package app.unrot.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.unrot.BuildConfig
import app.unrot.block.SettingChanges
import app.unrot.block.SettingChanges.Limit
import app.unrot.block.SettingChanges.Outcome
import app.unrot.block.SettingChanges.Pending
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Changes to limits go through here (see [SettingChanges]): loosening waits for the next trusted
 * day, tightening applies now. Waiting changes are kept on the phone and applied by
 * [Store.refreshToday] when their day comes. Everything runs under [Store]'s lock, so the two
 * can't deadlock.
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

    fun init(context: Context) {
        synchronized(Store) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs = p
            _firstLaunch.value = if (p.contains(FIRST_LAUNCH)) {
                p.getLong(FIRST_LAUNCH, 0L)
            } else {
                TrustedTime.now().also { p.edit { putLong(FIRST_LAUNCH, it) } }
            }
            _pending.value = p.all.mapNotNull { (key, value) ->
                if (!key.startsWith(PENDING_PREFIX)) return@mapNotNull null
                (value as? String)?.let(Pending::decode)?.let { key.removePrefix(PENDING_PREFIX) to it }
            }.toMap()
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
            request(limit, SettingChanges.stepTarget(Store.settings.value.valueOf(limit), _pending.value[limit.key], delta))
        }
    }

    fun set(limit: Limit, on: Boolean) = request(limit, if (on) 1 else 0)

    fun request(limit: Limit, value: Int) {
        synchronized(Store) {
            val current = Store.settings.value.valueOf(limit)
            when (val outcome = SettingChanges.decide(limit, current, value, TrustedTime.today(), inSetup())) {
                is Outcome.Now -> {
                    if (outcome.value != current) Store.updateSettings { it.withValue(limit.key, outcome.value) }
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

    /** Applies the waiting changes whose day has come. Called by [Store.refreshToday]. */
    fun applyDue(today: LocalDate) {
        synchronized(Store) {
            val due = SettingChanges.due(_pending.value, today)
            if (due.isEmpty()) return
            Store.updateSettings { settings -> due.entries.fold(settings) { s, (key, p) -> s.withValue(key, p.value) } }
            due.keys.forEach(::drop)
        }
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

/** A limit's current value as an Int (switches are 1 or 0). */
internal fun AppSettings.valueOf(limit: Limit): Int = when (limit) {
    Limit.Reels -> budget
    is Limit.Minutes -> timeLimits[limit.surface] ?: limit.defaultMinutes
    Limit.Blocking -> if (blockEnabled) 1 else 0
    Limit.BeastMode -> if (beastMode) 1 else 0
}

/** These settings with the limit stored under [key] set to [value]. */
internal fun AppSettings.withValue(key: String, value: Int): AppSettings = when {
    key == Limit.Reels.key -> copy(budget = value)
    key == Limit.Blocking.key -> copy(blockEnabled = value != 0)
    key == Limit.BeastMode.key -> copy(beastMode = value != 0)
    key.startsWith(Limit.MINUTES_PREFIX) -> copy(timeLimits = timeLimits + (key.removePrefix(Limit.MINUTES_PREFIX) to value))
    else -> this
}
