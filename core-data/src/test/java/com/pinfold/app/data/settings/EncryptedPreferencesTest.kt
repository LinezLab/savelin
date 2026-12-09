package com.pinfold.app.data.settings

import androidx.datastore.core.DataStoreFactory
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EncryptedPreferencesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val key = ByteArray(32) { (it + 1).toByte() }

    @Test
    fun codecRoundTripsEverySupportedType() {
        val source = mutablePreferencesOf(
            booleanPreferencesKey("flag") to true,
            intPreferencesKey("count") to 7,
            floatPreferencesKey("ratio") to 0.25f,
            stringPreferencesKey("theme") to "DARK",
            stringSetPreferencesKey("tags") to setOf("a", "b"),
        )
        val decoded = PreferencesCodec.decode(PreferencesCodec.encode(source))
        assertEquals(source.asMap(), decoded.asMap())
    }

    @Test
    fun encryptedSerializerWritesAnEnvelopeAndReadsItBack() {
        runBlocking {
            val file = File(folder.newFolder("datastore"), "settings-enc.preferences_pb")
            val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            val store = DataStoreFactory.create(
                serializer = EncryptedPreferencesSerializer { key },
                scope = scope,
                produceFile = { file },
            )
            store.edit { it[stringPreferencesKey("language")] = "English" }
            assertEquals("English", store.data.first()[stringPreferencesKey("language")])
            val raw = file.readBytes()
            assertTrue(com.pinfold.app.crypto.Crypto.isEnvelope(raw))
            assertTrue(!String(raw, Charsets.ISO_8859_1).contains("English"))
        }
    }

    @Test
    fun legacyPlaintextStoreMigratesIntoSeparateEncryptedFile() {
        runBlocking {
            val dir = folder.newFolder("migrate")
            val legacyFile = File(dir, "settings.preferences_pb")
            val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            val legacy = PreferenceDataStoreFactory.create(scope = scope, produceFile = { legacyFile })
            legacy.edit {
                it[stringPreferencesKey("themeMode")] = "LIGHT"
                it[booleanPreferencesKey("notifications")] = false
            }
            assertTrue(legacyFile.exists())

            val encryptedFile = File(dir, "settings-enc.preferences_pb")
            val encrypted = DataStoreFactory.create(
                serializer = EncryptedPreferencesSerializer { key },
                scope = scope,
                produceFile = { encryptedFile },
            )
            val values = legacy.data.first()
            encrypted.edit { prefs ->
                values.asMap().forEach { (k, v) ->
                    @Suppress("UNCHECKED_CAST")
                    prefs.put(k as Preferences.Key<Any>, v)
                }
            }
            legacyFile.delete()

            val restored = encrypted.data.first()
            assertEquals("LIGHT", restored[stringPreferencesKey("themeMode")])
            assertEquals(false, restored[booleanPreferencesKey("notifications")])
            assertTrue(!legacyFile.exists())
        }
    }
}
