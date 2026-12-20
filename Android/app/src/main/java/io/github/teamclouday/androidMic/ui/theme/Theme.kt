package io.github.teamclouday.androidMic.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.Themes

object MicSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val screen = 16.dp
    val toolbar = 56.dp
    val homeToolbar = 72.dp
}

object MicShapes {
    val card = RoundedCornerShape(18.dp)
    val onboarding = RoundedCornerShape(20.dp)
    val button = RoundedCornerShape(16.dp)
    val homeButton = RoundedCornerShape(13.dp)
    val field = RoundedCornerShape(12.dp)
    val segment = RoundedCornerShape(14.dp)
    val small = RoundedCornerShape(10.dp)
    val sheet = RoundedCornerShape(24.dp)
    val target = RoundedCornerShape(14.dp)
}

object MicMotion {
    const val push = 360
    const val pop = 340
    const val press = 110
    const val meter = 140
    const val status = 150
    const val scrim = 180
    const val sheet = 230
    const val dismiss = 150
    val pushEasing = CubicBezierEasing(.24f, .38f, .27f, 1f)
    val popEasing = CubicBezierEasing(.32f, .05f, .42f, 1f)
    val sheetEasing = CubicBezierEasing(.2f, .75f, .25f, 1f)
}

@Composable
fun AndroidMicTheme(theme: Themes, dynamicColor: Boolean, content: @Composable () -> Unit) {
    val dark = when (theme) {
        Themes.System -> isSystemInDarkTheme()
        Themes.Dark -> true
        Themes.Light -> false
    }
    val p = remember(dark) { MicPalette(dark) }
    // Keep the saved dynamicColor preference, but the Framer palette owns this UI.
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.accent, onPrimary = p.onAction,
        primaryContainer = p.selected, onPrimaryContainer = p.accent,
        secondary = p.accent, onSecondary = p.onAction,
        surface = p.surface, onSurface = p.text,
        surfaceVariant = p.selected, onSurfaceVariant = p.secondary,
        background = p.screen, onBackground = p.text,
        outline = p.border, outlineVariant = p.divider,
        error = p.error, scrim = p.scrim
    )
    CompositionLocalProvider(LocalMicPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = Typography,
            shapes = Shapes(extraSmall = MicShapes.small, small = MicShapes.field,
                medium = MicShapes.button, large = MicShapes.card, extraLarge = MicShapes.sheet),
            content = content)
    }
}
