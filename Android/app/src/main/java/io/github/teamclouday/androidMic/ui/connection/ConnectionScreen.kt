package io.github.teamclouday.androidMic.ui.connection

import io.github.teamclouday.androidMic.utils.validIp
import io.github.teamclouday.androidMic.utils.validPort
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.*
import io.github.teamclouday.androidMic.ui.components.AddressField
import io.github.teamclouday.androidMic.ui.components.MicButton
import io.github.teamclouday.androidMic.ui.components.Segments
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun ColumnScope.ConnectionScreen(
    initialMode: Mode, initialIp: String, initialPort: String, initialEndpoint: String,
    canConnect: Boolean, reconnect: Boolean, onConnect: (Mode, String, String, String) -> Unit) {
    val p = LocalMicPalette.current
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var ip by rememberSaveable { mutableStateOf(initialIp.takeIf(::validIp) ?: "") }
    var wifiPort by rememberSaveable { mutableStateOf(initialPort.takeIf { initialMode != Mode.ADB }?.ifBlank { "54345" } ?: "54345") }
    var adbPort by rememberSaveable { mutableStateOf(initialPort.takeIf { initialMode == Mode.ADB } ?: "") }
    var endpoint by rememberSaveable { mutableStateOf(initialEndpoint) }
    val wifi = mode in listOf(Mode.WIFI, Mode.UDP, Mode.QUIC)
    val port = if (wifi) wifiPort else adbPort
    val ready = mode == Mode.USB || validPort(port) && (!wifi || validIp(ip) && (mode != Mode.QUIC || endpoint.isNotBlank()))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(19.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("连接方式", style = MicType.label)
            Segments(listOf("Wi-Fi", "USB"), if (wifi) 0 else 1) { mode = if (it == 0) Mode.WIFI else Mode.USB }
        }
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(if (wifi) "Wi-Fi 协议" else "USB 方式", style = MicType.label)
            if (wifi) Segments(listOf("TCP", "UDP", "QUIC"), listOf(Mode.WIFI, Mode.UDP, Mode.QUIC).indexOf(mode)) { mode = listOf(Mode.WIFI, Mode.UDP, Mode.QUIC)[it] }
            else Segments(listOf("USB 串口", "USB ADB"), if (mode == Mode.USB) 0 else 1) { mode = if (it == 0) Mode.USB else Mode.ADB }
        }
        if (wifi) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("电脑地址", style = MicType.addressTitle)
                Text("让手机和电脑连上同一个 Wi-Fi，在电脑上打开 AndroidMic 接收端。", style = MicType.body, color = p.secondary)
                AddressField("IP 地址", ip, "例如 192.168.1.7", ip.isNotEmpty() && !validIp(ip), "请输入有效的 IPv4 地址。", KeyboardType.Decimal) { ip = it }
                AddressField("端口", wifiPort, "54345", wifiPort.isNotEmpty() && !validPort(wifiPort), "端口范围为 1–65535。", KeyboardType.Number) { wifiPort = it }
                Text("如果电脑端用了其他端口，在这里修改。", style = MicType.body, color = p.secondary)
                if (mode == Mode.QUIC) AddressField("Endpoint ID", endpoint, "粘贴电脑接收端显示的 Endpoint ID", false, "", KeyboardType.Text) { endpoint = it }
            }
        } else {
            Surface(color = p.surface, shape = MicShapes.card) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (mode == Mode.USB) "用 USB 数据线连接电脑" else "启用 USB 调试后连接电脑", style = MicType.cardTitle)
                    val steps = if (mode == Mode.USB) listOf("用 USB 数据线连接手机和电脑。", "在电脑接收端选择 USB 串口并启动。", "手机弹出 USB 配件授权时，点「允许」。")
                    else listOf("在手机的开发者选项里开启 USB 调试。", "用数据线连接电脑，并允许 USB 调试。", "在电脑接收端选择 USB ADB，查看日志里的端口。")
                    steps.forEachIndexed { index, step -> Text("${index + 1}. $step", style = MicType.body, color = p.secondary) }
                }
            }
            if (mode == Mode.ADB) AddressField("端口", adbPort, "输入接收端日志显示的端口", adbPort.isNotEmpty() && !validPort(adbPort), "端口范围为 1–65535。", KeyboardType.Number) { adbPort = it }
        }
        Spacer(Modifier.height(8.dp))
    }
    Spacer(Modifier.height(16.dp))
    MicButton(if (reconnect) "重新连接" else "连接", Modifier.fillMaxWidth(), enabled = ready && canConnect) { onConnect(mode, ip, port, endpoint.trim()) }
}
