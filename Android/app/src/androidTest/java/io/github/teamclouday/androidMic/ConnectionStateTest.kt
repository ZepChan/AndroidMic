package io.github.teamclouday.androidMic

import android.app.Activity
import androidx.test.platform.app.InstrumentationRegistry
import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.ResponseData
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.domain.streaming.TcpStreamer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

class ConnectionStateTest {
    @Test
    fun recordingResetAndUndoPreserveConnectionAndCurrentTheme() = runBlocking {
        val prefs = AndroidMicApp.appModule.appPreferences
        val original = RecordingParameters(prefs.sampleRate.get(), prefs.channelCount.get(), prefs.audioFormat.get(), prefs.audioSource.get())
        val theme = prefs.theme.get()
        val connection = listOf(prefs.mode.get().name, prefs.ip.get(), prefs.port.get(), prefs.endpointId.get())
        try {
            val custom = RecordingParameters(SampleRates.S48000, ChannelCount.Stereo, AudioFormat.F32, AudioSource.Recognition)
            prefs.saveRecordingParameters(custom)
            val undo = prefs.saveRecordingParameters(RecordingParameters())
            assertEquals(custom, undo)
            assertEquals(SampleRates.S44100, prefs.sampleRate.get())
            assertEquals(ChannelCount.Mono, prefs.channelCount.get())
            assertEquals(AudioFormat.I16, prefs.audioFormat.get())
            assertEquals(AudioSource.Mic, prefs.audioSource.get())
            prefs.theme.update(Themes.Dark)
            prefs.saveRecordingParameters(undo)
            assertEquals(custom, RecordingParameters(prefs.sampleRate.get(), prefs.channelCount.get(), prefs.audioFormat.get(), prefs.audioSource.get()))
            assertEquals(Themes.Dark, prefs.theme.get())
            assertEquals(connection, listOf(prefs.mode.get().name, prefs.ip.get(), prefs.port.get(), prefs.endpointId.get()))
        } finally {
            prefs.saveRecordingParameters(original)
            prefs.theme.update(theme)
        }
    }

    @Test
    fun serviceMessagesPreserveStateWithoutResettingMeterOnlyUpdates() {
        val events = "[{\"time\":1234,\"kind\":\"警告\",\"message\":\"连接中断\"}]"
        val state = ResponseData(phase = SessionPhase.Failed, failure = ConnectionFailure.Timeout,
            isConnected = false, isMuted = true, events = events)
        assertEquals(state, ResponseData.fromMessage(state.toResponseMsg()))
        val meter = ResponseData(micLevelDb = -23.5f)
        assertEquals(meter, ResponseData.fromMessage(meter.toResponseMsg()))
        assertNull(ResponseData.fromMessage(meter.toResponseMsg()).phase)
    }

    @Test
    fun tcpFailuresDistinguishRefusalTimeoutAndInvalidHandshake() {
        val scope = CoroutineScope(Dispatchers.IO)
        try {
            val closedPort = ServerSocket(0).use { it.localPort }
            val refused = TcpStreamer(scope, "Test", "127.0.0.1", closedPort)
            assertFalse(runBlocking { refused.connect() })
            assertEquals(ConnectionFailure.Refused, refused.failure)
            ServerSocket(0).use { server ->
                val responder = thread {
                    server.accept().use { socket ->
                        socket.getInputStream().read(ByteArray(11))
                        socket.getOutputStream().write("WrongServer".toByteArray())
                    }
                }
                val invalid = TcpStreamer(scope, "Test", "127.0.0.1", server.localPort)
                assertFalse(runBlocking { invalid.connect() })
                assertEquals(ConnectionFailure.Response, invalid.failure)
                responder.join()
            }
            ServerSocket(0).use { server ->
                val responder = thread { server.accept().use { Thread.sleep(1800) } }
                val timeout = TcpStreamer(scope, "Test", "127.0.0.1", server.localPort)
                assertFalse(runBlocking { timeout.connect() })
                assertEquals(ConnectionFailure.Timeout, timeout.failure)
                responder.join()
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cancelledBindingDoesNotNotifyActivityAndCanBeReleasedTwice() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as AndroidMicApp
        val owner = Activity()
        var callbacks = 0
        instrumentation.runOnMainSync {
            app.bindService(owner) { callbacks++ }
            app.unBindService(owner)
            app.unBindService(owner)
        }
        instrumentation.waitForIdleSync()
        assertEquals(0, callbacks)
    }
}
