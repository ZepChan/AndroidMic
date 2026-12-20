package io.github.teamclouday.androidMic

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Messenger
import io.github.teamclouday.androidMic.ui.MainActivity
import io.github.teamclouday.androidMic.ui.MainViewModel
import io.github.teamclouday.androidMic.domain.service.Command
import io.github.teamclouday.androidMic.domain.service.CommandData
import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.ForegroundService
import io.github.teamclouday.androidMic.domain.service.ResponseData
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.domain.streaming.CHECK_1
import io.github.teamclouday.androidMic.domain.streaming.CHECK_2
import io.github.teamclouday.androidMic.domain.streaming.TcpStreamer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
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
    @Config(application = AndroidMicApp::class)
    fun stoppingOldActivityKeepsNewActivityBoundAndResponsive() {
        val app = RuntimeEnvironment.getApplication() as AndroidMicApp
        val service = Robolectric.buildService(ForegroundService::class.java).create()
        shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(app, ForegroundService::class.java), service.get().onBind(Intent())
        )
        val oldActivity = Robolectric.buildActivity(MainActivity::class.java).create().start()
        val newActivity = Robolectric.buildActivity(MainActivity::class.java).create().start()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            oldActivity.stop()
            assertTrue("The visible activity still owns the service binding", AndroidMicApp.isBound)

            val vm = newActivity.get().vm
            vm.refreshAppVariables()
            assertFalse(vm.connection.value.serviceReady)
            vm.askForStatus()
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (!vm.connection.value.serviceReady && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(5)
            }
            assertEquals(SessionPhase.Idle, vm.connection.value.phase)
            assertTrue(vm.connection.value.serviceReady)
            newActivity.stop()
            assertFalse(AndroidMicApp.isBound)
        } finally {
            oldActivity.destroy()
            newActivity.destroy()
            service.destroy()
        }
    }

    @Test
    @Config(application = AndroidMicApp::class)
    fun stoppedActivityIgnoresLatePermissionResultAndCanBindAgain() {
        val app = RuntimeEnvironment.getApplication() as AndroidMicApp
        val responses = mutableListOf<Messenger>()
        val service = Messenger(Handler(Looper.getMainLooper()) { message ->
            if (message.what == Command.GetStatus.ordinal) {
                responses.add(message.replyTo)
                message.replyTo.send(ResponseData(isConnected = false, phase = SessionPhase.Idle).toResponseMsg())
            }
            true
        })
        shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(app, ForegroundService::class.java), service.binder
        )
        runBlocking { AndroidMicApp.appModule.appPreferences.mode.update(Mode.USB) }
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().start()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            val vm = activity.get().vm
            assertTrue(vm.connection.value.serviceReady)
            activity.stop()
            // This is the same public action invoked by the permission-result callback.
            runBlocking { vm.connectAfterPermission() }
            assertEquals(SessionPhase.Idle, vm.connection.value.phase)
            assertFalse(vm.connection.value.serviceReady)
            responses.last().send(ResponseData(isConnected = true, phase = SessionPhase.Live).toResponseMsg())
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(SessionPhase.Idle, vm.connection.value.phase)
            assertFalse(vm.connection.value.live)

            activity.start()
            runBlocking { vm.connectAfterPermission() }
            assertEquals(SessionPhase.Idle, vm.connection.value.phase)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(vm.connection.value.serviceReady)
            runBlocking { vm.connectAfterPermission() }
            assertEquals(SessionPhase.Connecting, vm.connection.value.phase)
            activity.stop()
        } finally {
            activity.destroy()
        }
    }

    @Test
    @Config(application = AndroidMicApp::class)
    fun disconnectedServiceDisablesCommandsUntilNewBindingSynchronizes() {
        val app = RuntimeEnvironment.getApplication() as AndroidMicApp
        val responses = mutableListOf<Messenger>()
        val service = Messenger(Handler(Looper.getMainLooper()) { message ->
            if (message.what == Command.GetStatus.ordinal) {
                responses.add(message.replyTo)
                message.replyTo.send(ResponseData(isConnected = true, phase = SessionPhase.Live).toResponseMsg())
            }
            true
        })
        val component = ComponentName(app, ForegroundService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(component, service.binder)
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().start()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            val vm = activity.get().vm
            assertEquals(SessionPhase.Live, vm.connection.value.phase)
            val connection = shadowOf(app).boundServiceConnections.single()
            connection.onServiceDisconnected(component)
            assertFalse(vm.connection.value.serviceReady)
            vm.onMuteSwitch()
            assertFalse(vm.connection.value.isMuted)
            vm.stopStream()
            assertFalse(vm.connection.value.serviceReady)
            // Losing a UI binding must not assert that the background stream stopped.
            assertTrue(vm.connection.value.live)
            assertEquals(SessionPhase.Live, vm.connection.value.phase)
            connection.onServiceConnected(component, service.binder)
            vm.onMuteSwitch()
            assertFalse(vm.connection.value.isMuted)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(vm.connection.value.serviceReady)
            assertEquals(SessionPhase.Live, vm.connection.value.phase)
            responses.first().send(ResponseData(isConnected = false, phase = SessionPhase.Failed).toResponseMsg())
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(SessionPhase.Live, vm.connection.value.phase)
            activity.stop()
        } finally {
            activity.destroy()
        }
    }

    @Test
    @Config(application = AndroidMicApp::class)
    fun remainingActivityReceivesLiveUpdatesWhenNewerActivityStops() {
        val app = RuntimeEnvironment.getApplication() as AndroidMicApp
        var recipient: Messenger? = null
        val service = Messenger(Handler(Looper.getMainLooper()) { message ->
            if (message.what == Command.BindCheck.ordinal) recipient = message.replyTo
            if (message.what == Command.GetStatus.ordinal) {
                message.replyTo.send(ResponseData(isConnected = true, phase = SessionPhase.Live).toResponseMsg())
            }
            true
        })
        shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(app, ForegroundService::class.java), service.binder
        )
        val oldActivity = Robolectric.buildActivity(MainActivity::class.java).create().start()
        val newActivity = Robolectric.buildActivity(MainActivity::class.java).create().start()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            newActivity.stop()
            // Releasing the same owner twice cannot release the remaining owner.
            app.unBindService(newActivity.get())
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(AndroidMicApp.isBound)
            requireNotNull(recipient).send(ResponseData(micLevelDb = -19f).toResponseMsg())
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(-19f, oldActivity.get().vm.connection.value.micLevelDb)
            assertNull(newActivity.get().vm.connection.value.micLevelDb)
            assertTrue(oldActivity.get().vm.connection.value.live)
            oldActivity.stop()
            assertFalse(AndroidMicApp.isBound)
            assertTrue(oldActivity.get().vm.connection.value.live)
        } finally {
            oldActivity.destroy()
            newActivity.destroy()
        }
    }

    @Test
    @Config(application = AndroidMicApp::class)
    fun cancelledBindingCannotAttachToReplacementActivity() {
        val app = RuntimeEnvironment.getApplication() as AndroidMicApp
        val service = Messenger(Handler(Looper.getMainLooper()) { message ->
            if (message.what == Command.GetStatus.ordinal) {
                message.replyTo.send(ResponseData(isConnected = false, phase = SessionPhase.Idle).toResponseMsg())
            }
            true
        })
        val component = ComponentName(app, ForegroundService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(component, service.binder)
        val oldActivity = Robolectric.buildActivity(MainActivity::class.java).create().start()
        val cancelledConnection = shadowOf(app).boundServiceConnections.single()
        oldActivity.stop()
        val newActivity = Robolectric.buildActivity(MainActivity::class.java).create().start()
        try {
            cancelledConnection.onServiceConnected(component, service.binder)
            assertFalse(AndroidMicApp.isBound)
            assertFalse(oldActivity.get().vm.connection.value.serviceReady)
            assertFalse(newActivity.get().vm.connection.value.serviceReady)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(AndroidMicApp.isBound)
            assertTrue(newActivity.get().vm.connection.value.serviceReady)
            assertFalse(oldActivity.get().vm.connection.value.serviceReady)
            newActivity.stop()
            assertFalse(AndroidMicApp.isBound)
        } finally {
            oldActivity.destroy()
            newActivity.destroy()
        }
    }

    @Test
    @Config(application = AndroidMicApp::class)
    fun returningDuringHandshakeReceivesItsTerminalResult() {
        val app = RuntimeEnvironment.getApplication() as AndroidMicApp
        val service = Robolectric.buildService(ForegroundService::class.java).create()
        shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(app, ForegroundService::class.java), service.get().onBind(Intent())
        )
        ServerSocket(0).use { server ->
            server.soTimeout = 3000
            runBlocking {
                AndroidMicApp.appModule.appPreferences.saveComputer(Mode.ADB, "", server.localPort.toString(), "")
            }
            val activity = Robolectric.buildActivity(MainActivity::class.java).create().start()
            val vm = activity.get().vm
            fun awaitState(condition: () -> Boolean) {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
                do {
                    shadowOf(Looper.getMainLooper()).idle()
                    if (condition()) return
                    Thread.sleep(5)
                } while (System.nanoTime() < deadline)
                fail("Service result did not reach the current activity; phase=${vm.connection.value.phase}")
            }
            try {
                awaitState { vm.connection.value.serviceReady }
                runBlocking { vm.connectAfterPermission() }
                server.accept().use { peer ->
                    peer.soTimeout = 3000
                    DataInputStream(peer.getInputStream()).readFully(ByteArray(CHECK_1.length))
                    activity.stop()
                    activity.start()
                    awaitState { vm.connection.value.serviceReady }
                    assertEquals(SessionPhase.Connecting, vm.connection.value.phase)
                    peer.getOutputStream().write(ByteArray(CHECK_2.length) { 'x'.code.toByte() })
                    awaitState { vm.connection.value.phase == SessionPhase.Failed }
                    assertEquals(ConnectionFailure.Response, vm.connection.value.failure)
                }
                activity.stop()
            } finally {
                activity.destroy()
                service.destroy()
            }
        }
    }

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
            vm.refreshAppVariables()
            shadowOf(Looper.getMainLooper()).idle()
            fun receive(data: ResponseData) {
                requireNotNull(recipient).send(data.toResponseMsg())
                shadowOf(Looper.getMainLooper()).idle()
            }
            receive(ResponseData(isConnected = true, phase = SessionPhase.Live, micLevelDb = -17f))
            assertEquals(-17f, vm.connection.value.micLevelDb)
            receive(ResponseData(phase = SessionPhase.Reconnecting))
            receive(ResponseData(micLevelDb = -9f))
            assertNull(vm.connection.value.micLevelDb)
            receive(ResponseData(isConnected = false, phase = SessionPhase.Failed,
                failure = ConnectionFailure.Accessory))
            receive(ResponseData(micLevelDb = -6f))
            assertEquals(SessionPhase.Failed, vm.connection.value.phase)
            assertFalse(vm.connection.value.live)
            assertNull(vm.connection.value.micLevelDb)
            receive(ResponseData(isConnected = true, phase = SessionPhase.Live, micLevelDb = -23f))
            assertEquals(-23f, vm.connection.value.micLevelDb)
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
                val pending = executor.submit<Boolean> { runBlocking { streamer.connect() } }
                server.accept().use { peer ->
                    peer.soTimeout = 3000
                    DataInputStream(peer.getInputStream()).readFully(ByteArray(CHECK_1.length))
                    streamer.shutdown()
                    assertFalse(pending.get(700, TimeUnit.MILLISECONDS))
                    assertFalse(streamer.isAlive())
                    assertFalse(runBlocking { streamer.connect() })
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
                    val pending = executor.submit<Boolean> { runBlocking { streamer.connect() } }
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
