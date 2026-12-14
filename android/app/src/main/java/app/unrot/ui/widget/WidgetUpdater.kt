package app.unrot.ui.widget

import android.app.AlarmManager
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
import app.unrot.data.TrustedTime
import app.unrot.detect.AppRule
import app.unrot.detect.ParserConfig
import app.unrot.ui.MainActivity
import java.time.ZoneId

/**
 * Keeps the home-screen widget current. The detector calls [request] when it saves a reel
 * (redrawn at once) or seconds on Home or Explore (redrawn at most every 30 s). After each draw
 * an alarm is set for a minute past midnight, so the new day shows; the widget's own 30-minute
 * update ([UnrotWidget]) is the fallback.
 */
object WidgetUpdater {
    private const val TAG = "UnrotWidget"
    private const val SECONDS_INTERVAL_MS = 30_000L
    /** The new-day redraw may come this much after its time (Android's shortest inexact window). */
    private const val NEW_DAY_WINDOW_MS = 10 * 60_000L
    private const val NEW_DAY_REQUEST = 1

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
        if (ids.isNotEmpty()) draw(context, manager, ids)
    }

    fun update(context: Context, manager: AppWidgetManager, ids: IntArray) = safely {
        if (ids.isNotEmpty()) draw(context, manager, ids)
    }

    /** The last widget was removed: no more new-day redraws. */
    fun cancelNewDay(context: Context) = safely {
        val alarm = PendingIntent.getBroadcast(
            context, NEW_DAY_REQUEST, newDayIntent(context, IntArray(0)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        ) ?: return@safely
        context.getSystemService(AlarmManager::class.java)?.cancel(alarm)
        alarm.cancel()
    }

    private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context))
        scheduleNewDay(context, manager)
    }

    /**
     * Sets (or moves) the alarm that redraws every widget a minute after the next midnight, so a
     * new day shows even if nothing else redraws it. Inexact (no exact-alarm permission) and it
     * doesn't wake the phone: it comes within [NEW_DAY_WINDOW_MS], or when the phone wakes up.
     * Timed on elapsedRealtime, like the trusted clock, so a changed clock doesn't move it.
     */
    private fun scheduleNewDay(context: Context, manager: AppWidgetManager) {
        val ids = manager.getAppWidgetIds(ComponentName(context, UnrotWidget::class.java))
        if (ids.isEmpty()) {
            cancelNewDay(context)
            return
        }
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val now = TrustedTime.now()
        val wait = WidgetText.newDayRedrawAt(now, ZoneId.systemDefault()) - now
        val alarm = PendingIntent.getBroadcast(
            context, NEW_DAY_REQUEST, newDayIntent(context, ids), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.setWindow(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + wait, NEW_DAY_WINDOW_MS, alarm)
    }

    /** An update for the widget receiver, by name: it isn't exported, so only Unrot and the system can send it one. */
    private fun newDayIntent(context: Context, ids: IntArray): Intent = Intent(context, UnrotWidget::class.java)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)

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
