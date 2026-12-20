package io.github.teamclouday.androidMic.ui

import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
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
import io.github.teamclouday.androidMic.SampleRates
import io.github.teamclouday.androidMic.RecordingParameters
import io.github.teamclouday.androidMic.Themes
import io.github.teamclouday.androidMic.domain.service.Command
import io.github.teamclouday.androidMic.domain.service.CommandData
import io.github.teamclouday.androidMic.domain.service.ResponseData
import io.github.teamclouday.androidMic.domain.service.ResponseKind
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.domain.service.ConnectionFailure
import org.json.JSONArray
import io.github.teamclouday.androidMic.ui.utils.UiHelper
import io.github.teamclouday.androidMic.utils.Either
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private const val TAG = "MainViewModel"

data class ConnectionEvent(val time: Long, val kind: String, val message: String)

class MainViewModel : ViewModel() {

    val prefs: AppPreferences = AndroidMicApp.appModule.appPreferences
    val uiHelper: UiHelper = AndroidMicApp.appModule.uiHelper

    private var service: Messenger? = null
    private var isBound = false
    private var hasServiceStatus = false

    private lateinit var messenger: Messenger
    private var replyHandler: ReplyHandler? = null


    val textLog = mutableStateOf("")
    val events = mutableStateOf<List<ConnectionEvent>>(emptyList())
    val phase = mutableStateOf(SessionPhase.Idle)
    val failure = mutableStateOf<ConnectionFailure?>(null)

    val isStreamStarted = mutableStateOf(false)
    val isButtonConnectClickable = mutableStateOf(false)

    val isMuted = mutableStateOf(false)
    val micLevelDb = mutableStateOf<Float?>(null)
    val recordingUndo = mutableStateOf<RecordingParameters?>(null)

    init {
        Log.d(TAG, "init")
    }

    private inner class ReplyHandler(looper: Looper) : Handler(looper) {
        override fun handleMessage(msg: Message) {
            if (!isBound || replyHandler !== this) return

            val data = ResponseData.fromMessage(msg)

            when (data.kind) {
                ResponseKind.Standard -> {
                    data.phase?.let {
                        phase.value = it
                        failure.value = data.failure
                        if (it != SessionPhase.Live) micLevelDb.value = null
                    }
                    data.events?.let { json ->
                        val array = JSONArray(json)
                        events.value = (0 until array.length()).map { index ->
                            val item = array.getJSONObject(index)
                            ConnectionEvent(item.getLong("time"), item.getString("kind"), item.getString("message"))
                        }
                        textLog.value = events.value.asReversed().joinToString("\n") { it.message }
                    }
                    data.isConnected?.let {
                        hasServiceStatus = true
                        isButtonConnectClickable.value = true
                        isStreamStarted.value = it
                        if (!it) micLevelDb.value = null
                    }

                    data.isMuted?.let {
                        isMuted.value = it
                    }

                    data.micLevelDb?.let { if (isStreamStarted.value && phase.value == SessionPhase.Live) micLevelDb.value = it }

                    data.msg?.takeIf { data.events == null }?.let {
                        addLogMessage(it)
                    }
                }
            }
        }
    }

    fun handlerServiceResponse() {
        replyHandler = ReplyHandler(Looper.getMainLooper())
        messenger = Messenger(replyHandler)
    }

    fun clearServiceBinding() {
        service = null
        isBound = false
        hasServiceStatus = false
        replyHandler = null
        isButtonConnectClickable.value = false
        micLevelDb.value = null
    }

    fun refreshAppVariables() {
        clearServiceBinding()
        service = AndroidMicApp.service
        isBound = AndroidMicApp.isBound && service != null
        if (!isBound) return

        handlerServiceResponse()

        val msg = CommandData(Command.BindCheck).toCommandMsg()
        msg.replyTo = messenger
        service?.send(msg)
    }

    fun onMuteSwitch() {
        if (!isBound || !hasServiceStatus) return

        val message = if (isMuted.value) {
            isMuted.value = false
            CommandData(Command.Unmute)
        } else {
            isMuted.value = true
            CommandData(Command.Mute)
        }.toCommandMsg()

        message.replyTo = messenger
        service?.send(message)
    }

    fun onConnectButton(): Dialogs? {
        if (!isBound || !hasServiceStatus) return null
        isMuted.value = false
        val message = if (isStreamStarted.value || phase.value == SessionPhase.Connecting || phase.value == SessionPhase.Reconnecting) {
            Log.d(TAG, "onConnectButton: stop stream")
            CommandData(Command.StopStream)
        } else {
            val res = runBlocking {
                CommandData.fromPref(prefs, Command.StartStream)
            }
            val data = when (res) {
                is Either.Left<CommandData> -> {
                    res.value
                }

                is Either.Right<Dialogs> -> {

                    val toastString = when (res.value) {
                        Dialogs.IpPort -> R.string.invalid_ip_port
                        Dialogs.Port -> R.string.invalid_port
                        Dialogs.EndpointId -> R.string.invalid_endpoint_id
                    }

                    uiHelper.makeToast(
                        uiHelper.getString(toastString)
                    )
                    return res.value
                }
            }

            Log.d(TAG, "onConnectButton: start stream")

            data
        }.toCommandMsg()

        // lock button to avoid duplicate events
        isButtonConnectClickable.value = false
        if (!isStreamStarted.value && phase.value != SessionPhase.Connecting && phase.value != SessionPhase.Reconnecting) {
            phase.value = SessionPhase.Connecting
            failure.value = null
        }

        message.replyTo = messenger
        service?.send(message)

        return null
    }

    fun setIpPort(ip: String, port: String) {
        viewModelScope.launch {
            prefs.ip.update(ip)
            prefs.port.update(port)
        }
    }

    fun setEndpointId(endpointId: String) {
        viewModelScope.launch {
            prefs.endpointId.update(endpointId)
        }
    }

    fun setMode(mode: Mode) {
        viewModelScope.launch {
            prefs.mode.update(mode)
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

    fun setDynamicColor(dynamicColor: Boolean) {
        viewModelScope.launch {
            prefs.dynamicColor.update(dynamicColor)
        }
    }

    fun cleanLog() {
        if (!isBound) return
        val message = CommandData(Command.ClearLogs).toCommandMsg()
        message.replyTo = messenger
        service?.send(message)
    }


    // ask foreground service for current status
    fun askForStatus() {
        if (!isBound) return
        val message = Message.obtain()
        message.what = Command.GetStatus.ordinal
        message.replyTo = messenger
        service?.send(message)
    }


    // helper function to append log message to textview
    private fun addLogMessage(message: String) {
        textLog.value = textLog.value + message + "\n"
    }

    var perms: List<String> = listOf()
    fun showPermissionDialog(perms: List<String>) {
        this.perms = perms
    }
}
