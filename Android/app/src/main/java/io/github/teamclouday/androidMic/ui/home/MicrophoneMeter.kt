package io.github.teamclouday.androidMic.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.ui.theme.*
import kotlin.math.roundToInt

@Composable
internal fun MicrophoneMeter(decibels: Float?) {
    val label = stringResource(R.string.mic_dashboard_level)
    val fraction = ((decibels ?: -60f) + 60f).div(60f).coerceIn(0f, 1f)
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.surfaceVariant
    val bars = 19
    Canvas(Modifier.fillMaxWidth().height(56.dp).semantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
    }) {
        val pitch = size.width / bars
        val width = (pitch - 4.dp.toPx()).coerceAtLeast(1f)
        for (index in 0 until bars) {
            val lit = kotlin.math.abs(index - 9) < (fraction * 10).roundToInt()
            val height = if (lit) size.height * (0.25f + 0.75f * (1f - kotlin.math.abs(index - 9) / 10f)) else 5.dp.toPx()
            drawRoundRect(
                color = if (lit) active else inactive,
                topLeft = Offset(index * pitch + (pitch - width) / 2, (size.height - height) / 2),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2)
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Text(decibels?.let { "${it.roundToInt()} dBFS" } ?: "—", color = active, style = MaterialTheme.typography.labelMedium)
    }
}
