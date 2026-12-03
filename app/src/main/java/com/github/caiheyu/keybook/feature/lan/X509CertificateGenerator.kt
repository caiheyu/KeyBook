package com.github.caiheyu.keybook.feature.lan

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

internal data class GeneratedTlsCert(
    val keyPair: KeyPair,
    val certificate: X509Certificate,
    val certificateDer: ByteArray,
    val expiresAtEpochMillis: Long,
    val sha256Fingerprint: String,
)

internal object X509CertificateGenerator {
    private val random = SecureRandom()
    private val utcFormatter = DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'").withZone(ZoneOffset.UTC)
    private val generalizedFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss'Z'").withZone(ZoneOffset.UTC)

    private val OID_SHA256_WITH_ECDSA = intArrayOf(1, 2, 840, 10045, 4, 3, 2)
    private val OID_COMMON_NAME = intArrayOf(2, 5, 4, 3)
    private val OID_ORGANIZATION = intArrayOf(2, 5, 4, 10)
    private val OID_BASIC_CONSTRAINTS = intArrayOf(2, 5, 29, 19)
    private val OID_KEY_USAGE = intArrayOf(2, 5, 29, 15)
    private val OID_SUBJECT_ALT_NAME = intArrayOf(2, 5, 29, 17)
    private val OID_EXT_KEY_USAGE = intArrayOf(2, 5, 29, 37)
    private val OID_SERVER_AUTH = intArrayOf(1, 3, 6, 1, 5, 5, 7, 3, 1)

    fun generateSelfSigned(
        ipAddresses: List<String>,
        now: Instant = Instant.now(),
        validityDays: Long = 365L,
    ): GeneratedTlsCert {
        val uniqueIps = ipAddresses.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        require(uniqueIps.isNotEmpty()) { "至少需要一个局域网 IP 地址" }

        val keyPairGenerator = KeyPairGenerator.getInstance("EC")
        keyPairGenerator.initialize(ECGenParameterSpec("secp256r1"), random)
        val keyPair = keyPairGenerator.generateKeyPair()

        val notBefore = now.minus(1, ChronoUnit.DAYS)
        val notAfter = now.plus(validityDays, ChronoUnit.DAYS)

        val serialBytes = ByteArray(16).also(random::nextBytes)
        serialBytes[0] = (serialBytes[0].toInt() and 0x7F).toByte()
        if (serialBytes.all { it == 0.toByte() }) serialBytes[serialBytes.lastIndex] = 1
        val serial = BigInteger(1, serialBytes)

        val sigAlgId = derSequence(derOid(OID_SHA256_WITH_ECDSA))
        val name = derSequence(
            derSet(derSequence(derOid(OID_ORGANIZATION), derUtf8String("KeyBook Local"))),
            derSet(derSequence(derOid(OID_COMMON_NAME), derUtf8String("KeyBook LAN"))),
        )
        val validity = derSequence(derTime(notBefore), derTime(notAfter))
        val spki = keyPair.public.encoded

        val sanEntries = uniqueIps.map { ip ->
            val raw = InetAddress.getByName(ip).address
            derTag(0x87, raw) // [7] IMPLICIT OCTET STRING (iPAddress)
        }
        val extensions = derSequence(
            derExtension(OID_BASIC_CONSTRAINTS, critical = true, value = derSequence()),
            derExtension(OID_KEY_USAGE, critical = true, value = byteArrayOf(0x03, 0x02, 0x07, 0x80.toByte())),
            derExtension(OID_EXT_KEY_USAGE, critical = false, value = derSequence(derOid(OID_SERVER_AUTH))),
            derExtension(OID_SUBJECT_ALT_NAME, critical = false, value = derSequence(*sanEntries.toTypedArray())),
        )

        val tbs = derSequence(
            derTag(0xA0, derInteger(BigInteger.valueOf(2))), // version v3 (2)
            derInteger(serial),
            sigAlgId,
            name,
            validity,
            name,
            spki,
            derTag(0xA3, extensions),
        )

        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private, random)
        signer.update(tbs)
        val signature = signer.sign()

        val certDer = derSequence(
            tbs,
            sigAlgId,
            derBitString(signature),
        )

        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate

        return GeneratedTlsCert(
            keyPair = keyPair,
            certificate = cert,
            certificateDer = certDer,
            expiresAtEpochMillis = notAfter.toEpochMilli(),
            sha256Fingerprint = sha256Fingerprint(certDer),
        )
    }

    fun sha256Fingerprint(certDer: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(certDer)
            .joinToString(":") { "%02X".format(it) }

    fun shortFingerprint(fullFingerprint: String): String =
        fullFingerprint.split(":").take(8).chunked(2).joinToString(" ") { it.joinToString("") }

    private fun derExtension(oid: IntArray, critical: Boolean, value: ByteArray): ByteArray =
        if (critical) {
            derSequence(derOid(oid), byteArrayOf(0x01, 0x01, 0xFF.toByte()), derOctetString(value))
        } else {
            derSequence(derOid(oid), derOctetString(value))
        }

    private fun derSequence(vararg elements: ByteArray): ByteArray = derTag(0x30, concat(*elements))

    private fun derSet(vararg elements: ByteArray): ByteArray = derTag(0x31, concat(*elements))

    private fun derInteger(value: BigInteger): ByteArray = derTag(0x02, value.toByteArray())

    private fun derBitString(bytes: ByteArray): ByteArray {
        val out = ByteArray(bytes.size + 1)
        out[0] = 0
        System.arraycopy(bytes, 0, out, 1, bytes.size)
        return derTag(0x03, out)
    }

    private fun derOctetString(bytes: ByteArray): ByteArray = derTag(0x04, bytes)

    private fun derUtf8String(text: String): ByteArray = derTag(0x0C, text.toByteArray(Charsets.UTF_8))

    private fun derTime(instant: Instant): ByteArray {
        val year = instant.atZone(ZoneOffset.UTC).year
        return if (year in 1950..2049) {
            derTag(0x17, utcFormatter.format(instant).toByteArray(Charsets.US_ASCII))
        } else {
            derTag(0x18, generalizedFormatter.format(instant).toByteArray(Charsets.US_ASCII))
        }
    }

    private fun derOid(arcs: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val stack = IntArray(5)
            var count = 0
            stack[count++] = v and 0x7F
            v = v ushr 7
            while (v > 0) {
                stack[count++] = (v and 0x7F) or 0x80
                v = v ushr 7
            }
            for (j in count - 1 downTo 0) {
                out.write(stack[j])
            }
        }
        return derTag(0x06, out.toByteArray())
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val length = content.size
        when {
            length < 0x80 -> out.write(length)
            length <= 0xFF -> {
                out.write(0x81)
                out.write(length)
            }
            length <= 0xFFFF -> {
                out.write(0x82)
                out.write((length ushr 8) and 0xFF)
                out.write(length and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((length ushr 16) and 0xFF)
                out.write((length ushr 8) and 0xFF)
                out.write(length and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun concat(vararg chunks: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        chunks.forEach(out::write)
        return out.toByteArray()
    }
}
