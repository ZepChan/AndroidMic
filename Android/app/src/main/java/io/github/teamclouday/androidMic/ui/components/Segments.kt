package io.github.teamclouday.androidMic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val p = LocalMicPalette.current
    Row(Modifier.fillMaxWidth().background(p.surface, MicShapes.segment).padding(4.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            Box(Modifier.weight(1f).height(41.dp).clip(MicShapes.small)
                .background(if (selected == index) p.selected else Color.Transparent)
                .selectable(selected == index, role = Role.Tab, onClick = { onSelect(index) }), contentAlignment = Alignment.Center) {
                Text(label, style = MicType.label.copy(fontWeight = if (selected == index) FontWeight.Bold else FontWeight.Medium), color = if (selected == index) p.accent else p.secondary)
            }
        }
    }
}
