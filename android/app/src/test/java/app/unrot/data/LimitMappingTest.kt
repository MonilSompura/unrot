package app.unrot.data

import app.unrot.block.BedtimeWindow
import app.unrot.block.SettingChanges
import app.unrot.block.SettingChanges.Limit
import org.junit.Assert.assertEquals
import org.junit.Test

/** How each limit maps onto [AppSettings] and bedtime, and how a waiting change lands at its moment. */
class LimitMappingTest {
    private val home = Limit.Minutes("com.instagram.android/home", defaultMinutes = 15)
    private val settings = AppSettings(budget = 30, blockEnabled = true, beastMode = true)
    private val friction = FrictionSettings(bedtimeEnabled = true, bedtimeStart = 23, bedtimeEnd = 7)

    private fun read(limit: Limit, s: AppSettings = settings) = valueOf(limit, s, friction)

    @Test fun readsTodaysValues() {
        assertEquals(30, read(Limit.Reels))
        assertEquals("the tab's default until changed", 15, read(home))
        assertEquals(20, read(home, settings.copy(timeLimits = mapOf(home.surface to 20))))
        assertEquals(1, read(Limit.Blocking))
        assertEquals(1, read(Limit.BeastMode))
        assertEquals(BedtimeWindow(true, 23, 7).value, read(Limit.Bedtime))
    }

    @Test fun writesEachLimit() {
        assertEquals(45, settings.withValue(Limit.Reels.key, 45).budget)
        assertEquals(mapOf(home.surface to 0), settings.withValue(home.key, 0).timeLimits)
        assertEquals(false, settings.withValue(Limit.Blocking.key, 0).blockEnabled)
        assertEquals(false, settings.withValue(Limit.BeastMode.key, 0).beastMode)
        assertEquals("unknown keys change nothing", settings, settings.withValue("bubble", 0))
        assertEquals("bedtime isn't in AppSettings", settings, settings.withValue(Limit.Bedtime.key, 0))
    }

    @Test fun bedtimeOfTheFrictionSettings() {
        val off = friction.withBedtime(BedtimeWindow(false, 22, 6))
        assertEquals(friction.copy(bedtimeEnabled = false, bedtimeStart = 22, bedtimeEnd = 6), off)
        assertEquals(BedtimeWindow(false, 22, 6), off.bedtime)
    }

    @Test fun waitingChangesLandTogether() {
        val tomorrow = 1_765_756_800_000L
        val pending = mapOf(
            Limit.Reels.key to SettingChanges.Pending(40, tomorrow),
            Limit.BeastMode.key to SettingChanges.Pending(0, tomorrow),
        )
        val applied = SettingChanges.due(pending, tomorrow).entries.fold(settings) { s, (key, p) -> s.withValue(key, p.value) }
        assertEquals(settings.copy(budget = 40, beastMode = false), applied)
    }
}
