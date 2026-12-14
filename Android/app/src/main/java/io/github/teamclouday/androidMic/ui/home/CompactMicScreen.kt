package io.github.teamclouday.androidMic.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.teamclouday.androidMic.Mode
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.Themes
import io.github.teamclouday.androidMic.ui.MainViewModel
import io.github.teamclouday.androidMic.ui.home.dialog.DialogEndpointId
import io.github.teamclouday.androidMic.ui.home.dialog.DialogIpPort
import io.github.teamclouday.androidMic.ui.home.dialog.DialogMode
import kotlin.math.roundToInt

private val dashboardColors = darkColorScheme(
    background = Color(0xFF131C2A),
    surface = Color(0xFF1B2839),
    surfaceVariant = Color(0xFF27374B),
    onBackground = Color(0xFFF6F9FC),
    onSurface = Color(0xFFF6F9FC),
    onSurfaceVariant = Color(0xFFA6B7CA),
    primary = Color(0xFF99EFCA),
    onPrimary = Color(0xFF0F231C),
    secondaryContainer = Color(0xFF99EFCA),
    onSecondaryContainer = Color(0xFF0F231C),
    outline = Color(0xFF64768D)
)

private val dashboardTypography = Typography().let { defaults ->
    defaults.copy(
        titleLarge = defaults.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp),
        headlineSmall = defaults.headlineSmall.copy(fontSize = 25.sp, lineHeight = 32.sp),
        bodyLarge = defaults.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp)
    )
}

private enum class MicPage { Home, Settings, Log }

@Composable
internal fun CompactMicScreen(vm: MainViewModel, openAppSettings: () -> Unit) {
    val page = rememberSaveable { mutableStateOf(MicPage.Home) }
    val connected = vm.isStreamStarted.value
    val muted = vm.isMuted.value
    BackHandler(page.value != MicPage.Home) { page.value = MicPage.Home }

    val theme = vm.prefs.theme.getAsState().value
    val colors = if (theme == Themes.Light) MaterialTheme.colorScheme else dashboardColors
    MaterialTheme(colorScheme = colors, typography = dashboardTypography) {
        Scaffold(contentWindowInsets = WindowInsets.safeContent.union(WindowInsets(bottom = 28.dp))) { inset ->
            Column(
                Modifier.fillMaxSize().padding(inset).padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when (page.value) {
                            MicPage.Home -> "AndroidMic"
                            MicPage.Settings -> stringResource(R.string.mic_dashboard_settings)
                            MicPage.Log -> stringResource(R.string.mic_dashboard_details)
                        },
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = {
                        page.value = if (page.value == MicPage.Home) MicPage.Settings else MicPage.Home
                    }) {
                        Text(stringResource(if (page.value == MicPage.Home) R.string.drawerHeader else R.string.mic_dashboard_back))
                    }
                }
                when (page.value) {
                    MicPage.Home -> {
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            DashboardCard {
                                Text(
                                    stringResource(when {
                                        muted && connected -> R.string.mic_dashboard_muted
                                        connected -> R.string.mic_dashboard_recording
                                        else -> R.string.mic_dashboard_ready
                                    }),
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                if (!muted || !connected) {
                                    Text(
                                        stringResource(if (connected) R.string.mic_dashboard_hint else R.string.mic_dashboard_connect_hint),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MicrophoneMeter(if (connected && !muted) vm.micLevelDb.value else null)
                            }
                            val mode = vm.prefs.mode.getAsState().value
                            val host = vm.prefs.ip.getAsState().value
                            val port = vm.prefs.port.getAsState().value
                            DashboardCard {
                                Text(stringResource(R.string.mic_dashboard_target), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(when (mode) {
                                    Mode.WIFI -> "Wi-Fi TCP"
                                    Mode.UDP -> "Wi-Fi UDP"
                                    else -> mode.name
                                }, style = MaterialTheme.typography.titleMedium)
                                when (mode) {
                                    Mode.WIFI, Mode.UDP, Mode.QUIC ->
                                        Text(if (port.isBlank()) stringResource(R.string.mic_dashboard_unset) else "$host:$port")
                                    Mode.ADB -> if (port.isNotBlank()) Text(port)
                                    Mode.USB -> Unit
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (connected) {
                                Button(
                                    onClick = vm::onMuteSwitch,
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                                    shape = RoundedCornerShape(13.dp)
                                ) {
                                    Text(stringResource(if (muted) R.string.unmute else R.string.mute))
                                }
                            }
                            ConnectButton(vm, Modifier.weight(1f), openAppSettings, compact = true)
                        }
                        TextButton(
                            onClick = { page.value = MicPage.Log },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text(stringResource(R.string.mic_dashboard_details)) }
                    }
                    MicPage.Settings -> {
                        DrawerBody(vm, modifier = Modifier.weight(1f)) { CompactConnectionSettings(vm) }
                        Button(
                            onClick = { page.value = MicPage.Home },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            shape = RoundedCornerShape(13.dp)
                        ) { Text(stringResource(R.string.mic_dashboard_saved)) }
                    }
                    MicPage.Log -> {
                        if (vm.textLog.value.isBlank()) {
                            Text(stringResource(R.string.mic_dashboard_empty), Modifier.weight(1f).padding(vertical = 16.dp))
                        } else {
                            ConnectionLog(vm, Modifier.weight(1f).fillMaxWidth())
                            TextButton(onClick = vm::cleanLog, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.mic_dashboard_clear))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactConnectionSettings(vm: MainViewModel) {
    val mode = vm.prefs.mode.getAsState().value
    val host = vm.prefs.ip.getAsState().value
    val port = vm.prefs.port.getAsState().value
    val modeDialog = rememberSaveable { mutableStateOf(false) }
    val addressDialog = rememberSaveable { mutableStateOf(false) }
    val endpointDialog = rememberSaveable { mutableStateOf(false) }

    DialogMode(vm, modeDialog)
    DialogIpPort(vm, addressDialog, portOnly = mode == Mode.ADB)
    DialogEndpointId(vm, endpointDialog)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Mode.WIFI to "Wi-Fi TCP", Mode.UDP to "Wi-Fi UDP", Mode.USB to "USB").forEach { (item, title) ->
                FilterChip(
                    selected = mode == item,
                    onClick = { vm.setMode(item) },
                    label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                )
            }
        }
        TextButton(onClick = { modeDialog.value = true }) {
            Text(stringResource(R.string.drawerMode) + " · " + mode.name)
        }
        if (mode != Mode.USB) {
            if (mode != Mode.ADB) {
                ConnectionSetting(stringResource(R.string.mic_dashboard_host), host) {
                    addressDialog.value = true
                }
            }
            ConnectionSetting(stringResource(R.string.dialog_port), port.ifBlank { "—" }) {
                addressDialog.value = true
            }
        }
        if (mode == Mode.QUIC) {
            ConnectionSetting(stringResource(R.string.dialog_endpoint_id), vm.prefs.endpointId.getAsState().value) {
                endpointDialog.value = true
            }
        }
    }
}

@Composable
private fun ConnectionSetting(label: String, value: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(13.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun DashboardCard(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) { content() }
    }
}

@Composable
private fun MicrophoneMeter(decibels: Float?) {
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
