package io.github.teamclouday.androidMic.domain.streaming

import android.content.Context
import io.github.teamclouday.androidMic.Mode
import io.github.teamclouday.androidMic.domain.audio.AudioPacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow


// manage streaming data
class MicStreamManager(
    ctx: Context,
    scope: CoroutineScope,
    val mode: Mode,
    ip: String?,
    port: Int?,
    endpointId: String?
) {

    private val streamer: Streamer = when (mode) {
        Mode.WIFI -> {
            TcpStreamer.wifi(ctx, scope, ip!!, port!!)
        }

        Mode.ADB -> {
            TcpStreamer.adb(scope, port!!)
        }

        Mode.USB -> {
            UsbStreamer(ctx, scope)
        }

        Mode.UDP -> {
            UdpStreamer(scope, ip!!, port!!)
        }

        Mode.QUIC -> {
            QuicStreamer(
                scope = scope,
                endpointId = endpointId!!,
                relayUrl = null,
                directAddresses = listOf(
                    "${ip!!}:${port!!}",
                )
            )
        }
    }

    suspend fun connect(): Boolean {
        return streamer.connect()
    }

    val failure get() = streamer.failure

    fun start(audioStream: Flow<AudioPacket>, onEvent: (TransportEvent) -> Unit) {
        streamer.start(audioStream, onEvent)
    }

    fun stop() {
        streamer.disconnect()
    }

    // should not call any methods after calling
    fun shutdown() {
        streamer.shutdown()
    }

    fun getInfo(): String {
        return "[Streaming Mode] ${mode.name}\n${streamer.getInfo()}"
    }

    fun isConnected(): Boolean {
        return streamer.isAlive()
    }
}
