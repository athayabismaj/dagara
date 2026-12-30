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
    fun `lockout countdown formats mm_ss for boundary and expired values`() {
        assertEquals("00:00", formatPinLockoutCountdown(0L))
        assertEquals("00:00", formatPinLockoutCountdown(-5L))
        assertEquals("00:26", formatPinLockoutCountdown(26L))
        assertEquals("00:59", formatPinLockoutCountdown(59L))
        assertEquals("01:00", formatPinLockoutCountdown(60L))
        assertEquals("05:00", formatPinLockoutCountdown(300L))
    }
}
