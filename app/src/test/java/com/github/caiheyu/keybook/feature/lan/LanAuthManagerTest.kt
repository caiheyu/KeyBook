package com.github.caiheyu.keybook.feature.lan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanAuthManagerTest {
    @Test
    fun passcodeUsesUnambiguousEightCharFormatAndAllowsFlexibleInput() {
        val auth = LanAuthManager()
        val code = auth.startNewPasscode()
        assertEquals(9, code.length)
        assertEquals('-', code[4])
        val stripped = code.replace("-", "")
        assertEquals(8, stripped.length)
        assertFalse(stripped.any { it in setOf('0', 'O', '1', 'I') })

        val result = auth.login(" ${stripped.lowercase()} ", "192.168.1.50", "Mozilla/5.0 Chrome/130.0")
        assertTrue(result is LanLoginResult.Success)
    }

    @Test
    fun fiveFailedAttemptsRotatePasscodeAndInvalidateOldOne() {
        val auth = LanAuthManager()
        val initial = auth.startNewPasscode()

        for (attempt in 1..4) {
            val result = auth.login("WRONG123", "192.168.1.99", "Chrome")
            assertTrue(result is LanLoginResult.InvalidPasscode)
            assertEquals(5 - attempt, (result as LanLoginResult.InvalidPasscode).remainingAttempts)
        }

        val fifth = auth.login("WRONG123", "192.168.1.99", "Chrome")
        assertTrue(fifth is LanLoginResult.LockedAndRotated)
        val rotated = (fifth as LanLoginResult.LockedAndRotated).newPasscode
        assertNotEquals(initial, rotated)
        assertEquals(rotated, auth.currentPasscode())

        assertTrue(auth.login(initial, "192.168.1.99", "Chrome") is LanLoginResult.InvalidPasscode)
        assertTrue(auth.login(rotated, "192.168.1.99", "Chrome") is LanLoginResult.Success)
    }

    @Test
    fun singleSessionRevokesPreviousClientOnNewLogin() {
        val auth = LanAuthManager()
        val code = auth.startNewPasscode()

        val first = auth.login(code, "192.168.1.10", "Mozilla/5.0 (Windows NT 10.0) Chrome/130.0") as LanLoginResult.Success
        assertTrue(auth.validateToken(first.token))
        assertEquals("192.168.1.10", auth.currentClient()?.remoteIp)

        val second = auth.login(code, "192.168.1.20", "Mozilla/5.0 (Macintosh) Safari/605.1") as LanLoginResult.Success
        assertFalse(auth.validateToken(first.token))
        assertTrue(auth.validateToken(second.token))
        assertEquals("192.168.1.20", auth.currentClient()?.remoteIp)

        assertTrue(auth.kickActiveSession())
        assertFalse(auth.validateToken(second.token))
        assertNull(auth.currentClient())
    }

    @Test
    fun resetAllClearsPasscodeAndSession() {
        val auth = LanAuthManager()
        val code = auth.startNewPasscode()
        val login = auth.login(code, "192.168.1.10", "Firefox") as LanLoginResult.Success
        assertNotNull(auth.currentPasscode())
        assertTrue(auth.validateToken(login.token))

        auth.resetAll()
        assertNull(auth.currentPasscode())
        assertFalse(auth.validateToken(login.token))
        assertTrue(auth.login(code, "192.168.1.10", "Firefox") is LanLoginResult.NotReady)
    }
}
