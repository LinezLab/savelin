package com.pinfold.app.crypto

import java.io.File

/**
 * AES-GCM at rest for the small files the app keeps next to its database (images, favicons,
 * blur previews, the laptop TLS key). The encrypted envelope is self-describing, so a reader
 * also accepts a plaintext file written before encryption was enabled: that keeps the one-time
 * migration and legacy imports safe without changing any stored path or file name.
 */
object FileCipher {
    /** AAD binds a file to its logical location; the path on disk never changes. */
    fun aadFor(file: File): String {
        val parent = file.parentFile?.name.orEmpty()
        return if (parent.isEmpty()) file.name else "$parent/${file.name}"
    }

    fun sealBytes(key: ByteArray, plaintext: ByteArray, aad: String): ByteArray =
        Crypto.seal(key, plaintext, aad.toByteArray(Charsets.UTF_8))

    /** Returns [stored] unchanged when it is not an envelope (legacy plaintext file). */
    fun openBytes(key: ByteArray, stored: ByteArray, aad: String): ByteArray =
        if (Crypto.isEnvelope(stored)) Crypto.open(key, stored, aad.toByteArray(Charsets.UTF_8)) else stored

    fun isEncrypted(file: File): Boolean = file.isFile && runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(5)
            var read = 0
            while (read < header.size) {
                val n = input.read(header, read, header.size - read)
                if (n < 0) break
                read += n
            }
            read == header.size && String(header, 0, 4) == "SNL1" && header[4] == 1.toByte()
        }
    }.getOrDefault(false)

    /** Atomic in-place seal: write a sibling temp file, fsync, then rename over the original. */
    fun sealFile(key: ByteArray, file: File, aad: String = aadFor(file)) {
        val sealed = sealBytes(key, file.readBytes(), aad)
        writeAtomically(file, sealed)
    }

    fun openFile(key: ByteArray, file: File, aad: String = aadFor(file)): ByteArray =
        openBytes(key, file.readBytes(), aad)

    fun writeAtomically(file: File, bytes: ByteArray) {
        val parent = file.parentFile ?: file.absoluteFile.parentFile
            ?: error("File has no parent directory")
        parent.mkdirs()
        // A unique temp name lets migration and a concurrent store write the same file safely.
        val temp = File(parent, file.name + ".tmp." + java.util.UUID.randomUUID().toString().take(8))
        try {
            java.io.FileOutputStream(temp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            if (!temp.renameTo(file)) {
                file.delete()
                if (!temp.renameTo(file)) error("Could not replace ${file.name}")
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }
}
