package com.pinfold.app.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileCipherTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val key = ByteArray(32) { (it * 7).toByte() }

    @Test
    fun sealFileRoundTripsAndReportsEncrypted() {
        val file = folder.newFile("12.webp")
        val plain = ByteArray(4096) { (it % 253).toByte() }
        file.writeBytes(plain)

        FileCipher.sealFile(key, file)

        assertTrue(FileCipher.isEncrypted(file))
        assertArrayEquals(plain, FileCipher.openFile(key, file))
        assertFalse(file.readBytes().contentEquals(plain))
    }

    @Test
    fun openFileStillReadsLegacyPlaintext() {
        val file = folder.newFile("legacy.webp")
        val plain = "old plaintext image".toByteArray()
        file.writeBytes(plain)
        assertFalse(FileCipher.isEncrypted(file))
        assertArrayEquals(plain, FileCipher.openFile(key, file))
    }

    @Test
    fun tamperedFileFailsClosed() {
        val file = folder.newFile("13.webp")
        file.writeBytes("image bytes".toByteArray())
        FileCipher.sealFile(key, file)
        val tampered = file.readBytes().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }
        file.writeBytes(tampered)
        var failed = false
        try {
            FileCipher.openFile(key, file)
        } catch (_: Exception) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun aadBindsTheLogicalPath() {
        val dir = folder.newFolder("images")
        val file = File(dir, "1.webp")
        file.writeBytes("x".toByteArray())
        FileCipher.sealFile(key, file)
        var failed = false
        try {
            FileCipher.openFile(key, file, "favicons/1.webp")
        } catch (_: Exception) {
            failed = true
        }
        assertTrue(failed)
        assertEquals("images/1.webp", FileCipher.aadFor(file))
    }
}
