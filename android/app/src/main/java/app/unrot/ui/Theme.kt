package app.unrot.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Unrot's palette: neutral surfaces, one ink, and status colors reserved for the budget meter. */
@Immutable
data class UnrotColors(
    val background: Color,
    val surface: Color,
    val ink: Color,
    val inkSecondary: Color,
    val hairline: Color,
    val track: Color,
    val onInk: Color,
    val warning: Color,
    val critical: Color,
)

private val Light = UnrotColors(
    background = Color(0xFFFAFAF8),
    surface = Color(0xFFFFFFFF),
    ink = Color(0xFF191919),
    inkSecondary = Color(0xFF666666),
    hairline = Color(0xFFE7E7E7),
    track = Color(0xFFEDEDEA),
    onInk = Color(0xFFFFFFFF),
    warning = Color(0xFFFBB315),
    critical = Color(0xFFDC3C3D),
)

private val Dark = UnrotColors(
    background = Color(0xFF111112),
    surface = Color(0xFF191919),
    ink = Color(0xFFEFEFEF),
    inkSecondary = Color(0xFF9C9C9C),
    hairline = Color(0xFF2A2A2A),
    track = Color(0xFF2A2A2A),
    onInk = Color(0xFF111112),
    warning = Color(0xFFFBB315),
    critical = Color(0xFFDC3C3D),
)

val LocalUnrotColors = staticCompositionLocalOf { Light }

object Unrot {
    val colors: UnrotColors @Composable get() = LocalUnrotColors.current
}

private val UnrotTypography = Typography(
    displayLarge = TextStyle(fontSize = 88.sp, lineHeight = 92.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-3).sp),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.2.sp),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun UnrotTheme(content: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) Dark else Light
    val scheme = (if (c == Dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.ink,
        onPrimary = c.onInk,
        background = c.background,
        onBackground = c.ink,
        surface = c.surface,
        onSurface = c.ink,
        surfaceContainerLow = c.surface,
        surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface,
        onSurfaceVariant = c.inkSecondary,
        outline = c.hairline,
        outlineVariant = c.hairline,
        error = c.critical,
    )
    CompositionLocalProvider(LocalUnrotColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = UnrotTypography, content = content)
    }
}
