package com.pinfold.app.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class PassphraseCryptoTest {
    private val passphrase = "correct horse battery staple".toCharArray()

    @Test
    fun bytesRoundTrip() {
        val plain = ByteArray(20_000) { (it % 241).toByte() }
        val envelope = PassphraseCrypto.seal(passphrase, plain)
        assertTrue(PassphraseCrypto.isEnvelope(envelope))
        assertTrue(PassphraseCrypto.isCompleteEnvelope(envelope))
        assertArrayEquals(plain, PassphraseCrypto.open(passphrase, envelope))
    }

    @Test
    fun wrongPassphraseFails() {
        val envelope = PassphraseCrypto.seal(passphrase, "backup".toByteArray())
        var failed = false
        try {
            PassphraseCrypto.open("wrong".toCharArray(), envelope)
        } catch (_: Exception) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun tamperedEnvelopeFails() {
        val envelope = PassphraseCrypto.seal(passphrase, "backup".toByteArray())
        envelope[envelope.lastIndex] = (envelope[envelope.lastIndex].toInt() xor 1).toByte()
        var failed = false
        try {
            PassphraseCrypto.open(passphrase, envelope)
        } catch (_: Exception) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun streamRoundTrip() {
        val plain = ByteArray(10_000) { (it % 199).toByte() }
        val out = ByteArrayOutputStream()
        PassphraseCrypto.sealOutput(passphrase, out).use { it.write(plain) }
        val opened = PassphraseCrypto.openInput(passphrase, ByteArrayInputStream(out.toByteArray())).readBytes()
        assertArrayEquals(plain, opened)
    }

    @Test
    fun plainZipIsNotAnEnvelope() {
        assertFalse(PassphraseCrypto.isEnvelope("PK\u0003\u0004".toByteArray()))
        assertFalse(PassphraseCrypto.isEnvelope(ByteArray(0)))
    }
}
