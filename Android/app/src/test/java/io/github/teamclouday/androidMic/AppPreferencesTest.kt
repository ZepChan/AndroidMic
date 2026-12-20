package io.github.teamclouday.androidMic

import android.app.Application
import io.github.teamclouday.androidMic.domain.service.Command
import io.github.teamclouday.androidMic.domain.service.CommandData
import io.github.teamclouday.androidMic.utils.Either
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppPreferencesTest {
    @Test
    fun savingSerialKeepsNetworkPortAndRecordingPreferences() = runBlocking {
        val prefs = AppPreferences(RuntimeEnvironment.getApplication())
        prefs.saveComputer(Mode.WIFI, "192.168.8.27", "58731", "endpoint")
        prefs.sampleRate.update(SampleRates.S48000)
        prefs.theme.update(Themes.Light)

        // A previously edited ADB field is hidden in serial mode and must not
        // replace the saved network port, even when that hidden draft is nonempty.
        prefs.saveComputer(Mode.USB, "192.168.8.27", "41236", "endpoint")
        assertEquals(Mode.USB, prefs.mode.get())
        assertEquals("58731", prefs.port.get())
        assertEquals("192.168.8.27", prefs.ip.get())
        assertEquals(SampleRates.S48000, prefs.sampleRate.get())
        assertEquals(Themes.Light, prefs.theme.get())
        assertTrue(prefs.computerConfigured.get())

        prefs.saveComputer(Mode.QUIC, "192.168.8.28", "58732", "new-endpoint")
        val settings = prefs.settings.first()
        val result = CommandData.fromSettings(settings, Command.StartStream)
        val start = (result as Either.Left).value
        assertEquals(Mode.QUIC, start.mode)
        assertEquals("192.168.8.28", start.ip)
        assertEquals(58732, start.port)
        assertEquals("new-endpoint", start.endpointId)
        assertEquals(SampleRates.S48000, start.sampleRate)
        assertEquals(Themes.Light, settings.theme)
        assertEquals("58732", prefs.port.get())
        assertEquals("new-endpoint", prefs.endpointId.get())
    }
}
