package app.unrot.data

import android.content.SharedPreferences
import androidx.core.content.edit
import app.unrot.block.BedtimeWindow
import app.unrot.block.SessionPolicy

/** Settings for the pause before Reels, the stopping cue and bedtime (rules: block/SessionPolicy.kt). */
data class FrictionSettings(
    val pauseEnabled: Boolean = true,
    /** The question on the pause; empty = [SessionPolicy.DEFAULT_PROMPT]. */
    val prompt: String = "",
    /** The stopping cue comes after this many reels in one session; 0 = off. */
    val cueEvery: Int = SessionPolicy.DEFAULT_CUE_EVERY,
    val bedtimeEnabled: Boolean = false,
    /** Bedtime runs from this hour (0-23)... */
    val bedtimeStart: Int = SessionPolicy.DEFAULT_BEDTIME_START,
    /** ...until this hour; it crosses midnight when the end is before the start. */
    val bedtimeEnd: Int = SessionPolicy.DEFAULT_BEDTIME_END,
) {
    fun sanitized(): FrictionSettings = copy(
        prompt = SessionPolicy.cleanPrompt(prompt),
        cueEvery = SessionPolicy.validCue(cueEvery),
        bedtimeStart = bedtimeStart.mod(24),
        bedtimeEnd = bedtimeEnd.mod(24),
    )

    /** Bedtime as one setting, which changes like a limit (see [LimitChanges]). */
    val bedtime: BedtimeWindow get() = BedtimeWindow(bedtimeEnabled, bedtimeStart.mod(24), bedtimeEnd.mod(24))

    fun withBedtime(b: BedtimeWindow): FrictionSettings = copy(bedtimeEnabled = b.on, bedtimeStart = b.start, bedtimeEnd = b.end)
}

/** Today's Reels/Shorts opens (new sessions) and closes (Close on the pause or the cue), per app. */
data class FrictionToday(
    val date: String,
    val opens: Map<String, Int> = emptyMap(),
    val closes: Map<String, Int> = emptyMap(),
) {
    val totalOpens: Int get() = opens.values.sum()
    val totalCloses: Int get() = closes.values.sum()
}

/** How [Store] keeps friction in its SharedPreferences: settings, and "opens|DATE|pkg" / "closes|DATE|pkg" counts. */
internal object FrictionKeys {
    const val OPENS = "opens"
    const val CLOSES = "closes"

    fun read(prefs: SharedPreferences): FrictionSettings = FrictionSettings(
        pauseEnabled = prefs.getBoolean("pauseEnabled", true),
        prompt = prefs.getString("pausePrompt", null).orEmpty(),
        cueEvery = prefs.getInt("cueEvery", SessionPolicy.DEFAULT_CUE_EVERY),
        bedtimeEnabled = prefs.getBoolean("bedtimeEnabled", false),
        bedtimeStart = prefs.getInt("bedtimeStart", SessionPolicy.DEFAULT_BEDTIME_START),
        bedtimeEnd = prefs.getInt("bedtimeEnd", SessionPolicy.DEFAULT_BEDTIME_END),
    ).sanitized()

    /** Saves [settings] and returns them as saved (cleaned up). */
    fun write(prefs: SharedPreferences, settings: FrictionSettings): FrictionSettings {
        val s = settings.sanitized()
        prefs.edit {
            putBoolean("pauseEnabled", s.pauseEnabled)
            putString("pausePrompt", s.prompt)
            putInt("cueEvery", s.cueEvery)
            putBoolean("bedtimeEnabled", s.bedtimeEnabled)
            putInt("bedtimeStart", s.bedtimeStart)
            putInt("bedtimeEnd", s.bedtimeEnd)
        }
        return s
    }

    fun count(prefs: SharedPreferences, kind: String, date: String, pkg: String): Int = prefs.getInt(prefix(kind, date) + pkg, 0)

    /** Adds one to today's [kind] count for [pkg] and returns the new count. */
    fun bump(prefs: SharedPreferences, kind: String, date: String, pkg: String): Int {
        val n = count(prefs, kind, date, pkg) + 1
        prefs.edit { putInt(prefix(kind, date) + pkg, n) }
        return n
    }

    fun today(prefs: SharedPreferences, date: String): FrictionToday {
        val all = prefs.all
        return FrictionToday(date, ints(all, prefix(OPENS, date)), ints(all, prefix(CLOSES, date)))
    }

    /** Key prefixes of one day's counts, for "Reset today". */
    fun dayPrefixes(date: String): List<String> = listOf(prefix(OPENS, date), prefix(CLOSES, date))

    private fun prefix(kind: String, date: String) = "$kind|$date|"

    private fun ints(all: Map<String, *>, prefix: String): Map<String, Int> =
        all.filterKeys { it.startsWith(prefix) }
            .mapNotNull { (key, value) -> (value as? Int)?.let { key.removePrefix(prefix) to it } }
            .toMap()
}
