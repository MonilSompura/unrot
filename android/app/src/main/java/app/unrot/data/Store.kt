package app.unrot.data

import android.content.Context
import android.content.SharedPreferences
import app.unrot.BuildConfig
import app.unrot.block.BedtimeWindow
import app.unrot.block.Budget
import app.unrot.block.SessionPolicy
import app.unrot.block.SettingChanges.Limit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val budget: Int = 30,
    val blockEnabled: Boolean = true,
    val beastMode: Boolean = false,
    val bubbleEnabled: Boolean = true,
    /** Daily minutes per timed surface ("<package>/<key>"); missing = the tab's default, 0 = no limit. */
    val timeLimits: Map<String, Int> = emptyMap(),
    /** Where the user dragged the floating counter: offset from the right and top edges, px (-1 = default). */
    val bubbleX: Int = -1,
    val bubbleY: Int = -1,
) {
    fun limitMinutes(tab: app.unrot.detect.TimedTab): Int = timeLimits[tab.surface] ?: tab.defaultMinutes
}

data class Today(
    val date: String,
    val perApp: Map<String, Int>,
    /** Seconds used today per timed surface ("<package>/<key>"). */
    val seconds: Map<String, Int> = emptyMap(),
) {
    val total: Int get() = perApp.values.sum()
    fun secondsOn(surface: String): Int = seconds[surface] ?: 0
}

data class BreakState(val until: Long = 0L, val lastWeek: String? = null)

data class DebugInfo(
    val eventsByType: Map<String, Long> = emptyMap(),
    val lastFeedId: String? = null,
    val lastSignatureHash: String? = null,
    val learnedIds: Map<String, String> = emptyMap(),
    val log: List<String> = emptyList(),
)

/**
 * Everything the app keeps, on this phone only (SharedPreferences). Shared by the detector
 * service and the UI, which run in the same process.
 */
object Store {
    private const val PREFS = "unrot"
    private lateinit var prefs: SharedPreferences

    private val _settings = MutableStateFlow(AppSettings())
    private val _today = MutableStateFlow(Today(TrustedTime.today().toString(), emptyMap()))
    private val _breaks = MutableStateFlow(BreakState())
    private val _debug = MutableStateFlow(DebugInfo())

    private val _consented = MutableStateFlow(false)
    /** The user agreed to the disclosure in the app. The service reads nothing before this. */
    val consented: StateFlow<Boolean> = _consented.asStateFlow()

    val settings: StateFlow<AppSettings> = _settings.asStateFlow()
    val today: StateFlow<Today> = _today.asStateFlow()
    val breaks: StateFlow<BreakState> = _breaks.asStateFlow()
    val debug: StateFlow<DebugInfo> = _debug.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        TrustedTime.init(context)
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _consented.value = prefs.getBoolean("consentGiven", false)
        loadInstead()
        _settings.value = AppSettings(
            budget = prefs.getInt("budget", 30),
            blockEnabled = prefs.getBoolean("blockEnabled", true),
            beastMode = prefs.getBoolean("beastMode", false),
            bubbleEnabled = prefs.getBoolean("bubbleEnabled", true),
            bubbleX = prefs.getInt("bubbleX", -1),
            bubbleY = prefs.getInt("bubbleY", -1),
            timeLimits = prefs.all
                .filterKeys { it.startsWith(LIMIT_PREFIX) }
                .mapNotNull { (key, value) -> (value as? Int)?.let { key.removePrefix(LIMIT_PREFIX) to it } }
                .toMap(),
        )
        // Saved in the phone's language by older versions ("٢٠٢٦-W٥٠"): read as "2026-W50".
        _breaks.value = BreakState(prefs.getLong("breakUntil", 0L), prefs.getString("lastBreakWeek", null)?.let(Budget::asciiDigits))
        LimitChanges.init(context, History.firstDay(prefs.all))
        Protection.init(context)
        loadFriction() // before refreshToday(): a waiting bedtime change may land on it
        refreshToday()
    }

    /** Re-reads today's counts. Also handles the switch to a new day at midnight. */
    @Synchronized
    fun refreshToday(): Today {
        val now = TrustedTime.now()
        LimitChanges.applyDue(now) // a loosened limit takes effect on the next (trusted) day
        val date = TrustedTime.dateOf(now).toString()
        val all = prefs.all
        return Today(date, intsWithPrefix(all, countPrefix(date)), intsWithPrefix(all, secondsPrefix(date)))
            .also { _today.value = it }
    }

    @Synchronized
    fun increment(pkg: String): Today {
        val key = countPrefix(TrustedTime.today().toString()) + pkg
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
        return refreshToday()
    }

    /** Adds [seconds] of use to a timed surface (e.g. Instagram Home) for today. */
    @Synchronized
    fun addSeconds(surface: String, seconds: Int): Today {
        if (seconds <= 0) return _today.value
        val key = secondsPrefix(TrustedTime.today().toString()) + surface
        prefs.edit().putInt(key, prefs.getInt(key, 0) + seconds).apply()
        return refreshToday()
    }

    /** Reels and timed seconds for each of the last [days] days, oldest first (today last). */
    @Synchronized
    fun history(days: Int): List<DayUsage> = History.lastDays(prefs.all, TrustedTime.today(), days)

    /** Goes up with each [resetToday], so the detector also forgets today's Reels sessions (kept in memory). */
    @Volatile var resets = 0
        private set

    /** A test tool: debug builds only, and never in Beast Mode. */
    @Synchronized
    fun resetToday() {
        if (!BuildConfig.DEBUG || _settings.value.beastMode) return
        Protection.resetToday()
        val date = TrustedTime.today().toString()
        val prefixes = listOf(countPrefix(date), secondsPrefix(date)) + FrictionKeys.dayPrefixes(date)
        val editor = prefs.edit()
        prefs.all.keys.filter { k -> prefixes.any { k.startsWith(it) } }.forEach(editor::remove)
        editor.apply()
        resets++
        refreshToday()
        refreshFrictionToday()
    }

    @Synchronized
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val s = transform(_settings.value).let { t ->
            t.copy(
                budget = t.budget.coerceIn(Budget.MIN_BUDGET, Budget.MAX_BUDGET),
                timeLimits = t.timeLimits.mapValues { it.value.coerceIn(0, Budget.MAX_TIME_MINUTES) },
            )
        }
        val editor = prefs.edit()
            .putInt("budget", s.budget)
            .putBoolean("blockEnabled", s.blockEnabled)
            .putBoolean("beastMode", s.beastMode)
            .putBoolean("bubbleEnabled", s.bubbleEnabled)
            .putInt("bubbleX", s.bubbleX)
            .putInt("bubbleY", s.bubbleY)
        s.timeLimits.forEach { (surface, minutes) -> editor.putInt(LIMIT_PREFIX + surface, minutes) }
        editor.apply()
        _settings.value = s
    }

    @Synchronized
    fun startBreak(nowMillis: Long) {
        val b = BreakState(nowMillis + Budget.BREAK_MINUTES * 60_000L, Budget.isoWeek(TrustedTime.dateOf(nowMillis)))
        prefs.edit().putLong("breakUntil", b.until).putString("lastBreakWeek", b.lastWeek).apply()
        _breaks.value = b
    }

    // ---- Friction: the pause before Reels, the stopping cue and bedtime (keys in data/Friction.kt)

    private val _friction = MutableStateFlow(FrictionSettings())
    private val _frictionToday = MutableStateFlow(FrictionToday(TrustedTime.today().toString()))
    val friction: StateFlow<FrictionSettings> = _friction.asStateFlow()
    /** Today's Reels/Shorts opens and closes, per app. */
    val frictionToday: StateFlow<FrictionToday> = _frictionToday.asStateFlow()

    private fun loadFriction() {
        _friction.value = FrictionKeys.read(prefs)
        refreshFrictionToday()
    }

    /**
     * Changes the pause, its question and the cue at once. A bedtime change goes through
     * [LimitChanges] like a limit: a looser one waits until tomorrow, and in Beast Mode none is
     * taken while bedtime is on (checked at the moment of the call).
     */
    @Synchronized
    fun updateFriction(transform: (FrictionSettings) -> FrictionSettings) {
        val before = _friction.value
        val wanted = transform(before)
        _friction.value = FrictionKeys.write(prefs, wanted.withBedtime(before.bedtime))
        if (wanted.bedtime != before.bedtime) LimitChanges.request(Limit.Bedtime, wanted.bedtime.value)
    }

    /** Sets bedtime as [LimitChanges] decided: a change it allows now, or a waiting one whose time came. */
    @Synchronized
    internal fun setBedtime(bedtime: BedtimeWindow) {
        _friction.value = FrictionKeys.write(prefs, _friction.value.withBedtime(bedtime))
    }

    /** In Beast Mode, bedtime can't change while it's on. Read now, on the trusted clock. */
    @Synchronized
    fun bedtimeLocked(): Boolean {
        val f = _friction.value
        return SessionPolicy.bedtimeLocked(_settings.value.beastMode, f.bedtimeEnabled, TrustedTime.localTime(), f.bedtimeStart, f.bedtimeEnd)
    }

    /** Records a new Reels/Shorts session ("open") in [pkg]; returns today's opens there. */
    @Synchronized
    fun addOpen(pkg: String): Int =
        FrictionKeys.bump(prefs, FrictionKeys.OPENS, TrustedTime.today().toString(), pkg).also { refreshFrictionToday() }

    /** Records a Close on the pause or the stopping cue in [pkg]. */
    @Synchronized
    fun addClose(pkg: String): Int =
        FrictionKeys.bump(prefs, FrictionKeys.CLOSES, TrustedTime.today().toString(), pkg).also { refreshFrictionToday() }

    @Synchronized
    fun opensToday(pkg: String): Int = FrictionKeys.count(prefs, FrictionKeys.OPENS, TrustedTime.today().toString(), pkg)

    /** Re-reads today's opens and closes; also moves to the new day after midnight. */
    @Synchronized
    fun refreshFrictionToday(): FrictionToday =
        FrictionKeys.today(prefs, TrustedTime.today().toString()).also { _frictionToday.value = it }

    fun publishDebug(info: DebugInfo) {
        _debug.value = info
    }

    private fun countPrefix(date: String) = "count|$date|"
    private fun secondsPrefix(date: String) = "secs|$date|"
    private const val LIMIT_PREFIX = "limit|"

    private fun intsWithPrefix(all: Map<String, *>, prefix: String): Map<String, Int> =
        all.filterKeys { it.startsWith(prefix) }
            .mapNotNull { (key, value) -> (value as? Int)?.let { key.removePrefix(prefix) to it } }
            .toMap()

    // ---- doing something instead (shared by the "instead" features) ----

    private val _plan = MutableStateFlow(InsteadPlan())
    /** The if-then plan shown at the urge. */
    val plan: StateFlow<InsteadPlan> = _plan.asStateFlow()

    private val _contact = MutableStateFlow<Contact?>(null)
    /** The person the reach-out option messages. */
    val contact: StateFlow<Contact?> = _contact.asStateFlow()

    private val _insteadToday = MutableStateFlow(InsteadDay("", emptyMap(), 0))
    /** What was done instead today (refreshed on every record). */
    val insteadToday: StateFlow<InsteadDay> = _insteadToday.asStateFlow()

    @Synchronized
    fun loadInstead() {
        _plan.value = InsteadPlan(prefs.getString("planIdea", "walk") ?: "walk", prefs.getString("planCustom", null))
        val name = prefs.getString("contactName", null)
        val phone = prefs.getString("contactPhone", null)
        _contact.value = if (name != null && phone != null) Contact(name, phone) else null
        refreshInstead()
    }

    @Synchronized
    fun setPlan(plan: InsteadPlan) {
        prefs.edit().putString("planIdea", plan.ideaId).putString("planCustom", plan.custom).apply()
        _plan.value = plan
    }

    @Synchronized
    fun setContact(contact: Contact?) {
        prefs.edit().putString("contactName", contact?.name).putString("contactPhone", contact?.phone).apply()
        _contact.value = contact
    }

    /** Records that [ideaId] was done instead of scrolling, for about [minutes] minutes. */
    @Synchronized
    fun recordInstead(ideaId: String, minutes: Int): InsteadDay {
        val date = TrustedTime.today().toString()
        val countKey = InsteadKeys.countKey(date, ideaId)
        val minutesKey = InsteadKeys.minutesKey(date)
        prefs.edit()
            .putInt(countKey, prefs.getInt(countKey, 0) + 1)
            .putInt(minutesKey, prefs.getInt(minutesKey, 0) + minutes.coerceAtLeast(0))
            .apply()
        return refreshInstead()
    }

    /** What was done instead on each of the last [days] days, oldest first. */
    @Synchronized
    fun insteadDays(days: Int): List<InsteadDay> {
        val all = prefs.all
        val today = TrustedTime.today()
        return (days - 1 downTo 0).map { InsteadKeys.day(all, today.minusDays(it.toLong()).toString()) }
    }

    @Synchronized
    fun refreshInstead(): InsteadDay = InsteadKeys.day(prefs.all, TrustedTime.today().toString()).also { _insteadToday.value = it }

    /** Records the user's agreement to the disclosure (and when). */
    @Synchronized
    fun giveConsent() {
        prefs.edit().putBoolean("consentGiven", true).putLong("consentAt", System.currentTimeMillis()).apply()
        _consented.value = true
    }

    /** A random per-install salt for tokenizing screen dumps (debug builds only). */
    @Synchronized
    fun dumpSalt(): String = prefs.getString("dumpSalt", null) ?: java.util.UUID.randomUUID().toString().also {
        prefs.edit().putString("dumpSalt", it).apply()
    }
}
