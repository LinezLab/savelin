package com.pinfold.app.crypto

import java.io.InputStream
import java.io.OutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom

/**
 * AES-256-GCM and HKDF helpers. Everything here is plain JVM code so it can be unit tested
 * without an Android runtime.
 */
object Crypto {
    private const val MAGIC = "SNL1"
    private const val VERSION: Byte = 1
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private val random = SecureRandom()

    fun randomBytes(size: Int): ByteArray = ByteArray(size).also { random.nextBytes(it) }

    /** RFC 5869 HKDF-SHA256 with an empty salt. */
    fun hkdf(ikm: ByteArray, info: String, length: Int = 32): ByteArray {
        val prk = hmac(ByteArray(32), ikm) // extract with zero salt
        val okm = ByteArray(length)
        var previous = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val input = previous + info.toByteArray(Charsets.UTF_8) + byteArrayOf(counter.toByte())
            previous = hmac(prk, input)
            val take = minOf(previous.size, length - offset)
            previous.copyInto(okm, offset, 0, take)
            offset += take
            counter++
        }
        return okm
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    /** Envelope: magic "SNL1", version, 12-byte IV, then GCM ciphertext+tag. */
    fun seal(key: ByteArray, plaintext: ByteArray, aad: ByteArray = ByteArray(0)): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        cipher.updateAAD(aad)
        val iv = cipher.iv
        val sealed = cipher.doFinal(plaintext)
        return MAGIC.toByteArray() + VERSION + iv + sealed
    }

    fun open(key: ByteArray, envelope: ByteArray, aad: ByteArray = ByteArray(0)): ByteArray {
        require(envelope.size > 5 + IV_BYTES) { "not an encrypted envelope" }
        require(String(envelope, 0, 4) == MAGIC && envelope[4] == VERSION) { "unsupported envelope" }
        val iv = envelope.copyOfRange(5, 5 + IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(envelope, 5 + IV_BYTES, envelope.size - 5 - IV_BYTES)
    }

    fun isEnvelope(bytes: ByteArray): Boolean =
        bytes.size > 5 + IV_BYTES && String(bytes, 0, 4) == MAGIC && bytes[4] == VERSION

    /** Streaming seal: header is written first, then the GCM-authenticated stream. */
    fun sealStream(key: ByteArray, input: InputStream, output: OutputStream, aad: ByteArray = ByteArray(0)) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        cipher.updateAAD(aad)
        output.write(MAGIC.toByteArray())
        output.write(VERSION.toInt())
        output.write(cipher.iv)
        CipherOutputStream(output, cipher).use { it -> input.copyTo(it) }
    }

    fun openStream(key: ByteArray, input: InputStream, aad: ByteArray = ByteArray(0)): InputStream {
        val header = input.readNBytesCompat(5 + IV_BYTES)
        require(header.size == 5 + IV_BYTES && String(header, 0, 4) == MAGIC && header[4] == VERSION) {
            "not an encrypted stream"
        }
        val iv = header.copyOfRange(5, 5 + IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(aad)
        return CipherInputStream(input, cipher)
    }

    private fun InputStream.readNBytesCompat(count: Int): ByteArray {
        val out = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = read(out, offset, count - offset)
            if (read < 0) break
            offset += read
        }
        return if (offset == count) out else out.copyOf(offset)
    }
}
