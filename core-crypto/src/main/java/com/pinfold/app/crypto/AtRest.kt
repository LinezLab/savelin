package com.pinfold.app.crypto

import android.content.Context
import java.io.File

/**
 * Process-wide access to the Keystore-wrapped master key. [init] must run once before any
 * encrypted store is opened (PinfoldApplication does it at startup).
 */
object AtRest {
    enum class Purpose(val info: String) {
        DB("sonil/db/v1"),
        FILES("sonil/files/v1"),
        SETTINGS("sonil/settings/v1"),
        WORK("sonil/work/v1"),
    }

    @Volatile private var master: ByteArray? = null
    @Volatile private var backupKey: ByteArray? = null
    @Volatile var lastError: String? = null
        private set
    private var vault: KeystoreVault? = null
    private lateinit var keyDir: File
    private val subkeys = HashMap<Purpose, ByteArray>()

    @Synchronized
    fun init(context: Context) {
        if (master != null) return
        try {
            keyDir = File(context.applicationContext.filesDir, "keys").apply { mkdirs() }
            val keystore = KeystoreVault()
            vault = keystore
            val masterFile = File(keyDir, "master.bin")
            val loaded = if (masterFile.exists()) {
                keystore.unwrap(masterFile.readBytes())
            } else {
                Crypto.randomBytes(32).also { masterFile.writeBytes(keystore.wrap(it)) }
            }
            synchronized(subkeys) { subkeys.clear() }
            master = loaded
            val backupFile = File(keyDir, "backup.bin")
            backupKey = if (backupFile.exists()) keystore.unwrap(backupFile.readBytes()) else null
            lastError = null
        } catch (t: Throwable) {
            // Fail open for the app shell: callers check isReady() and fall back rather than
            // crashing before the first screen.
            lastError = "${t.javaClass.simpleName}: ${t.message.orEmpty()}"
            master = null
        }
    }

    fun isReady(): Boolean = master != null

    fun subkey(purpose: Purpose): ByteArray {
        val root = master ?: error("AtRest.init() has not been called")
        return synchronized(subkeys) {
            subkeys.getOrPut(purpose) { Crypto.hkdf(root, purpose.info) }
        }
    }

    fun backupKey(): ByteArray? = backupKey?.copyOf()

    fun hasBackupKey(): Boolean = backupKey != null

    /** Returns the wrapped auto-backup key, creating and persisting it on first use. */
    fun ensureBackupKey(): ByteArray = synchronized(this) {
        backupKey?.copyOf() ?: RecoveryKey.generate().also { saveBackupKey(it) }
    }

    /** Persists the auto-backup key wrapped by the Keystore key and caches it. */
    fun saveBackupKey(key: ByteArray) {
        val keystore = vault ?: error("AtRest.init() has not been called")
        File(keyDir, "backup.bin").writeBytes(keystore.wrap(key))
        backupKey = key
    }
}
