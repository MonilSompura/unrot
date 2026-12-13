package app.unrot.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The accessibility filter (XML) and the parser rules (JSON) must list the same apps. */
class ConfigConsistencyTest {
    private val rules = ParserConfig.parse(File("src/main/assets/parser_ids.json").readText())

    @Test fun detectorConfigListsExactlyTheConfiguredApps() {
        val xml = File("src/main/res/xml/detector_config.xml").readText()
        val packages = Regex("""android:packageNames="([^"]+)"""").find(xml)!!.groupValues[1].split(',').map(String::trim).toSet()
        assertEquals(rules.map { it.pkg }.toSet(), packages)
    }

    @Test fun everyAppHasAWayToFindItsFeed() {
        rules.forEach { assertTrue(it.pkg, it.feedIds.isNotEmpty() || it.idHints.isNotEmpty()) }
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
}
