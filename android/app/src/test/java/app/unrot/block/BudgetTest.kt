package app.unrot.block

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class BudgetTest {
    @Test fun blocksOnlyWhenEnabledOverBudgetAndNotOnBreak() {
        assertFalse(Budget.shouldBlock(29, 30, true, nowMillis = 1000, breakUntilMillis = 0))
        assertTrue(Budget.shouldBlock(30, 30, true, nowMillis = 1000, breakUntilMillis = 0))
        assertFalse(Budget.shouldBlock(30, 30, false, nowMillis = 1000, breakUntilMillis = 0))
        assertFalse(Budget.shouldBlock(30, 30, true, nowMillis = 1000, breakUntilMillis = 2000))
    }

    @Test fun oneBreakPerWeekAndNoneInBeastMode() {
        val week = Budget.isoWeek(LocalDate.of(2026, 12, 13))
        assertTrue(Budget.breakAvailable(false, null, week))
        assertFalse(Budget.breakAvailable(false, week, week))
        assertTrue(Budget.breakAvailable(false, "2026-W49", week))
        assertFalse(Budget.breakAvailable(true, null, week))
    }

    @Test fun beastModeLocksSettingsOnlyOnceBudgetIsUsed() {
        assertFalse(Budget.settingsLocked(true, 10, 30))
        assertTrue(Budget.settingsLocked(true, 30, 30))
        assertFalse(Budget.settingsLocked(false, 99, 30))
    }

    @Test fun isoWeekHandlesYearBoundary() {
        assertEquals("2026-W50", Budget.isoWeek(LocalDate.of(2026, 12, 13)))
        assertEquals("2026-W53", Budget.isoWeek(LocalDate.of(2027, 1, 1)))
    }

    @Test fun isoWeekIsTheSameInEveryLanguage() {
        val before = Locale.getDefault()
        try {
            for (tag in listOf("ar-EG-u-nu-arab", "fa-IR-u-nu-arabext", "hi-IN-u-nu-deva", "en-US")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                assertEquals(tag, "2026-W50", Budget.isoWeek(LocalDate.of(2026, 12, 13)))
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun weekKeysSavedInAnotherLanguageReadTheSame() {
        assertEquals("2026-W50", Budget.asciiDigits("٢٠٢٦-W٥٠")) // Arabic
        assertEquals("2026-W50", Budget.asciiDigits("۲۰۲۶-W۵۰")) // Persian
        assertEquals("2026-W50", Budget.asciiDigits("\u200F٢٠٢٦-W٥٠")) // with a right-to-left mark
        assertEquals("2026-W50", Budget.asciiDigits("2026-W50"))
        // So the week's break, taken before switching language, still counts as taken.
        assertFalse(Budget.breakAvailable(false, Budget.asciiDigits("٢٠٢٦-W٥٠"), Budget.isoWeek(LocalDate.of(2026, 12, 13))))
    }

    @Test fun meterLevel() {
        assertEquals(Budget.Level.NORMAL, Budget.level(0, 30))
        assertEquals(Budget.Level.NORMAL, Budget.level(20, 30))
        assertEquals(Budget.Level.WARNING, Budget.level(21, 30))
        assertEquals(Budget.Level.USED, Budget.level(30, 30))
        assertEquals(Budget.Level.USED, Budget.level(45, 30))
    }

    @Test fun timeLimits() {
        assertFalse(Budget.timeOver(14 * 60 + 59, 15))
        assertTrue(Budget.timeOver(15 * 60, 15))
        assertFalse("0 minutes means no limit", Budget.timeOver(99_999, 0))
        assertEquals(Budget.Level.WARNING, Budget.timeLevel(11 * 60, 15))
        assertEquals(Budget.Level.NORMAL, Budget.timeLevel(99_999, 0))
    }

    @Test fun timeBlocksOnlyWhenEnabledOverAndNotOnBreak() {
        assertTrue(Budget.shouldBlockTime(900, 15, true, nowMillis = 10, breakUntilMillis = 0))
        assertFalse(Budget.shouldBlockTime(900, 15, false, nowMillis = 10, breakUntilMillis = 0))
        assertFalse(Budget.shouldBlockTime(900, 15, true, nowMillis = 10, breakUntilMillis = 20))
        assertFalse(Budget.shouldBlockTime(899, 15, true, nowMillis = 10, breakUntilMillis = 0))
    }
}
