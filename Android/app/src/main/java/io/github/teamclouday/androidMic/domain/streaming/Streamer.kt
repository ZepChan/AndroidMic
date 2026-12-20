package io.github.teamclouday.androidMic.domain.streaming

import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.audio.AudioPacket
import kotlinx.coroutines.flow.Flow


const val CHECK_1 = "AndroidMic1"
const val CHECK_2 = "AndroidMic2"

const val DEFAULT_PORT: Int = 54345

enum class TransportEvent { Reconnecting, Restored, RetryExhausted, Disconnected }

interface Streamer {
    val failure: ConnectionFailure? get() = null
    suspend fun connect(): Boolean
    fun disconnect(): Boolean
    fun shutdown()
    fun start(audioStream: Flow<AudioPacket>, onEvent: (TransportEvent) -> Unit)
    fun getInfo(): String
    fun isAlive(): Boolean
}
