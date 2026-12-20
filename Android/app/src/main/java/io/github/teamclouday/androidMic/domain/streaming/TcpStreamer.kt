package io.github.teamclouday.androidMic.domain.streaming

import Message.Messages
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Messenger
import android.util.Log
import com.google.protobuf.ByteString
import io.github.teamclouday.androidMic.domain.service.AudioPacket
import io.github.teamclouday.androidMic.domain.service.Command
import io.github.teamclouday.androidMic.domain.service.CommandData
import io.github.teamclouday.androidMic.domain.service.ConnectionFailure
import io.github.teamclouday.androidMic.utils.toBigEndianU32
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.ConnectException
import java.net.SocketTimeoutException

class TcpStreamer(
    private val scope: CoroutineScope,
    private val tag: String,
    private val ip: String,
    private val port: Int,
    private val retryOnDisconnect: Boolean = false
) : Streamer {

    private val connectionLock = Any()
    @Volatile private var socket: Socket? = null
    private var connectingSocket: Socket? = null
    private var closed = false
    private var streamJob: Job? = null
    override var failure: ConnectionFailure? = null
        private set
    private var connectionObserver: (Boolean) -> Unit = {}

    override fun observeConnection(observer: (Boolean) -> Unit) {
        connectionObserver = observer
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 1500
        private const val RECONNECT_ATTEMPTS = 10
        private const val RECONNECT_DELAY_MS = 1000L

        fun wifi(
            ctx: Context,
            scope: CoroutineScope,
            ip: String,
            port: Int
        ): TcpStreamer {

            // check WIFI
            // reference: https://stackoverflow.com/questions/70107145/connectivity-manager-allnetworks-deprecated
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            val wifiAvailable = cm.allNetworks.any {
                cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            require(wifiAvailable) {
                "Wifi not available"
            }

            return TcpStreamer(
                scope = scope,
                tag = "WifiStreamer",
                ip = ip,
                port = port,
                retryOnDisconnect = true
            )
        }

        fun adb(
            scope: CoroutineScope,
            port: Int
        ) = TcpStreamer(
            scope = scope,
            tag = "AdbStreamer",
            ip = "127.0.0.1",
            port = port
        )
    }

    override fun connect(): Boolean {
        val connection = openConnection()
        return synchronized(connectionLock) {
            if (closed) {
                connection?.let(::closeSocket)
                false
            } else {
                socket = connection
                connection != null
            }
        }
    }

    override fun start(audioStream: Flow<AudioPacket>, tx: Messenger) {
        streamJob?.cancel()
        streamJob = scope.launch(Dispatchers.IO) {
            audioStream.collect { data ->
                val connection = socket ?: return@collect
                try {
                    val packet = Messages.AudioPacketMessage.newBuilder()
                        .setBuffer(ByteString.copyFrom(data.buffer))
                        .setSampleRate(data.sampleRate)
                        .setAudioFormat(data.audioFormat)
                        .setChannelCount(data.channelCount)
                        .build()
                        .toByteArray()

                    // Write the length and payload together to avoid waiting for an ACK.
                    connection.getOutputStream().write(packet.size.toBigEndianU32() + packet)
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    Log.d(tag, "Stream disconnected: ${e.message}")
                    closeSocket(connection)
                    synchronized(connectionLock) {
                        if (socket === connection) socket = null
                    }
                    connectionObserver(false)
                    // Keep draining the microphone while disconnected, so audio captured
                    // during the outage is never played after reconnection.
                    launch {
                        if (retryOnDisconnect && !reconnect()) {
                            currentCoroutineContext().ensureActive()
                            tx.send(CommandData(Command.StopStream).toCommandMsg())
                        }
                    }
                }
            }
        }
    }

    private suspend fun reconnect(): Boolean {
        val context = currentCoroutineContext()
        repeat(RECONNECT_ATTEMPTS) {
            delay(RECONNECT_DELAY_MS)
            val connection = openConnection() ?: return@repeat
            val accepted = synchronized(connectionLock) {
                if (context.isActive) {
                    socket = connection
                    true
                } else {
                    false
                }
            }
            if (accepted) {
                Log.i(tag, "Wi-Fi audio stream reconnected")
                connectionObserver(true)
                return true
            }
            closeSocket(connection)
        }
        return false
    }

    override fun disconnect(): Boolean {
        val connections = synchronized(connectionLock) {
            streamJob?.cancel()
            streamJob = null
            val previous = listOfNotNull(socket, connectingSocket)
            socket = null
            connectingSocket = null
            previous
        }
        connections.forEach(::closeSocket)
        return connections.isNotEmpty()
    }

    private fun closeSocket(connection: Socket) {
        try {
            connection.close()
        } catch (e: IOException) {
            Log.d(tag, "Socket close failed", e)
        }
    }

    // shutdown streamer
    override fun shutdown() {
        synchronized(connectionLock) { closed = true }
        disconnect()
    }

    // get connected server information
    override fun getInfo(): String {
        if (socket == null) return ""
        return "[Device Address]:${socket?.remoteSocketAddress}"
    }

    // return true if is connected for streaming
    override fun isAlive(): Boolean {
        return socket?.let { it.isConnected && !it.isClosed } == true
    }


    private fun openConnection(): Socket? {
        failure = null
        val connection = Socket()
        synchronized(connectionLock) {
            if (closed) {
                closeSocket(connection)
                return null
            }
            connectingSocket = connection
        }
        return try {
            connection.tcpNoDelay = true
            connection.connect(InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS)
            connection.soTimeout = CONNECT_TIMEOUT_MS
            val output = connection.getOutputStream()
            output.write(CHECK_1.toByteArray())
            output.flush()

            val expected = CHECK_2.toByteArray()
            val received = ByteArray(expected.size)
            DataInputStream(connection.getInputStream()).readFully(received)
            if (!received.contentEquals(expected)) {
                failure = ConnectionFailure.Response
                closeSocket(connection)
                null
            } else {
                connection
            }
        } catch (e: IOException) {
            failure = when (e) {
                is SocketTimeoutException -> ConnectionFailure.Timeout
                is ConnectException -> ConnectionFailure.Refused
                else -> ConnectionFailure.Response
            }
            Log.d(tag, "Connection failed: ${e.message}")
            closeSocket(connection)
            null
        } finally {
            synchronized(connectionLock) {
                if (connectingSocket === connection) connectingSocket = null
            }
        }
    }
}
