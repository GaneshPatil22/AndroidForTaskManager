package com.corelearnly.brain.core

import java.security.SecureRandom

/**
 * ULIDs for everything the client creates (captures, goals, comments, …).
 * 48-bit millisecond time + 80 random bits, Crockford base32, uppercase:
 * the server refuses lowercase. The server is idempotent on these ids.
 */
object Ulid {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    val PATTERN = Regex("^[0-9A-HJKMNP-TV-Z]{26}$")
    private val random = SecureRandom()

    fun next(timeMs: Long = System.currentTimeMillis(), rnd: java.util.Random = random): String {
        require(timeMs in 0..0xFFFF_FFFF_FFFFL) { "time out of range" }
        val out = CharArray(26)
        var t = timeMs
        for (i in 9 downTo 0) {
            out[i] = ALPHABET[(t and 31).toInt()]
            t = t ushr 5
        }
        val bytes = ByteArray(10).also { rnd.nextBytes(it) }
        // 80 bits -> 16 base32 chars.
        var bitBuf = 0L
        var bits = 0
        var pos = 10
        for (b in bytes) {
            bitBuf = (bitBuf shl 8) or (b.toLong() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out[pos++] = ALPHABET[((bitBuf ushr bits) and 31).toInt()]
            }
        }
        return String(out)
    }

    /** The time a ULID was made, in ms. */
    fun time(id: String): Long = id.take(10).fold(0L) { acc, c -> (acc shl 5) or ALPHABET.indexOf(c).toLong() }
}
