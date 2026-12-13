package app.unrot.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.unrot.block.Budget

/** Fill color for the budget meter: ink, then warning, then critical (always shown with a text label). */
@Composable
fun meterColor(level: Budget.Level): Color = when (level) {
    Budget.Level.NORMAL -> Unrot.colors.ink
    Budget.Level.WARNING -> Unrot.colors.warning
    Budget.Level.USED -> Unrot.colors.critical
}

/** A rounded progress meter: [fraction] of the track filled in [color]. */
@Composable
fun Meter(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp, description: String? = null) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(600), label = "meter")
    val c by animateColorAsState(color, tween(600), label = "meterColor")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(Unrot.colors.track)
            .let { if (description != null) it.semantics { contentDescription = description } else it },
    ) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f).height(height).clip(CircleShape).background(c))
    }
}

/** Small letter-spaced section heading. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = Unrot.colors.inkSecondary,
        modifier = modifier.padding(top = 36.dp, bottom = 8.dp),
    )
}

@Composable
fun Hairline() = HorizontalDivider(thickness = 1.dp, color = Unrot.colors.hairline)

/** Full-width pill button: filled ink (primary) or outlined (secondary). */
@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true) {
    val c = Unrot.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(shape)
            .then(if (primary) Modifier.background(if (enabled) c.ink else c.track) else Modifier.border(1.dp, c.hairline, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> c.inkSecondary
                primary -> c.onInk
                else -> c.ink
            },
            textAlign = TextAlign.Center,
        )
    }
}

/** A settings row: title, optional subtitle, and something on the right. */
@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .let { if (onClick != null) it.clickable(enabled = enabled, onClick = onClick) else it }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) Unrot.colors.ink else Unrot.colors.inkSecondary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Unrot.colors.inkSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }
        trailing()
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, subtitle: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = Unrot.colors
    ListRow(title, subtitle, onClick = { onChange(!checked) }, enabled = enabled) {
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = c.ink,
                checkedThumbColor = c.onInk,
                checkedBorderColor = c.ink,
                uncheckedTrackColor = c.track,
                uncheckedThumbColor = c.inkSecondary,
                uncheckedBorderColor = c.track,
                disabledCheckedTrackColor = c.inkSecondary,
                disabledCheckedThumbColor = c.track,
                disabledUncheckedTrackColor = c.track,
                disabledUncheckedThumbColor = c.hairline,
            ),
        )
    }
}

/** A row that opens something: a chevron on the right. */
@Composable
fun LinkRow(title: String, subtitle: String? = null, onClick: () -> Unit) {
    ListRow(title, subtitle, onClick = onClick) {
        Text("›", style = MaterialTheme.typography.headlineSmall, color = Unrot.colors.inkSecondary)
    }
}

/** A quiet bordered block for occasional content (banners, setup). */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Unrot.colors.surface)
            .border(1.dp, Unrot.colors.hairline, RoundedCornerShape(24.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Compact limit row: title (and subtitle) on the left, "−  value  +" on the right. */
@Composable
fun StepperRow(title: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, enabled: Boolean, subtitle: String? = null) {
    ListRow(title, subtitle, enabled = enabled) {
        SmallRoundButton("−", "Lower $title", onMinus, enabled)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) Unrot.colors.ink else Unrot.colors.inkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 64.dp),
        )
        SmallRoundButton("+", "Raise $title", onPlus, enabled)
    }
}

@Composable
private fun SmallRoundButton(symbol: String, label: String, onClick: () -> Unit, enabled: Boolean) {
    val c = Unrot.colors
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .border(1.dp, c.hairline, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = MaterialTheme.typography.titleMedium, color = if (enabled) c.ink else c.hairline)
    }
}
