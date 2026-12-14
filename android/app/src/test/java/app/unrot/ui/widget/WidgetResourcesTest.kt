package app.unrot.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Widget mistakes that would otherwise only show up on a phone, as "Problem loading widget". */
class WidgetResourcesTest {
    private fun file(path: String) = File("src/main/$path").readText()

    /** The classes RemoteViews can inflate (see android.widget.RemoteViews); a plain View isn't one. */
    private val remoteViewsClasses = setOf(
        "FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout",
        "AnalogClock", "Button", "Chronometer", "ImageButton", "ImageView", "ProgressBar", "TextClock", "TextView",
        "ViewFlipper", "ListView", "GridView", "StackView", "AdapterViewFlipper", "ViewStub",
    )

    @Test fun layoutUsesOnlyViewsRemoteViewsCanInflate() {
        val tags = Regex("""<([A-Za-z][\w.]*)""").findAll(file("res/layout/widget_unrot.xml")).map { it.groupValues[1] }.toSet()
        assertTrue("not allowed in RemoteViews: ${tags - remoteViewsClasses}", remoteViewsClasses.containsAll(tags))
    }

    @Test fun updatesEveryHalfHourIfTheNewDayAlarmIsLate() {
        assertTrue(file("res/xml/widget_info.xml").contains("android:updatePeriodMillis=\"1800000\""))
    }

    @Test fun manifestRegistersTheWidget() {
        val manifest = file("AndroidManifest.xml")
        val receiver = Regex("""<receiver[^>]*android:name="\.ui\.widget\.UnrotWidget"[\s\S]*?</receiver>""").find(manifest)?.value
        assertNotNull("widget receiver missing", receiver)
        assertTrue(receiver!!.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue(receiver.contains("android:resource=\"@xml/widget_info\""))
    }

    @Test fun otherAppsCantSendTheWidgetUpdates() {
        // The new-day alarm targets the widget receiver by name: it must stay unexported.
        val manifest = file("AndroidManifest.xml")
        val receiver = Regex("""<receiver[^>]*android:name="\.ui\.widget\.UnrotWidget"[^>]*>""").find(manifest)?.value
        assertNotNull(receiver)
        assertTrue(receiver!!.contains("android:exported=\"false\""))
        assertFalse("the alarm is inexact: no exact-alarm permission", manifest.contains("EXACT_ALARM"))
    }

    @Test fun darkModeOverridesEveryNeutralColor() {
        fun colors(path: String) = Regex("""<color name="(\w+)">""").findAll(file(path)).map { it.groupValues[1] }.toSet()
        assertEquals(colors("res/values/widget.xml") - setOf("widget_warning", "widget_critical"), colors("res/values-night/widget.xml"))
    }
}
