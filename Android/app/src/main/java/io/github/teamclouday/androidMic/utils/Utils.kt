package io.github.teamclouday.androidMic.utils


// helper function to ignore some exceptions
inline fun ignore(body: () -> Unit) {
    try {
        body()
    } catch (e: Exception) {
        e.printStackTrace()
    }
}


internal fun validIp(value: String) = value.split('.').let { parts ->
    parts.size == 4 && parts.all { it.isNotEmpty() && it.all(Char::isDigit) && it.toIntOrNull() in 0..255 }
}
internal fun validPort(value: String) = value.isNotEmpty() && value.all(Char::isDigit) && value.toIntOrNull() in 1..65535

fun Int.toBigEndianU32(): ByteArray {
    val unsigned = this.toLong() and 0xFFFFFFFFL

    val bytes = ByteArray(4)
    for (i in 0 until 4) {
        bytes[i] = (unsigned shr (24 - i * 8) and 0xFF).toByte()
    }

    return bytes
}

fun ByteArray.chunked(size: Int): List<ByteArray> {
    if (size <= 0) throw IllegalArgumentException("Size must be greater than 0")
    return (0 until size step size).map { start ->
        copyOfRange(
            start, (start + size).coerceAtMost(
                size
            )
        )
    }
}

sealed class Either<out A, out B> {
    class Left<A>(val value: A) : Either<A, Nothing>()
    class Right<B>(val value: B) : Either<Nothing, B>()
}
