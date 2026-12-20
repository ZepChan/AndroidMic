package io.github.teamclouday.androidMic

import android.app.Application
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Messenger
import io.github.teamclouday.androidMic.ui.MainViewModel
import io.github.teamclouday.androidMic.domain.service.Command
import io.github.teamclouday.androidMic.domain.service.CommandData
import io.github.teamclouday.androidMic.domain.service.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.ForegroundService
import io.github.teamclouday.androidMic.domain.service.ResponseData
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.domain.streaming.CHECK_1
import io.github.teamclouday.androidMic.domain.streaming.CHECK_2
import io.github.teamclouday.androidMic.domain.streaming.TcpStreamer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.DataInputStream
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ConnectionLifecycleTest {
    @Test
    fun reconnectingAndFailedSessionsIgnoreLateMeterUpdates() {
        AndroidMicApp.appModule = AppModuleImpl(RuntimeEnvironment.getApplication())
        var recipient: Messenger? = null
        AndroidMicApp.isBound = true
        AndroidMicApp.service = Messenger(Handler(Looper.getMainLooper()) {
            recipient = it.replyTo
            true
        })
        try {
            val vm = MainViewModel()
            vm.handlerServiceResponse()
            vm.refreshAppVariables()
            shadowOf(Looper.getMainLooper()).idle()
            fun receive(data: ResponseData) {
                requireNotNull(recipient).send(data.toResponseMsg())
                shadowOf(Looper.getMainLooper()).idle()
            }
            receive(ResponseData(isConnected = true, phase = SessionPhase.Live, micLevelDb = -17f))
            assertEquals(-17f, vm.micLevelDb.value)
            receive(ResponseData(phase = SessionPhase.Reconnecting))
            receive(ResponseData(micLevelDb = -9f))
            assertNull(vm.micLevelDb.value)
            receive(ResponseData(isConnected = false, phase = SessionPhase.Failed,
                failure = ConnectionFailure.Accessory))
            receive(ResponseData(micLevelDb = -6f))
            assertEquals(SessionPhase.Failed, vm.phase.value)
            assertFalse(vm.isStreamStarted.value)
            assertNull(vm.micLevelDb.value)
            receive(ResponseData(isConnected = true, phase = SessionPhase.Live, micLevelDb = -23f))
            assertEquals(-23f, vm.micLevelDb.value)
        } finally {
            AndroidMicApp.service = null
            AndroidMicApp.isBound = false
        }
    }

    @Test
    fun cancelDuringHandshakeRespondsImmediatelyAndIgnoresLateSuccess() {
        val controller = Robolectric.buildService(ForegroundService::class.java).create()
        val service = controller.get()
        val responses = LinkedBlockingQueue<ResponseData>()
        val recipient = Messenger(Handler(Looper.getMainLooper()) {
            responses.add(ResponseData.fromMessage(it))
            true
        })
        val commands = Messenger(service.onBind(Intent()))
        fun send(data: CommandData) = commands.send(data.toCommandMsg().apply { replyTo = recipient })
        fun awaitPhase(expected: SessionPhase, timeoutMs: Long) {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            do {
                shadowOf(Looper.getMainLooper()).idle()
                if (responses.any { it.phase == expected }) return
                Thread.sleep(5)
            } while (System.nanoTime() < deadline)
            fail("Expected $expected within ${timeoutMs}ms; received $responses")
        }
        try {
            send(CommandData(Command.BindCheck))
            ServerSocket(0).use { server ->
                server.soTimeout = 3000
                send(CommandData(Command.StartStream, Mode.ADB, port = server.localPort))
                server.accept().use { peer ->
                    peer.soTimeout = 3000
                    val check = ByteArray(CHECK_1.toByteArray().size)
                    DataInputStream(peer.getInputStream()).readFully(check)
                    assertArrayEquals(CHECK_1.toByteArray(), check)
                    awaitPhase(SessionPhase.Connecting, 500)
                    responses.clear()
                    send(CommandData(Command.StopStream))
                    // The receiver withholds its response. Cancellation must not wait for
                    // the 1500ms handshake deadline before the service can handle Stop.
                    awaitPhase(SessionPhase.Idle, 700)
                    runCatching { peer.getOutputStream().write(CHECK_2.toByteArray()) }
                    Thread.sleep(100)
                    send(CommandData(Command.GetStatus))
                    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
                    do {
                        shadowOf(Looper.getMainLooper()).idle()
                        if (responses.any { it.events != null && it.isConnected == false }) break
                        Thread.sleep(5)
                    } while (System.nanoTime() < deadline)
                    val status = responses.last { it.events != null && it.isConnected != null }
                    assertEquals(SessionPhase.Idle, status.phase)
                    assertFalse(status.isConnected!!)
                    assertFalse(responses.any { it.phase == SessionPhase.Live })
                }
            }
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun tcpShutdownClosesPendingHandshakeAndCannotConnectAgain() {
        val scope = CoroutineScope(Dispatchers.IO)
        val executor = Executors.newSingleThreadExecutor()
        ServerSocket(0).use { server ->
            val streamer = TcpStreamer.adb(scope, server.localPort)
            try {
                server.soTimeout = 3000
                val pending = executor.submit<Boolean> { streamer.connect() }
                server.accept().use { peer ->
                    peer.soTimeout = 3000
                    DataInputStream(peer.getInputStream()).readFully(ByteArray(CHECK_1.length))
                    streamer.shutdown()
                    assertFalse(pending.get(700, TimeUnit.MILLISECONDS))
                    assertFalse(streamer.isAlive())
                    assertFalse(streamer.connect())
                }
            } finally {
                streamer.shutdown()
                scope.cancel()
                executor.shutdownNow()
            }
        }
    }

    @Test
    fun tcpAcceptsOnlyTheExpectedHandshake() {
        for (valid in listOf(false, true)) {
            val scope = CoroutineScope(Dispatchers.IO)
            val executor = Executors.newSingleThreadExecutor()
            ServerSocket(0).use { server ->
                val streamer = TcpStreamer.adb(scope, server.localPort)
                try {
                    server.soTimeout = 3000
                    val pending = executor.submit<Boolean> { streamer.connect() }
                    server.accept().use { peer ->
                        peer.soTimeout = 3000
                        DataInputStream(peer.getInputStream()).readFully(ByteArray(CHECK_1.length))
                        val response = if (valid) CHECK_2.toByteArray() else ByteArray(CHECK_2.length) { 'x'.code.toByte() }
                        peer.getOutputStream().write(response)
                        assertEquals(valid, pending.get(2, TimeUnit.SECONDS))
                        assertEquals(valid, streamer.isAlive())
                        assertEquals(if (valid) null else ConnectionFailure.Response, streamer.failure)
                    }
                } finally {
                    streamer.shutdown()
                    scope.cancel()
                    executor.shutdownNow()
                }
            }
        }
    }
}
