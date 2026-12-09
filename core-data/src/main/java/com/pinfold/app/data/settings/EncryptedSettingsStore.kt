package com.pinfold.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.pinfold.app.crypto.AtRest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Process-wide DataStore instances. The encrypted file has a new name so the legacy plaintext
 * file can be read once, copied over, and only then deleted (idempotent on every launch).
 */
object EncryptedSettingsStore {
    private const val NAME = "settings-enc"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile private var store: DataStore<Preferences>? = null
    @Volatile private var legacy: DataStore<Preferences>? = null

    fun file(context: Context): File =
        File(context.applicationContext.filesDir, "datastore/$NAME.preferences_pb")

    fun legacyFile(context: Context): File =
        File(context.applicationContext.filesDir, "datastore/settings.preferences_pb")

    fun get(context: Context): DataStore<Preferences> {
        store?.let { return it }
        return synchronized(this) {
            store ?: DataStoreFactory.create(
                serializer = EncryptedPreferencesSerializer { AtRest.subkey(AtRest.Purpose.SETTINGS) },
                scope = scope,
                produceFile = { file(context) },
            ).also { store = it }
        }
    }

    /** Plaintext fallback for the fail-safe shell when the Keystore key is unavailable. */
    fun legacyOnly(context: Context): DataStore<Preferences> {
        legacy?.let { return it }
        return synchronized(this) {
            legacy ?: PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { legacyFile(context) },
            ).also { legacy = it }
        }
    }

    /** Copies every legacy value into the encrypted store, then deletes the old file. */
    suspend fun migrateLegacy(context: Context) {
        val file = legacyFile(context)
        if (!file.exists()) return
        val old = legacyOnly(context)
        val values = old.data.first()
        if (values.asMap().isNotEmpty()) {
            get(context).edit { prefs ->
                values.asMap().forEach { (key, value) ->
                    @Suppress("UNCHECKED_CAST")
                    prefs.put(key as Preferences.Key<Any>, value)
                }
            }
        }
        file.delete()
    }
}
