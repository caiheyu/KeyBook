package com.github.caiheyu.keybook.feature.lan

import com.github.caiheyu.keybook.core.crypto.CryptoBox
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.security.KeyStore
import java.security.SecureRandom
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class LanInfrastructureTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun certificateManagerReusesWithinFiveSanIpsAndEvictsOldest() {
        val dir = tempFolder.newFolder("lan")
        val bundleFile = File(dir, "tls_bundle.json")
        val manager = LanCertificateManager(
            storageFile = bundleFile,
            secretProtector = InMemorySecretProtector(),
            clock = { Instant.parse("2026-06-01T00:00:00Z") },
        )

        val cert1 = manager.ensureCertificateForIp("192.168.1.10")
        cert1.certificate.verify(cert1.certificate.publicKey)
        assertEquals(listOf("192.168.1.10"), cert1.sanIps)
        val certSanValues = cert1.certificate.subjectAlternativeNames
            .orEmpty()
            .mapNotNull { it.getOrNull(1) as? String }
        assertTrue("192.168.1.10" in certSanValues)
        assertTrue("127.0.0.1" in certSanValues)

        // Same IP reuses the exact same certificate (same fingerprint).
        val cert1Reuse = manager.ensureCertificateForIp("192.168.1.10")
        assertEquals(cert1.sha256Fingerprint, cert1Reuse.sha256Fingerprint)

        // Add up to 5 IPs and verify LRU eviction on the 6th.
        manager.ensureCertificateForIp("192.168.1.11")
        manager.ensureCertificateForIp("192.168.1.12")
        manager.ensureCertificateForIp("192.168.1.13")
        val cert5 = manager.ensureCertificateForIp("192.168.1.14")
        assertEquals(
            listOf("192.168.1.14", "192.168.1.13", "192.168.1.12", "192.168.1.11", "192.168.1.10"),
            cert5.sanIps,
        )
        // Reusing an existing SAN IP keeps the same certificate without re-signing.
        val reuseOld = manager.ensureCertificateForIp("192.168.1.11")
        assertEquals(cert5.sha256Fingerprint, reuseOld.sha256Fingerprint)
        assertEquals("192.168.1.11", reuseOld.sanIps.first())

        // Adding a 6th distinct IP evicts the least recently used (192.168.1.10).
        val cert6 = manager.ensureCertificateForIp("10.0.0.5")
        assertEquals(5, cert6.sanIps.size)
        assertTrue("10.0.0.5" in cert6.sanIps)
        assertTrue("192.168.1.10" !in cert6.sanIps)
        assertNotEquals(cert5.sha256Fingerprint, cert6.sha256Fingerprint)

        // Always a single file on disk (no leftover cert files).
        assertEquals(listOf("tls_bundle.json"), dir.list()?.toList())

        // Reset replaces certificate with fresh keypair.
        val reset = manager.resetCertificate("10.0.0.5")!!
        assertNotEquals(cert6.sha256Fingerprint, reset.sha256Fingerprint)
        assertEquals(listOf("10.0.0.5"), reset.sanIps)
    }

    @Test
    fun httpsServerHandlesTlsHandshakeAuthAndStaticAssets() {
        val bundleFile = File(tempFolder.newFolder("lan-srv"), "tls_bundle.json")
        val certManager = LanCertificateManager(
            storageFile = bundleFile,
            secretProtector = InMemorySecretProtector(),
            clock = { Instant.now() },
        )
        val tls = certManager.ensureCertificateForIp("127.0.0.1")
        val auth = LanAuthManager()
        val passcode = auth.startNewPasscode()
        val sseHub = LanSseHub()
        val staticAssets = LanStaticAssets(
            provider = object : WebAssetProvider {
                override fun open(relativePath: String): ByteArray? = when (relativePath) {
                    "index.html" -> "<html><body>KeyBook Web</body></html>".toByteArray()
                    else -> null
                }
            },
        )
        val router = LanApiRouter(
            authManager = auth,
            staticAssets = staticAssets,
            appVersion = "1.2",
            onAuthStateChanged = {},
            onSessionReplaced = { sseHub.closeSessionsOtherThan(it.ifEmpty { null }) },
            apiHandler = { req ->
                if (req.method == "GET" && req.path == "/api/ping-auth") {
                    LanHttpServer.jsonResponse(200, "OK", """{"pong":true}""")
                } else null
            },
        )

        val server = LanHttpServer(
            bindAddress = InetAddress.getByName("127.0.0.1"),
            preferredPort = 18443,
            sslContext = tls.sslContext,
            sseHub = sseHub,
            handler = router::handle,
        )
        val port = server.start()
        try {
            val client = buildTrustingClient(tls)

            // 1. Static HTML serves with strict CSP and security headers.
            client.newCall(Request.Builder().url("https://127.0.0.1:$port/").build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body!!.string().contains("KeyBook Web"))
                assertTrue(resp.header("Content-Security-Policy")!!.contains("default-src 'self'"))
                assertEquals("DENY", resp.header("X-Frame-Options"))
            }

            // 2. Public health endpoint succeeds over TLS.
            client.newCall(Request.Builder().url("https://127.0.0.1:$port/api/health").build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body!!.string().contains("\"status\":\"ok\""))
            }

            // 3. Protected endpoint rejects unauthenticated call.
            client.newCall(Request.Builder().url("https://127.0.0.1:$port/api/ping-auth").build()).execute().use { resp ->
                assertEquals(401, resp.code)
            }

            // 4. Login with valid passcode returns token and authorizes subsequent calls.
            val loginBody = """{"passcode":"$passcode"}""".toRequestBody("application/json".toMediaType())
            val token = client.newCall(
                Request.Builder().url("https://127.0.0.1:$port/api/auth/login").post(loginBody).build(),
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                val text = resp.body!!.string()
                Regex("\"token\":\"([^\"]+)\"").find(text)!!.groupValues[1]
            }

            client.newCall(
                Request.Builder()
                    .url("https://127.0.0.1:$port/api/ping-auth")
                    .header("Authorization", "Bearer $token")
                    .build(),
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("""{"pong":true}""", resp.body!!.string())
            }

            // 5. Path traversal attempt is blocked.
            client.newCall(Request.Builder().url("https://127.0.0.1:$port/..%2Fsecret").build()).execute().use { resp ->
                assertEquals(403, resp.code)
            }

            // 6. SSE stream delivers connected + vault_changed + session_revoked when replaced by a second login.
            val sseCall = client.newCall(
                Request.Builder().url("https://127.0.0.1:$port/api/events?token=$token").build(),
            )
            sseCall.execute().use { sseResp ->
                assertEquals(200, sseResp.code)
                assertTrue(sseResp.header("Content-Type")!!.contains("text/event-stream"))
                val reader = sseResp.body!!.charStream().buffered()
                val connectedLine = reader.readLine()
                assertEquals("event: connected", connectedLine)
                reader.readLine() // data line
                reader.readLine() // blank line

                sseHub.broadcast("vault_changed", """{"source":"PHONE"}""")
                assertEquals("event: vault_changed", reader.readLine())
                assertTrue(reader.readLine().contains("PHONE"))
                reader.readLine()

                // Second client logs in -> first session is revoked over SSE immediately.
                val loginBody2 = """{"passcode":"$passcode"}""".toRequestBody("application/json".toMediaType())
                client.newCall(
                    Request.Builder().url("https://127.0.0.1:$port/api/auth/login").post(loginBody2).build(),
                ).execute().use { secondResp ->
                    assertEquals(200, secondResp.code)
                }
                assertEquals("event: session_revoked", reader.readLine())
                assertTrue(reader.readLine().contains("replaced"))
            }

            // First token is now rejected with 401.
            client.newCall(
                Request.Builder()
                    .url("https://127.0.0.1:$port/api/ping-auth")
                    .header("Authorization", "Bearer $token")
                    .build(),
            ).execute().use { resp ->
                assertEquals(401, resp.code)
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun httpsServerBindsAdditionalLoopbackAddressAlongWithPrimary() {
        val bundleFile = File(tempFolder.newFolder("lan-dual"), "tls_bundle.json")
        val certManager = LanCertificateManager(
            storageFile = bundleFile,
            secretProtector = InMemorySecretProtector(),
            clock = { Instant.now() },
        )
        val primaryIp = "127.0.0.2"
        val tls = certManager.ensureCertificateForIp(primaryIp)
        val sseHub = LanSseHub()
        val server = LanHttpServer(
            bindAddress = InetAddress.getByName(primaryIp),
            additionalBindAddresses = listOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))),
            preferredPort = 18543,
            sslContext = tls.sslContext,
            sseHub = sseHub,
            handler = { LanHttpServer.jsonResponse(200, "OK", """{"ok":true}""") },
        )
        val port = server.start()
        try {
            val client = buildTrustingClient(tls)
            // Reachable on primary address
            client.newCall(Request.Builder().url("https://$primaryIp:$port/api/health").build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("""{"ok":true}""", resp.body!!.string())
            }
            // Also reachable on 127.0.0.1 (used by adb forward) with valid SAN
            client.newCall(Request.Builder().url("https://127.0.0.1:$port/api/health").build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("""{"ok":true}""", resp.body!!.string())
            }
        } finally {
            server.stop()
        }
    }

    private fun buildTrustingClient(tls: LanTlsMaterial): OkHttpClient {
        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("lan", tls.certificate)
        }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(ks)
        }
        val trustManager = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
        val clientSsl = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustManager), null)
        }
        return OkHttpClient.Builder()
            .sslSocketFactory(clientSsl.socketFactory, trustManager)
            .build()
    }

    private class InMemorySecretProtector : LocalSecretProtector {
        private val key = ByteArray(32).also(SecureRandom()::nextBytes)

        override fun encrypt(purpose: String, plaintext: ByteArray): CryptoBox {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
            cipher.updateAAD(purpose.toByteArray())
            return CryptoBox(cipher.iv.copyOf(), cipher.doFinal(plaintext))
        }

        override fun decrypt(purpose: String, box: CryptoBox): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, box.nonce))
            cipher.updateAAD(purpose.toByteArray())
            return cipher.doFinal(box.ciphertext)
        }
    }
}
