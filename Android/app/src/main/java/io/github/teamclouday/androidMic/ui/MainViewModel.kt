package io.github.teamclouday.androidMic.ui

import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.teamclouday.androidMic.AndroidMicApp
import io.github.teamclouday.androidMic.AppPreferences
import io.github.teamclouday.androidMic.AudioFormat
import io.github.teamclouday.androidMic.AudioSource
import io.github.teamclouday.androidMic.ChannelCount
import io.github.teamclouday.androidMic.Dialogs
import io.github.teamclouday.androidMic.Mode
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.RecordingParameters
import io.github.teamclouday.androidMic.SampleRates
import io.github.teamclouday.androidMic.Themes
import io.github.teamclouday.androidMic.domain.service.Command
import io.github.teamclouday.androidMic.domain.service.CommandData
import io.github.teamclouday.androidMic.domain.service.ResponseData
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.ui.utils.UiHelper
import io.github.teamclouday.androidMic.utils.Either
import java.lang.ref.WeakReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class ConnectionDraft(
    val mode: Mode, val ip: String, val port: String, val endpoint: String, val reconnect: Boolean,
) : java.io.Serializable

class MainViewModel : ViewModel() {

    private val prefs: AppPreferences = AndroidMicApp.appModule.appPreferences
    val settings = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val uiHelper: UiHelper = AndroidMicApp.appModule.uiHelper

    private var service: Messenger? = null
    private lateinit var messenger: Messenger
    private var replyHandler: ReplyHandler? = null

    private val _connection = MutableStateFlow(ConnectionUiState())
    val connection = _connection.asStateFlow()
    val recordingUndo = mutableStateOf<RecordingParameters?>(null)

    // The service may retain its last Messenger after the activity unbinds.
    private class ReplyHandler(owner: MainViewModel) : Handler(Looper.getMainLooper()) {
        private val ownerRef = WeakReference(owner)

        override fun handleMessage(msg: Message) {
            val owner = ownerRef.get() ?: return
            if (owner.replyHandler !== this) return
            owner._connection.value = owner.connection.value.receive(ResponseData.fromMessage(msg))
        }
    }

    fun clearServiceBinding() {
        service = null
        replyHandler = null
        _connection.value = connection.value.detached()
    }

    fun refreshAppVariables() {
        clearServiceBinding()
        if (!AndroidMicApp.isBound) return
        service = AndroidMicApp.service ?: return
        val handler = ReplyHandler(this)
        replyHandler = handler
        messenger = Messenger(handler)

        send(CommandData(Command.BindCheck))
    }

    fun onMuteSwitch() {
        val state = connection.value
        if (!state.canMute) return
        val command = if (state.isMuted) Command.Unmute else Command.Mute
        send(CommandData(command))
    }

    internal suspend fun connectAfterPermission(draft: ConnectionDraft? = null): Boolean {
        val binding = replyHandler ?: return false
        val latest = prefs.settings.first()
        if (replyHandler !== binding) return false
        val state = connection.value
        val replace = draft?.reconnect == true && state.canStop
        if (!state.canStart && !replace) return state.active
        val target = if (draft == null) latest else latest.copy(
            mode = draft.mode, ip = draft.ip, port = draft.port, endpointId = draft.endpoint
        )
        val action = if (replace) Command.RestartStream else Command.StartStream
        val result = CommandData.fromSettings(target, action)
        val command = when (result) {
            is Either.Left -> result.value
            is Either.Right -> {
                val error = when (result.value) {
                    Dialogs.IpPort -> R.string.invalid_ip_port
                    Dialogs.Port -> R.string.invalid_port
                    Dialogs.EndpointId -> R.string.invalid_endpoint_id
                }
                uiHelper.makeToast(uiHelper.getString(error))
                return false
            }
        }
        if (!send(command)) return false
        _connection.value = state.copy(phase = SessionPhase.Connecting, failure = null, micLevelDb = null)
        if (draft != null) viewModelScope.launch {
            prefs.saveComputer(draft.mode, draft.ip, draft.port, draft.endpoint)
        }
        return true
    }

    fun stopStream() {
        val state = connection.value
        if (!state.canStop) return
        _connection.value = state.copy(stopping = true, micLevelDb = null)
        send(CommandData(Command.StopStream))
    }

    private fun send(command: CommandData): Boolean {
        val target = service ?: return false
        return try {
            target.send(command.toCommandMsg().apply { replyTo = messenger })
            true
        } catch (_: RemoteException) {
            clearServiceBinding()
            false
        }
    }

    fun setSampleRate(sampleRate: SampleRates) {
        recordingUndo.value = null
        viewModelScope.launch {
            prefs.sampleRate.update(sampleRate)
        }
    }

    fun setChannelCount(channelCount: ChannelCount) {
        recordingUndo.value = null
        viewModelScope.launch {
            prefs.channelCount.update(channelCount)
        }
    }

    fun setAudioFormat(audioFormat: AudioFormat) {
        recordingUndo.value = null
        viewModelScope.launch {
            prefs.audioFormat.update(audioFormat)
        }
    }

    fun setAudioSource(audioSource: AudioSource) {
        recordingUndo.value = null
        viewModelScope.launch {
            prefs.audioSource.update(audioSource)
        }
    }

    fun resetRecordingParameters() {
        viewModelScope.launch {
            val previous = prefs.saveRecordingParameters(RecordingParameters())
            if (recordingUndo.value == null) recordingUndo.value = previous
        }
    }

    fun undoRecordingParameters() {
        val previous = recordingUndo.value ?: return
        recordingUndo.value = null
        viewModelScope.launch { prefs.saveRecordingParameters(previous) }
    }

    fun setTheme(theme: Themes) {
        viewModelScope.launch {
            prefs.theme.update(theme)
        }
    }

    fun cleanLog() {
        send(CommandData(Command.ClearLogs))
    }

    fun askForStatus() {
        send(CommandData(Command.GetStatus))
    }
}
