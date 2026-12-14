package app.unrot.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InsteadTest {
    @Test fun everyNeedHasIdeas() {
        Need.entries.forEach { assertTrue(it.label, InsteadIdeas.forNeed(it).isNotEmpty()) }
        assertEquals(InsteadIdeas.all.size, InsteadIdeas.all.map { it.id }.toSet().size)
    }

    @Test fun planSentenceUsesTheIdeaOrTheUsersWords() {
        assertEquals("When I feel the urge to scroll, I will take a 10-minute walk.", InsteadPlan().sentence)
        assertEquals("When I feel the urge to scroll, I will call Mum.", InsteadPlan("message", "call Mum.").sentence)
        assertEquals(2, InsteadPlan("message", "call Mum").idea.minutes)
    }

    @Test fun dayReadsOnlyItsOwnKeys() {
        val prefs = mapOf(
            InsteadKeys.countKey("2026-12-14", "walk") to 2,
            InsteadKeys.countKey("2026-12-14", "breathe") to 1,
            InsteadKeys.countKey("2026-12-13", "walk") to 5,
            InsteadKeys.minutesKey("2026-12-14") to 25,
            "count|2026-12-14|com.instagram.android" to 30,
        )
        val day = InsteadKeys.day(prefs, "2026-12-14")
        assertEquals(mapOf("walk" to 2, "breathe" to 1), day.byIdea)
        assertEquals(3, day.count)
        assertEquals(25, day.minutes)
    }
}
