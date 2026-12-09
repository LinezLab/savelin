package com.pinfold.app.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Wraps small secrets with a non-exportable AES-GCM key in the Android Keystore. */
class KeystoreVault(private val alias: String = "sonil.master.v1") {
    private val keyStore: KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun key(): SecretKey {
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(false)
            .build()
        return try {
            generator.init(spec)
            generator.generateKey()
        } catch (_: StrongBoxUnavailableException) {
            generator.init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setUserAuthenticationRequired(false)
                    .build(),
            )
            generator.generateKey()
        }
    }

    fun wrap(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.doFinal(plain)
        return MAGIC + VERSION + cipher.iv + sealed
    }

    fun unwrap(blob: ByteArray): ByteArray {
        require(blob.size > MAGIC.size + 1 + IV_BYTES && blob.copyOf(MAGIC.size).contentEquals(MAGIC)) {
            "not a wrapped key"
        }
        require(blob[MAGIC.size] == VERSION) { "unsupported wrapped key version" }
        val iv = blob.copyOfRange(MAGIC.size + 1, MAGIC.size + 1 + IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        val offset = MAGIC.size + 1 + IV_BYTES
        return cipher.doFinal(blob, offset, blob.size - offset)
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        val MAGIC = "SNK1".toByteArray()
        const val VERSION: Byte = 1
        const val IV_BYTES = 12
    }
}
