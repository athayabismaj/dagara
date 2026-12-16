package id.dagara.app.ui.settings

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileValidationTest {
    @Test
    fun passwordRequiresOldDistinctMinimumAndConfirmation() {
        assertNotNull(validatePasswordChange("", "new-pass", "new-pass"))
        assertNotNull(validatePasswordChange("old-pass", "short", "short"))
        assertNotNull(validatePasswordChange("old-pass", "1234567", "1234567"))
        assertNotNull(validatePasswordChange("old-pass", "a".repeat(73), "a".repeat(73)))
        assertNotNull(validatePasswordChange("same-pass", "same-pass", "same-pass"))
        assertNotNull(validatePasswordChange("old-pass", "new-pass", "different"))
        assertNull(validatePasswordChange("old-pass", "new-pass", "new-pass"))
        assertNull(validatePasswordChange("old-pass", "a".repeat(72), "a".repeat(72)))
    }

    @Test
    fun pinChangeAllowsLegacyOldPinAndEnforcesSixNonWeakDigitsForNewPin() {
        assertNotNull(validatePinChange("12ab", "246810", "246810"))
        assertNotNull(validatePinChange("1234", "12345", "12345"))
        assertNotNull(validatePinChange("1234", "1234567", "1234567"))
        assertNotNull(validatePinChange("1234", "111111", "111111"))
        assertNotNull(validatePinChange("1234", "123456", "123456"))
        assertNotNull(validatePinChange("1234", "654321", "654321"))
        assertNotNull(validatePinChange("246810", "246810", "246810"))
        assertNotNull(validatePinChange("1234", "246810", "999999"))
        assertNull(validatePinChange("1234", "246810", "246810"))
        assertNull(validatePinChange("123456", "578902", "578902"))
    }

    @Test
    fun profileRequiresValidNameUsernameAndOptionalValidEmail() {
        assertNotNull(validateProfileForm("P", null))
        assertNotNull(validateProfileForm("Pemilik Toko", "email-tidak-valid"))
        assertNotNull(validateProfileForm("Pemilik Toko", "a".repeat(151)))
        assertNull(validateProfileForm("Pemilik Toko", null))
        assertNull(validateProfileForm("Pemilik Toko", "pemilik@tbterminal.id"))

        assertNotNull(validateProfileForm("Pemilik Toko", "ab", "pemilik@tbterminal.id"))
        assertNotNull(validateProfileForm("Pemilik Toko", "user spasi", "pemilik@tbterminal.id"))
        assertNull(validateProfileForm("Pemilik Toko", "owner.barokah", "pemilik@tbterminal.id"))
    }
}
