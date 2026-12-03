package com.github.caiheyu.keybook.feature.lan

import android.content.Context
import com.github.caiheyu.keybook.core.crypto.CryptoBox
import com.github.caiheyu.keybook.core.crypto.VaultCrypto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.File
import java.security.KeyFactory
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

internal interface LocalSecretProtector {
    fun encrypt(purpose: String, plaintext: ByteArray): CryptoBox
    fun decrypt(purpose: String, box: CryptoBox): ByteArray
}

internal data class LanTlsMaterial(
    val sslContext: SSLContext,
    val certificate: X509Certificate,
    val sha256Fingerprint: String,
    val shortFingerprint: String,
    val sanIps: List<String>,
    val expiresAtEpochMillis: Long,
)

internal data class LanCertSummary(
    val shortFingerprint: String,
    val sanIps: List<String>,
    val expiresAtEpochMillis: Long,
)

@Serializable
private data class StoredTlsBundle(
    val version: Int = LanCertificateManager.CURRENT_BUNDLE_VERSION,
    val sanIps: List<String>,
    val expiresAtEpochMillis: Long,
    val certDerBase64: String,
    val keyNonceBase64: String,
    val keyCiphertextBase64: String,
)

@Singleton
class LanCertificateManager internal constructor(
    private val storageFile: File,
    private val secretProtector: LocalSecretProtector,
    private val clock: () -> Instant,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        vaultCrypto: VaultCrypto,
    ) : this(
        storageFile = File(File(context.filesDir, "lan"), "tls_bundle.json"),
        secretProtector = object : LocalSecretProtector {
            override fun encrypt(purpose: String, plaintext: ByteArray): CryptoBox =
                vaultCrypto.encryptLocalSecret(purpose, plaintext)

            override fun decrypt(purpose: String, box: CryptoBox): ByteArray =
                vaultCrypto.decryptLocalSecret(purpose, box)
        },
        clock = { Instant.now() },
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    internal fun ensureCertificateForIp(ip: String): LanTlsMaterial {
        val normalizedIp = ip.trim()
        require(normalizedIp.isNotEmpty()) { "无效的局域网 IP" }
        val now = clock()
        val renewThreshold = now.plus(RENEW_BEFORE_DAYS, ChronoUnit.DAYS).toEpochMilli()

        val existing = readBundleOrNull()
        if (existing != null &&
            existing.version == CURRENT_BUNDLE_VERSION &&
            existing.expiresAtEpochMillis > renewThreshold &&
            normalizedIp in existing.sanIps
        ) {
            val loaded = runCatching { loadMaterial(existing) }.getOrNull()
            if (loaded != null) {
                val reordered = buildLruIps(normalizedIp, existing.sanIps)
                if (reordered != existing.sanIps) {
                    writeBundle(existing.copy(sanIps = reordered))
                }
                return loaded.copy(sanIps = reordered)
            }
        }

        val updatedIps = buildLruIps(normalizedIp, existing?.sanIps.orEmpty())
        return generateAndPersist(updatedIps, now)
    }

    @Synchronized
    internal fun currentSummary(): LanCertSummary? {
        val bundle = readBundleOrNull() ?: return null
        val certDer = runCatching { Base64.getDecoder().decode(bundle.certDerBase64) }.getOrNull() ?: return null
        val fullFp = X509CertificateGenerator.sha256Fingerprint(certDer)
        return LanCertSummary(
            shortFingerprint = X509CertificateGenerator.shortFingerprint(fullFp),
            sanIps = bundle.sanIps,
            expiresAtEpochMillis = bundle.expiresAtEpochMillis,
        )
    }

    @Synchronized
    internal fun resetCertificate(currentIp: String?): LanTlsMaterial? {
        if (storageFile.exists()) {
            storageFile.delete()
        }
        val ip = currentIp?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return generateAndPersist(listOf(ip), clock())
    }

    private fun generateAndPersist(sanIps: List<String>, now: Instant): LanTlsMaterial {
        val certSanIps = (sanIps + LOOPBACK_IP).distinct()
        val generated = X509CertificateGenerator.generateSelfSigned(
            ipAddresses = certSanIps,
            now = now,
            validityDays = CERT_VALIDITY_DAYS,
        )
        val pkcs8 = generated.keyPair.private.encoded
        val encryptedKey = try {
            secretProtector.encrypt(SECRET_PURPOSE, pkcs8)
        } finally {
            pkcs8.fill(0)
        }
        val encoder = Base64.getEncoder()
        val bundle = StoredTlsBundle(
            sanIps = sanIps,
            expiresAtEpochMillis = generated.expiresAtEpochMillis,
            certDerBase64 = encoder.encodeToString(generated.certificateDer),
            keyNonceBase64 = encoder.encodeToString(encryptedKey.nonce),
            keyCiphertextBase64 = encoder.encodeToString(encryptedKey.ciphertext),
        )
        writeBundle(bundle)
        return buildMaterial(
            privateKey = generated.keyPair.private,
            certificate = generated.certificate,
            fingerprint = generated.sha256Fingerprint,
            sanIps = sanIps,
            expiresAtEpochMillis = generated.expiresAtEpochMillis,
        )
    }

    private fun loadMaterial(bundle: StoredTlsBundle): LanTlsMaterial {
        val decoder = Base64.getDecoder()
        val certDer = decoder.decode(bundle.certDerBase64)
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
        val pkcs8 = secretProtector.decrypt(
            SECRET_PURPOSE,
            CryptoBox(
                nonce = decoder.decode(bundle.keyNonceBase64),
                ciphertext = decoder.decode(bundle.keyCiphertextBase64),
            ),
        )
        val privateKey = try {
            KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
        } finally {
            pkcs8.fill(0)
        }
        val fullFp = X509CertificateGenerator.sha256Fingerprint(certDer)
        return buildMaterial(
            privateKey = privateKey,
            certificate = cert,
            fingerprint = fullFp,
            sanIps = bundle.sanIps,
            expiresAtEpochMillis = bundle.expiresAtEpochMillis,
        )
    }

    private fun buildMaterial(
        privateKey: PrivateKey,
        certificate: X509Certificate,
        fingerprint: String,
        sanIps: List<String>,
        expiresAtEpochMillis: Long,
    ): LanTlsMaterial {
        val password = CharArray(0)
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setKeyEntry("keybook-lan", privateKey, password, arrayOf(certificate))
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore, password)
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, null)
        }
        return LanTlsMaterial(
            sslContext = sslContext,
            certificate = certificate,
            sha256Fingerprint = fingerprint,
            shortFingerprint = X509CertificateGenerator.shortFingerprint(fingerprint),
            sanIps = sanIps,
            expiresAtEpochMillis = expiresAtEpochMillis,
        )
    }

    private fun readBundleOrNull(): StoredTlsBundle? {
        if (!storageFile.exists()) return null
        return runCatching {
            json.decodeFromString<StoredTlsBundle>(storageFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    private fun writeBundle(bundle: StoredTlsBundle) {
        storageFile.parentFile?.mkdirs()
        val temp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        temp.writeText(json.encodeToString(bundle), Charsets.UTF_8)
        if (!temp.renameTo(storageFile)) {
            storageFile.writeText(json.encodeToString(bundle), Charsets.UTF_8)
            temp.delete()
        }
    }

    companion object {
        const val MAX_SAN_IPS = 5
        internal const val CURRENT_BUNDLE_VERSION = 2
        private const val LOOPBACK_IP = "127.0.0.1"
        private const val CERT_VALIDITY_DAYS = 365L
        private const val RENEW_BEFORE_DAYS = 30L
        private const val SECRET_PURPOSE = "lan-tls-private-key-v1"

        internal fun buildLruIps(currentIp: String, existing: List<String>): List<String> =
            (listOf(currentIp) + existing.filter { it != currentIp }).take(MAX_SAN_IPS)
    }
}
