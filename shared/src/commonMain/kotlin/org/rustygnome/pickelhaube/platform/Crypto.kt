package org.rustygnome.pickelhaube.platform

/** PBKDF2 with HMAC-SHA256 of [password] (as UTF-8): a key of [keyBytes] bytes. */
expect fun pbkdf2HmacSha256(password: CharArray, salt: ByteArray, iterations: Int, keyBytes: Int): ByteArray

/** AES-GCM with a 128 bit tag: the cipher text with the tag at its end. */
expect fun aesGcmEncrypt(key: ByteArray, iv: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray

/** The plain text of [data] (cipher text and tag); [AuthenticationTagException] if the tag does not fit. */
expect fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, aad: ByteArray, data: ByteArray): ByteArray

/** The data or the key is not the one encrypted with (AES-GCM's tag does not fit). */
class AuthenticationTagException : Exception("Tag mismatch")

/** Writes a warning to the platform's log. */
expect fun logWarning(tag: String, message: String, error: Throwable? = null)

/**
 * AES-GCM (96 bit IV, 128 bit tag) on an AES block function [encryptBlock] of the key, for platforms
 * whose libraries offer AES but not GCM to the app (iOS: CommonCrypto). As NIST SP 800-38D.
 */
internal class AesGcm(private val encryptBlock: (ByteArray) -> ByteArray) {

    private val h = Block.of(encryptBlock(ByteArray(16)))

    fun encrypt(iv: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray {
        val (j0, out) = crypt(iv, plain)
        return out + tag(j0, aad, out)
    }

    fun decrypt(iv: ByteArray, aad: ByteArray, data: ByteArray): ByteArray {
        if (data.size < 16) throw AuthenticationTagException()
        val cipher = data.copyOfRange(0, data.size - 16)
        val (j0, plain) = crypt(iv, cipher)
        val expected = tag(j0, aad, cipher)
        var diff = 0
        for (i in 0 until 16) diff = diff or (expected[i].toInt() xor data[cipher.size + i].toInt())
        if (diff != 0) throw AuthenticationTagException()
        return plain
    }

    /** CTR mode from inc32(J0): [input] en- or decrypted, and J0. */
    private fun crypt(iv: ByteArray, input: ByteArray): Pair<ByteArray, ByteArray> {
        require(iv.size == 12) { "Only 96 bit IVs are supported" }
        val j0 = iv + byteArrayOf(0, 0, 0, 1)
        val counter = j0.copyOf()
        val out = ByteArray(input.size)
        var offset = 0
        while (offset < input.size) {
            increment(counter)
            val stream = encryptBlock(counter)
            for (i in 0 until minOf(16, input.size - offset)) out[offset + i] = (input[offset + i].toInt() xor stream[i].toInt()).toByte()
            offset += 16
        }
        return j0 to out
    }

    private fun tag(j0: ByteArray, aad: ByteArray, cipher: ByteArray): ByteArray {
        var y = Block(0, 0)
        fun absorb(data: ByteArray) {
            var offset = 0
            while (offset < data.size) {
                val block = ByteArray(16)
                data.copyInto(block, 0, offset, minOf(offset + 16, data.size))
                y = (y xor Block.of(block)) * h
                offset += 16
            }
        }
        absorb(aad)
        absorb(cipher)
        y = (y xor Block(aad.size.toLong() * 8, cipher.size.toLong() * 8)) * h
        val e = Block.of(encryptBlock(j0))
        return (y xor e).bytes()
    }

    private fun increment(counter: ByteArray) {
        for (i in 15 downTo 12) {
            counter[i] = (counter[i] + 1).toByte()
            if (counter[i].toInt() != 0) return
        }
    }

    /** 128 bits, [hi] the first 64 (bit 0 of GCM being the highest bit of [hi]). */
    private data class Block(val hi: Long, val lo: Long) {
        infix fun xor(o: Block) = Block(hi xor o.hi, lo xor o.lo)

        /** Multiplication in GF(2^128) as GCM defines it. */
        operator fun times(o: Block): Block {
            var zh = 0L
            var zl = 0L
            var vh = o.hi
            var vl = o.lo
            for (i in 0 until 128) {
                val bit = if (i < 64) (hi ushr (63 - i)) and 1L else (lo ushr (127 - i)) and 1L
                if (bit == 1L) {
                    zh = zh xor vh
                    zl = zl xor vl
                }
                val carry = vl and 1L
                vl = (vl ushr 1) or (vh shl 63)
                vh = vh ushr 1
                if (carry == 1L) vh = vh xor (0xE1L shl 56)
            }
            return Block(zh, zl)
        }

        fun bytes(): ByteArray = ByteArray(16) { i ->
            (if (i < 8) hi ushr (56 - 8 * i) else lo ushr (56 - 8 * (i - 8))).toByte()
        }

        companion object {
            fun of(b: ByteArray): Block {
                var hi = 0L
                var lo = 0L
                for (i in 0 until 8) hi = (hi shl 8) or (b[i].toLong() and 0xff)
                for (i in 8 until 16) lo = (lo shl 8) or (b[i].toLong() and 0xff)
                return Block(hi, lo)
            }
        }
    }
}
