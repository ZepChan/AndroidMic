package io.github.teamclouday.androidMic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun ChoiceRow(label: String, selected: Boolean, description: String? = null, ring: Boolean = false, onClick: () -> Unit) {
    val p = LocalMicPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = if (description != null) 64.dp else 48.dp)
        .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, style = if (ring) MicType.option.copy(fontWeight = FontWeight.SemiBold) else MicType.option)
            if (description != null) Text(description, Modifier.padding(top = 2.dp), style = MicType.settingValue, color = p.secondary)
        }
        Canvas(Modifier.size(20.dp)) {
            if (selected) drawCircle(p.accent)
            else drawCircle(MicColors.Radio, style = Stroke(2.dp.toPx()))
        }
    }
}
