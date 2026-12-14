package app.unrot.block

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The floating counter bubble and the full-screen block screen. Both are accessibility
 * overlays (no "display over other apps" permission). Call only on the main thread.
 */
class Overlays(
    private val service: AccessibilityService,
    private val onBubbleLongPress: () -> Unit,
    /** Saved bubble position (offset from right, from top, px); null = default. */
    private val bubblePosition: () -> Pair<Int, Int>?,
    private val onBubbleMoved: (x: Int, y: Int) -> Unit,
    private val onGoBack: () -> Unit,
    private val onStartBreak: () -> Unit,
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private val themed = ContextThemeWrapper(service, android.R.style.Theme_Material)
    private var bubble: BubbleView? = null
    private var block: BlockView? = null
    private var blockBottom: Int? = null
    private var card: FrictionCardView? = null
    private var cardBottom: Int? = null

    @Volatile var bubbleVisible = false
        private set
    @Volatile var blockVisible = false
        private set
    /** The pause before Reels or the stopping cue is up. */
    @Volatile var cardVisible = false
        private set
    val anyVisible: Boolean get() = bubbleVisible || blockVisible || cardVisible

    /** Shows or updates the floating counter. Tap it to expand; hold it to save a screen dump. */
    fun showBubble(state: BubbleState) {
        if (cardVisible) return // the pause and the cue keep the screen to themselves
        val view = bubble ?: BubbleView(themed).takeIf { add(it.root, it.params) }?.also {
            bubble = it
            bubbleVisible = true
        } ?: return
        view.update(state)
    }

    fun hideBubble() {
        bubble?.let {
            it.dispose()
            remove(it.root)
        }
        bubble = null
        bubbleVisible = false
    }

    /** What the block screen says: a big [figure] ("24"), its [caption] ("of 20 reels"), a title and a message. */
    data class BlockContent(val figure: String, val caption: String, val title: String, val message: String)

    /**
     * Shows the block screen. If [bottom] is given (top of the app's tab bar, in screen pixels),
     * the block stops there so the other tabs stay usable.
     */
    fun showBlock(content: BlockContent, breakAvailable: Boolean, bottom: Int?) {
        val view = block ?: BlockView(themed, onGoBack, onStartBreak).takeIf { add(it.root, blockParams(bottom)) }?.also {
            block = it
            blockVisible = true
            blockBottom = bottom
        } ?: return
        if (bottom != blockBottom) {
            update(view.root, blockParams(bottom))
            blockBottom = bottom
        }
        view.update(content, breakAvailable)
    }

    fun hideBlock() {
        block?.let {
            it.dispose()
            remove(it.root)
        }
        block = null
        blockBottom = null
        blockVisible = false
    }

    /**
     * Shows the pause before Reels or the stopping cue ([FrictionCardView]) in the block screen's
     * window, stopping at [bottom] like the block. The same card again only moves; a new one
     * starts its own countdown.
     */
    fun showCard(content: FrictionCard, bottom: Int?, onClose: () -> Unit, onContinue: () -> Unit) {
        val shown = card
        if (shown != null && shown.key == content.key) {
            if (bottom != cardBottom) {
                update(shown.root, blockParams(bottom))
                cardBottom = bottom
            }
            shown.update(content)
            return
        }
        hideCard()
        hideBubble()
        val view = FrictionCardView(themed, content, onClose, onContinue)
        if (!add(view.root, blockParams(bottom))) {
            view.dispose()
            return
        }
        card = view
        cardBottom = bottom
        cardVisible = true
    }

    fun hideCard() {
        card?.let {
            it.dispose()
            remove(it.root)
        }
        card = null
        cardBottom = null
        cardVisible = false
    }

    fun hideAll() {
        hideBubble()
        hideBlock()
        hideCard()
    }

    /** The floating counter: a small pill ("🧠 12" or "⏱ 11:48") that expands into today's limits. */
    private inner class BubbleView(private val ctx: Context) {
        private val handler = Handler(Looper.getMainLooper())
        private var expanded = false
        private var state: BubbleState? = null
        private var rows: List<Pair<String, String>> = emptyList()
        private val shape = GradientDrawable().apply {
            setColor(0xEB111112.toInt())
            setStroke(dp(1).coerceAtLeast(1), 0x26FFFFFF)
        }
        private val header = TextView(ctx).apply {
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(INK_DARK)
        }
        private val list = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        private val collapse = Runnable { setExpanded(false) }

        val params: WindowManager.LayoutParams = bubbleParams().apply {
            bubblePosition()?.let { (px, py) ->
                x = px
                y = py
            }
        }

        val root: View = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = shape
            addView(header)
            addView(list)
            setOnTouchListener(DragTapHold())
        }

        /** Tap = expand/collapse, hold still = save a dump, drag = move the bubble anywhere. */
        private inner class DragTapHold : View.OnTouchListener {
            private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
            private var downX = 0f
            private var downY = 0f
            private var startX = 0
            private var startY = 0
            private var dragging = false
            private var held = false
            private val hold = Runnable {
                held = true
                onBubbleLongPress()
            }

            override fun onTouch(v: View, e: android.view.MotionEvent): Boolean {
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX
                        downY = e.rawY
                        startX = params.x
                        startY = params.y
                        dragging = false
                        held = false
                        if (app.unrot.BuildConfig.DEBUG) handler.postDelayed(hold, android.view.ViewConfiguration.getLongPressTimeout().toLong())
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (!dragging && !held && (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop)) {
                            dragging = true
                            handler.removeCallbacks(hold)
                            handler.removeCallbacks(collapse)
                        }
                        if (dragging) {
                            val metrics = service.resources.displayMetrics
                            // gravity is TOP|END, so x is the distance from the right edge
                            params.x = (startX - dx.toInt()).coerceIn(0, (metrics.widthPixels - v.width).coerceAtLeast(0))
                            params.y = (startY + dy.toInt()).coerceIn(0, (metrics.heightPixels - v.height).coerceAtLeast(0))
                            update(v, params)
                        }
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        handler.removeCallbacks(hold)
                        when {
                            dragging -> {
                                onBubbleMoved(params.x, params.y)
                                if (expanded) handler.postDelayed(collapse, AUTO_COLLAPSE_MS)
                            }
                            !held -> {
                                v.performClick()
                                setExpanded(!expanded)
                            }
                        }
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(hold)
                }
                return true
            }
        }

        init {
            setExpanded(false)
        }

        fun update(state: BubbleState) {
            this.state = state
            showHeader()
            if (state.rows != rows) {
                rows = state.rows
                list.removeAllViews()
                rows.forEach { (label, value) -> list.addView(row(ctx, label, value)) }
            }
        }

        /** Collapsed: the icon or count. Expanded: the title ("Today") over the rows. */
        private fun showHeader() {
            val s = state ?: return
            val text = if (expanded) s.title else s.collapsed
            if (header.text.toString() != text) header.text = text
            header.setTextColor(if (expanded) INK_SECONDARY_DARK else INK_DARK)
            header.textSize = if (expanded) 12f else 14f
            header.letterSpacing = if (expanded) 0.1f else 0f
        }

        private fun setExpanded(on: Boolean) {
            expanded = on
            showHeader()
            handler.removeCallbacks(collapse)
            list.visibility = if (on) View.VISIBLE else View.GONE
            shape.cornerRadius = if (on) dp(18).toFloat() else dp(100).toFloat()
            if (on) {
                root.setPadding(dp(16), dp(12), dp(16), dp(12))
                header.setPadding(0, 0, 0, dp(6))
                root.minimumWidth = dp(200)
                handler.postDelayed(collapse, AUTO_COLLAPSE_MS)
            } else {
                root.setPadding(dp(13), dp(7), dp(13), dp(7))
                header.setPadding(0, 0, 0, 0)
                root.minimumWidth = 0
            }
        }

        private fun row(context: Context, label: String, value: String) = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
            addView(TextView(context).apply {
                text = label
                textSize = 13f
                setTextColor(INK_SECONDARY_DARK)
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(TextView(context).apply {
                text = value
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(INK_DARK)
                setPadding(dp(16), 0, 0, 0)
            })
        }

        fun dispose() = handler.removeCallbacksAndMessages(null)
    }

    private fun bubbleParams() = WindowManager.LayoutParams(
        WRAP_CONTENT, WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.END
        x = dp(12)
        y = dp(140)
    }

    private fun blockParams(bottom: Int?) = WindowManager.LayoutParams(
        MATCH_PARENT, bottom ?: MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP
        y = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    /** Never crash the service over an overlay: if Android refuses it, log and carry on. */
    private fun add(view: View, params: WindowManager.LayoutParams): Boolean = try {
        wm.addView(view, params)
        true
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not show overlay", e)
        false
    }

    private fun update(view: View, params: WindowManager.LayoutParams) {
        try {
            wm.updateViewLayout(view, params)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not resize overlay", e)
        }
    }

    private fun remove(view: View) {
        try {
            wm.removeView(view)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not remove overlay", e)
        }
    }

    private fun dp(value: Int) = (value * service.resources.displayMetrics.density).toInt()

    /** The block screen: a calm, dark interstitial with one clear way out and one (rare) way through. */
    private class BlockView(
        context: Context,
        onGoBack: () -> Unit,
        private val onStartBreak: () -> Unit,
    ) {
        private val handler = Handler(Looper.getMainLooper())
        private val density = context.resources.displayMetrics.density
        private val count = text(context, 72f, INK_DARK, medium = true)
        private val ofBudget = text(context, 16f, INK_SECONDARY_DARK)
        private val title = text(context, 22f, INK_DARK, medium = true)
        private val message = text(context, 15f, INK_SECONDARY_DARK)
        private val breakButton = pill(context, primary = false)
        private val breakCaption = text(context, 13f, INK_SECONDARY_DARK)
        private var countdown = NOT_STARTED

        val root: View = FrameLayout(context).apply {
            setBackgroundColor(0xF7111112.toInt())
            isClickable = true // swallow touches so the feed underneath can't be scrolled
            val column = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                val pad = dp(32)
                setPadding(pad, pad, pad, pad)
                addView(text(context, 12f, INK_SECONDARY_DARK, medium = true).apply {
                    text = "UNROT"
                    letterSpacing = 0.12f
                })
                addView(space(context, 28))
                addView(count)
                addView(ofBudget)
                addView(space(context, 28))
                addView(title)
                addView(space(context, 10))
                addView(message)
                addView(space(context, 40))
                addView(pill(context, primary = true).apply {
                    text = "Go back"
                    setOnClickListener { onGoBack() }
                }, pillParams())
                addView(space(context, 12))
                addView(breakButton, pillParams())
                addView(space(context, 10))
                addView(breakCaption)
            }
            addView(column, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
        }

        init {
            breakButton.setOnClickListener {
                when (countdown) {
                    NOT_STARTED -> {
                        countdown = Budget.BREAK_WAIT_SECONDS
                        tick.run()
                    }
                    0 -> onStartBreak()
                }
            }
        }

        private val tick: Runnable = object : Runnable {
            override fun run() {
                if (countdown > 0) {
                    breakButton.isEnabled = false
                    breakButton.setTextColor(INK_SECONDARY_DARK)
                    breakButton.text = "Wait ${countdown}s"
                    countdown--
                    handler.postDelayed(this, 1000)
                } else {
                    breakButton.isEnabled = true
                    breakButton.setTextColor(INK_DARK)
                    breakButton.text = "Start ${Budget.BREAK_MINUTES}-minute break"
                }
            }
        }

        fun update(content: BlockContent, breakAvailable: Boolean) {
            count.text = content.figure
            ofBudget.text = content.caption
            title.text = content.title
            message.text = content.message
            val v = if (breakAvailable) View.VISIBLE else View.GONE
            breakButton.visibility = v
            breakCaption.visibility = v
            breakCaption.text = "One break a week"
            if (countdown == NOT_STARTED) breakButton.text = "Take a ${Budget.BREAK_MINUTES}-minute break"
        }

        fun dispose() = handler.removeCallbacksAndMessages(null)

        private fun dp(v: Int) = (v * density).toInt()

        private fun space(context: Context, heightDp: Int) =
            View(context).apply { layoutParams = LinearLayout.LayoutParams(1, dp(heightDp)) }

        private fun pillParams() = LinearLayout.LayoutParams(MATCH_PARENT, dp(56)).apply {
            marginStart = dp(8)
            marginEnd = dp(8)
        }

        private fun text(context: Context, size: Float, color: Int, medium: Boolean = false) = TextView(context).apply {
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(color)
            if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

        private fun pill(context: Context, primary: Boolean) = TextView(context).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (primary) 0xFF111112.toInt() else INK_DARK)
            isClickable = true
            isFocusable = true
            val shape = GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                if (primary) setColor(INK_DARK) else setStroke(dp(1).coerceAtLeast(1), 0xFF3A3A3A.toInt())
            }
            background = RippleDrawable(ColorStateList.valueOf(if (primary) 0x22000000 else 0x22FFFFFF), shape, shape)
        }

        companion object {
            const val NOT_STARTED = -1
        }
    }

    private companion object {
        const val TAG = "UnrotOverlay"
        const val INK_DARK = 0xFFEFEFEF.toInt()
        const val INK_SECONDARY_DARK = 0xFF9C9C9C.toInt()
        const val AUTO_COLLAPSE_MS = 6000L
    }
}
