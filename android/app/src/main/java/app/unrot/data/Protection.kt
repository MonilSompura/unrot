package app.unrot.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import app.unrot.BuildConfig
import app.unrot.block.OffTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.ZoneId

/** Today's time with protection off, and the reason behind most of it. */
data class OffToday(val seconds: Int = 0, val reason: OffTime.Reason? = null)

/**
 * Records when Unrot's detector was off (switched off in Settings, force-stopped, or stopped by
 * the phone). While it runs it leaves a [heartbeat] every minute; when it's switched off it marks
 * the time. When it comes back, [onConnected] adds the gap to that day's off time. Kept on the
 * phone only.
 */
object Protection {
    const val HEARTBEAT_MS = OffTime.HEARTBEAT_MS
    private const val TAG = "UnrotProtection"
    private const val PREFS = "unrot_protection"
    private const val HEARTBEAT = "heartbeat"
    private const val OFF_SINCE = "offSince"
    private const val LAST_REASON = "lastReason"
    private const val OFF_PREFIX = "off|"
    private const val EXITS = 5

    private var prefs: SharedPreferences? = null
    private val _today = MutableStateFlow(OffToday())
    val today: StateFlow<OffToday> = _today.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        refresh()
    }

    /** Proof of life while the detector runs. */
    @Synchronized
    fun heartbeat() {
        prefs?.edit { putString(HEARTBEAT, TrustedTime.mark().encode()) }
    }

    /** The detector is being switched off (onUnbind, onDestroy). Written at once: the process may go next. */
    @Synchronized
    fun onTurnedOff() {
        val p = prefs ?: return
        if (p.contains(OFF_SINCE)) return
        p.edit(commit = true) { putString(OFF_SINCE, TrustedTime.mark().encode()) }
    }

    /** The detector is back: records the gap since it went off, if any, and returns it. Never throws. */
    @Synchronized
    fun onConnected(context: Context): OffTime.Period? = try {
        record(context)
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not record the off time", e)
        prefs?.edit { remove(OFF_SINCE) } // a stale mark would turn into a huge gap next time
        null
    }

    private fun record(context: Context): OffTime.Period? {
        val p = prefs ?: return null
        val offSince = p.getString(OFF_SINCE, null)?.let(OffTime.Mark::decode)
        val heartbeat = p.getString(HEARTBEAT, null)?.let(OffTime.Mark::decode)
        val exits = if (offSince == null && heartbeat != null) recentExits(context, heartbeat.pid) else emptyList()
        val now = TrustedTime.mark()
        val period = OffTime.period(now, offSince, heartbeat, exits)
        p.edit {
            remove(OFF_SINCE)
            putString(HEARTBEAT, now.encode())
            if (period != null) {
                OffTime.secondsByDay(period.fromMs, period.toMs, ZoneId.systemDefault()).forEach { (day, seconds) ->
                    val key = "$OFF_PREFIX$day|${period.reason.name}"
                    putInt(key, p.getInt(key, 0) + seconds)
                }
                putString(LAST_REASON, period.reason.name) // kept for debugging; the banner shows the main reason
            }
        }
        refresh()
        return period
    }

    /** Re-reads today's off time (also after midnight). */
    @Synchronized
    fun refresh() {
        val p = prefs ?: return
        val prefix = todayPrefix()
        val byReason = p.all.mapNotNull { (key, value) ->
            if (!key.startsWith(prefix)) return@mapNotNull null
            val reason = OffTime.Reason.entries.find { it.name == key.removePrefix(prefix) }
            if (reason != null && value is Int) reason to value else null
        }.toMap()
        _today.value = OffToday(byReason.values.sum(), OffTime.mainReason(byReason))
    }

    /** Debug builds only, like [Store.resetToday]. */
    @Synchronized
    fun resetToday() {
        val p = prefs ?: return
        if (!BuildConfig.DEBUG) return
        val prefix = todayPrefix()
        p.edit { p.all.keys.filter { it.startsWith(prefix) }.forEach { remove(it) } }
        refresh()
    }

    private fun todayPrefix() = "$OFF_PREFIX${TrustedTime.today()}|"

    /** How the app's process with [pid] died, newest first (Android 11+). None for a mark without a pid. */
    private fun recentExits(context: Context, pid: Int): List<OffTime.Exit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || pid == OffTime.NO_PID) return emptyList()
        return try {
            context.getSystemService(ActivityManager::class.java)
                ?.getHistoricalProcessExitReasons(context.packageName, pid, EXITS)
                .orEmpty()
                .map { OffTime.Exit(it.pid, it.timestamp, it.reason == ApplicationExitInfo.REASON_USER_REQUESTED) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "No exit reasons", e)
            emptyList()
        }
    }
}
