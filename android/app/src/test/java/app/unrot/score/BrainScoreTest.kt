package app.unrot.score

import org.junit.Assert.assertEquals
import org.junit.Test

class BrainScoreTest {
    @Test fun healthDropsHalfAPointPerReel() {
        assertEquals(100, BrainScore.health(0))
        assertEquals(85, BrainScore.health(30))
        assertEquals(50, BrainScore.health(100))
        assertEquals(0, BrainScore.health(500))
    }

    @Test fun stages() {
        assertEquals(BrainScore.Stage.FRESH, BrainScore.stage(BrainScore.health(0)))
        assertEquals(BrainScore.Stage.OKAY, BrainScore.stage(BrainScore.health(30)))
        assertEquals(BrainScore.Stage.FOGGY, BrainScore.stage(BrainScore.health(100)))
        assertEquals(BrainScore.Stage.ROTTING, BrainScore.stage(BrainScore.health(150)))
        assertEquals(BrainScore.Stage.GONE, BrainScore.stage(BrainScore.health(200)))
    }
}
