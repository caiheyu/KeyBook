package com.github.caiheyu.keybook.feature.lan

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

data class LanConnectedClient(
    val sessionId: String,
    val remoteIp: String,
    val userAgent: String,
    val connectedAtMillis: Long,
    val lastActiveAtMillis: Long,
)

sealed interface LanLoginResult {
    data class Success(val token: String, val client: LanConnectedClient) : LanLoginResult
    data class InvalidPasscode(val remainingAttempts: Int) : LanLoginResult
    data class LockedAndRotated(val newPasscode: String) : LanLoginResult
    data object NotReady : LanLoginResult
}

internal class LanAuthManager(
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val random: SecureRandom = SecureRandom(),
) {
    private var rawPasscode: String? = null
    private var failedAttempts: Int = 0
    private var activeToken: String? = null
    private var activeClient: LanConnectedClient? = null

    @Synchronized
    fun startNewPasscode(): String {
        failedAttempts = 0
        val raw = generateRawPasscode()
        rawPasscode = raw
        return formatPasscode(raw)
    }

    @Synchronized
    fun currentPasscode(): String? = rawPasscode?.let(::formatPasscode)

    @Synchronized
    fun currentClient(): LanConnectedClient? = activeClient

    @Synchronized
    fun login(input: String, remoteIp: String, userAgent: String): LanLoginResult {
        val expected = rawPasscode ?: return LanLoginResult.NotReady
        val normalized = normalizeInput(input)
        val matched = normalized.length == PASSCODE_LENGTH && constantTimeEquals(expected, normalized)
        if (!matched) {
            failedAttempts += 1
            return if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                failedAttempts = 0
                val rotated = generateRawPasscode()
                rawPasscode = rotated
                LanLoginResult.LockedAndRotated(formatPasscode(rotated))
            } else {
                LanLoginResult.InvalidPasscode(MAX_FAILED_ATTEMPTS - failedAttempts)
            }
        }
        failedAttempts = 0
        val token = generateSessionToken()
        val now = nowMillis()
        val client = LanConnectedClient(
            sessionId = token.take(12),
            remoteIp = remoteIp.ifBlank { "未知设备" },
            userAgent = simplifyUserAgent(userAgent),
            connectedAtMillis = now,
            lastActiveAtMillis = now,
        )
        // Single active session: new login immediately revokes any previous session.
        activeToken = token
        activeClient = client
        return LanLoginResult.Success(token, client)
    }

    @Synchronized
    fun validateToken(token: String?): Boolean {
        val expected = activeToken ?: return false
        if (token.isNullOrEmpty()) return false
        val valid = constantTimeEquals(expected, token)
        if (valid) {
            activeClient = activeClient?.copy(lastActiveAtMillis = nowMillis())
        }
        return valid
    }

    @Synchronized
    fun logout(token: String?): Boolean {
        val expected = activeToken ?: return false
        if (token.isNullOrEmpty() || !constantTimeEquals(expected, token)) return false
        activeToken = null
        activeClient = null
        return true
    }

    @Synchronized
    fun kickActiveSession(): Boolean {
        val had = activeToken != null
        activeToken = null
        activeClient = null
        return had
    }

    @Synchronized
    fun resetAll() {
        rawPasscode = null
        failedAttempts = 0
        activeToken = null
        activeClient = null
    }

    private fun generateRawPasscode(): String = buildString(PASSCODE_LENGTH) {
        repeat(PASSCODE_LENGTH) {
            append(ALPHABET[random.nextInt(ALPHABET.length)])
        }
    }

    private fun generateSessionToken(): String {
        val bytes = ByteArray(32).also(random::nextBytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun normalizeInput(input: String): String =
        input.uppercase(Locale.ROOT).filter { it != '-' && !it.isWhitespace() }

    private fun formatPasscode(raw: String): String =
        if (raw.length == 8) "${raw.substring(0, 4)}-${raw.substring(4)}" else raw

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    private fun simplifyUserAgent(ua: String): String {
        val lower = ua.lowercase(Locale.ROOT)
        val browser = when {
            "edg/" in lower -> "Edge"
            "firefox/" in lower -> "Firefox"
            "chrome/" in lower && "edg/" !in lower -> "Chrome"
            "safari/" in lower && "chrome/" !in lower -> "Safari"
            else -> "浏览器"
        }
        val os = when {
            "windows" in lower -> "Windows"
            "mac os" in lower || "macintosh" in lower -> "macOS"
            "linux" in lower && "android" !in lower -> "Linux"
            "android" in lower -> "Android"
            "iphone" in lower || "ipad" in lower -> "iOS"
            else -> ""
        }
        return if (os.isNotEmpty()) "$browser · $os" else browser
    }

    companion object {
        const val PASSCODE_LENGTH = 8
        const val MAX_FAILED_ATTEMPTS = 5
        // Unambiguous Crockford-like 32-character alphabet (no 0/O/1/I).
        private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }
}
