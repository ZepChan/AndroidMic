package io.github.teamclouday.androidMic.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.*
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.ui.ConnectionUiState
import io.github.teamclouday.androidMic.ui.components.MicButton
import io.github.teamclouday.androidMic.ui.logs.HomeLog
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun ColumnScope.MicHomeScreen(
    first: Boolean, mode: Mode, ip: String, port: String,
    state: ConnectionUiState, level: State<Float?>,
    onSetup: () -> Unit, onLog: () -> Unit,
    onMute: () -> Unit, connect: () -> Unit,
) {
    val p = LocalMicPalette.current
    if (first) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { FirstConnection() }
        Spacer(Modifier.height(16.dp))
        MicButton("添加电脑", Modifier.fillMaxWidth().heightIn(min = 54.dp)) { onSetup() }
    } else {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MicSpacing.lg)) {
            StatusCard(state.phase, state.isMuted, state.failure, level)
            Surface(onClick = { onSetup() }, enabled = !state.busy && !state.stopping,
                color = p.homeSurface, shape = MicShapes.target) {
                Column(Modifier.fillMaxWidth().heightIn(min = 71.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("连接目标", style = MicType.body, color = p.homeSecondary)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(targetAddress(mode, ip, port),
                            Modifier.weight(1f), style = MicType.target, color = p.homeText)
                        Text(mode.transportName(), style = MicType.compactCaption, color = p.homeAccent)
                        Text("›", Modifier.padding(start = 8.dp), style = MicType.setting, color = p.homeSecondary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MicSpacing.sm)) {
                if (state.live) {
                    MicButton(if (state.isMuted) "取消静音" else "静音", Modifier.weight(1f), home = true, enabled = state.canMute, onClick = onMute)
                    MicButton("断开连接", Modifier.weight(1f), primary = false, home = true, enabled = state.canStop, onClick = connect)
                } else MicButton(if (state.busy) "取消连接" else if (state.failure == ConnectionFailure.Address) "检查设置" else if (state.phase == SessionPhase.Failed) "重试" else "连接电脑",
                    Modifier.fillMaxWidth(), enabled = state.canStop || state.canStart, home = true,
                    onClick = { if (state.failure == ConnectionFailure.Address && state.phase == SessionPhase.Failed) onSetup() else connect() })
            }
            HomeLog(state.events) { onLog() }
        }
    }
}

private fun targetAddress(mode: Mode, ip: String, port: String) = when (mode) {
    Mode.USB -> "USB 数据线"
    Mode.ADB -> "端口 $port"
    else -> "$ip:$port"
}

@Composable
private fun FirstConnection() {
    val p = LocalMicPalette.current
    Surface(color = p.surface, shape = MicShapes.onboarding) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 24.dp)) {
            Box(Modifier.size(58.dp).background(p.selected, MicShapes.button), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Computer, null, Modifier.size(28.dp), tint = p.accent)
            }
            Text("连接你的电脑", Modifier.padding(top = 14.dp, bottom = 6.dp), style = MicType.firstTitle, color = p.text)
            Text("连接后，这部手机就能用作电脑的麦克风。", style = MicType.body, color = p.secondary)
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = p.divider)
            listOf("在电脑上打开 AndroidMic 接收端" to "支持 Windows、macOS 和 Linux。",
                "选择连接方式" to "用 Wi-Fi 或 USB，把手机连接到电脑。").forEachIndexed { index, (title, help) ->
                Row(Modifier.padding(top = if (index == 0) 12.dp else 13.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(22.dp).background(p.selected, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${index + 1}", style = MicType.label, color = p.accent)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = MicType.cardTitle, color = p.text)
                        Text(help, style = MicType.body, color = p.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Mode.transportName(): String = when (this) {
    Mode.WIFI -> "Wi-Fi TCP"
    Mode.UDP -> "Wi-Fi UDP"
    Mode.USB -> stringResource(R.string.mic_transport_usb_serial)
    Mode.ADB -> "USB ADB"
    Mode.QUIC -> "QUIC"
}
