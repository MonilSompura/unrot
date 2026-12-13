package app.unrot.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File

/**
 * Replays a real YouTube Shorts session recorded on the emulator (Dec 2026, text anonymized by
 * tools/anonymize_dumps.py): 7 frames, 6 different Shorts (frames 4 and 5 are the same Short
 * because one swipe didn't advance). No scroll events were sent during this session.
 */
class ReplayTest {
    private val rules = ParserConfig.parse(File("src/main/assets/parser_ids.json").readText()).associateBy { it.pkg }

    @Test fun youtubeShortsSessionCountsSixShorts() {
        val frames = File("src/test/resources/dumps/youtube_shorts_session").listFiles()!!.sortedBy { it.name }
        assertEquals(7, frames.size)
        val counter = ReelCounter()
        var counted = 0
        for (frame in frames) {
            val dump = SnapJson.decode(frame.readText())
            val parser = FeedParser(rules.getValue(dump.pkg!!))
            val feed = parser.findFeed(dump.root, dump.screenW, dump.screenH)
            assertNotNull("feed not found in ${frame.name}", feed)
            val parts = parser.reelParts(feed!!, dump.screenW, dump.screenH)
            if (counter.onFeedSettled(dump.pkg, parts)) counted++
            if (counter.onFeedSettled(dump.pkg, parts)) counted++ // a second check of the same frame
        }
        assertEquals(6, counted)
    }

    @Test fun youtubeFeedIdsFromConfigMatchTheRealApp() {
        val dump = SnapJson.decode(File("src/test/resources/dumps/youtube_shorts_session/01.json").readText())
        val ids = dump.root.walk().mapNotNull { it.viewId }.toSet()
        rules.getValue("com.google.android.youtube").feedIds.forEach { assertEquals(it, true, it in ids) }
    }
}
