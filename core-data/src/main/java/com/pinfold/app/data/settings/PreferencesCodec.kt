package com.pinfold.app.data.settings

import androidx.datastore.core.Serializer
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.pinfold.app.crypto.Crypto
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

@Serializable
internal data class StoredPreference(val name: String, val type: String, val value: String)

@Serializable
internal data class StoredPreferences(val version: Int = 1, val entries: List<StoredPreference> = emptyList())

/** Stable typed encoding of a Preferences map so it can be sealed as one blob. */
internal object PreferencesCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(preferences: Preferences): ByteArray {
        val entries = preferences.asMap().map { (key, value) ->
            when (value) {
                is Boolean -> StoredPreference(key.name, "boolean", value.toString())
                is Int -> StoredPreference(key.name, "int", value.toString())
                is Long -> StoredPreference(key.name, "long", value.toString())
                is Float -> StoredPreference(key.name, "float", value.toString())
                is Double -> StoredPreference(key.name, "double", value.toString())
                is Set<*> -> StoredPreference(key.name, "string_set", json.encodeToString(value.map { it.toString() }))
                else -> StoredPreference(key.name, "string", value.toString())
            }
        }
        return json.encodeToString(StoredPreferences(entries = entries)).toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): Preferences {
        val stored = json.decodeFromString<StoredPreferences>(String(bytes, Charsets.UTF_8))
        val prefs = mutablePreferencesOf()
        for (entry in stored.entries) {
            when (entry.type) {
                "boolean" -> entry.value.toBooleanStrictOrNull()?.let { prefs[booleanPreferencesKey(entry.name)] = it }
                "int" -> entry.value.toIntOrNull()?.let { prefs[intPreferencesKey(entry.name)] = it }
                "long" -> entry.value.toLongOrNull()?.let { prefs[longPreferencesKey(entry.name)] = it }
                "float" -> entry.value.toFloatOrNull()?.let { prefs[floatPreferencesKey(entry.name)] = it }
                "double" -> entry.value.toDoubleOrNull()?.let { prefs[doublePreferencesKey(entry.name)] = it }
                "string_set" -> runCatching { json.decodeFromString<List<String>>(entry.value) }
                    .getOrNull()?.let { prefs[stringSetPreferencesKey(entry.name)] = it.toSet() }
                else -> prefs[stringPreferencesKey(entry.name)] = entry.value
            }
        }
        return prefs
    }
}

/**
 * DataStore serializer that seals the whole preferences blob with the settings subkey. It also
 * accepts a legacy plaintext blob on read, so a crash mid-migration can never strand settings;
 * the next write upgrades the file.
 */
class EncryptedPreferencesSerializer(
    private val keyProvider: () -> ByteArray,
) : Serializer<Preferences> {
    override val defaultValue: Preferences = emptyPreferences()

    override suspend fun readFrom(input: InputStream): Preferences {
        val bytes = input.readBytes()
        if (bytes.isEmpty()) return defaultValue
        val plain = if (Crypto.isEnvelope(bytes)) Crypto.open(keyProvider(), bytes) else bytes
        return PreferencesCodec.decode(plain)
    }

    override suspend fun writeTo(t: Preferences, output: OutputStream) {
        output.write(Crypto.seal(keyProvider(), PreferencesCodec.encode(t)))
    }
}
