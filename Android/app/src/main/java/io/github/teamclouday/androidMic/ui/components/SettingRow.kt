package io.github.teamclouday.androidMic.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    val p = LocalMicPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 47.dp).clickable(onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MicType.setting)
        Text("$value  ›", style = MicType.settingValue, color = p.secondary)
    }
}
