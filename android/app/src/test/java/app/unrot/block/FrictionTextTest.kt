package app.unrot.block

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrictionTextTest {
    @Test fun pauseAndCue() {
        assertEquals("Opened Reels 4× today", FrictionText.opened("Reels", 4))
        assertEquals("20 reels in a row", FrictionText.inARow(20))
        assertEquals("Continue in 7s", FrictionText.continueLabel(7))
        assertEquals("Continue", FrictionText.continueLabel(0))
    }

    @Test fun surfaceNameDropsTheAppName() {
        assertEquals("Reels", FrictionText.surfaceName("Instagram Reels", "Instagram"))
        assertEquals("Shorts", FrictionText.surfaceName("YouTube Shorts", "YouTube"))
        assertEquals("TikTok", FrictionText.surfaceName("TikTok", "TikTok"))
    }

    @Test fun bedtime() {
        assertEquals("07:00", FrictionText.hour(7))
        assertEquals("23:00", FrictionText.hour(23))
        assertEquals("Bedtime until 07:00", FrictionText.bedtimeUntil(7))
        assertEquals("The rest of Instagram still works: use the tabs below.", FrictionText.bedtimeMessage("Instagram", tabBar = true))
        assertEquals("Put the phone away. You'll fall asleep sooner.", FrictionText.bedtimeMessage("YouTube", tabBar = false))
    }

    @Test fun quietLineInTheApp() {
        assertNull(FrictionText.todayLine(0, 0))
        assertEquals("Opened Reels 2× today", FrictionText.todayLine(2, 0))
        assertEquals("Opened Reels 5× today · closed 3×", FrictionText.todayLine(5, 3))
    }

    @Test fun cueSetting() {
        assertEquals("Every 20", FrictionText.cueValue(20))
        assertEquals("Off", FrictionText.cueValue(0))
    }
}
