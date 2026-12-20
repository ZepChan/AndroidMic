package io.github.teamclouday.androidMic.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.*
import io.github.teamclouday.androidMic.ui.components.SettingRow
import io.github.teamclouday.androidMic.ui.navigation.MicPage
import io.github.teamclouday.androidMic.ui.theme.*

internal fun SampleRates.label() = "${value / 1000.0}".removeSuffix(".0") + " kHz"
internal fun AudioFormat.label() = when (description) {
    "u8" -> "8 位无符号整数（u8）"
    "i16" -> "16 位整数音频"
    "i24" -> "24 位整数（i24）"
    "i32" -> "32 位整数（i32）"
    else -> "32 位浮点（f32）"
}
internal fun AudioSource.label() = listOf("麦克风", "语音识别", "语音通话", "低延迟现场收音", "原始音频", "强制尝试原始音频")[ordinal]
internal fun Themes.label() = when (this) { Themes.System -> "跟随系统"; Themes.Light -> "亮色"; Themes.Dark -> "深色" }
internal val sourceDescriptions = listOf("通用录音，适合大多数场景。", "针对语音识别优化的录音预设。", "可能启用系统回声消除。", "适合实时处理与回放，例如卡拉 OK。", "设备支持时，采集未经处理的信号。", "跳过支持检查，尝试采集原始信号。")
@Composable
internal fun ColumnScope.RecordingSettings(
    parameters: RecordingParameters, currentTheme: Themes, canUndo: Boolean,
    onReset: () -> Unit, onUndo: () -> Unit, open: (MicPage) -> Unit, theme: () -> Unit) {
    val p = LocalMicPalette.current
    val (rate, channels, format, source) = parameters
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("录音参数", style = MicType.settingSection, color = p.secondary)
            Surface(color = p.sheet, shape = MicShapes.button) {
                Column {
                    SettingRow("采样率", rate.label()) { open(MicPage.Rate) }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = p.divider)
                    SettingRow("通道数量", if (channels == ChannelCount.Mono) "单声道" else "立体声") { open(MicPage.Channels) }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = p.divider)
                    SettingRow("音频格式", format.label()) { open(MicPage.Format) }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = p.divider)
                    SettingRow("音频来源", source.label()) { open(MicPage.Source) }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = p.divider)
                    Row(Modifier.fillMaxWidth().heightIn(min = 47.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("恢复默认录音参数", Modifier.weight(1f).heightIn(min = 47.dp)
                            .clickable(onClick = onReset).padding(horizontal = 16.dp).wrapContentHeight(),
                            style = MicType.setting, color = if (p.dark) Color(0xFF70DBBD) else p.accent)
                        if (canUndo) {
                            Text("已恢复", style = MicType.settingValue, color = p.secondary)
                            Text("撤销", Modifier.heightIn(min = 47.dp).clickable(onClick = onUndo)
                                .padding(start = 4.dp, end = 16.dp).wrapContentHeight(), style = MicType.settingValue, color = p.accent)
                        }
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("其它", style = MicType.settingSection, color = p.secondary)
            Surface(color = p.sheet, shape = MicShapes.button) {
                Column {
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = theme).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.DarkMode, null, Modifier.size(24.dp))
                        Column(Modifier.weight(1f)) { Text("主题", style = MicType.setting.copy(fontWeight = FontWeight.Bold)); Text(currentTheme.label(), style = MicType.settingValue, color = p.secondary) }
                        Text("›", color = p.secondary)
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = p.divider)
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(24.dp))
                        Column { Text("版本", style = MicType.setting.copy(fontWeight = FontWeight.Bold)); Text("2.2.12", style = MicType.settingValue, color = p.secondary) }
                    }
                }
            }
        }
    }
}
