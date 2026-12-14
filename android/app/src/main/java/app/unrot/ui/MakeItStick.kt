package app.unrot.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.unrot.data.Checklist

private const val INSTAGRAM = "com.instagram.android"

/** One step of the checklist. [open] is its one-tap action; null means it's a tip only. */
private enum class StickStep(val id: String, val title: String, val subtitle: String, val open: ((Context) -> Unit)?) {
    GRAYSCALE(
        "grayscale",
        "Turn on grayscale",
        "In Accessibility, find Color correction (Samsung: Color adjustment) and pick Grayscale.",
        SystemActions::openAccessibilitySettings,
    ),
    NOTIFICATIONS(
        "notifications",
        "Turn off Instagram notifications",
        "Fewer pings, fewer quick looks. Keep Messages on if you need them.",
        { SystemActions.openNotificationSettings(it, INSTAGRAM) },
    ),
    BATTERY(
        "battery",
        "Keep Unrot running",
        "Set battery use to Unrestricted so counting doesn't stop.",
        SystemActions::openBatterySettings,
    ),
    BEDROOM("bedroom", "Keep the phone out of the bedroom", "Charge it in another room overnight.", null),
}

/**
 * "Make it stick": nudges people choose for themselves. In Olson et al. 2022 they cut phone use
 * by 57 minutes a day, against 11 for tracking alone. Each tick is saved on the phone.
 */
@Composable
fun MakeItStickSection(context: Context) {
    val done by remember {
        Checklist.init(context)
        Checklist.done
    }.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        // Back from battery settings: tick the step once Android reports Unrot as unrestricted.
        if (SystemActions.isBatteryUnrestricted(context)) Checklist.setDone(StickStep.BATTERY.id, true)
        onPauseOrDispose { }
    }
    SectionLabel("Make it stick")
    Text(
        "In a trial, steps like these cut phone use by 57 minutes a day. Tracking alone cut 11.",
        style = MaterialTheme.typography.bodySmall,
        color = Unrot.colors.inkSecondary,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    StickStep.entries.forEachIndexed { i, step ->
        if (i > 0) Hairline()
        val onOpen = step.open?.let { action -> { action(context) } }
        StickStepRow(step, done = step.id in done, onDone = { Checklist.setDone(step.id, it) }, onOpen = onOpen)
    }
}

/** A step with an action opens it on tap and has its own tick; a tip is ticked by tapping the row. */
@Composable
private fun StickStepRow(step: StickStep, done: Boolean, onDone: (Boolean) -> Unit, onOpen: (() -> Unit)?) {
    val c = Unrot.colors
    val rowAction = if (onOpen != null) {
        Modifier.clickable(onClickLabel = "Open settings", onClick = onOpen)
    } else {
        Modifier.toggleable(value = done, role = Role.Checkbox, onValueChange = onDone)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(rowAction)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StickTick(done, title = step.title, onDone = if (onOpen != null) onDone else null)
        Column(Modifier.weight(1f)) {
            Text(step.title, style = MaterialTheme.typography.bodyLarge, color = if (done) c.inkSecondary else c.ink)
            Text(step.subtitle, style = MaterialTheme.typography.bodySmall, color = c.inkSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        if (onOpen != null) {
            Text("›", style = MaterialTheme.typography.headlineSmall, color = c.inkSecondary, modifier = Modifier.padding(start = 16.dp))
        }
    }
}

/** A round tick: an empty ring, or filled ink with a check. A 48dp target when it toggles by itself. */
@Composable
private fun StickTick(done: Boolean, title: String, onDone: ((Boolean) -> Unit)?) {
    val c = Unrot.colors
    val target = if (onDone != null) {
        Modifier
            .toggleable(value = done, role = Role.Checkbox, onValueChange = onDone)
            .semantics { contentDescription = "Done: $title" }
    } else {
        Modifier
    }
    Box(Modifier.size(48.dp).then(target), contentAlignment = Alignment.CenterStart) {
        Canvas(Modifier.size(24.dp)) {
            if (done) {
                drawCircle(c.ink)
                val check = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.52f)
                    lineTo(size.width * 0.44f, size.height * 0.67f)
                    lineTo(size.width * 0.73f, size.height * 0.36f)
                }
                drawPath(check, c.onInk, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            } else {
                val ring = 1.5.dp.toPx()
                drawCircle(c.inkSecondary, radius = size.minDimension / 2 - ring / 2, style = Stroke(ring))
            }
        }
    }
}
