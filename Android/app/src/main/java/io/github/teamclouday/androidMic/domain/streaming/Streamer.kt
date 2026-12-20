package io.github.teamclouday.androidMic.domain.streaming

import android.os.Messenger
import io.github.teamclouday.androidMic.domain.service.AudioPacket
import io.github.teamclouday.androidMic.domain.service.ConnectionFailure
import kotlinx.coroutines.flow.Flow

const val CHECK_1 = "AndroidMic1"
const val CHECK_2 = "AndroidMic2"

const val DEFAULT_PORT: Int = 54345

interface Streamer {
    val failure: ConnectionFailure? get() = null
    fun observeConnection(observer: (Boolean) -> Unit) {}
    fun connect(): Boolean
    fun disconnect(): Boolean
    fun shutdown()
    fun start(audioStream: Flow<AudioPacket>, tx: Messenger)
    fun getInfo(): String
    fun isAlive(): Boolean
}
