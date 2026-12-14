package app.unrot.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.unrot.block.BedtimeWindow
import app.unrot.block.FrictionText
import app.unrot.block.SessionPolicy
import app.unrot.block.SettingChanges.Limit
import app.unrot.data.AppSettings
import app.unrot.data.LimitChanges
import app.unrot.data.Store
import java.time.LocalTime

/** The pause before Reels, the stopping cue and bedtime, with a quiet line about today's opens. */
@Composable
fun FrictionSection(settings: AppSettings) {
    val f by Store.friction.collectAsStateWithLifecycle()
    val stats by Store.frictionToday.collectAsStateWithLifecycle()
    var editingPrompt by rememberSaveable { mutableStateOf(false) }
    var now by remember { mutableStateOf(app.unrot.data.TrustedTime.localTime()) }
    LifecycleResumeEffect(Unit) {
        Store.refreshFrictionToday()
        now = app.unrot.data.TrustedTime.localTime()
        onPauseOrDispose { }
    }
    val c = Unrot.colors
    // In Beast Mode, bedtime can't be switched off or moved while it's on (checked again on each tap).
    val locked = SessionPolicy.bedtimeLocked(settings.beastMode, f.bedtimeEnabled, now, f.bedtimeStart, f.bedtimeEnd)
    // Bedtime changes like a limit: less of it waits until tomorrow. The rows show today's.
    val pending by LimitChanges.pending.collectAsStateWithLifecycle()
    val changeBedtime: ((BedtimeWindow) -> BedtimeWindow) -> Unit = { change ->
        now = app.unrot.data.TrustedTime.localTime() // the time of the tap, not of the last resume
        LimitChanges.changeBedtime(change)
    }

    SectionLabel("Friction")
    FrictionText.todayLine(stats.totalOpens, stats.totalCloses)?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = c.inkSecondary, modifier = Modifier.padding(bottom = 4.dp))
    }
    SwitchRow(
        "Pause before Reels",
        f.pauseEnabled,
        subtitle = "A ${SessionPolicy.PAUSE_SECONDS}-second wait with a one-tap close. Longer after ${SessionPolicy.FREE_OPENS} opens a day.",
    ) { on -> Store.updateFriction { it.copy(pauseEnabled = on) } }
    Hairline()
    ListRow("Your question", SessionPolicy.prompt(f.prompt), onClick = { editingPrompt = true }, enabled = f.pauseEnabled) {
        Text("›", style = MaterialTheme.typography.headlineSmall, color = c.inkSecondary)
    }
    Hairline()
    StepperRow(
        title = "Stopping cue",
        subtitle = "A check-in after this many reels in a row.",
        value = FrictionText.cueValue(f.cueEvery),
        onMinus = { Store.updateFriction { it.copy(cueEvery = SessionPolicy.stepCue(it.cueEvery, up = false)) } },
        onPlus = { Store.updateFriction { it.copy(cueEvery = SessionPolicy.stepCue(it.cueEvery, up = true)) } },
        enabled = true,
    )
    Hairline()
    SwitchRow("Bedtime", f.bedtimeEnabled, subtitle = "Reels, Shorts, Home and Explore close at night.", enabled = !locked) { on ->
        changeBedtime { it.copy(on = on) }
    }
    if (f.bedtimeEnabled) {
        // Moving an hour keeps bedtime on, even if it was set to turn off tomorrow.
        Hairline()
        StepperRow(
            title = "Starts",
            value = FrictionText.hour(f.bedtimeStart),
            onMinus = { changeBedtime { it.copy(on = true, start = SessionPolicy.stepHour(it.start, -1, it.end)) } },
            onPlus = { changeBedtime { it.copy(on = true, start = SessionPolicy.stepHour(it.start, 1, it.end)) } },
            enabled = !locked,
        )
        Hairline()
        StepperRow(
            title = "Ends",
            value = FrictionText.hour(f.bedtimeEnd),
            onMinus = { changeBedtime { it.copy(on = true, end = SessionPolicy.stepHour(it.end, -1, it.start)) } },
            onPlus = { changeBedtime { it.copy(on = true, end = SessionPolicy.stepHour(it.end, 1, it.start)) } },
            enabled = !locked,
        )
        PendingNote(pending, Limit.Bedtime)
        if (locked) {
            Text(
                "Beast Mode is on: bedtime can't change until ${FrictionText.hour(f.bedtimeEnd)}.",
                style = MaterialTheme.typography.bodySmall,
                color = c.inkSecondary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }

    if (editingPrompt) PromptDialog(f.prompt, onDismiss = { editingPrompt = false })
}

/** Edits the question the pause asks. Empty = the default. */
@Composable
private fun PromptDialog(current: String, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current) }
    val c = Unrot.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                Store.updateFriction { it.copy(prompt = text) }
                onDismiss()
            }) { Text("Save", color = c.ink) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.inkSecondary) }
        },
        title = { Text("Your question") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(SessionPolicy.MAX_PROMPT_LENGTH) },
                placeholder = { Text(SessionPolicy.DEFAULT_PROMPT) },
                supportingText = { Text("Shown on the pause. Leave it empty for the default.") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        containerColor = c.surface,
        titleContentColor = c.ink,
        textContentColor = c.inkSecondary,
    )
}
