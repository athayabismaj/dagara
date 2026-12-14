package id.dagara.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePreferencesValidationTest {
    @Test
    fun acceptsSupportedPaperMoneyAndLockPresets() {
        val grouped = validateDevicePreferences("80mm", "1.000", "15", ownerBiometricUnlock = true)
        assertNull(grouped.error)
        assertEquals("80mm", grouped.preferences?.paperSize)
        assertEquals("1000", grouped.preferences?.cashTolerance)
        assertEquals(15, grouped.preferences?.autoLockMinutes)
        assertEquals(true, grouped.preferences?.ownerBiometricUnlock)

        val commaZero = validateDevicePreferences("58mm", "1000,00", "5", ownerBiometricUnlock = true)
        assertNull(commaZero.error)
        assertEquals("1000", commaZero.preferences?.cashTolerance)
        assertEquals(5, commaZero.preferences?.autoLockMinutes)
        assertTrue(commaZero.preferences?.ownerBiometricUnlock == true)

        val oneMinute = validateDevicePreferences("58mm", "0", "1")
        assertNull(oneMinute.error)
        assertEquals(1, oneMinute.preferences?.autoLockMinutes)

        val disabled = validateDevicePreferences("58mm", "0", "0", ownerBiometricUnlock = true)
        assertNull(disabled.error)
        assertEquals(0, disabled.preferences?.autoLockMinutes)
        assertFalse(disabled.preferences?.ownerBiometricUnlock ?: true)
    }

    @Test
    fun normalizeLegacyCashToleranceInput_roundsLegacyDecimalsHalfUp() {
        assertEquals("1001", normalizeLegacyCashToleranceInput("1000.50"))
        assertEquals("1250", normalizeLegacyCashToleranceInput("1250,49"))
        assertEquals("1000", normalizeLegacyCashToleranceInput("1.000"))
    }

    @Test
    fun rejectsUnsupportedPaperInvalidMoneyAndNonPresetLockDurations() {
        assertNotNull(validateDevicePreferences("A4", "0", "15").error)
        assertNotNull(validateDevicePreferences("58mm", "1000,50", "15").error)
        assertNotNull(validateDevicePreferences("58mm", "1000.50", "15").error)
        assertNotNull(validateDevicePreferences("58mm", "0", "30").error)
        assertNotNull(validateDevicePreferences("58mm", "0", "2").error)
        assertNotNull(validateDevicePreferences("58mm", "0", "-1").error)
        assertNotNull(validateDevicePreferences("58mm", "0", "121").error)
    }
}
