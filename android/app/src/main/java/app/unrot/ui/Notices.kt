package app.unrot.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.unrot.BuildConfig
import app.unrot.block.OffTime
import app.unrot.block.SettingChanges
import app.unrot.block.SettingChanges.Limit
import app.unrot.block.SettingChanges.Pending
import app.unrot.data.LimitChanges
import app.unrot.data.OffToday
import app.unrot.data.TrustedTime

/** Under a limit row while a loosening waits: "Changes to 45 tomorrow" and a small "Cancel". */
@Composable
fun PendingNote(pending: Map<String, Pending>, limit: Limit) {
    val change = pending[limit.key] ?: return
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            SettingChanges.note(limit, change.value),
            style = MaterialTheme.typography.bodySmall,
            color = Unrot.colors.inkSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            "Cancel",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = Unrot.colors.ink,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button) { LimitChanges.cancel(limit) }
                .minimumInteractiveComponentSize()
                .padding(horizontal = 8.dp),
        )
    }
}

/** Shown in the setup period, so the rule doesn't come as a surprise later. */
@Composable
fun SetupPeriodNote() {
    val firstLaunch by LimitChanges.firstLaunch.collectAsStateWithLifecycle()
    if (!SettingChanges.inSetup(firstLaunch, TrustedTime.now())) return
    Text(
        "For your first 24 hours, changes apply right away. After that, loosening a limit waits until the next day.",
        style = MaterialTheme.typography.bodySmall,
        color = Unrot.colors.inkSecondary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/** Debug builds, during the setup period: a way to try the next-day rule without waiting a day. */
@Composable
fun EndSetupPeriodButton() {
    val firstLaunch by LimitChanges.firstLaunch.collectAsStateWithLifecycle()
    if (!BuildConfig.DEBUG || !SettingChanges.inSetup(firstLaunch, TrustedTime.now())) return
    Pill("End setup period", { LimitChanges.endSetupPeriod() }, primary = false)
}

/** "Unrot was off for 2 h 10 min today (turned off in Settings)". */
@Composable
fun OffTimeBanner(off: OffToday) {
    Panel {
        Text(OffTime.banner(off.seconds, off.reason), style = MaterialTheme.typography.bodyMedium, color = Unrot.colors.ink)
    }
}

/** True on Android 13+ while Unrot may not post notifications yet. */
@Composable
fun notificationsNeedAsking(): Boolean {
    val context = LocalContext.current
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
}

/**
 * An action that first asks to post notifications (Android 13+, so Unrot can say when it's been
 * switched off) and then runs [then], whatever the answer.
 */
@Composable
fun rememberAskNotificationsThen(then: () -> Unit): () -> Unit {
    val next by rememberUpdatedState(then)
    val ask = notificationsNeedAsking()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { next() }
    return {
        if (ask && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (e: ActivityNotFoundException) {
                next()
            }
        } else {
            next()
        }
    }
}
