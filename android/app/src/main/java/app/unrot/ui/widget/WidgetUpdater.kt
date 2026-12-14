package app.unrot.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import app.unrot.R
import app.unrot.block.Budget
import app.unrot.data.Store
import app.unrot.detect.AppRule
import app.unrot.detect.ParserConfig
import app.unrot.ui.MainActivity

/**
 * Keeps the home-screen widget current. The detector calls [request] when it saves a reel
 * (redrawn at once) or seconds on Home or Explore (redrawn at most every 30 s). The widget's
 * own 30-minute update ([UnrotWidget]) covers the switch to a new day.
 */
object WidgetUpdater {
    private const val TAG = "UnrotWidget"
    private const val SECONDS_INTERVAL_MS = 30_000L

    private val main = Handler(Looper.getMainLooper())
    private val throttle = Throttle(SECONDS_INTERVAL_MS)
    @Volatile private var appContext: Context? = null
    @Volatile private var rules: List<AppRule>? = null

    private val meters = mapOf(
        Budget.Level.NORMAL to R.id.widget_meter,
        Budget.Level.WARNING to R.id.widget_meter_warning,
        Budget.Level.USED to R.id.widget_meter_used,
    )

    private val redraw = Runnable {
        synchronized(throttle) { throttle.ran(SystemClock.uptimeMillis()) }
        appContext?.let(::updateAll)
    }

    /** Asks for a redraw: right away when [now] (a reel was counted), otherwise within 30 s. Any thread. */
    fun request(context: Context, now: Boolean = false) {
        appContext = context.applicationContext
        synchronized(throttle) {
            val delay = throttle.request(SystemClock.uptimeMillis(), urgent = now) ?: return
            main.removeCallbacks(redraw)
            main.postDelayed(redraw, delay)
        }
    }

    /** Draws every placed Unrot widget. Does nothing when none is placed. */
    fun updateAll(context: Context) = safely {
        val manager = AppWidgetManager.getInstance(context) ?: return@safely
        val ids = manager.getAppWidgetIds(ComponentName(context, UnrotWidget::class.java))
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context))
    }

    fun update(context: Context, manager: AppWidgetManager, ids: IntArray) = safely {
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context))
    }

    private fun views(context: Context): RemoteViews {
        Store.init(context)
        // refreshToday() also starts a new day after midnight.
        val content = WidgetText.build(Store.refreshToday(), Store.settings.value, rules(context))
        return RemoteViews(context.packageName, R.layout.widget_unrot).apply {
            setTextViewText(R.id.widget_count, content.count)
            setTextViewText(R.id.widget_caption, content.caption)
            setTextViewText(R.id.widget_emoji, content.emoji)
            setTextViewText(R.id.widget_timers, content.timers)
            setViewVisibility(R.id.widget_timers, if (content.timers.isEmpty()) View.GONE else View.VISIBLE)
            // RemoteViews can't recolor a bar before Android 12, so there's one bar per color.
            meters.forEach { (level, id) ->
                setViewVisibility(id, if (level == content.level) View.VISIBLE else View.GONE)
                setProgressBar(id, WidgetText.PROGRESS_MAX, content.progress, false)
            }
            setContentDescription(R.id.widget_root, content.description)
            setOnClickPendingIntent(R.id.widget_root, openApp(context))
        }
    }

    /** Opens Unrot like its launcher icon does (brings it to the front if it's already open). */
    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun rules(context: Context): List<AppRule> = rules
        ?: context.assets.open(ParserConfig.ASSET).bufferedReader().use { ParserConfig.parse(it.readText()) }.also { rules = it }

    /** Never crash the app, and with it the detector, over a widget: log and carry on. */
    private inline fun safely(block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not update the widget", e)
        }
    }
}
