package app.unrot.data

import app.unrot.block.SettingChanges
import app.unrot.block.SettingChanges.Limit
import org.junit.Assert.assertEquals
import org.junit.Test

/** How each limit maps onto [AppSettings], and how a waiting change lands on its day. */
class LimitMappingTest {
    private val home = Limit.Minutes("com.instagram.android/home", defaultMinutes = 15)
    private val settings = AppSettings(budget = 30, blockEnabled = true, beastMode = true)

    @Test fun readsTodaysValues() {
        assertEquals(30, settings.valueOf(Limit.Reels))
        assertEquals("the tab's default until changed", 15, settings.valueOf(home))
        assertEquals(20, settings.copy(timeLimits = mapOf(home.surface to 20)).valueOf(home))
        assertEquals(1, settings.valueOf(Limit.Blocking))
        assertEquals(1, settings.valueOf(Limit.BeastMode))
    }

    @Test fun writesEachLimit() {
        assertEquals(45, settings.withValue(Limit.Reels.key, 45).budget)
        assertEquals(mapOf(home.surface to 0), settings.withValue(home.key, 0).timeLimits)
        assertEquals(false, settings.withValue(Limit.Blocking.key, 0).blockEnabled)
        assertEquals(false, settings.withValue(Limit.BeastMode.key, 0).beastMode)
        assertEquals("unknown keys change nothing", settings, settings.withValue("bubble", 0))
    }

    @Test fun waitingChangesLandTogether() {
        val tomorrow = java.time.LocalDate.of(2026, 12, 15)
        val pending = mapOf(
            Limit.Reels.key to SettingChanges.Pending(40, tomorrow),
            Limit.BeastMode.key to SettingChanges.Pending(0, tomorrow),
        )
        val applied = SettingChanges.due(pending, tomorrow).entries.fold(settings) { s, (key, p) -> s.withValue(key, p.value) }
        assertEquals(settings.copy(budget = 40, beastMode = false), applied)
    }
}
