package io.github.teamclouday.androidMic.ui.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.teamclouday.androidMic.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.teamclouday.androidMic.ui.MainViewModel
import io.github.teamclouday.androidMic.ui.ConnectionDraft
import io.github.teamclouday.androidMic.ui.connection.ConnectionScreen
import io.github.teamclouday.androidMic.utils.validIp
import io.github.teamclouday.androidMic.utils.validPort
import io.github.teamclouday.androidMic.ui.logs.LogScreen
import io.github.teamclouday.androidMic.ui.navigation.MicNavigation
import io.github.teamclouday.androidMic.ui.navigation.MicPage
import io.github.teamclouday.androidMic.ui.settings.AudioChoices
import io.github.teamclouday.androidMic.ui.settings.RecordingSettings
import io.github.teamclouday.androidMic.ui.settings.ThemeSheet
import io.github.teamclouday.androidMic.ui.theme.*
import kotlinx.coroutines.launch

@Composable
internal fun CompactMicScreen(vm: MainViewModel, settings: AppSettings, openAppSettings: () -> Unit, onLeaveApp: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(MicPage.Home) }
    var themeSheet by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var issues by rememberSaveable { mutableStateOf(false) }
    var requesting by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<ConnectionDraft?>(null) }
    val scope = rememberCoroutineScope()
    val mode = settings.mode
    val ip = settings.ip
    val port = settings.port
    val configured = settings.computerConfigured
    val first = !configured && when (mode) {
        Mode.USB -> false
        Mode.ADB -> !validPort(port)
        else -> !validIp(ip) || !validPort(port)
    }
    val connection = vm.connection.collectAsStateWithLifecycle()
    // Only the meter needs to recompose for each audio sample.
    val state by remember(connection) { derivedStateOf { connection.value.copy(micLevelDb = null) } }
    val level = remember(connection) { derivedStateOf { connection.value.micLevelDb } }
    fun back() { requesting = false; pending = null; page = if (page in listOf(MicPage.Rate, MicPage.Channels, MicPage.Format, MicPage.Source)) MicPage.Settings else MicPage.Home }
    BackHandler {
        when {
            themeSheet -> themeSheet = false
            page != MicPage.Home -> back()
            else -> onLeaveApp()
        }
    }
    val requestPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (!requesting) return@rememberLauncherForActivityResult
        requesting = false
        val draft = pending
        if (result.values.all { it }) {
            scope.launch {
                page = if (vm.connectAfterPermission(draft)) MicPage.Home else MicPage.Setup
                pending = null
            }
        } else {
            pending = null
            permissionDenied = true
        }
    }
    fun requestAccess(target: Mode) {
        val permissions = getRecordAudioPermission()
        if (target in listOf(Mode.WIFI, Mode.UDP, Mode.QUIC)) permissions.addAll(getWifiPermission())
        requesting = true
        requestPermissions.launch(permissions.distinct().toTypedArray())
    }

    MicNavigation(page, state.busy, state.events.isNotEmpty(), ::back, { page = MicPage.Settings }, vm::cleanLog) { currentPage ->
        when (currentPage) {
            MicPage.Home -> MicHomeScreen(
                first, mode, ip, port, state, level, onSetup = { page = MicPage.Setup }, onLog = { page = MicPage.Log },
                onMute = vm::onMuteSwitch,
                connect = { if (state.active) vm.stopStream() else requestAccess(mode) },
            )
            MicPage.Setup -> ConnectionScreen(
                mode, ip, port, settings.endpointId, pending == null && state.canConfigure, state.live,
            ) { draftMode, draftIp, draftPort, endpoint ->
                pending = ConnectionDraft(draftMode, draftIp, draftPort, endpoint, state.live)
                requestAccess(draftMode)
            }
            MicPage.Settings -> RecordingSettings(
                settings.recording, settings.theme, vm.recordingUndo.value != null,
                vm::resetRecordingParameters, vm::undoRecordingParameters,
                open = { page = it }, theme = { themeSheet = true },
            )
            MicPage.Rate, MicPage.Channels, MicPage.Format, MicPage.Source ->
                AudioChoices(settings.recording, currentPage) { index ->
                    when (currentPage) {
                        MicPage.Rate -> vm.setSampleRate(SampleRates.entries[index])
                        MicPage.Channels -> vm.setChannelCount(ChannelCount.entries[index])
                        MicPage.Format -> vm.setAudioFormat(AudioFormat.entries[index])
                        else -> vm.setAudioSource(AudioSource.entries[index])
                    }
                }
            MicPage.Log -> LogScreen(state.events, issues) { issues = it }
        }
    }
    ThemeSheet(settings.theme, vm::setTheme, themeSheet) { themeSheet = false }
    if (permissionDenied) AlertDialog(onDismissRequest = { permissionDenied = false },
        title = { Text("需要麦克风权限") }, text = { Text("请允许麦克风及所需的网络权限，才能向电脑传送声音。") },
        confirmButton = { TextButton(onClick = { permissionDenied = false; openAppSettings() }) { Text("打开应用设置") } },
        dismissButton = { TextButton(onClick = { permissionDenied = false }) { Text("取消") } })
}
