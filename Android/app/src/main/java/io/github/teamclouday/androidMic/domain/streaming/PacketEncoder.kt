package io.github.teamclouday.androidMic.domain.streaming

import Message.Messages
import com.google.protobuf.ByteString
import com.google.protobuf.CodedOutputStream
import com.google.protobuf.MessageLite
import io.github.teamclouday.androidMic.domain.audio.AudioPacket
import io.github.teamclouday.androidMic.utils.toBigEndianU32


// TCP/ADB use a plain audio message. USB and UDP wrap it with a sequence number.
// QUIC carries the same wrapper directly in a datagram, without a length prefix.
internal object PacketEncoder {
    fun connect() = Messages.MessageWrapper.newBuilder()
        .setConnect(Messages.ConnectMessage.getDefaultInstance()).build().toByteArray()

    private fun audio(packet: AudioPacket) = Messages.AudioPacketMessage.newBuilder()
        .setBuffer(ByteString.copyFrom(packet.buffer))
        .setSampleRate(packet.sampleRate)
        .setAudioFormat(packet.audioFormat)
        .setChannelCount(packet.channelCount)
        .build()

    fun payload(packet: AudioPacket) = audio(packet).toByteArray()

    fun plain(packet: AudioPacket) = audio(packet).framed()

    fun ordered(packet: AudioPacket, sequence: Int, framed: Boolean = true): ByteArray {
        val message = Messages.MessageWrapper.newBuilder().setAudioPacket(
            Messages.AudioPacketMessageOrdered.newBuilder()
                .setSequenceNumber(sequence).setAudioPacket(audio(packet)).build()
        ).build()
        return if (framed) message.framed() else message.toByteArray()
    }

    private fun MessageLite.framed(): ByteArray {
        val size = getSerializedSize()
        val bytes = ByteArray(4 + size)
        size.toBigEndianU32().copyInto(bytes)
        val output = CodedOutputStream.newInstance(bytes, 4, size)
        writeTo(output)
        output.checkNoSpaceLeft()
        return bytes
    }
}
