package io.github.teamclouday.androidMic

import kotlinx.coroutines.flow.map
import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import androidx.annotation.RequiresApi
import io.github.teamclouday.androidMic.ChannelCount.Mono
import io.github.teamclouday.androidMic.utils.PreferencesManager
import io.github.teamclouday.androidMic.utils.PreferencesManager.Companion.editor

object DefaultStates {
    const val IP = "192.168."
    const val PORT = "54345"
}

data class RecordingParameters(
    val sampleRate: SampleRates = SampleRates.S44100,
    val channelCount: ChannelCount = Mono,
    val audioFormat: AudioFormat = AudioFormat.I16,
    val audioSource: AudioSource = AudioSource.Mic,
)

data class AppSettings(
    val mode: Mode,
    val ip: String,
    val port: String,
    val endpointId: String,
    val computerConfigured: Boolean,
    val theme: Themes,
    val dynamicColor: Boolean,
    val recording: RecordingParameters,
)

class AppPreferences(
    context: Context
) : PreferencesManager(context, "settings") {
    val mode = enumPreference("mode", Mode.WIFI)

    val ip = stringPreference("ip", "192.168.")
    val port = stringPreference("port", "")
    val endpointId = stringPreference("endpointId", "")
    val computerConfigured = booleanPreference("computerConfigured", false)

    suspend fun saveComputer(mode: Mode, ip: String, port: String, endpointId: String) {
        dataStore.editor {
            this@AppPreferences.mode.value = mode
            this@AppPreferences.ip.value = ip
            // USB accessory mode has no port field; keep the last network/ADB port.
            if (mode != Mode.USB) this@AppPreferences.port.value = port
            this@AppPreferences.endpointId.value = endpointId
            computerConfigured.value = true
        }
    }


    val theme = enumPreference("theme", Themes.System)
    val dynamicColor = booleanPreference("dynamicColor", true)

    val sampleRate = enumPreference("sampleRate", SampleRates.S44100)
    val channelCount = enumPreference("channelCount", Mono)
    val audioFormat = enumPreference("audioFormat", AudioFormat.I16)
    val audioSource = enumPreference("audioSource", AudioSource.Mic)

    // Decode every field from the same committed DataStore revision.
    val settings = dataStore.data.map { snapshot ->
        AppSettings(
            mode = mode.readFrom(snapshot),
            ip = ip.readFrom(snapshot),
            port = port.readFrom(snapshot),
            endpointId = endpointId.readFrom(snapshot),
            computerConfigured = computerConfigured.readFrom(snapshot),
            theme = theme.readFrom(snapshot),
            dynamicColor = dynamicColor.readFrom(snapshot),
            recording = RecordingParameters(
                sampleRate.readFrom(snapshot), channelCount.readFrom(snapshot),
                audioFormat.readFrom(snapshot), audioSource.readFrom(snapshot),
            ),
        )
    }

    /** Reset and undo touch only recording parameters, in a single DataStore transaction. */
    suspend fun saveRecordingParameters(parameters: RecordingParameters): RecordingParameters {
        lateinit var previous: RecordingParameters
        dataStore.editor {
            previous = RecordingParameters(sampleRate.value, channelCount.value, audioFormat.value, audioSource.value)
            sampleRate.value = parameters.sampleRate
            channelCount.value = parameters.channelCount
            audioFormat.value = parameters.audioFormat
            audioSource.value = parameters.audioSource
        }
        return previous
    }

}

enum class AudioSource {
    Mic,
    Recognition,
    Communication,
    Performance,

    // raw microphone signal, no gain control / noise suppression / EQ
    // useful for measurement tools (RTA, SPL meters, ...)
    Unprocessed,

    // some devices (e.g. Samsung) don't advertise the unprocessed source
    // but still deliver raw audio with it, so skip the support check
    UnprocessedForced;

    fun getSource(): Int {

        return when (this) {
            Mic -> MediaRecorder.AudioSource.MIC
            Recognition -> MediaRecorder.AudioSource.VOICE_RECOGNITION
            Communication -> MediaRecorder.AudioSource.VOICE_COMMUNICATION
            Performance -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaRecorder.AudioSource.VOICE_PERFORMANCE
            } else {
                MediaRecorder.AudioSource.MIC
            }
            // voice recognition is required by the CDD to have AGC and noise reduction
            // disabled, so it is the closest thing to raw audio on older devices
            Unprocessed, UnprocessedForced -> MediaRecorder.AudioSource.UNPROCESSED
        }
    }

    // the name is what gets saved in the preferences
    override fun toString(): String {
        return when (this) {
            UnprocessedForced -> "Unprocessed (forced)"
            else -> name
        }
    }
}

enum class Mode {
    WIFI, UDP, USB, ADB, QUIC
}

enum class Themes {
    System,
    Dark,
    Light
}

enum class Dialogs {
    IpPort,
    Port,
    EndpointId,
}

// well, this can go crazy: https://github.com/audiojs/sample-rate
enum class SampleRates(val value: Int) {
    S8000(8000),
    S11025(11025),
    S16000(16000),
    S22050(22050),
    S44100(44100),
    S48000(48000),
    S88200(88200),
    S96600(96600),
    S176400(176400),
    S192000(192000),
    S352800(352800),
    S384000(384000),
}

enum class AudioFormat(val value: Int, val description: String) {
    I8(android.media.AudioFormat.ENCODING_PCM_8BIT, "u8"),
    I16(android.media.AudioFormat.ENCODING_PCM_16BIT, "i16"),

    @RequiresApi(Build.VERSION_CODES.S)
    I24(android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED, "i24"),

    @RequiresApi(Build.VERSION_CODES.S)
    I32(android.media.AudioFormat.ENCODING_PCM_32BIT, "i32"),
    F32(android.media.AudioFormat.ENCODING_PCM_FLOAT, "f32");

    override fun toString(): String = description
}


enum class ChannelCount(val value: Int) {
    Mono(1),
    Stereo(2)
}
