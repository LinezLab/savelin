package com.pinfold.app.laptop

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * Self-signed EC P-256 certificate generated with platform JCA + a minimal DER encoder.
 * BouncyCastle cannot be used reliably here: Android registers its own stripped "BC"
 * provider, and bundled org.bouncycastle classes get shadowed by it at runtime.
 */
object LaptopCert {
    private const val ALIAS = "sonil-lan"
    private const val PASSWORD = "sonil-lan"
    private const val VALID_MS = 365L * 24 * 60 * 60 * 1000
    private const val DIR = "laptop"

    data class Material(val keyStore: KeyStore, val sslContext: SSLContext, val fingerprint: String)

    fun material(context: Context, hostnames: List<String>, addresses: List<String>, regenerate: Boolean = false): Material {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val keyFile = File(dir, "key.pk8")
        val publicFile = File(dir, "key.pub")
        val certFile = File(dir, "cert.der")
        // The key pair is kept, but the certificate is always rebuilt: it must carry the current
        // addresses as subjectAltName entries, and older installs may hold a certificate from
        // a previous implementation that browsers refuse.
        val pair = if (!regenerate && keyFile.exists() && publicFile.exists()) {
            readKeyPair(readStored(keyFile), readStored(publicFile)).also {
                // Re-seal a key pair written before file encryption existed.
                resealIfPlaintext(keyFile)
                resealIfPlaintext(publicFile)
            }
        } else {
            generateKey().also {
                writeStored(keyFile, it.private.encoded)
                writeStored(publicFile, it.public.encoded)
            }
        }
        val cert = generateCert(pair, hostnames, addresses)
        certFile.writeBytes(cert.encoded)
        val key = readPrivateKey(readStored(keyFile))

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, PASSWORD.toCharArray())
        ks.setKeyEntry(ALIAS, key, PASSWORD.toCharArray(), arrayOf(cert))
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, PASSWORD.toCharArray())
        val ssl = SSLContext.getInstance("TLS")
        ssl.init(kmf.keyManagers, null, SecureRandom())
        return Material(ks, ssl, fingerprint(cert))
    }

    fun fingerprint(cert: X509Certificate): String =
        MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02X".format(it) }

    private fun generateKey(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(256, SecureRandom()) }.generateKeyPair()

    private fun generateCert(pair: KeyPair, hostnames: List<String>, addresses: List<String>): X509Certificate =
        readCertificate(buildCertificateDer(pair, hostnames.firstOrNull() ?: "savelin.local", addresses))

    /** Raw DER of a self-signed certificate; internal so the JVM tests can parse and verify it. */
    internal fun buildCertificateDer(pair: KeyPair, commonName: String, addresses: List<String> = emptyList()): ByteArray {
        val now = System.currentTimeMillis()
        val name = derName(commonName)
        val algId = derAlgorithmEcdsaSha256()
        val serial = BigInteger(64, SecureRandom()).abs().max(BigInteger.ONE)
        val tbs = derSequence(
            byteArrayOf(0xA0.toByte(), 0x03, 0x02, 0x01, 0x02), // [0] version v3
            derInteger(serial),
            algId,
            name,
            derValidity(now - 60_000, now + VALID_MS),
            name,
            pair.public.encoded, // SubjectPublicKeyInfo (already DER)
            derExtensions(derSubjectAltName(commonName, addresses)),
        )
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(pair.private)
            update(tbs)
            sign()
        }
        return derSequence(tbs, algId, derBitString(signature))
    }

    /** [3] extensions wrapper. */
    private fun derExtensions(extensions: ByteArray) = der(0xA3, extensions)

    /** SEQUENCE of Extension; subjectAltName OID 2.5.29.17 = 55 1D 11. */
    private fun derSubjectAltName(commonName: String, addresses: List<String>): ByteArray {
        val names = ArrayList<ByteArray>()
        names += der(0x82, commonName.toByteArray(Charsets.US_ASCII)) // dNSName
        addresses.mapNotNull { it.trim().takeIf { v -> v.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+")) } }
            .forEach { ip ->
                val octets = ip.split('.').map { it.toInt() }
                names += der(0x87, ByteArray(octets.size) { octets[it].toByte() }) // iPAddress
            }
        val generalNames = derSequence(names.fold(ByteArray(0)) { acc, n -> acc + n })
        val extension = derSequence(derOid(0x55, 0x1D, 0x11), der(0x04, generalNames))
        return derSequence(extension)
    }

    private fun readPrivateKey(bytes: ByteArray): java.security.PrivateKey =
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))

    private fun filesKey(): ByteArray? =
        if (com.pinfold.app.crypto.AtRest.isReady()) {
            com.pinfold.app.crypto.AtRest.subkey(com.pinfold.app.crypto.AtRest.Purpose.FILES)
        } else {
            null
        }

    private fun readStored(file: File): ByteArray =
        filesKey()?.let { com.pinfold.app.crypto.FileCipher.openFile(it, file) } ?: file.readBytes()

    private fun writeStored(file: File, bytes: ByteArray) {
        val key = filesKey()
        if (key == null) {
            com.pinfold.app.crypto.FileCipher.writeAtomically(file, bytes)
        } else {
            com.pinfold.app.crypto.FileCipher.writeAtomically(
                file,
                com.pinfold.app.crypto.FileCipher.sealBytes(
                    key,
                    bytes,
                    com.pinfold.app.crypto.FileCipher.aadFor(file),
                ),
            )
        }
    }

    private fun resealIfPlaintext(file: File) {
        val key = filesKey() ?: return
        if (!com.pinfold.app.crypto.FileCipher.isEncrypted(file)) {
            com.pinfold.app.crypto.FileCipher.sealFile(key, file)
        }
    }

    /** Rebuilds the key pair from the stored private key and public key. */
    private fun readKeyPair(privateBytes: ByteArray, publicBytes: ByteArray): KeyPair {
        val factory = KeyFactory.getInstance("EC")
        val private = factory.generatePrivate(PKCS8EncodedKeySpec(privateBytes))
        val public = factory.generatePublic(X509EncodedKeySpec(publicBytes))
        return KeyPair(public, private)
    }

    private fun readCertificate(bytes: ByteArray): X509Certificate =
        java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(bytes.inputStream()) as X509Certificate

    private fun derSequence(vararg parts: ByteArray) = der(0x30, parts.fold(ByteArray(0)) { acc, p -> acc + p })

    private fun derInteger(value: BigInteger) = der(0x02, value.toByteArray())

    private fun derBitString(bytes: ByteArray) = der(0x03, byteArrayOf(0) + bytes)

    private fun derOid(vararg bytes: Int) = der(0x06, ByteArray(bytes.size) { bytes[it].toByte() })

    private fun derUtf8(value: String) = der(0x0C, value.toByteArray(Charsets.UTF_8))

    private fun derUtcTime(epochMs: Long): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return der(0x17, fmt.format(Date(epochMs)).toByteArray(Charsets.US_ASCII))
    }

    private fun derName(commonName: String): ByteArray {
        val cnOid = derOid(0x55, 0x04, 0x03)
        val attribute = derSequence(cnOid, derUtf8(commonName))
        val rdn = der(0x31, attribute)
        return derSequence(rdn)
    }

    private fun derAlgorithmEcdsaSha256(): ByteArray =
        derSequence(derOid(0x2A, 0x86, 0x48, 0xCE, 0x3D, 0x04, 0x03, 0x02))

    private fun derValidity(notBefore: Long, notAfter: Long): ByteArray =
        derSequence(derUtcTime(notBefore), derUtcTime(notAfter))

    private fun der(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        if (len < 0x80) {
            out.write(len)
        } else {
            var n = len
            val bytes = ByteArrayOutputStream()
            while (n > 0) {
                bytes.write(n and 0xFF)
                n = n ushr 8
            }
            val arr = bytes.toByteArray().reversedArray()
            out.write(0x80 or arr.size)
            out.write(arr)
        }
        out.write(content)
        return out.toByteArray()
    }
}
