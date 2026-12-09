package com.pinfold.app.crypto

import java.security.MessageDigest

/** Base32 (Crockford) recovery key: 32 random bytes plus a 4-byte checksum. */
object RecoveryKey {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val KEY_BYTES = 32
    private const val CHECK_BYTES = 4

    fun generate(): ByteArray = Crypto.randomBytes(KEY_BYTES)

    fun encode(key: ByteArray): String {
        require(key.size == KEY_BYTES) { "recovery key must be $KEY_BYTES bytes" }
        val payload = key + checksum(key)
        val text = base32Encode(payload)
        return text.chunked(4).joinToString("-")
    }

    /** Returns null when the text is malformed or the checksum does not match. */
    fun decode(text: String): ByteArray? {
        val clean = text.uppercase().filter { it.isLetterOrDigit() }
        val payload = base32Decode(clean) ?: return null
        if (payload.size < KEY_BYTES + CHECK_BYTES) return null
        val key = payload.copyOfRange(0, KEY_BYTES)
        val check = payload.copyOfRange(KEY_BYTES, KEY_BYTES + CHECK_BYTES)
        if (!MessageDigest.isEqual(check, checksum(key))) return null
        return key
    }

    private fun checksum(key: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(key).copyOf(CHECK_BYTES)

    private fun base32Encode(bytes: ByteArray): String {
        val out = StringBuilder()
        var buffer = 0L
        var bits = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toLong() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out.append(ALPHABET[((buffer shr bits) and 0x1F).toInt()])
            }
        }
        if (bits > 0) out.append(ALPHABET[((buffer shl (5 - bits)) and 0x1F).toInt()])
        return out.toString()
    }

    private fun base32Decode(text: String): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0L
        var bits = 0
        for (ch in text) {
            val value = when (ch) {
                '0', 'O' -> 0
                '1', 'I', 'L' -> 1
                else -> ALPHABET.indexOf(ch).takeIf { it >= 0 } ?: return null
            }
            buffer = (buffer shl 5) or value.toLong()
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write(((buffer shr bits) and 0xFF).toInt())
            }
        }
        return out.toByteArray()
    }
}
