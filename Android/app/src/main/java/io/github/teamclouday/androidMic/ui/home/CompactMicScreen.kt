package io.github.teamclouday.androidMic.ui.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import io.github.teamclouday.androidMic.*
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.domain.service.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.ui.ConnectionEvent
import io.github.teamclouday.androidMic.ui.MainViewModel
import io.github.teamclouday.androidMic.ui.home.dialog.transportName
import io.github.teamclouday.androidMic.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.roundToInt

private enum class MicPage(val title: String) {
    Home("AndroidMic"), Setup("添加电脑"), Settings("设置"), Log("连接日志"),
    Rate("采样率"), Channels("通道数量"), Format("音频格式"), Source("音频来源");

    val depth get() = when (this) {
        Home -> 0
        Rate, Channels, Format, Source -> 2
        else -> 1
    }
    val settings get() = this == Settings || depth == 2
}

private fun validIp(value: String) = value.split('.').let { parts ->
    parts.size == 4 && parts.all { it.isNotEmpty() && it.all(Char::isDigit) && it.toIntOrNull() in 0..255 }
}
private fun validPort(value: String) = value.isNotEmpty() && value.all(Char::isDigit) && value.toIntOrNull() in 1..65535
private fun SampleRates.label() = "${value / 1000.0}".removeSuffix(".0") + " kHz"
private fun AudioFormat.label() = when (description) {
    "u8" -> "8 位无符号整数（u8）"
    "i16" -> "16 位整数音频"
    "i24" -> "24 位整数（i24）"
    "i32" -> "32 位整数（i32）"
    else -> "32 位浮点（f32）"
}
private fun AudioSource.label() = listOf("麦克风", "语音识别", "语音通话", "低延迟现场收音", "原始音频", "强制尝试原始音频")[ordinal]
private fun Themes.label() = when (this) { Themes.System -> "跟随系统"; Themes.Light -> "亮色"; Themes.Dark -> "深色" }
private val sourceDescriptions = listOf("通用录音，适合大多数场景。", "针对语音识别优化的录音预设。", "可能启用系统回声消除。", "适合实时处理与回放，例如卡拉 OK。", "设备支持时，采集未经处理的信号。", "跳过支持检查，尝试采集原始信号。")
private fun ConnectionFailure.title() = when (this) {
    ConnectionFailure.Refused -> "连接被拒绝"
    ConnectionFailure.Timeout -> "连接超时"
    ConnectionFailure.Offline -> "手机未连接 Wi-Fi"
    ConnectionFailure.Address -> "连接设置有误"
    ConnectionFailure.Response -> "接收端响应异常"
    ConnectionFailure.Accessory -> "USB 配件未就绪"
}
private fun ConnectionFailure.help() = when (this) {
    ConnectionFailure.Refused -> "请打开电脑接收端，并核对端口。"
    ConnectionFailure.Timeout -> "请检查是否在同一 Wi-Fi，并核对 IP 和端口。"
    ConnectionFailure.Offline -> "请连接与电脑相同的 Wi-Fi，再重试。"
    ConnectionFailure.Address -> "请检查电脑的 IP 地址和端口。"
    ConnectionFailure.Response -> "请检查 IP、端口和电脑接收端。"
    ConnectionFailure.Accessory -> "请在电脑接收端启动 USB 串口，并允许手机上的配件授权。"
}

@Composable
internal fun CompactMicScreen(vm: MainViewModel, openAppSettings: () -> Unit, onLeaveApp: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(MicPage.Home) }
    var themeSheet by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var issues by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val p = LocalMicPalette.current
    val mode by vm.prefs.mode.getAsState()
    val ip by vm.prefs.ip.getAsState()
    val port by vm.prefs.port.getAsState()
    val configured by vm.prefs.computerConfigured.getAsState()
    val first = !configured && when (mode) {
        Mode.USB -> false
        Mode.ADB -> !validPort(port)
        else -> !validIp(ip) || !validPort(port)
    }
    val phase = vm.phase.value
    val busy = phase == SessionPhase.Connecting || phase == SessionPhase.Reconnecting
    val live = vm.isStreamStarted.value
    fun back() { page = if (page in listOf(MicPage.Rate, MicPage.Channels, MicPage.Format, MicPage.Source)) MicPage.Settings else MicPage.Home }
    BackHandler {
        when {
            themeSheet -> themeSheet = false
            page != MicPage.Home -> back()
            else -> onLeaveApp()
        }
    }
    val requestPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) {
            if (vm.onConnectButton() != null) page = MicPage.Setup else page = MicPage.Home
        } else permissionDenied = true
    }
    val connect: () -> Unit = {
        if (live || busy) vm.onConnectButton() else {
            val permissions = getRecordAudioPermission()
            if (mode in listOf(Mode.WIFI, Mode.UDP, Mode.QUIC)) permissions.addAll(getWifiPermission())
            requestPermissions.launch(permissions.distinct().toTypedArray())
        }
    }
    val pageTransition = updateTransition(page, label = "Page navigation")
    Box(Modifier.fillMaxSize()) {
    pageTransition.AnimatedContent(modifier = Modifier.fillMaxSize().clipToBounds(),
        transitionSpec = {
            val forward = targetState.depth >= initialState.depth
            val duration = if (forward) MicMotion.push else MicMotion.pop
            val easing = if (forward) MicMotion.pushEasing else MicMotion.popEasing
            (slideInHorizontally(tween(duration, easing = easing)) { if (forward) it else -(it * .26f).toInt() }
                .togetherWith(slideOutHorizontally(tween(duration, easing = easing)) { if (forward) -(it * .26f).toInt() else it }))
                // AnimatedContent retains the entering z-index for the page's later exit.
                .apply { targetContentZIndex = targetState.depth.toFloat() }.using(null)
        }) { currentPage ->
        val shade by pageTransition.animateFloat(transitionSpec = {
            tween(if (targetState.depth >= initialState.depth) MicMotion.push else MicMotion.pop,
                easing = if (targetState.depth >= initialState.depth) MicMotion.pushEasing else MicMotion.popEasing)
        }, label = "Page shade") { if (it.depth > currentPage.depth) .48f else 0f }
        val radius by pageTransition.animateDp(transitionSpec = {
            tween(if (targetState.depth >= initialState.depth) MicMotion.push else MicMotion.pop,
                easing = if (targetState.depth >= initialState.depth) MicMotion.pushEasing else MicMotion.popEasing)
        }, label = "Page corner") { if (it.depth < currentPage.depth) 30.dp else 0.dp }
        Surface(color = if (currentPage.settings) p.settings else p.screen, contentColor = p.text,
            modifier = Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.RoundedCornerShape(radius))
                .drawWithContent { drawContent(); drawRect(Color.Black.copy(alpha = shade)) }) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
                .padding(bottom = MicSpacing.screen)) {
                MicToolbar(currentPage, busy, vm.events.value.isNotEmpty(), ::back,
                    { page = MicPage.Settings }, vm::cleanLog)
                Spacer(Modifier.height(8.dp))
                Column(Modifier.weight(1f).padding(horizontal = MicSpacing.screen)) {
                    when (currentPage) {
                        MicPage.Home -> if (first) {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { FirstConnection() }
                            Spacer(Modifier.height(16.dp))
                            MicButton("添加电脑", Modifier.fillMaxWidth().heightIn(min = 54.dp)) { page = MicPage.Setup }
                        } else {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MicSpacing.lg)) {
                                StatusCard(vm)
                                Surface(onClick = { page = MicPage.Setup }, enabled = !live && !busy,
                                    color = p.homeSurface, shape = MicShapes.target) {
                                    Column(Modifier.fillMaxWidth().heightIn(min = 71.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("连接目标", style = MicType.compactCaption, color = p.homeSecondary)
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text(targetAddress(mode, ip, port),
                                                Modifier.weight(1f), style = MicType.target, color = p.homeText)
                                            Text(mode.transportName(), style = MicType.compactCaption, color = p.homeAccent)
                                            Text("›", Modifier.padding(start = 8.dp), style = MicType.setting, color = p.homeSecondary)
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MicSpacing.sm)) {
                                    if (live && !busy) {
                                        MicButton(if (vm.isMuted.value) "取消静音" else "静音", Modifier.weight(1f), home = true, onClick = vm::onMuteSwitch)
                                        MicButton("断开连接", Modifier.weight(1f), primary = false, home = true, onClick = connect)
                                    } else MicButton(if (busy) "取消连接" else if (vm.failure.value == ConnectionFailure.Address) "检查设置" else if (phase == SessionPhase.Failed) "重试" else "连接电脑",
                                        Modifier.fillMaxWidth(), enabled = busy || vm.isButtonConnectClickable.value, home = true,
                                        onClick = { if (vm.failure.value == ConnectionFailure.Address && phase == SessionPhase.Failed) page = MicPage.Setup else connect() })
                                }
                                HomeLog(vm.events.value) { page = MicPage.Log }
                            }
                        }
                        MicPage.Setup -> ConnectionSetup(vm) { draftMode, draftIp, draftPort, endpoint ->
                            scope.launch {
                                vm.prefs.saveComputer(draftMode, draftIp, draftPort, endpoint)
                                val permissions = getRecordAudioPermission()
                                if (draftMode in listOf(Mode.WIFI, Mode.UDP, Mode.QUIC)) permissions.addAll(getWifiPermission())
                                requestPermissions.launch(permissions.distinct().toTypedArray())
                            }
                        }
                        MicPage.Settings -> RecordingSettings(vm, { page = it }, { themeSheet = true })
                        MicPage.Rate, MicPage.Channels, MicPage.Format, MicPage.Source -> AudioChoices(vm, currentPage)
                        MicPage.Log -> FullLog(vm.events.value, issues) { issues = it }
                    }
                }
            }
        }
    }
    if (pageTransition.isRunning) Box(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
    })
    }
    ThemeSheet(vm, visible = themeSheet, onDismiss = { themeSheet = false })
    if (permissionDenied) AlertDialog(onDismissRequest = { permissionDenied = false },
        title = { Text("需要麦克风权限") }, text = { Text("请允许麦克风及所需的网络权限，才能向电脑传送声音。") },
        confirmButton = { TextButton(onClick = { permissionDenied = false; openAppSettings() }) { Text("打开应用设置") } },
        dismissButton = { TextButton(onClick = { permissionDenied = false }) { Text("取消") } })
}

@Composable
private fun MicToolbar(page: MicPage, busy: Boolean, hasLogs: Boolean, back: () -> Unit,
    settings: () -> Unit, clear: () -> Unit) {
    val p = LocalMicPalette.current
    Row(Modifier.fillMaxWidth().height(if (page == MicPage.Home) MicSpacing.homeToolbar else MicSpacing.toolbar)
        .padding(start = if (page == MicPage.Home) 16.dp else 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (page != MicPage.Home) {
            Box(Modifier.size(56.dp).clickable(role = Role.Button, onClickLabel = "返回", onClick = back)
                .semantics { contentDescription = "返回" }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(16.dp)) {
                    val scale = size.width / 16f
                    val path = Path().apply { moveTo(10 * scale, 3 * scale); lineTo(5 * scale, 8 * scale); lineTo(10 * scale, 13 * scale) }
                    drawPath(path, p.text, style = Stroke(1.8f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Text(page.title, Modifier.weight(1f), style = if (page == MicPage.Home) MicType.homeTitle else MicType.pageTitle,
            color = if (page == MicPage.Home) p.homeText else p.text)
        if (page == MicPage.Home) {
            Box(Modifier.size(56.dp).clickable(enabled = !busy, role = Role.Button, onClick = settings), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.size(50.dp, 44.dp).background(p.homeSurface, MicShapes.field), contentAlignment = Alignment.Center) {
                    Text("设置", style = MicType.label, color = if (busy) p.homeSecondary else p.homeText)
                }
            }
        } else if (page == MicPage.Log) {
            Box(Modifier.size(56.dp).clickable(enabled = hasLogs, role = Role.Button, onClick = clear), contentAlignment = Alignment.Center) {
                Text("清空", style = MicType.setting.copy(fontWeight = FontWeight.SemiBold), color = if (hasLogs) p.accent else p.secondary.copy(alpha = .5f))
            }
        }
    }
}

private fun targetAddress(mode: Mode, ip: String, port: String) = when (mode) {
    Mode.USB -> "USB 数据线"
    Mode.ADB -> "端口 $port"
    else -> "$ip:$port"
}

@Composable
private fun MicButton(label: String, modifier: Modifier = Modifier, primary: Boolean = true,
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

@Composable
private fun FirstConnection() {
    val p = LocalMicPalette.current
    Surface(color = p.surface, shape = MicShapes.onboarding) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 24.dp)) {
            Box(Modifier.size(58.dp).background(p.selected, MicShapes.button), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Computer, null, Modifier.size(28.dp), tint = p.accent)
            }
            Text("连接你的电脑", Modifier.padding(top = 14.dp, bottom = 6.dp), style = MicType.firstTitle, color = p.text)
            Text("连接后，这部手机就能用作电脑的麦克风。", style = MicType.firstBody, color = p.secondary)
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = p.divider)
            listOf("在电脑上打开 AndroidMic 接收端" to "支持 Windows、macOS 和 Linux。",
                "选择连接方式" to "用 Wi-Fi 或 USB，把手机连接到电脑。").forEachIndexed { index, (title, help) ->
                Row(Modifier.padding(top = if (index == 0) 12.dp else 13.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(22.dp).background(p.selected, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${index + 1}", style = MicType.label, color = p.accent)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = MicType.label, color = p.text)
                        Text(help, style = MicType.caption, color = p.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(vm: MainViewModel) {
    val p = LocalMicPalette.current
    val phase = vm.phase.value
    val muted = vm.isMuted.value
    val live = phase == SessionPhase.Live
    val busy = phase == SessionPhase.Connecting || phase == SessionPhase.Reconnecting
    val failure = vm.failure.value.takeIf { phase == SessionPhase.Failed }
    val title = failure?.title() ?: when { phase == SessionPhase.Reconnecting -> "正在重新连接"; busy -> "正在连接电脑"; live && muted -> "已静音"; live -> "正在收音"; else -> "麦克风待连接" }
    val titleOpacity = remember(title) { Animatable(.45f) }
    LaunchedEffect(title) { titleOpacity.animateTo(1f, tween(MicMotion.status)) }
    val tone = if (failure != null || phase == SessionPhase.Reconnecting) p.warning else if (live || busy) p.homeAccent else p.homeSecondary
    Surface(color = p.homeSurface, shape = MicShapes.card) {
        Column(Modifier.fillMaxWidth().heightIn(min = 219.dp).padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(8.dp).background(if (live) p.homeAction else tone, CircleShape))
                Text(when { failure != null -> "连接失败"; phase == SessionPhase.Reconnecting -> "连接中断"; busy -> "连接中"; live -> "已连接"; else -> "未连接" }, style = MicType.compactCaption, color = tone)
            }
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(title, Modifier.graphicsLayer {
                    alpha = titleOpacity.value
                    translationY = (1f - titleOpacity.value) / .55f * 3.dp.toPx()
                },
                    style = MicType.statusTitle, color = p.homeText)
                Text(failure?.help() ?: when { busy -> "等待接收端响应，可随时取消。"; live && muted -> "已暂停向电脑发送声音。"; live -> "对着手机说话。"; else -> "连接电脑后开始收音" }, style = MicType.body, color = p.homeSecondary)
            }
            MicrophoneMeter(if (live && !muted) vm.micLevelDb.value else null)
        }
    }
}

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

@Composable
private fun ColumnScope.ConnectionSetup(vm: MainViewModel, onConnect: (Mode, String, String, String) -> Unit) {
    val p = LocalMicPalette.current
    var mode by rememberSaveable { mutableStateOf(vm.prefs.mode.getBlocking()) }
    var ip by rememberSaveable { mutableStateOf(vm.prefs.ip.getBlocking().takeIf(::validIp) ?: "") }
    var wifiPort by rememberSaveable { mutableStateOf(vm.prefs.port.getBlocking().takeIf { vm.prefs.mode.getBlocking() != Mode.ADB }?.ifBlank { "54345" } ?: "54345") }
    var adbPort by rememberSaveable { mutableStateOf(vm.prefs.port.getBlocking().takeIf { vm.prefs.mode.getBlocking() == Mode.ADB } ?: "") }
    var endpoint by rememberSaveable { mutableStateOf(vm.prefs.endpointId.getBlocking()) }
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
                Text("如果电脑端用了其他端口，在这里修改。", style = MicType.caption, color = p.secondary)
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
    MicButton("连接", Modifier.fillMaxWidth(), enabled = ready && vm.isButtonConnectClickable.value) { onConnect(mode, ip, port, endpoint.trim()) }
}

@Composable
private fun AddressField(label: String, value: String, placeholder: String, invalid: Boolean, error: String,
    keyboard: KeyboardType, onChange: (String) -> Unit) {
    val p = LocalMicPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MicType.label)
        Surface(color = p.surface, shape = MicShapes.field, border = if (invalid) BorderStroke(1.dp, p.error) else null) {
            BasicTextField(value, { onChange(it.trim()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics { contentDescription = label; if (invalid) error(error) },
                textStyle = MicType.boardNote.copy(color = p.text), singleLine = true,
                cursorBrush = SolidColor(p.accent), keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                decorationBox = { input ->
                    Box(Modifier.padding(horizontal = 13.dp, vertical = 13.dp), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(placeholder, style = MicType.boardNote, color = p.secondary)
                        input()
                    }
                })
        }
        if (invalid) Text(error, style = MicType.caption, color = p.error)
    }
}

@Composable
private fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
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

@Composable
private fun ColumnScope.RecordingSettings(vm: MainViewModel, open: (MicPage) -> Unit, theme: () -> Unit) {
    val p = LocalMicPalette.current
    val rate by vm.prefs.sampleRate.getAsState()
    val channels by vm.prefs.channelCount.getAsState()
    val format by vm.prefs.audioFormat.getAsState()
    val source by vm.prefs.audioSource.getAsState()
    val currentTheme by vm.prefs.theme.getAsState()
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
                            .clickable(onClick = vm::resetRecordingParameters).padding(horizontal = 16.dp).wrapContentHeight(),
                            style = MicType.setting, color = if (p.dark) Color(0xFF70DBBD) else p.accent)
                        if (vm.recordingUndo.value != null) {
                            Text("已恢复", style = MicType.settingValue, color = p.secondary)
                            Text("撤销", Modifier.heightIn(min = 47.dp).clickable(onClick = vm::undoRecordingParameters)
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

@Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    val p = LocalMicPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 47.dp).clickable(onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MicType.setting)
        Text("$value  ›", style = MicType.settingValue, color = p.secondary)
    }
}

@Composable
private fun ColumnScope.AudioChoices(vm: MainViewModel, page: MicPage) {
    val p = LocalMicPalette.current
    val rate by vm.prefs.sampleRate.getAsState()
    val channels by vm.prefs.channelCount.getAsState()
    val format by vm.prefs.audioFormat.getAsState()
    val source by vm.prefs.audioSource.getAsState()
    val labels = when (page) {
        MicPage.Rate -> SampleRates.entries.map { it.label() }
        MicPage.Channels -> listOf("单声道", "立体声")
        MicPage.Format -> AudioFormat.entries.map { it.label() }
        else -> AudioSource.entries.map { it.label() }
    }
    val selected = when (page) { MicPage.Rate -> rate.ordinal; MicPage.Channels -> channels.ordinal; MicPage.Format -> format.ordinal; else -> source.ordinal }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Surface(color = p.sheet, shape = MicShapes.button) {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                labels.forEachIndexed { index, label ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = p.divider)
                    ChoiceRow(label, index == selected, if (page == MicPage.Source) sourceDescriptions[index] else null) {
                        when (page) {
                            MicPage.Rate -> vm.setSampleRate(SampleRates.entries[index])
                            MicPage.Channels -> vm.setChannelCount(ChannelCount.entries[index])
                            MicPage.Format -> vm.setAudioFormat(AudioFormat.entries[index])
                            else -> vm.setAudioSource(AudioSource.entries[index])
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, description: String? = null, ring: Boolean = false, onClick: () -> Unit) {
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

@Composable
private fun ThemeSheet(vm: MainViewModel, visible: Boolean, onDismiss: () -> Unit) {
    val p = LocalMicPalette.current
    val theme by vm.prefs.theme.getAsState()
    val visibility = remember { MutableTransitionState(false) }
    val sheetOffset = with(LocalDensity.current) { 22.dp.roundToPx() }
    visibility.targetState = visible
    if (!visibility.currentState && !visibility.targetState) return
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f); window?.setWindowAnimations(0) }
        AnimatedVisibility(visibleState = visibility, enter = fadeIn(tween(180)), exit = fadeOut(tween(150))) {
        Box(Modifier.fillMaxSize().background(p.scrim).clickable(onClick = onDismiss)
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).padding(bottom = 24.dp), contentAlignment = Alignment.BottomCenter) {
            Surface(color = p.sheet, shape = MicShapes.sheet, modifier = Modifier.fillMaxWidth()
                .animateEnterExit(enter = slideInVertically(tween(MicMotion.sheet, easing = MicMotion.sheetEasing)) { sheetOffset },
                    exit = slideOutVertically(tween(150)) { sheetOffset })
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
                Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 18.dp, bottom = 12.dp)) {
                    Box(Modifier.fillMaxWidth().height(38.dp), contentAlignment = Alignment.Center) { Text("主题", style = MicType.sheetTitle) }
                    Column(Modifier.selectableGroup()) {
                        listOf(Themes.System, Themes.Light, Themes.Dark).forEachIndexed { index, option ->
                            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = p.divider)
                            ChoiceRow(option.label(), theme == option, ring = true) { vm.setTheme(option); onDismiss() }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(46.dp).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                        Text("取消", style = MicType.label, color = p.accent)
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun HomeLog(events: List<ConnectionEvent>, open: () -> Unit) {
    val p = LocalMicPalette.current
    Surface(onClick = open, color = p.homeSurface, shape = MicShapes.card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("连接日志 ›", Modifier.weight(1f).heightIn(min = 42.dp).wrapContentHeight(), style = MicType.logTitle, color = p.homeText)
            }
            EventList(events.take(3), false)
        }
    }
}

@Composable
private fun ColumnScope.FullLog(events: List<ConnectionEvent>, issues: Boolean, onFilter: (Boolean) -> Unit) {
    val p = LocalMicPalette.current
    val filtered = events.filter { !issues || it.kind != "信息" }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Segments(listOf("全部事件", "警告与错误"), if (issues) 1 else 0) { onFilter(it == 1) }
        Surface(color = p.surface, shape = MicShapes.card) {
            if (filtered.isEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 35.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(if (issues) "✓" else "—", style = MicType.pageTitle, color = p.accent)
                Text(if (issues) "暂无警告或错误" else "暂无连接事件", style = MicType.cardTitle)
                Text(if (issues) "这个筛选下没有需要处理的事件。" else "连接电脑后，这里会显示连接和收音事件。", style = MicType.body, color = p.secondary)
            } else Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }) { EventList(filtered, issues) }
        }
        Text("${filtered.size} 条事件", style = MicType.caption, color = p.secondary)
    }
}

@Composable
private fun EventList(events: List<ConnectionEvent>, issues: Boolean) {
    val p = LocalMicPalette.current
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { SimpleDateFormat("MM-dd HH:mm:ss", locale) }
    if (events.isEmpty()) Text(if (issues) "暂无警告或错误" else "暂无连接事件", Modifier.padding(vertical = 10.dp), style = MicType.body, color = p.secondary)
    events.forEachIndexed { index, event ->
        if (index > 0) HorizontalDivider(color = p.divider)
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("● ${event.kind}", style = MicType.smallLabel, color = when (event.kind) { "错误" -> p.error; "警告" -> p.warning; else -> p.accent })
                Text(dateFormat.format(Date(event.time)), style = MicType.caption, color = p.secondary)
            }
            Text(event.message, style = MicType.body, color = p.text)
        }
    }
}
