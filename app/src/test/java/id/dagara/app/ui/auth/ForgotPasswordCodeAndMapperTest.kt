package id.dagara.app.ui.auth

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.ui.auth.components.OtpCodeLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForgotPasswordCodeAndMapperTest {

    @Test
    fun otpSingleDigitTypingAdvancesAndAutoSubmitsOnSixthDigit() {
        var digits = OtpCodeLogic.emptyDigits()
        for (i in 0..4) {
            val res = OtpCodeLogic.applyInput(digits, i, (i + 1).toString())
            digits = res.digits
            assertEquals(i + 1, res.nextFocusIndex)
            assertFalse(res.shouldAutoSubmit)
        }
        val last = OtpCodeLogic.applyInput(digits, 5, "6")
        assertEquals(listOf("1", "2", "3", "4", "5", "6"), last.digits)
        assertEquals(5, last.nextFocusIndex)
        assertTrue(last.shouldAutoSubmit)
    }

    @Test
    fun otpTypingOverFilledBoxReplacesExistingDigit() {
        val current = listOf("1", "2", "", "", "", "")
        val res = OtpCodeLogic.applyInput(current, 0, "19")
        assertEquals(listOf("9", "2", "", "", "", ""), res.digits)
        assertEquals(1, res.nextFocusIndex)
        assertFalse(res.shouldAutoSubmit)
    }

    @Test
    fun otpPasteSixDigitsFillsAllBoxesAndTriggersAutoSubmit() {
        val res = OtpCodeLogic.applyPaste(
            currentDigits = listOf("9", "", "", "", "", ""),
            index = 2,
            clipboardText = "Kode OTP: 48-29-16",
        )
        assertEquals(listOf("4", "8", "2", "9", "1", "6"), res.digits)
        assertEquals(5, res.nextFocusIndex)
        assertTrue(res.shouldAutoSubmit)
    }

    @Test
    fun otpInputSixDigitsOverFilledBoxDropsOldDigitAndFillsSix() {
        val res = OtpCodeLogic.applyInput(
            currentDigits = listOf("9", "", "", "", "", ""),
            index = 0,
            rawInput = "9482916",
        )
        assertEquals(listOf("4", "8", "2", "9", "1", "6"), res.digits)
        assertTrue(res.shouldAutoSubmit)
    }

    @Test
    fun otpPastePartialDigitsFillsSequentiallyFromIndex() {
        val res = OtpCodeLogic.applyPaste(
            currentDigits = listOf("4", "", "", "", "", ""),
            index = 1,
            clipboardText = "82",
        )
        assertEquals(listOf("4", "8", "2", "", "", ""), res.digits)
        assertEquals(3, res.nextFocusIndex)
        assertFalse(res.shouldAutoSubmit)
    }

    @Test
    fun otpNonDigitInputIsIgnored() {
        val initial = listOf("4", "", "", "", "", "")
        val res = OtpCodeLogic.applyInput(initial, 1, "abc")
        assertEquals(initial, res.digits)
        assertEquals(1, res.nextFocusIndex)
        assertFalse(res.shouldAutoSubmit)
    }

    @Test
    fun otpBackspaceOnEmptyBoxMovesBackAndClearsPreviousBox() {
        val current = listOf("4", "8", "", "", "", "")
        val res = OtpCodeLogic.applyBackspace(current, 2)
        assertEquals(listOf("4", "", "", "", "", ""), res.digits)
        assertEquals(1, res.nextFocusIndex)
        assertFalse(res.shouldAutoSubmit)

        val atZero = OtpCodeLogic.applyBackspace(listOf("", "8", "", "", "", ""), 0)
        assertEquals(0, atZero.nextFocusIndex)
    }

    @Test
    fun otpArrowNavigationStaysWithinBounds() {
        assertEquals(0, OtpCodeLogic.arrowLeft(0))
        assertEquals(2, OtpCodeLogic.arrowLeft(3))
        assertEquals(4, OtpCodeLogic.arrowRight(3))
        assertEquals(5, OtpCodeLogic.arrowRight(5))
    }

    @Test
    fun passwordValidationFollowsBackend8To72RuleWithoutRequiringDigits() {
        assertEquals(
            ForgotPasswordValidatorAndErrorMapper.ERROR_REQUIRED,
            ForgotPasswordValidatorAndErrorMapper.validateNewPasswords("", "").newPasswordError,
        )
        assertEquals(
            ForgotPasswordValidatorAndErrorMapper.ERROR_PASSWORD_MIN,
            ForgotPasswordValidatorAndErrorMapper.validateNewPasswords("abc123", "abc123").newPasswordError,
        )
        assertEquals(
            ForgotPasswordValidatorAndErrorMapper.ERROR_PASSWORD_MAX,
            ForgotPasswordValidatorAndErrorMapper.validateNewPasswords("a".repeat(73), "a".repeat(73)).newPasswordError,
        )
        // Kata sandi 8 huruf tanpa angka sah di backend -> valid (tidak memblokir)
        val noDigitsValid = ForgotPasswordValidatorAndErrorMapper.validateNewPasswords("katasandi", "katasandi")
        assertTrue(noDigitsValid.isValid)
        assertEquals(PasswordStrengthLevel.FAIR, ForgotPasswordValidatorAndErrorMapper.evaluatePasswordStrength("katasandi"))
        assertTrue(ForgotPasswordValidatorAndErrorMapper.shouldSuggestDigitOrSymbol("katasandi"))

        assertEquals(PasswordStrengthLevel.STRONG, ForgotPasswordValidatorAndErrorMapper.evaluatePasswordStrength("Tokoku2026!"))
        assertFalse(ForgotPasswordValidatorAndErrorMapper.shouldSuggestDigitOrSymbol("Tokoku2026!"))
    }

    @Test
    fun errorMapperMapsStrictlyByErrorCode() {
        val rateLimited = ForgotPasswordValidatorAndErrorMapper.mapRequestCodeFailure(
            code = ApiErrorCodes.RATE_LIMITED,
            retryAfterSeconds = 120L,
        )
        assertEquals(120L, rateLimited.retryAfterSeconds)
        assertTrue(rateLimited.message.contains("2 menit"))

        val sendNetFail = ForgotPasswordValidatorAndErrorMapper.mapRequestCodeFailure(
            code = ApiErrorCodes.NETWORK_UNAVAILABLE,
        )
        assertEquals(ForgotPasswordValidatorAndErrorMapper.FAILURE_SEND_CODE, sendNetFail.message)
        assertNull(sendNetFail.retryAfterSeconds)

        val invalidCode = ForgotPasswordValidatorAndErrorMapper.mapResetPasswordFailure(
            code = ApiErrorCodes.RESET_CODE_INVALID,
        )
        assertTrue(invalidCode is ForgotPasswordResetFailure.ReturnToCodeStep)
        assertEquals(
            ForgotPasswordValidatorAndErrorMapper.ERROR_CODE_INVALID_OR_EXPIRED,
            (invalidCode as ForgotPasswordResetFailure.ReturnToCodeStep).message,
        )

        val defaultPw = ForgotPasswordValidatorAndErrorMapper.mapResetPasswordFailure(
            code = ApiErrorCodes.DEFAULT_CREDENTIAL_FORBIDDEN,
        )
        assertTrue(defaultPw is ForgotPasswordResetFailure.NewPasswordFieldError)

        val saveNetFail = ForgotPasswordValidatorAndErrorMapper.mapResetPasswordFailure(
            code = ApiErrorCodes.NETWORK_TIMEOUT,
        )
        assertEquals(
            ForgotPasswordResetFailure.FailureBanner(ForgotPasswordValidatorAndErrorMapper.FAILURE_SAVE_PASSWORD),
            saveNetFail,
        )
    }
}
