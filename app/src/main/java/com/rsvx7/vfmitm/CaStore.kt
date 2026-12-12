package com.rsvx7.vfmitm

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

object CaStore {
    private lateinit var dir: File
    private lateinit var caKey: PrivateKey
    private lateinit var caCert: X509Certificate
    private val cache = ConcurrentHashMap<String, SSLContext>()

    fun init(d: File) {
        dir = d
        dir.mkdirs()
        val kf = File(dir, "ca.key")
        val cf = File(dir, "ca.crt")
        if (kf.exists() && cf.exists()) {
            caKey = KeyFactory.getInstance("RSA")
                .generatePrivate(PKCS8EncodedKeySpec(kf.readBytes()))
            caCert = readCert(cf)
        } else {
            val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            caKey = kp.private
            caCert = buildCa(kp)
            kf.writeBytes(caKey.encoded)
            cf.writeText(pem(caCert))
        }
    }

    fun caPem(): String = pem(caCert)

    private fun pem(c: X509Certificate): String {
        val b = android.util.Base64.encodeToString(c.encoded, android.util.Base64.NO_WRAP)
        return "-----BEGIN CERTIFICATE-----\n" +
                b.chunked(64).joinToString("\n") +
                "\n-----END CERTIFICATE-----\n"
    }

    private fun readCert(f: File): X509Certificate {
        val cf = java.security.cert.CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(f.inputStream()) as X509Certificate
    }

    private fun buildCa(kp: java.security.KeyPair): X509Certificate {
        val now = System.currentTimeMillis()
        val name = X500Name("CN=VfMitm Root CA, O=VfMitm, C=EG")
        val b = JcaX509v3CertificateBuilder(
            name, BigInteger.valueOf(now), Date(now - 86400000L),
            Date(now + 3650L * 86400000L), name, kp.public
        )
        b.addExtension(Extension.basicConstraints, true, BasicConstraints(true))
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(kp.private)
        return JcaX509CertificateConverter().getCertificate(b.build(signer))
    }

    fun context(host: String): SSLContext = cache.getOrPut(host) {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val now = System.currentTimeMillis()
        val name = X500Name("CN=$host")
        val b = JcaX509v3CertificateBuilder(
            X500Name(caCert.subjectX500Principal.name), BigInteger.valueOf(now),
            Date(now - 86400000L), Date(now + 400L * 86400000L), name, kp.public
        )
        b.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        b.addExtension(
            Extension.subjectAlternativeName, false,
            GeneralNames(GeneralName(GeneralName.dNSName, host))
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(caKey)
        val leaf = JcaX509CertificateConverter().getCertificate(b.build(signer))

        val ks = KeyStore.getInstance(KeyStore.getDefaultType())
        ks.load(null, null)
        ks.setKeyEntry("leaf", kp.private, "x".toCharArray(), arrayOf(leaf, caCert))
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, "x".toCharArray())
        SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
    }

    fun subjectHashOld(c: X509Certificate): String {
        val md = MessageDigest.getInstance("MD5")
        val rdns = org.bouncycastle.asn1.x500.X500Name(c.subjectX500Principal.name).getRDNs()
        for (rdn in rdns.reversedArray()) {
            for (atv in rdn.typesAndValues) {
                md.update(atv.type.id.toByteArray(Charsets.US_ASCII))
                md.update(atv.value.toASN1Primitive().encoded)
            }
        }
        val d = md.digest()
        val v = (d[0].toInt() and 0xff) or ((d[1].toInt() and 0xff) shl 8) or
                ((d[2].toInt() and 0xff) shl 16) or ((d[3].toInt() and 0xff) shl 24)
        return String.format("%08x", v)
    }
}