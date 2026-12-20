package io.github.teamclouday.androidMic

import Message.Messages
import io.github.teamclouday.androidMic.domain.audio.AudioPacket
import io.github.teamclouday.androidMic.domain.streaming.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer

class TransportTest {
    private val audio = AudioPacket(byteArrayOf(1, 2, -3, 4), 48000, 1, 2)

    private fun unpack(frame: ByteArray): ByteArray {
        assertEquals(frame.size - 4, ByteBuffer.wrap(frame).int)
        return frame.copyOfRange(4, frame.size)
    }

    @Test
    fun framingMatchesReceiverProtocols() {
        val tcp = Messages.AudioPacketMessage.parseFrom(unpack(PacketEncoder.plain(audio)))
        assertEquals(48000, tcp.sampleRate)
        assertEquals(1, tcp.channelCount)
        assertEquals(2, tcp.audioFormat)
        assertArrayEquals(audio.buffer, tcp.buffer.toByteArray())
        val quic = PacketEncoder.ordered(audio, 17, framed = false)
        assertArrayEquals(quic, unpack(PacketEncoder.ordered(audio, 17)))
        val ordered = Messages.MessageWrapper.parseFrom(quic).audioPacket
        assertEquals(17, ordered.sequenceNumber)
        assertEquals(tcp, ordered.audioPacket)
    }

    private fun DatagramSocket.readPacket(): DatagramPacket {
        val packet = DatagramPacket(ByteArray(1024), 1024)
        receive(packet)
        return packet
    }

    @Test
    fun udpHandshakeAndOrderedAudioUseSameSocket() = runBlocking {
        DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { peer ->
            peer.soTimeout = 3000
            val transport = UdpStreamer(this, "127.0.0.1", peer.localPort)
            try {
                assertFalse(transport.isAlive())
                val handshake = async(Dispatchers.IO) { transport.connect() }
                val request = peer.readPacket()
                assertTrue(Messages.MessageWrapper.parseFrom(unpack(request.data.copyOf(request.length))).hasConnect())
                val ack = CHECK_2.toByteArray()
                peer.send(DatagramPacket(ack, ack.size, request.socketAddress))
                assertTrue(handshake.await())
                assertTrue(transport.isAlive())
                transport.start(flowOf(audio, audio)) { fail("Unexpected event: $it") }
                repeat(2) { index ->
                    val packet = peer.readPacket()
                    assertEquals(request.socketAddress, packet.socketAddress)
                    val frame = Messages.MessageWrapper.parseFrom(unpack(packet.data.copyOf(packet.length)))
                    assertEquals(index, frame.audioPacket.sequenceNumber)
                    assertArrayEquals(audio.buffer, frame.audioPacket.audioPacket.buffer.toByteArray())
                }
            } finally {
                transport.shutdown()
            }
            assertFalse(transport.isAlive())
            assertFalse(transport.connect())
        }
    }

    @Test
    fun closingUdpInterruptsPendingHandshake() = runBlocking {
        DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { peer ->
            peer.soTimeout = 3000
            val transport = UdpStreamer(this, "127.0.0.1", peer.localPort)
            val handshake = async(Dispatchers.IO) { transport.connect() }
            try {
                peer.readPacket()
            } finally {
                transport.shutdown()
            }
            assertFalse(withTimeout(1000) { handshake.await() })
            assertFalse(transport.isAlive())
        }
    }
}
