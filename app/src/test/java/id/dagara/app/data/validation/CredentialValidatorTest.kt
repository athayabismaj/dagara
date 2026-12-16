package id.dagara.app.data.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialValidatorTest {

    @Test
    fun passwordRequiresBetween8And72Characters() {
        assertFalse(CredentialValidator.isValidPasswordLength(""))
        assertFalse(CredentialValidator.isValidPasswordLength("1234567"))
        assertTrue(CredentialValidator.isValidPasswordLength("12345678"))
        assertTrue(CredentialValidator.isValidPasswordLength("a".repeat(72)))
        assertFalse(CredentialValidator.isValidPasswordLength("a".repeat(73)))

        assertNotNull(CredentialValidator.validatePassword(""))
        assertNotNull(CredentialValidator.validatePassword("1234567"))
        assertNull(CredentialValidator.validatePassword("12345678"))
        assertNull(CredentialValidator.validatePassword("a".repeat(72)))
        assertNotNull(CredentialValidator.validatePassword("a".repeat(73)))
    }

    @Test
    fun pinRequires4To6NumericDigitsOnly() {
        assertFalse(CredentialValidator.isValidPin(""))
        assertFalse(CredentialValidator.isValidPin("123"))
        assertTrue(CredentialValidator.isValidPin("1234"))
        assertTrue(CredentialValidator.isValidPin("12345"))
        assertTrue(CredentialValidator.isValidPin("123456"))
        assertFalse(CredentialValidator.isValidPin("1234567"))
        assertFalse(CredentialValidator.isValidPin("12ab"))
        assertFalse(CredentialValidator.isValidPin("12ab56"))
        assertFalse(CredentialValidator.isValidPin("12 34"))

        assertNotNull(CredentialValidator.validatePin(""))
        assertNotNull(CredentialValidator.validatePin("123"))
        assertNull(CredentialValidator.validatePin("1234"))
        assertNull(CredentialValidator.validatePin("12345"))
        assertNull(CredentialValidator.validatePin("123456"))
        assertNotNull(CredentialValidator.validatePin("1234567"))
        assertNotNull(CredentialValidator.validatePin("12a4"))
    }

    @Test
    fun newPinEnforcesExactSixDigitsAndRejectsWeakPins() {
        assertFalse(CredentialValidator.isExactSixDigitPin("12345"))
        assertTrue(CredentialValidator.isExactSixDigitPin("246810"))
        assertFalse(CredentialValidator.isExactSixDigitPin("1234567"))

        assertTrue(CredentialValidator.isWeakPin("111111"))
        assertTrue(CredentialValidator.isWeakPin("000000"))
        assertTrue(CredentialValidator.isWeakPin("123456"))
        assertTrue(CredentialValidator.isWeakPin("012345"))
        assertTrue(CredentialValidator.isWeakPin("456789"))
        assertTrue(CredentialValidator.isWeakPin("654321"))
        assertTrue(CredentialValidator.isWeakPin("987654"))
        assertTrue(CredentialValidator.isWeakPin("543210"))
        assertFalse(CredentialValidator.isWeakPin("246810"))
        assertFalse(CredentialValidator.isWeakPin("135790"))

        assertNotNull(CredentialValidator.validateNewPin(""))
        assertNotNull(CredentialValidator.validateNewPin("1234"))
        assertEquals(CredentialValidator.WEAK_PIN_MESSAGE, CredentialValidator.validateNewPin("111111"))
        assertEquals(CredentialValidator.WEAK_PIN_MESSAGE, CredentialValidator.validateNewPin("123456"))
        assertEquals(CredentialValidator.WEAK_PIN_MESSAGE, CredentialValidator.validateNewPin("654321"))
        assertNull(CredentialValidator.validateNewPin("246810"))
    }
}
