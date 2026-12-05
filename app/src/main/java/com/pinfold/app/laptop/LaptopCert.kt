package com.pinfold.app.laptop

import android.content.Context
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.ContentSigner
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

object LaptopCert {
    private const val ALIAS = "sonil-lan"
    private const val PASSWORD = "sonil-lan"
    private const val VALID_MS = 365L * 24 * 60 * 60 * 1000
    private const val DIR = "laptop"

    init {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
    }

    data class Material(val keyStore: KeyStore, val sslContext: SSLContext, val fingerprint: String)

    fun material(context: Context, hostnames: List<String>, addresses: List<String>, regenerate: Boolean = false): Material {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val keyFile = File(dir, "key.pk8")
        val certFile = File(dir, "cert.der")
        if (regenerate || !keyFile.exists() || !certFile.exists()) {
            val pair = generateKey()
            val cert = generateCert(pair, hostnames, addresses)
            keyFile.writeBytes(pair.private.encoded)
            certFile.writeBytes(cert.encoded)
        }
        val key = readPrivateKey(keyFile.readBytes())
        val cert = readCertificate(certFile.readBytes())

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
        KeyPairGenerator.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME).apply {
            initialize(256, SecureRandom())
        }.generateKeyPair()

    private fun generateCert(pair: KeyPair, hostnames: List<String>, addresses: List<String>): X509Certificate {
        val now = System.currentTimeMillis()
        val subject = X500Name("CN=${hostnames.firstOrNull() ?: "savelin.local"}")
        val builder = X509v3CertificateBuilder(
            subject,
            BigInteger(64, SecureRandom()).abs().add(BigInteger.ONE),
            Date(now - 60_000),
            Date(now + VALID_MS),
            subject,
            SubjectPublicKeyInfo.getInstance(pair.public.encoded),
        )
        // SANs are built via the generic extension helper below to avoid extra BC API surface.
        addSan(builder, hostnames + addresses)
        val signer: ContentSigner = JcaContentSignerBuilder("SHA256withECDSA")
            .setProvider(BouncyCastleProvider.PROVIDER_NAME)
            .build(pair.private)
        return JcaX509CertificateConverter().setProvider(BouncyCastleProvider.PROVIDER_NAME)
            .getCertificate(builder.build(signer))
    }

    private fun addSan(builder: X509v3CertificateBuilder, values: List<String>) {
        val names = values.distinct().filter { it.isNotBlank() }
        if (names.isEmpty()) return
        // org.bouncycastle.asn1.x509.GeneralNames accepts DNS and IP strings via GeneralName.
        val generalNames = org.bouncycastle.asn1.x509.GeneralNames(
            names.map { name ->
                val isIp = name.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))
                if (isIp) org.bouncycastle.asn1.x509.GeneralName(org.bouncycastle.asn1.x509.GeneralName.iPAddress, name)
                else org.bouncycastle.asn1.x509.GeneralName(org.bouncycastle.asn1.x509.GeneralName.dNSName, name)
            }.toTypedArray(),
        )
        builder.addExtension(org.bouncycastle.asn1.x509.Extension.subjectAlternativeName, false, generalNames)
    }

    private fun readPrivateKey(bytes: ByteArray): java.security.PrivateKey {
        val spec = java.security.spec.PKCS8EncodedKeySpec(bytes)
        return KeyFactory.getInstance("EC", BouncyCastleProvider.PROVIDER_NAME).generatePrivate(spec)
    }

    private fun readCertificate(bytes: ByteArray): X509Certificate =
        java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(bytes.inputStream()) as X509Certificate
}
