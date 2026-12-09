package com.pinfold.app.network.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.pinfold.app.crypto.AtRest
import com.pinfold.app.crypto.FileCipher
import java.io.File

/**
 * Reads and writes the app's media files with the files subkey. Paths stay exactly as they were
 * (`images/12.webp`, `favicons/example.com.webp`); only the bytes inside are sealed. Reads accept
 * legacy plaintext files so an interrupted migration never loses an image.
 */
object EncryptedMedia {
    private fun key(): ByteArray? =
        if (AtRest.isReady()) AtRest.subkey(AtRest.Purpose.FILES) else null

    fun read(file: File): ByteArray? = runCatching {
        key()?.let { FileCipher.openFile(it, file) } ?: file.readBytes()
    }.getOrNull()

    fun readOrThrow(file: File): ByteArray =
        key()?.let { FileCipher.openFile(it, file) } ?: file.readBytes()

    fun write(file: File, bytes: ByteArray) {
        val key = key()
        if (key == null) {
            FileCipher.writeAtomically(file, bytes)
        } else {
            FileCipher.writeAtomically(file, FileCipher.sealBytes(key, bytes, FileCipher.aadFor(file)))
        }
    }

    fun decodeBitmap(file: File): Bitmap? =
        read(file)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
}
