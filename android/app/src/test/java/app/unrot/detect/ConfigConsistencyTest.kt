package app.unrot.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The accessibility filter (XML) and the parser rules (JSON) must list the same apps, and the
 * privacy copy must name every package the service listens to.
 */
class ConfigConsistencyTest {
    private val rules = ParserConfig.parse(File("src/main/assets/parser_ids.json").readText())
    private val listenedTo = Regex("""android:packageNames="([^"]+)"""")
        .find(File("src/main/res/xml/detector_config.xml").readText())!!
        .groupValues[1].split(',').map(String::trim).toSet()

    @Test fun detectorConfigListsExactlyTheConfiguredApps() {
        assertEquals(rules.flatMap { it.packages }.toSet(), listenedTo)
    }

    @Test fun listensOnlyToInstagramYouTubeAndTikTok() {
        // Adding a package? Name it in the privacy copy too: strings.xml, the setup sheet, README, SECURITY.md.
        val expected = setOf("com.instagram.android", "com.google.android.youtube", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
        assertEquals(expected, listenedTo)
    }

    @Test fun everyPackageHasExactlyOneRule() {
        val all = rules.flatMap { it.packages }
        assertEquals(all.distinct(), all)
    }

    @Test fun everyAppHasAWayToFindItsFeedOrIsTimedAsAWhole() {
        rules.forEach { assertTrue(it.pkg, it.feedIds.isNotEmpty() || it.idHints.isNotEmpty() || it.wholeAppTimer != null) }
    }

    @Test fun feedIdsBelongToTheirApp() {
        rules.forEach { rule -> rule.feedIds.forEach { assertTrue(it, it.startsWith("${rule.pkg}:id/")) } }
    }

    @Test fun tabIdsBelongToTheirApp() {
        rules.forEach { rule ->
            (rule.reelTabIds + rule.timedTabs.flatMap { it.tabIds }).forEach {
                assertTrue(it, it.startsWith("${rule.pkg}:id/") || it.startsWith("desc:"))
            }
        }
    }

    @Test fun instagramHasHomeAndExploreTimers() {
        val ig = rules.single { it.pkg == "com.instagram.android" }
        assertEquals(listOf("home", "explore"), ig.timedTabs.map { it.key })
        ig.timedTabs.forEach { assertTrue(it.label, it.defaultMinutes > 0) }
        // a tab is either counted (reels) or timed, never both
        assertTrue(ig.timedTabs.flatMap { it.tabIds }.none { it in ig.reelTabIds })
    }

    @Test fun aWholeAppTimerIsTheAppsOnlySurface() {
        // Also catches a tab timer that lost its tabIds, which would otherwise time (and block) the whole app.
        rules.filter { it.wholeAppTimer != null }.forEach { rule ->
            assertEquals(rule.pkg, 1, rule.timedTabs.size)
            assertTrue(rule.pkg, rule.feedIds.isEmpty() && rule.idHints.isEmpty() && rule.reelTabIds.isEmpty())
        }
    }

    @Test fun tiktokIsOneWholeAppTimerForBothPackages() {
        val tiktok = rules.single { it.pkg == "com.zhiliaoapp.musically" }
        assertEquals(listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), tiktok.packages)
        val timer = tiktok.timedTabs.single()
        assertTrue(timer.wholeApp)
        assertEquals("TikTok", timer.label)
        assertEquals(15, timer.defaultMinutes)
        assertEquals("com.zhiliaoapp.musically/app", timer.surface)
        assertFalse(tiktok.countsReels)
    }

    @Test fun privacyCopyNamesExactlyThePackagesListenedTo() {
        val disclosure = Regex("""<string name="detector_disclosure">([^<]+)</string>""")
            .find(File("src/main/res/values/strings.xml").readText())!!.groupValues[1]
        val named = Regex("""\bcom\.[a-z0-9_.]*[a-z0-9_]""").findAll(disclosure).map { it.value }.toSet()
        assertEquals(listenedTo, named)
        listOf("Instagram", "YouTube", "TikTok").forEach { assertTrue(it, it in disclosure) }
        listOf("../../README.md", "../../SECURITY.md").forEach { doc ->
            val text = File(doc).readText()
            listenedTo.forEach { assertTrue("$doc should name $it", it in text) }
        }
    }
}
