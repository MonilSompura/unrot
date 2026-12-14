package app.unrot.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TokensTest {
    private val node = SnapNode(
        "id/feed", "View", "creator_one", "Like", Bounds(0, 0, 10, 10), true,
        listOf(SnapNode(null, "TextView", "secret message", null, Bounds(0, 0, 5, 5), true)),
    )

    @Test fun scrubRemovesEveryWordButKeepsEquality() {
        val scrubbed = Tokens.scrub(node, "salt")
        val texts = scrubbed.walk().flatMap { listOfNotNull(it.text, it.desc) }.toList()
        assertTrue(texts.all { it.matches(Regex("t[0-9a-f]{10}")) })
        assertFalse(SnapJson.encode(ScreenDump("p", 10, 10, "now", scrubbed)).contains("secret"))
        assertEquals(Tokens.of("Like", "salt"), Tokens.of("Like", "salt"))
        assertNotEquals(Tokens.of("Like", "salt"), Tokens.of("Like", "other salt"))
        assertEquals("id/feed", scrubbed.viewId) // layout and IDs stay
    }

    @Test fun toStringNeverPrintsText() {
        assertFalse(node.toString().contains("creator_one"))
        assertFalse(node.toString().contains("secret"))
    }

    /** Real screens committed as fixtures must hold no words (only tokens, or no text at all). */
    @Test fun committedFixturesAreTextFree() {
        val dir = File("src/test/resources/dumps")
        val real = dir.walk().filter { it.isFile && it.extension == "json" && !it.name.contains("synthetic") }.toList()
        assertTrue(real.isNotEmpty())
        real.forEach { f ->
            val dump = SnapJson.decode(f.readText())
            dump.root.walk().flatMap { listOfNotNull(it.text, it.desc) }.forEach {
                assertTrue("${f.name}: \"$it\" is not a token", it.matches(Regex("t[0-9a-f]+|t\\d{3,}")))
            }
        }
    }
}
