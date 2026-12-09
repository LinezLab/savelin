package com.pinfold.app.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.crypto.AEADBadTagException

class CryptoTest {
    private val key = ByteArray(32) { it.toByte() }

    @Test
    fun hkdfIsDeterministicAndPurposeSeparated() {
        val a = Crypto.hkdf(key, "sonil/db/v1")
        val b = Crypto.hkdf(key, "sonil/db/v1")
        val c = Crypto.hkdf(key, "sonil/files/v1")
        assertArrayEquals(a, b)
        assertFalse(a.contentEquals(c))
        assertEquals(32, a.size)
        assertEquals(16, Crypto.hkdf(key, "x", 16).size)
    }

    @Test
    fun aeadRoundTripAndTamperDetection() {
        val plain = "secret bookmark".toByteArray()
        val envelope = Crypto.seal(key, plain, "aad".toByteArray())
        assertTrue(Crypto.isEnvelope(envelope))
        assertArrayEquals(plain, Crypto.open(key, envelope, "aad".toByteArray()))

        val tampered = envelope.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }
        assertThrows { Crypto.open(key, tampered, "aad".toByteArray()) }
        assertThrows { Crypto.open(key, envelope, "other".toByteArray()) }
        assertThrows { Crypto.open(ByteArray(32) { 9 }, envelope, "aad".toByteArray()) }
    }

    @Test
    fun streamRoundTrip() {
        val data = ByteArray(50_000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        Crypto.sealStream(key, ByteArrayInputStream(data), out, "path".toByteArray())
        val opened = Crypto.openStream(key, ByteArrayInputStream(out.toByteArray()), "path".toByteArray())
            .readBytes()
        assertArrayEquals(data, opened)
    }

    @Test
    fun recoveryKeyRoundTripAndChecksum() {
        val raw = RecoveryKey.generate()
        val text = RecoveryKey.encode(raw)
        assertTrue(text.contains("-"))
        assertArrayEquals(raw, RecoveryKey.decode(text))
        assertArrayEquals(raw, RecoveryKey.decode(text.lowercase().replace("-", " ")))
        val corrupted = text.toCharArray().also { it[0] = if (it[0] == '0') '1' else '0' }.concatToString()
        assertNull(RecoveryKey.decode(corrupted))
        assertNull(RecoveryKey.decode("not a key"))
    }

    @Test
    fun envelopeRejectsForeignBytes() {
        assertFalse(Crypto.isEnvelope(ByteArray(0)))
        assertFalse(Crypto.isEnvelope("PK\u0003\u0004 plain zip".toByteArray()))
    }

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected an exception")
        } catch (_: AEADBadTagException) {
        } catch (_: IllegalArgumentException) {
        } catch (_: Exception) {
        }
    }
}
