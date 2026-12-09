package com.pinfold.app.security

import android.content.Context
import com.pinfold.app.crypto.AtRest
import com.pinfold.app.crypto.FileCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * One-time in-place sealing of the media written before encryption existed. Readers accept
 * plaintext during the pass, writes are atomic, and the marker is only written when every file
 * succeeded, so a crash simply retries on the next launch.
 */
object MediaEncryptionMigration {
    private const val MARKER = "encryption.files.v1"
    private val ROOTS = listOf("images", "favicons", "laptop")

    fun ensureInBackground(context: Context) {
        if (!AtRest.isReady()) return
        CoroutineScope(Dispatchers.IO).launch { ensure(context.applicationContext) }
    }

    fun ensure(context: Context) {
        if (!AtRest.isReady()) return
        val marker = File(context.filesDir, MARKER)
        if (marker.exists()) return
        val key = AtRest.subkey(AtRest.Purpose.FILES)
        var failed = false
        ROOTS.forEach { root ->
            val dir = File(context.filesDir, root)
            if (!dir.isDirectory) return@forEach
            dir.walkTopDown()
                .filter { it.isFile && !it.name.endsWith(".tmp") }
                .forEach { file ->
                    val done = runCatching {
                        if (!FileCipher.isEncrypted(file)) FileCipher.sealFile(key, file)
                    }.isSuccess
                    if (!done) failed = true
                }
        }
        if (!failed) marker.writeText("1")
    }
}
