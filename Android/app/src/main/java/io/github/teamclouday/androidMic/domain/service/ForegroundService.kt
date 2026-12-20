package io.github.teamclouday.androidMic.domain.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log
import io.github.teamclouday.androidMic.Mode
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.domain.audio.MicAudioManager
import io.github.teamclouday.androidMic.domain.streaming.MicStreamManager
import io.github.teamclouday.androidMic.utils.ignore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import org.json.JSONArray
import org.json.JSONObject
import kotlin.time.Duration.Companion.milliseconds


data class ServiceStates(
    var isStreamStarted: Boolean = false,
    var isAudioStarted: Boolean = false,
    var isMuted: Boolean = false,
    var mode: Mode = Mode.WIFI
)

private const val TAG = "ForegroundService"
const val WAIT_PERIOD = 500L


const val BIND_SERVICE_ACTION = "BIND_SERVICE_ACTION"
const val STOP_STREAM_ACTION = "STOP_STREAM_ACTION"
const val MUTE_ACTION = "MUTE_ACTION"
const val UNMUTE_ACTION = "UNMUTE_ACTION"

class ForegroundService : Service() {
    private val scope = CoroutineScope(Dispatchers.Default)

    fun updateNotification() {
        val notificationManager =
            getSystemService(NotificationManager::class.java)
        val notification = messageui.getNotification(states.isMuted)
        notificationManager.notify(NOTIF_ID, notification)
    }

    private inner class ServiceHandler(looper: Looper) : Handler(looper) {
        override fun handleMessage(msg: Message) {

            val commandData = CommandData.fromMessage(msg)

            when (Command.entries[msg.what]) {
                Command.StartStream -> startStream(commandData, msg.replyTo)
                Command.StopStream -> stopStream(msg.replyTo)
                Command.GetStatus -> getStatus(msg.replyTo)
                Command.ClearLogs -> clearLogs(msg.replyTo)
                Command.BindCheck -> {
                    uiMessenger = msg.replyTo
                }

                Command.Mute -> {
                    states.isMuted = true
                    managerAudio?.mute()
                    updateNotification()
                    reply(uiMessenger, ResponseData(msg = "已静音，暂停发送声音。", isMuted = true))
                }

                Command.Unmute -> {
                    states.isMuted = false
                    managerAudio?.unmute()
                    updateNotification()
                    reply(uiMessenger, ResponseData(msg = "已取消静音。", isMuted = false))
                }
            }

        }
    }

    private var phase = SessionPhase.Idle
    private var failure: ConnectionFailure? = null
    private val events = ArrayDeque<JSONObject>()
    private val eventStore by lazy { getSharedPreferences("connection-log", MODE_PRIVATE) }

    @Synchronized
    private fun clearLogs(replyTo: Messenger?) {
        events.clear()
        eventStore.edit().remove("events").apply()
        reply(replyTo, ResponseData(events = "[]"))
    }

    @Synchronized
    private fun reply(replyTo: Messenger?, resp: ResponseData) {
        resp.phase?.let { phase = it; failure = resp.failure }
        resp.msg?.let { message ->
            events.addFirst(JSONObject().put("time", System.currentTimeMillis())
                .put("kind", when (resp.phase) {
                    SessionPhase.Failed -> "错误"
                    SessionPhase.Reconnecting -> "警告"
                    else -> "信息"
                }).put("message", message))
            while (events.size > 100) events.removeLast()
            eventStore.edit().putString("events", JSONArray(events.toList()).toString()).apply()
        }
        val response = resp.copy(
            events = if (resp.msg != null || resp.events != null) JSONArray(events.toList()).toString() else null
        )
        try {
            replyTo?.send(response.toResponseMsg())
        } catch (_: RemoteException) {
            // Events remain available when the activity returns from the background.
        }
    }

    private lateinit var handlerThread: HandlerThread
    private lateinit var serviceLooper: Looper
    private lateinit var serviceHandler: ServiceHandler
    private lateinit var serviceMessenger: Messenger

    private var managerAudio: MicAudioManager? = null
    private var managerStream: MicStreamManager? = null
    private var connectionJob: Job? = null
    private var wifiLocks: List<WifiManager.WifiLock> = emptyList()


    private val states = ServiceStates()
    private lateinit var messageui: MessageUi

    // This field is true if the UI is running
    private var isBind = false
    @Volatile private var uiMessenger: Messenger? = null


    override fun onCreate() {
        Log.d(TAG, "onCreate")
        runCatching {
            val saved = JSONArray(eventStore.getString("events", "[]"))
            for (index in 0 until minOf(saved.length(), 100)) events.addLast(saved.getJSONObject(index))
        }.onFailure { Log.w(TAG, "Could not restore connection log", it) }
        // create message handler
        handlerThread = HandlerThread("MicServiceStart", Process.THREAD_PRIORITY_BACKGROUND)
        handlerThread.start()
        serviceLooper = handlerThread.looper
        serviceHandler = ServiceHandler(handlerThread.looper)
        serviceMessenger = Messenger(serviceHandler)

        // Create the NotificationChannel, but only on API 26+ because
        // the NotificationChannel class is new and not in the support library
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = getString(R.string.app_name)
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(CHANNEL_ID, name, importance)
            // Register the channel with the system
            val notificationManager: NotificationManager =
                getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
        messageui = MessageUi(this)
    }

    // note that onBind is only called on the first call of bind()
    // that's why we set isBind = true in onStartCommand
    override fun onBind(intent: Intent?): IBinder? {
        Log.d(TAG, "onBind")
        isBind = true

        return serviceMessenger.binder
    }

    private var serviceShouldStop = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand")
        when (intent?.action) {
            STOP_STREAM_ACTION -> {
                Log.d(TAG, "STOP_STREAM_ACTION")
                serviceHandler.post { stopStream(null) }
            }

            BIND_SERVICE_ACTION -> {
                isBind = true
                serviceShouldStop = false
            }

            MUTE_ACTION -> {
                states.isMuted = true
                managerAudio?.mute()
                updateNotification()
                reply(uiMessenger, ResponseData(msg = "已静音，暂停发送声音。", isMuted = true))
            }

            UNMUTE_ACTION -> {
                states.isMuted = false
                managerAudio?.unmute()
                updateNotification()
                reply(uiMessenger, ResponseData(msg = "已取消静音。", isMuted = false))
            }

            else -> {
                Log.w(TAG, "unknown action for onStartCommand")
            }
        }
        return START_STICKY
    }

    override fun onUnbind(intent: Intent?): Boolean {
        super.onUnbind(intent)
        Log.d(TAG, "onUnbind")
        isBind = false
        uiMessenger = null

        if (!states.isStreamStarted) {
            // delay to handle reconfiguration
            // (Service is not destroy when the screen rotate)
            serviceShouldStop = true
            scope.launch {
                delay(3000.milliseconds)
                if (serviceShouldStop)
                    stopService()
            }
        }
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "onDestroy")
        stopService()
    }

    private fun stopService() {
        Log.d(TAG, "stopService")
        managerAudio?.shutdown()
        managerAudio = null
        shutdownStream()
        serviceLooper.quitSafely()
        ignore { handlerThread.join(WAIT_PERIOD) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }


    private fun showMessage(msg: String) {
        if (!isBind) {
            messageui.showMessage(msg)
        }
    }

    // start streaming
    private fun startStream(msg: CommandData, replyTo: Messenger) {
        states.isMuted = false
        // check connection state
        if (states.isStreamStarted) {
            reply(
                replyTo,
                ResponseData(
                    msg = this.getString(R.string.stream_already_started),
                    isConnected = true,
                    isMuted = states.isMuted,
                )
            )
            return
        }
        shutdownStream()
        shutdownAudio()

        reply(replyTo, ResponseData(phase = SessionPhase.Connecting, msg = "正在连接电脑接收端。"))

        Log.d(TAG, "startStream [start]")

        try {
            managerStream =
                MicStreamManager(applicationContext, scope, msg.mode!!, msg.ip, msg.port, msg.endpointId)
        } catch (e: IllegalArgumentException) {
            Log.d(TAG, "start stream with mode ${msg.mode!!.name} failed:\n${e.message}")

            reply(
                replyTo,
                ResponseData(
                    msg = applicationContext.getString(R.string.error) + e.message,
                    phase = SessionPhase.Failed,
                    failure = when {
                        msg.mode == Mode.USB -> ConnectionFailure.Accessory
                        e.message == "Wifi not available" -> ConnectionFailure.Offline
                        else -> ConnectionFailure.Address
                    },
                    isConnected = false,
                    isMuted = states.isMuted,
                )
            )
            return
        }

        val stream = managerStream!!
        connectionJob = scope.launch(Dispatchers.IO) {
            try {
                val connected = runInterruptible { stream.connect() && stream.isConnected() }
                serviceHandler.post {
                    if (managerStream === stream) {
                        connectionJob = null
                        finishConnection(msg, uiMessenger ?: replyTo, stream, connected)
                    } else {
                        stream.shutdown()
                    }
                }
            } catch (_: CancellationException) {
                stream.shutdown()
            } catch (e: Exception) {
                Log.e(TAG, "Connection failed", e)
                serviceHandler.post {
                    if (managerStream === stream) {
                        connectionJob = null
                        finishConnection(msg, uiMessenger ?: replyTo, stream, false)
                    }
                }
            }
        }
    }

    private fun finishConnection(msg: CommandData, replyTo: Messenger, stream: MicStreamManager, connected: Boolean) {
        if (!connected) {

            reply(
                replyTo,
                ResponseData(
                    msg = applicationContext.getString(R.string.failed_to_connect),
                    phase = SessionPhase.Failed,
                    failure = stream.failure ?: ConnectionFailure.Response,
                    isConnected = false,
                    isMuted = states.isMuted,
                )
            )
            shutdownStream()
            return
        }


        if (!startAudio(msg, replyTo)) {
            shutdownStream()
            shutdownAudio()
            reply(replyTo, ResponseData(isConnected = false, phase = SessionPhase.Failed,
                failure = ConnectionFailure.Response, msg = "无法启动麦克风，请检查权限与录音参数。"))
            return
        }

        stream.observeConnection { alive ->
            serviceHandler.post {
                if (managerStream !== stream) return@post
                if (!alive && msg.mode != Mode.WIFI) {
                    stopStream(null, if (msg.mode == Mode.USB) ConnectionFailure.Accessory else ConnectionFailure.Response)
                } else {
                    reply(uiMessenger, ResponseData(
                        phase = if (alive) SessionPhase.Live else SessionPhase.Reconnecting,
                        msg = if (alive) "已重新连接电脑，恢复收音。" else "连接中断，正在自动重连。"
                    ))
                }
            }
        }

        var lastMeterUpdate = 0L
        stream.start(
            managerAudio!!.audioStream().onEach { packet ->
                val recipient = uiMessenger
                val now = SystemClock.elapsedRealtime()
                if (recipient != null && now - lastMeterUpdate >= 100) {
                    lastMeterUpdate = now
                    try {
                        reply(recipient, ResponseData(micLevelDb = packet.peakDbfs()))
                    } catch (_: RemoteException) {
                        // The activity can unbind while the foreground stream keeps running.
                    }
                }
            },
            serviceMessenger
        )

        states.isStreamStarted = true
        if (msg.mode in listOf(Mode.WIFI, Mode.UDP, Mode.QUIC)) {
            acquireWifiLocks()
        }
        Log.d(TAG, "startStream [connected]")

        reply(
            replyTo,
            ResponseData(
                msg = "已连接电脑，开始收音。",
                isConnected = true,
                phase = SessionPhase.Live,
                isMuted = states.isMuted,
            )
        )

    }

    // stop streaming
    fun stopStream(replyTo: Messenger?, terminalFailure: ConnectionFailure? = null) {
        Log.d(TAG, "stopStream")

        val exhausted = phase == SessionPhase.Reconnecting && replyTo == null

        stopAudio(replyTo)

        shutdownStream()

        reply(
            uiMessenger,
            ResponseData(
                msg = applicationContext.getString(R.string.device_disconnected),
                isConnected = false,
                phase = if (exhausted || terminalFailure != null) SessionPhase.Failed else SessionPhase.Idle,
                failure = terminalFailure ?: if (exhausted) ConnectionFailure.Timeout else null,
                isMuted = states.isMuted,
            )
        )

        if (!isBind) {
            stopService()
        }
    }

    private fun shutdownStream() {
        connectionJob?.cancel()
        connectionJob = null
        val previous = managerStream
        managerStream = null
        previous?.shutdown()
        states.isStreamStarted = false
        releaseWifiLocks()
    }

    // wifi power saving holds packets back, sometimes for hundreds of ms
    private fun acquireWifiLocks() {
        releaseWifiLocks()
        val wifiManager = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager

        @Suppress("DEPRECATION")
        val modes = mutableListOf(WifiManager.WIFI_MODE_FULL_HIGH_PERF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            modes.add(WifiManager.WIFI_MODE_FULL_LOW_LATENCY)
        }

        wifiLocks = modes.map { mode ->
            wifiManager.createWifiLock(mode, "AndroidMic:stream").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseWifiLocks() {
        wifiLocks.forEach { if (it.isHeld) it.release() }
        wifiLocks = emptyList()
    }


    // start mic
    private fun startAudio(msg: CommandData, replyTo: Messenger): Boolean {
        // check audio state
        if (states.isAudioStarted) {
            reply(replyTo, ResponseData(msg = this.getString(R.string.microphone_already_started)))
            return true
        }

        Log.d(TAG, "startAudio [start]")

        // start audio recording
        managerAudio?.shutdown()
        try {
            managerAudio = MicAudioManager(
                ctx = applicationContext,
                scope = scope,
                sampleRate = msg.sampleRate!!.value,
                audioFormat = msg.audioFormat!!.value,
                channelCount = msg.channelCount!!.value,
                audioSource = msg.audioSource!!,
                forceUnprocessed = msg.forceUnprocessed,
            )
        } catch (e: IllegalArgumentException) {
            reply(replyTo, ResponseData(msg = application.getString(R.string.error) + e.message))
            return false
        }

        managerAudio?.start()

        // we need to start in foreground to use the mic
        // but no need to specify a flag because we declared
        // the type in manifest
        startForeground(NOTIF_ID, messageui.getNotification(states.isMuted))

        Log.d(TAG, "startAudio [recording]")
        states.isAudioStarted = true

        var startMsg = application.getString(R.string.mic_start_recording)
        if (managerAudio?.isUnprocessedFallback == true) {
            startMsg += "\n" + application.getString(R.string.unprocessed_not_supported)
        }
        reply(replyTo, ResponseData(msg = startMsg))

        return true
    }

    // stop mic
    private fun stopAudio(replyTo: Messenger?) {
        Log.d(TAG, "stopAudio")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        shutdownAudio()
        reply(replyTo, ResponseData(msg = application.getString(R.string.recording_stopped)))
    }


    private fun shutdownAudio() {
        managerAudio?.shutdown()
        managerAudio = null
        states.isAudioStarted = false
    }


    private fun getStatus(replyTo: Messenger) {
        Log.d(TAG, "getStatus")

        reply(replyTo, ResponseData(isConnected = states.isStreamStarted, isMuted = states.isMuted,
            phase = phase, failure = failure, events = ""))
    }
}
