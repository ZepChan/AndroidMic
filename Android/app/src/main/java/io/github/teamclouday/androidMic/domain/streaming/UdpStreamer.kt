package io.github.teamclouday.androidMic.domain.streaming

import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.audio.AudioPacket
import io.github.teamclouday.androidMic.utils.toBigEndianU32
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow


class UdpStreamer(
    private val scope: CoroutineScope,
    private val ip: String,
    private val port: Int,
) : Streamer {
    private val socket = DatagramSocket()
    private var streamJob: Job? = null
    @Volatile private var ready = false
    override var failure: ConnectionFailure? = null
        private set

    override suspend fun connect(): Boolean = withContext(Dispatchers.IO) {
        if (socket.isClosed) return@withContext false
        failure = null
        ready = try {
            socket.soTimeout = 1500
            socket.connect(InetSocketAddress(ip, port))
            val request = PacketEncoder.connect()
            send(request.size.toBigEndianU32() + request)
            val expected = CHECK_2.toByteArray()
            val reply = DatagramPacket(ByteArray(expected.size + 1), expected.size + 1)
            socket.receive(reply)
            reply.length == expected.size && reply.data.copyOf(reply.length).contentEquals(expected)
        } catch (_: SocketTimeoutException) {
            failure = ConnectionFailure.Timeout
            false
        } catch (_: IOException) {
            false
        }
        if (!ready && failure == null) failure = ConnectionFailure.Response
        isAlive()
    }

    private fun send(bytes: ByteArray) = socket.send(DatagramPacket(bytes, bytes.size))

    override fun start(audioStream: Flow<AudioPacket>, onEvent: (TransportEvent) -> Unit) {
        streamJob?.cancel()
        streamJob = scope.launch(Dispatchers.IO) {
            var sequence = 0
            try {
                audioStream.collect { send(PacketEncoder.ordered(it, sequence++)) }
            } catch (_: IOException) {
                currentCoroutineContext().ensureActive()
                ready = false
                onEvent(TransportEvent.Disconnected)
            }
        }
    }

    override fun disconnect(): Boolean {
        ready = false
        streamJob?.cancel()
        streamJob = null
        socket.close()
        return true
    }

    override fun shutdown() { disconnect() }
    override fun getInfo() = "[Device Address]:$ip"
    override fun isAlive() = ready && !socket.isClosed
}
