package com.pinfold.app.backup

import android.content.Context
import com.pinfold.app.crypto.AtRest
import com.pinfold.app.crypto.Crypto
import com.pinfold.app.crypto.FileCipher
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class DriveToken(val token: String, val expiresAt: Long)

/**
 * The short-lived Drive access token, sealed with the work subkey next to the master key. It is
 * never written to DataStore; expiry is tracked so opportunistic backups only run while valid.
 */
object DriveTokenStore {
    private const val AAD = "keys/drive-token.bin"
    private val json = Json { ignoreUnknownKeys = true }

    private fun file(context: Context) = File(context.filesDir, "keys/drive-token.bin")

    /** Returns false when secure storage is unavailable, so the UI does not claim a saved session. */
    fun save(context: Context, token: String, expiresAt: Long): Boolean {
        if (!AtRest.isReady()) return false
        return runCatching {
            val plain = json.encodeToString(DriveToken(token, expiresAt)).toByteArray(Charsets.UTF_8)
            FileCipher.writeAtomically(
                file(context),
                Crypto.seal(AtRest.subkey(AtRest.Purpose.WORK), plain, AAD.toByteArray(Charsets.UTF_8)),
            )
            true
        }.getOrDefault(false)
    }

    fun load(context: Context): DriveToken? = runCatching {
        val f = file(context)
        if (!f.exists() || !AtRest.isReady()) {
            null
        } else {
            val plain = Crypto.open(
                AtRest.subkey(AtRest.Purpose.WORK),
                f.readBytes(),
                AAD.toByteArray(Charsets.UTF_8),
            )
            json.decodeFromString<DriveToken>(String(plain, Charsets.UTF_8))
        }
    }.getOrNull()

    fun valid(context: Context): DriveToken? =
        load(context)?.takeIf { it.expiresAt > System.currentTimeMillis() }

    fun clear(context: Context) {
        file(context).delete()
    }
}
