package io.github.teamclouday.androidMic.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun MicButton(label: String, modifier: Modifier = Modifier, primary: Boolean = true,
    enabled: Boolean = true, home: Boolean = false, onClick: () -> Unit) {
    val p = LocalMicPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .975f else 1f, tween(MicMotion.press), label = "Button press")
    Surface(onClick = onClick, enabled = enabled, interactionSource = interaction,
        modifier = modifier.heightIn(min = 52.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        shape = if (home) MicShapes.homeButton else MicShapes.button,
        color = if (!enabled) p.disabled else if (primary) (if (home) p.homeAction else p.action) else p.homeSurface) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
            Text(label, style = if (home) MicType.homeButton else MicType.button, color = if (!enabled) p.secondary else if (primary) (if (home) p.homeOnAction else p.onAction) else p.homeText)
        }
    }
}
