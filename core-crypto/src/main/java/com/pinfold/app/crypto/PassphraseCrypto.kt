package com.pinfold.app.crypto

import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase envelope used by manual backups and exports: PBKDF2-HMAC-SHA256 derives an
 * AES-256-GCM key, and the header carries the iteration count, salt and IV so any future
 * install can open the file with the same passphrase (or recovery key text).
 *
 * Layout: "SNLB", version (1), iterations (int), salt (16), IV (12), ciphertext+tag.
 */
object PassphraseCrypto {
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'N'.code.toByte(), 'L'.code.toByte(), 'B'.code.toByte())
    private const val VERSION = 1
    private const val ITERATIONS = 310_000
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 2_000_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val HEADER = 4 + 1 + 4 + SALT_BYTES + IV_BYTES

    /** Works with a short sniffed prefix as well as a complete envelope. */
    fun isEnvelope(bytes: ByteArray): Boolean {
        if (bytes.size < 5) return false
        for (i in MAGIC.indices) if (bytes[i] != MAGIC[i]) return false
        return bytes[4].toInt() == VERSION
    }

    fun isCompleteEnvelope(bytes: ByteArray): Boolean = bytes.size > HEADER && isEnvelope(bytes)

    fun derive(passphrase: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(passphrase, salt, iterations, 256))
            .encoded

    fun seal(passphrase: CharArray, plaintext: ByteArray): ByteArray {
        val salt = Crypto.randomBytes(SALT_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derive(passphrase, salt), "AES"))
        return header(salt, cipher.iv) + cipher.doFinal(plaintext)
    }

    fun open(passphrase: CharArray, envelope: ByteArray): ByteArray {
        require(isCompleteEnvelope(envelope)) { "not an encrypted backup" }
        val parsed = parseHeader(envelope)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(derive(passphrase, parsed.salt, parsed.iterations), "AES"),
            GCMParameterSpec(TAG_BITS, parsed.iv),
        )
        return cipher.doFinal(envelope, HEADER, envelope.size - HEADER)
    }

    /** Writes the header and returns the stream the plaintext should be written to. */
    fun sealOutput(passphrase: CharArray, output: OutputStream): OutputStream {
        val salt = Crypto.randomBytes(SALT_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derive(passphrase, salt), "AES"))
        DataOutputStream(output).apply {
            write(MAGIC)
            writeByte(VERSION)
            writeInt(ITERATIONS)
            write(salt)
            write(cipher.iv)
            flush()
        }
        return CipherOutputStream(output, cipher)
    }

    /** Consumes the header and returns a stream that authenticates on the last read. */
    fun openInput(passphrase: CharArray, input: InputStream): InputStream {
        val header = ByteArray(HEADER)
        var read = 0
        while (read < header.size) {
            val n = input.read(header, read, header.size - read)
            if (n < 0) break
            read += n
        }
        require(read == header.size && isEnvelope(header)) { "not an encrypted backup" }
        val parsed = parseHeader(header)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(derive(passphrase, parsed.salt, parsed.iterations), "AES"),
            GCMParameterSpec(TAG_BITS, parsed.iv),
        )
        return CipherInputStream(input, cipher)
    }

    private fun header(salt: ByteArray, iv: ByteArray): ByteArray =
        ByteBuffer.allocate(HEADER)
            .put(MAGIC)
            .put(VERSION.toByte())
            .putInt(ITERATIONS)
            .put(salt)
            .put(iv)
            .array()

    private class Parsed(val iterations: Int, val salt: ByteArray, val iv: ByteArray)

    private fun parseHeader(bytes: ByteArray): Parsed {
        val iterations = ByteBuffer.wrap(bytes, 5, 4).int
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "unsupported iteration count" }
        val salt = bytes.copyOfRange(9, 9 + SALT_BYTES)
        val iv = bytes.copyOfRange(9 + SALT_BYTES, HEADER)
        return Parsed(iterations, salt, iv)
    }
}
