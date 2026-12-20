package io.github.teamclouday.androidMic.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun ToolbarIconButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Clip outside clickable so both hit testing and feedback use the same circle.
    Box(
        modifier = Modifier.size(56.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled, role = Role.Button, interactionSource = null,
                indication = ripple(bounded = false, radius = 28.dp, color = color),
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}
