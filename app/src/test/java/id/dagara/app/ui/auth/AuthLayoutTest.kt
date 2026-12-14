package id.dagara.app.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthLayoutTest {
    @Test
    fun `phone uses compact auth layout and tablet uses wide layout`() {
        assertFalse(usesWideAuthLayout(411))
        assertTrue(usesWideAuthLayout(720))
        assertTrue(usesWideAuthLayout(1280))
    }

    @Test
    fun `pin submit requires exactly six digits and idle request`() {
        assertFalse(canSubmitPin("12345", false))
        assertTrue(canSubmitPin("123456", false))
        assertFalse(canSubmitPin("123456", true))
        assertFalse(canSubmitPin("12345a", false))
    }

    @Test
    fun `lockout countdown formats mm_ss for boundary and expired values`() {
        assertEquals("00:00", formatPinLockoutCountdown(0L))
        assertEquals("00:00", formatPinLockoutCountdown(-5L))
        assertEquals("00:26", formatPinLockoutCountdown(26L))
        assertEquals("00:59", formatPinLockoutCountdown(59L))
        assertEquals("01:00", formatPinLockoutCountdown(60L))
        assertEquals("05:00", formatPinLockoutCountdown(300L))
    }

    @Test
    fun `lockout progress total resolves nearest backoff tier cleanly`() {
        assertEquals(30L, resolveLockoutProgressTotalSeconds(26L, 26L))
        assertEquals(60L, resolveLockoutProgressTotalSeconds(45L, 45L))
        assertEquals(300L, resolveLockoutProgressTotalSeconds(120L, 120L))
        assertEquals(900L, resolveLockoutProgressTotalSeconds(600L, 600L))
        assertEquals(2400L, resolveLockoutProgressTotalSeconds(2400L, 2400L))
    }
}
