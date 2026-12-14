package io.github.teamclouday.androidMic.domain.service

import android.media.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10

// definition of an audio packet
data class AudioPacket(
    val buffer: ByteArray,
    val sampleRate: Int,
    val channelCount: Int,
    val audioFormat: Int,
)

internal fun AudioPacket.peakDbfs(): Float {
    val bytes = ByteBuffer.wrap(buffer).order(ByteOrder.LITTLE_ENDIAN)
    val sampleSize = when (audioFormat) {
        AudioFormat.ENCODING_PCM_8BIT -> 1
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
        AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
        else -> 2
    }
    var peak = 0.0
    while (bytes.remaining() >= sampleSize) {
        val sample = when (audioFormat) {
            AudioFormat.ENCODING_PCM_8BIT -> ((bytes.get().toInt() and 255) - 128) / 128.0
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                val low = bytes.get().toInt() and 255
                val mid = bytes.get().toInt() and 255
                val high = bytes.get().toInt()
                (low or (mid shl 8) or (high shl 16)) / 8388608.0
            }
            AudioFormat.ENCODING_PCM_32BIT -> bytes.int / 2147483648.0
            AudioFormat.ENCODING_PCM_FLOAT -> bytes.float.toDouble()
            else -> bytes.short / 32768.0
        }
        if (sample.isFinite()) peak = maxOf(peak, abs(sample))
    }
    return (20 * log10(peak.coerceIn(0.001, 1.0))).toFloat()
}
