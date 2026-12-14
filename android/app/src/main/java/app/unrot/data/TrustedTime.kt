package app.unrot.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import app.unrot.block.OffTime
import app.unrot.block.TrustedClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The app's clock: [TrustedClock] fed with the phone's clocks, its state kept in prefs. Use it
 * for anything a changed date or time could abuse: day keys, break expiry, ISO weeks, the moment a
 * loosened limit takes effect. Dates use the phone's time zone, which may change (travel).
 */
object TrustedTime {
    private const val PREFS = "unrot_clock"
    private const val KEY = "state"
    private const val SAVE_EVERY_MS = 60_000L

    private var prefs: SharedPreferences? = null
    private var boot = TrustedClock.UNKNOWN_BOOT
    private var state: TrustedClock.State? = null
    private var savedAtElapsed = -SAVE_EVERY_MS

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        boot = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, TrustedClock.UNKNOWN_BOOT)
        } catch (e: RuntimeException) {
            TrustedClock.UNKNOWN_BOOT
        }
        state = p.getString(KEY, null)?.let(TrustedClock.State::decode)
        prefs = p
        now()
    }

    /** Trusted milliseconds since the epoch (the plain wall clock until [init] runs). */
    @Synchronized
    fun now(): Long {
        val p = prefs ?: return System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val reading = TrustedClock.read(System.currentTimeMillis(), elapsed, boot, state)
        state = reading.state
        if (reading.newBoot || elapsed - savedAtElapsed >= SAVE_EVERY_MS) {
            p.edit { putString(KEY, reading.state.encode()) }
            savedAtElapsed = elapsed
        }
        return reading.ms
    }

    fun today(): LocalDate = dateOf(now())

    fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    /** The trusted local time of day, e.g. for bedtime. */
    fun localTime(): java.time.LocalTime = Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault()).toLocalTime()

    /** A trusted time on the phone's own clock, for showing it ("Until 14:05"). */
    fun toWall(ms: Long): Long = ms + (System.currentTimeMillis() - now())

    /** Every clock at once, and this process's pid, for the protection heartbeat. */
    @Synchronized
    fun mark(): OffTime.Mark = OffTime.Mark(
        now(), System.currentTimeMillis(), SystemClock.elapsedRealtime(), SystemClock.uptimeMillis(), boot, android.os.Process.myPid(),
    )
}
