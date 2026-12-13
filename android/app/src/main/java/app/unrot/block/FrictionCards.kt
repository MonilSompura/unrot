package app.unrot.block

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * What the pause before Reels or the stopping cue shows. Showing the same [key] again keeps the
 * countdown; a new key starts a new card.
 */
data class FrictionCard(
    val kind: Kind,
    val pkg: String,
    val session: Long,
    /** Reels in the session when the cue came up (0 for the pause). */
    val reels: Int,
    val title: String,
    val caption: String,
    /** Continue unlocks after this many seconds. */
    val waitSeconds: Int,
) {
    enum class Kind { PAUSE, CUE }

    val key: String get() = "$kind|$pkg|$session|$reels"
}

/**
 * The pause (a dark interstitial like the block screen) and the stopping cue (a softer card over
 * the dimmed feed). Close is the big button; Continue unlocks after a countdown. Both swallow
 * touches, so the feed can't be scrolled past them. Main thread only; [Overlays] adds the window.
 */
internal class FrictionCardView(
    context: Context,
    card: FrictionCard,
    private val onClose: () -> Unit,
    private val onContinue: () -> Unit,
) {
    val key = card.key
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val pause = card.kind == FrictionCard.Kind.PAUSE
    private val title = text(context, if (pause) 26f else 22f, INK, medium = true)
    private val caption = text(context, 15f, INK_SECONDARY)
    private val closeButton = pill(context, primary = true)
    private val continueButton = pill(context, primary = false)
    private var secondsLeft = card.waitSeconds
    private var answered = false

    val root: View = FrameLayout(context).apply {
        isClickable = true // swallow touches so the feed underneath can't be scrolled
        setBackgroundColor(if (pause) PAUSE_BACKGROUND else CUE_SCRIM)
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = dp(if (pause) 32 else 28)
            setPadding(pad, pad, pad, pad)
            if (pause) {
                addView(text(context, 12f, INK_SECONDARY, medium = true).apply {
                    text = BRAND
                    letterSpacing = 0.12f
                })
                addView(space(context, 28))
            } else {
                background = GradientDrawable().apply {
                    setColor(CARD_COLOR)
                    cornerRadius = dp(28).toFloat()
                    setStroke(dp(1).coerceAtLeast(1), CARD_STROKE)
                }
            }
            addView(title)
            addView(space(context, if (pause) 12 else 8))
            addView(caption)
            addView(space(context, if (pause) 40 else 28))
            addView(closeButton, pillParams())
            addView(space(context, 12))
            addView(continueButton, pillParams())
        }
        val params = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER)
        if (!pause) {
            params.marginStart = dp(24)
            params.marginEnd = dp(24)
        }
        addView(column, params)
    }

    private val tick: Runnable = object : Runnable {
        override fun run() {
            val ready = secondsLeft <= 0
            continueButton.text = FrictionText.continueLabel(secondsLeft)
            continueButton.isEnabled = ready
            continueButton.setTextColor(if (ready) INK else INK_SECONDARY)
            if (!ready) {
                secondsLeft--
                handler.postDelayed(this, 1000)
            }
        }
    }

    init {
        closeButton.text = FrictionText.CLOSE
        closeButton.setOnClickListener {
            if (!answered) {
                answered = true
                onClose()
            }
        }
        continueButton.setOnClickListener {
            if (!answered && secondsLeft <= 0) {
                answered = true
                onContinue()
            }
        }
        update(card)
        tick.run()
    }

    fun update(card: FrictionCard) {
        title.text = card.title
        caption.text = card.caption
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
        setTextColor(if (primary) ON_INK else INK)
        isClickable = true
        isFocusable = true
        val shape = GradientDrawable().apply {
            cornerRadius = dp(100).toFloat()
            if (primary) setColor(INK) else setStroke(dp(1).coerceAtLeast(1), PILL_STROKE)
        }
        background = RippleDrawable(ColorStateList.valueOf(if (primary) 0x22000000 else 0x22FFFFFF), shape, shape)
    }

    private companion object {
        const val BRAND = "UNROT"
        // The block screen's palette (Overlays.BlockView).
        const val INK = 0xFFEFEFEF.toInt()
        const val INK_SECONDARY = 0xFF9C9C9C.toInt()
        const val ON_INK = 0xFF111112.toInt()
        const val PILL_STROKE = 0xFF3A3A3A.toInt()
        const val PAUSE_BACKGROUND = 0xF7111112.toInt()
        // The cue is softer: the feed stays faintly visible around a card.
        const val CUE_SCRIM = 0xB3111112.toInt()
        const val CARD_COLOR = 0xFA191919.toInt()
        const val CARD_STROKE = 0x26FFFFFF
    }
}
