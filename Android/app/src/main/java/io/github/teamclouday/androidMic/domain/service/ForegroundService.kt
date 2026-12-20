package io.github.teamclouday.androidMic.domain.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import io.github.teamclouday.androidMic.R

const val BIND_SERVICE_ACTION = "BIND_SERVICE_ACTION"
const val STOP_STREAM_ACTION = "STOP_STREAM_ACTION"
const val MUTE_ACTION = "MUTE_ACTION"
const val UNMUTE_ACTION = "UNMUTE_ACTION"

class ForegroundService : Service() {
    private val thread = HandlerThread("MicServiceStart", Process.THREAD_PRIORITY_BACKGROUND)
    private lateinit var handler: Handler
    private lateinit var commands: Messenger
    private lateinit var session: MicSessionController
    private val log by lazy { ConnectionLog(applicationContext) }
    private val notifications by lazy { MessageUi(this) }
    private var recipient: Messenger? = null
    @Volatile private var bound = false
    @Volatile private var destroyed = false

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, getString(R.string.app_name), NotificationManager.IMPORTANCE_DEFAULT
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        thread.start()
        handler = Handler(thread.looper, ::handleCommand)
        session = MicSessionController(
            applicationContext, handler, ::publish,
            foreground = { muted -> startForeground(NOTIF_ID, notifications.getNotification(muted)) },
            removeForeground = { stopForeground(STOP_FOREGROUND_REMOVE) },
        )
        commands = Messenger(handler)
    }

    private fun handleCommand(message: Message): Boolean {
        if (destroyed) return true
        val data = CommandData.fromMessage(message)
        when (data.command) {
            Command.BindCheck -> recipient = message.replyTo
            Command.GetStatus -> send(message.replyTo, session.state.response().copy(events = log.snapshot()))
            Command.ClearLogs -> {
                log.clear()
                send(message.replyTo, ResponseData(events = "[]"))
            }
            Command.StartStream, Command.RestartStream -> {
                if (recipient == null && bound) recipient = message.replyTo
                session.start(data)
            }
            Command.StopStream -> session.stop(StopReason.User)
            Command.Mute -> session.setMuted(true)
            Command.Unmute -> session.setMuted(false)
        }
        return true
    }

    private fun publish(response: ResponseData) {
        val events = response.msg?.let { log.append(it, response.phase) }
        send(recipient, if (events == null) response else response.copy(events = events))
        if (!bound && (response.phase == SessionPhase.Idle || response.phase == SessionPhase.Failed)) stopSelf()
    }

    private fun send(target: Messenger?, response: ResponseData) {
        try {
            target?.send(response.toResponseMsg())
        } catch (_: RemoteException) {
            if (recipient === target) recipient = null
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            BIND_SERVICE_ACTION -> markBound()
            STOP_STREAM_ACTION -> handler.post { session.stop(StopReason.User) }
            MUTE_ACTION -> handler.post { session.setMuted(true) }
            UNMUTE_ACTION -> handler.post { session.setMuted(false) }
        }
        return START_STICKY
    }

    private val stopIfUnused = Runnable {
        if (!bound && !session.state.streaming) stopSelf()
    }

    private fun markBound() {
        bound = true
        handler.removeCallbacks(stopIfUnused)
    }

    override fun onBind(intent: Intent?): IBinder {
        markBound()
        return commands.binder
    }

    override fun onRebind(intent: Intent?) {
        markBound()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        bound = false
        handler.post { recipient = null }
        // Allow a replacement activity to bind during a configuration change.
        handler.postDelayed(stopIfUnused, 3000L)
        return true
    }

    override fun onDestroy() {
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        handler.post {
            recipient = null
            session.close()
            thread.quitSafely()
        }
        super.onDestroy()
    }
}
