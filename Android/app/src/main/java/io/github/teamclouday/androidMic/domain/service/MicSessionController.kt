package io.github.teamclouday.androidMic.domain.service

import android.content.Context
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import io.github.teamclouday.androidMic.Mode
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.audio.MicAudioManager
import io.github.teamclouday.androidMic.domain.audio.peakDbfs
import io.github.teamclouday.androidMic.domain.streaming.MicStreamManager
import io.github.teamclouday.androidMic.domain.streaming.TransportEvent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.onEach


// The handler owns session state. Only the handshake and audio pipeline run off it.
internal class MicSessionController(
    private val context: Context,
    private val handler: Handler,
    private val emit: (ResponseData) -> Unit,
    private val foreground: (Boolean) -> Unit,
    private val removeForeground: () -> Unit,
) {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Default)
    private val locks = WifiLocks(context)
    private var handshake: Job? = null
    private var stream: MicStreamManager? = null
    private var audio: MicAudioManager? = null
    var state = SessionState()
        private set

    fun start(config: CommandData) {
        val keepMuted = config.command == Command.RestartStream && state.muted
        if (config.command == Command.RestartStream) release()
        if (stream != null) {
            emit(state.response(context.getString(R.string.stream_already_started)))
            return
        }
        state = SessionState(SessionPhase.Connecting, muted = keepMuted)
        emit(state.response("正在连接电脑接收端。"))
        val target = try {
            MicStreamManager(context, scope, requireNotNull(config.mode), config.ip, config.port, config.endpointId)
        } catch (e: Exception) {
            val error = when {
                config.mode == Mode.USB -> ConnectionFailure.Accessory
                e.message == "Wifi not available" -> ConnectionFailure.Offline
                else -> ConnectionFailure.Address
            }
            fail(error, context.getString(R.string.error) + e.message)
            return
        }
        stream = target
        handshake = scope.launch(Dispatchers.IO) {
            val connected = try {
                target.connect() && target.isConnected()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Connection failed", e)
                false
            }
            handler.post {
                if (stream !== target) return@post
                handshake = null
                if (connected) beginRecording(config, target)
                else fail(target.failure ?: ConnectionFailure.Response, context.getString(R.string.failed_to_connect))
            }
        }
    }

    private fun beginRecording(config: CommandData, target: MicStreamManager) {
        try {
            foreground(state.muted)
            val mic = MicAudioManager(
                ctx = context,
                sampleRate = requireNotNull(config.sampleRate).value,
                audioFormat = requireNotNull(config.audioFormat).value,
                channelCount = requireNotNull(config.channelCount).value,
                audioSource = requireNotNull(config.audioSource),
                forceUnprocessed = config.forceUnprocessed,
            )
            audio = mic
            if (state.muted) mic.mute()
            mic.start()
            if (config.mode in listOf(Mode.WIFI, Mode.UDP, Mode.QUIC)) locks.acquire()
            observeTransport(target, mic)
            var message = context.getString(R.string.mic_start_recording)
            if (mic.isUnprocessedFallback) message += "\n" + context.getString(R.string.unprocessed_not_supported)
            emit(ResponseData(msg = message))
            state = state.copy(phase = SessionPhase.Live)
            emit(state.response("已连接电脑，开始收音。"))
        } catch (e: Exception) {
            Log.e(TAG, "Cannot start recording", e)
            fail(ConnectionFailure.Response, "无法启动麦克风，请检查权限与录音参数。")
        }
    }

    private fun observeTransport(target: MicStreamManager, mic: MicAudioManager) {
        var lastMeterUpdate = 0L
        target.start(mic.audioStream().onEach { packet ->
            val now = SystemClock.elapsedRealtime()
            if (now - lastMeterUpdate >= 100) {
                lastMeterUpdate = now
                val level = packet.peakDbfs()
                handler.post {
                    if (stream === target && state.phase == SessionPhase.Live && !state.muted)
                        emit(ResponseData(micLevelDb = level))
                }
            }
        }) { event ->
            handler.post {
                if (stream !== target) return@post
                when (event) {
                    TransportEvent.Restored -> {
                        state = state.copy(phase = SessionPhase.Live)
                        emit(state.response("已重新连接电脑，恢复收音。"))
                    }
                    TransportEvent.Reconnecting -> {
                        state = state.copy(phase = SessionPhase.Reconnecting)
                        emit(state.response("连接中断，正在自动重连。"))
                    }
                    TransportEvent.RetryExhausted -> stop(StopReason.RetryExhausted)
                    TransportEvent.Disconnected -> stop(
                        if (target.mode == Mode.USB) StopReason.AccessoryLost else StopReason.TransportLost
                    )
                }
            }
        }
    }

    fun setMuted(muted: Boolean) {
        val mic = audio ?: return
        if (muted) mic.mute() else mic.unmute()
        state = state.copy(muted = muted)
        foreground(muted)
        emit(ResponseData(isMuted = muted, msg = if (muted) "已静音，暂停发送声音。" else "已取消静音。"))
    }

    private fun fail(error: ConnectionFailure, message: String) {
        release()
        state = SessionState(SessionPhase.Failed, failure = error)
        emit(state.response(message))
    }

    fun stop(reason: StopReason) {
        val recording = audio != null
        release()
        if (recording) emit(ResponseData(msg = context.getString(R.string.recording_stopped)))
        state = state.stopped(reason)
        emit(state.response(context.getString(R.string.device_disconnected)))
    }

    private fun release() {
        val previous = stream
        stream = null
        handshake?.cancel()
        handshake = null
        runCatching { previous?.shutdown() }.onFailure { Log.w(TAG, "Transport shutdown", it) }
        runCatching { audio?.shutdown() }.onFailure { Log.w(TAG, "Audio shutdown", it) }
        audio = null
        locks.release()
        removeForeground()
    }

    fun close() {
        release()
        // Allow asynchronous transport cleanup launched by shutdown() to finish.
        job.complete()
    }

    private companion object { const val TAG = "MicSession" }
}
