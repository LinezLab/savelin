package com.pinfold.app.laptop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

class LaptopCertDerTest {
    @Test
    fun buildsValidSelfSignedEcCertificate() {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val der = LaptopCert.buildCertificateDer(pair, "savelin.local", listOf("192.168.43.1"))
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(der.inputStream()) as X509Certificate

        cert.checkValidity()
        cert.verify(pair.public)
        assertEquals(pair.public, cert.publicKey)
        assertTrue(cert.subjectX500Principal.name.contains("CN=savelin.local"))
        assertTrue(cert.sigAlgName.contains("ECDSA", ignoreCase = true))
        // Browsers reject certificates without a subjectAltName, so it must be present.
        val names = (cert.subjectAlternativeNames ?: emptyList()).flatten().map { it.toString() }
        assertTrue("SAN missing: $names", names.any { it.contains("savelin.local") })
        assertTrue("SAN missing: $names", names.any { it.contains("192.168.43.1") })
    }
}
