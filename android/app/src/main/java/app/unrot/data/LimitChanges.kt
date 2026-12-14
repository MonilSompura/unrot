package app.unrot.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.unrot.BuildConfig
import app.unrot.block.BedtimeWindow
import app.unrot.block.SettingChanges
import app.unrot.block.SettingChanges.Limit
import app.unrot.block.SettingChanges.Outcome
import app.unrot.block.SettingChanges.Pending
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.ZoneId

/**
 * Changes to limits and bedtime go through here (see [SettingChanges]): loosening waits for the
 * next trusted day, tightening applies now. Waiting changes are kept on the phone, each with the
 * trusted instant it takes over, and applied by [Store.refreshToday] once that comes. Everything
 * runs under [Store]'s lock, so the two can't deadlock.
 */
object LimitChanges {
    private const val PREFS = "unrot_changes"
    private const val FIRST_LAUNCH = "firstLaunch"
    private const val PENDING_PREFIX = "pending|"

    private var prefs: SharedPreferences? = null
    private val _firstLaunch = MutableStateFlow(0L)
    private val _pending = MutableStateFlow<Map<String, Pending>>(emptyMap())

    /** When the app was first launched (trusted time): the setup period runs 24 hours from here. */
    val firstLaunch: StateFlow<Long> = _firstLaunch.asStateFlow()

    /** Changes waiting for tomorrow, by [Limit.key]. */
    val pending: StateFlow<Map<String, Pending>> = _pending.asStateFlow()

    /** [firstUse]: the first day [Store] counted anything, for installs from before the first launch was kept. */
    fun init(context: Context, firstUse: LocalDate?) {
        synchronized(Store) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = p
            val zone = ZoneId.systemDefault()
            _firstLaunch.value = if (p.contains(FIRST_LAUNCH)) {
                p.getLong(FIRST_LAUNCH, 0L)
            } else {
                SettingChanges.firstLaunch(firstUse, TrustedTime.now(), zone).also { p.edit { putLong(FIRST_LAUNCH, it) } }
            }
            val saved = p.all.mapNotNull { (key, value) ->
                if (!key.startsWith(PENDING_PREFIX) || value !is String) return@mapNotNull null
                Pending.decode(value, zone)?.let { Triple(key, value, it) }
            }
            // Older versions kept a day: keep the instant it means here, so a later zone change can't move it.
            val old = saved.filter { (_, text, pending) -> text != pending.encode() }
            if (old.isNotEmpty()) p.edit { old.forEach { (key, _, pending) -> putString(key, pending.encode()) } }
            _pending.value = saved.associate { (key, _, pending) -> key.removePrefix(PENDING_PREFIX) to pending }
        }
    }

    /** The first 24 hours after first launch, when every change applies at once. */
    fun inSetup(): Boolean = SettingChanges.inSetup(_firstLaunch.value, TrustedTime.now())

    /** Debug builds only: ends the setup period now, to try the next-day rule without waiting a day. */
    fun endSetupPeriod() {
        if (!BuildConfig.DEBUG) return
        synchronized(Store) {
            val ended = TrustedTime.now() - SettingChanges.SETUP_MS
            prefs?.edit { putLong(FIRST_LAUNCH, ended) }
            _firstLaunch.value = ended
        }
    }

    /** Moves a stepper by [delta] from where it's heading: tomorrow's value if one is waiting. */
    fun step(limit: Limit, delta: Int) {
        synchronized(Store) {
            request(limit, SettingChanges.stepTarget(current(limit), _pending.value[limit.key], delta))
        }
    }

    fun set(limit: Limit, on: Boolean) = request(limit, if (on) 1 else 0)

    /** Changes bedtime from where it's heading (tomorrow's, if a change waits), like [step]. */
    fun changeBedtime(change: (BedtimeWindow) -> BedtimeWindow) {
        synchronized(Store) {
            val heading = _pending.value[Limit.Bedtime.key]?.let { BedtimeWindow.of(it.value) } ?: Store.friction.value.bedtime
            request(Limit.Bedtime, change(heading).value)
        }
    }

    fun request(limit: Limit, value: Int) {
        synchronized(Store) {
            // In Beast Mode bedtime can't change while it's on, checked at the moment of the change.
            if (limit == Limit.Bedtime && Store.bedtimeLocked()) return
            val current = current(limit)
            when (val outcome = SettingChanges.decide(limit, current, value, TrustedTime.now(), ZoneId.systemDefault(), inSetup())) {
                is Outcome.Now -> {
                    if (outcome.value != current) apply(mapOf(limit.key to outcome.value))
                    drop(limit.key)
                }
                is Outcome.Later -> keep(limit.key, outcome.pending)
            }
        }
    }

    /** Keeps today's value: the waiting change is dropped. */
    fun cancel(limit: Limit) {
        synchronized(Store) { drop(limit.key) }
    }

    /** Applies the waiting changes whose moment has come at [nowMs] (trusted). Called by [Store.refreshToday]. */
    fun applyDue(nowMs: Long) {
        synchronized(Store) {
            val due = SettingChanges.due(_pending.value, nowMs)
            if (due.isEmpty()) return
            apply(due.mapValues { it.value.value })
            due.keys.forEach(::drop)
        }
    }

    private fun current(limit: Limit): Int = valueOf(limit, Store.settings.value, Store.friction.value)

    /** Sets limits by key: bedtime among the friction settings, the rest in [AppSettings]. */
    private fun apply(values: Map<String, Int>) {
        values[Limit.Bedtime.key]?.let { Store.setBedtime(BedtimeWindow.of(it)) }
        val rest = values - Limit.Bedtime.key
        if (rest.isNotEmpty()) Store.updateSettings { settings -> rest.entries.fold(settings) { s, (key, value) -> s.withValue(key, value) } }
    }

    private fun keep(key: String, pending: Pending) {
        prefs?.edit { putString(PENDING_PREFIX + key, pending.encode()) }
        _pending.value += key to pending
    }

    private fun drop(key: String) {
        if (key !in _pending.value) return
        prefs?.edit { remove(PENDING_PREFIX + key) }
        _pending.value -= key
    }
}

/** A limit's current value as an Int (switches are 1 or 0, bedtime a [BedtimeWindow.value]). */
internal fun valueOf(limit: Limit, settings: AppSettings, friction: FrictionSettings): Int = when (limit) {
    Limit.Reels -> settings.budget
    is Limit.Minutes -> settings.timeLimits[limit.surface] ?: limit.defaultMinutes
    Limit.Blocking -> if (settings.blockEnabled) 1 else 0
    Limit.BeastMode -> if (settings.beastMode) 1 else 0
    Limit.Bedtime -> friction.bedtime.value
}

/** These settings with the limit stored under [key] set to [value] (bedtime is in [FrictionSettings]). */
internal fun AppSettings.withValue(key: String, value: Int): AppSettings = when {
    key == Limit.Reels.key -> copy(budget = value)
    key == Limit.Blocking.key -> copy(blockEnabled = value != 0)
    key == Limit.BeastMode.key -> copy(beastMode = value != 0)
    key.startsWith(Limit.MINUTES_PREFIX) -> copy(timeLimits = timeLimits + (key.removePrefix(Limit.MINUTES_PREFIX) to value))
    else -> this
}
