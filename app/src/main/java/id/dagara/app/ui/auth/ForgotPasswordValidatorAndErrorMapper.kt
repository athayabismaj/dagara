package id.dagara.app.ui.auth

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.validation.CredentialValidator
import java.util.Locale

enum class ForgotPasswordStep {
    EMAIL,
    CODE,
    NEW_PASSWORD,
}

enum class PasswordStrengthLevel(val label: String) {
    NONE(""),
    WEAK("Lemah"),
    FAIR("Cukup"),
    STRONG("Kuat"),
}

internal data class NewPasswordValidationResult(
    val newPasswordError: String? = null,
    val confirmPasswordError: String? = null,
) {
    val isValid: Boolean
        get() = newPasswordError == null && confirmPasswordError == null
}

internal data class ForgotPasswordRequestFailure(
    val message: String,
    val retryAfterSeconds: Long? = null,
)

internal sealed interface ForgotPasswordResetFailure {
    data class ReturnToCodeStep(val message: String) : ForgotPasswordResetFailure
    data class NewPasswordFieldError(val message: String) : ForgotPasswordResetFailure
    data class FailureBanner(val message: String) : ForgotPasswordResetFailure
}

internal object ForgotPasswordValidatorAndErrorMapper {
    private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private val CODE_REGEX = Regex("^\\d{6}$")

    const val ERROR_REQUIRED = "Wajib diisi."
    const val ERROR_INVALID_EMAIL = "Format email salah."
    const val ERROR_CODE_INCOMPLETE = "Masukkan 6 angka."
    const val ERROR_CODE_INVALID_OR_EXPIRED =
        "Kode salah atau sudah kedaluwarsa. Periksa lagi emailmu atau kirim ulang kode."
    const val ERROR_PASSWORD_MIN = "Minimal ${CredentialValidator.PASSWORD_MIN_LENGTH} karakter."
    const val ERROR_PASSWORD_MAX = "Maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter."
    const val ERROR_PASSWORD_MISMATCH = "Kata sandi tidak sama."
    const val ERROR_DEFAULT_PASSWORD_FORBIDDEN =
        "Kata sandi bawaan tidak diizinkan. Gunakan kata sandi lain."

    const val FAILURE_SEND_CODE = "Kode belum terkirim. Periksa koneksi, lalu coba lagi."
    const val FAILURE_SAVE_PASSWORD = "Kata sandi belum tersimpan. Coba lagi."

    fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> ERROR_REQUIRED
            !EMAIL_REGEX.matches(trimmed) -> ERROR_INVALID_EMAIL
            else -> null
        }
    }

    fun validateCode(code: String): String? {
        val trimmed = code.trim()
        return if (CODE_REGEX.matches(trimmed)) null else ERROR_CODE_INCOMPLETE
    }

    fun validateNewPasswords(
        newPassword: String,
        confirmPassword: String,
    ): NewPasswordValidationResult {
        val passError = when {
            newPassword.isEmpty() -> ERROR_REQUIRED
            newPassword.length < CredentialValidator.PASSWORD_MIN_LENGTH -> ERROR_PASSWORD_MIN
            newPassword.length > CredentialValidator.PASSWORD_MAX_LENGTH -> ERROR_PASSWORD_MAX
            else -> null
        }
        val confirmError = when {
            confirmPassword.isEmpty() -> ERROR_REQUIRED
            confirmPassword != newPassword -> ERROR_PASSWORD_MISMATCH
            else -> null
        }
        return NewPasswordValidationResult(
            newPasswordError = passError,
            confirmPasswordError = confirmError,
        )
    }

    fun evaluatePasswordStrength(password: String): PasswordStrengthLevel {
        if (password.isEmpty()) return PasswordStrengthLevel.NONE
        if (password.length < CredentialValidator.PASSWORD_MIN_LENGTH ||
            password.length > CredentialValidator.PASSWORD_MAX_LENGTH
        ) {
            return PasswordStrengthLevel.WEAK
        }
        val hasDigit = password.any(Char::isDigit)
        val hasUpper = password.any(Char::isUpperCase)
        val hasSymbol = password.any { !it.isLetterOrDigit() }
        return if (password.length >= 12 || (hasDigit && (hasUpper || hasSymbol))) {
            PasswordStrengthLevel.STRONG
        } else {
            PasswordStrengthLevel.FAIR
        }
    }

    fun shouldSuggestDigitOrSymbol(password: String): Boolean {
        if (password.length !in CredentialValidator.PASSWORD_MIN_LENGTH..CredentialValidator.PASSWORD_MAX_LENGTH) {
            return false
        }
        val hasDigit = password.any(Char::isDigit)
        val hasSymbol = password.any { !it.isLetterOrDigit() }
        return !hasDigit || !hasSymbol
    }

    /**
     * Memetakan kegagalan `POST /api/v1/auth/password/forgot` murni dari `error.code` & `Retry-After`.
     * Tidak pernah membocorkan eksistensi email (anti-enumerasi).
     */
    fun mapRequestCodeFailure(
        code: String,
        retryAfterSeconds: Long? = null,
    ): ForgotPasswordRequestFailure {
        val normalized = code.trim().uppercase(Locale.ROOT)
        return when (normalized) {
            ApiErrorCodes.RATE_LIMITED,
            "TOO_MANY_REQUESTS",
            "TOO_MANY_ATTEMPTS",
            "HTTP_429" -> {
                val safeRetry = retryAfterSeconds?.takeIf { it > 0L }
                val msg = if (safeRetry != null) {
                    val wait = UserFacingErrorMapper.formatRetryWaitDuration(safeRetry)
                    "Terlalu banyak percobaan. Coba lagi dalam $wait."
                } else {
                    "Terlalu banyak percobaan. Tunggu sebentar lalu coba lagi."
                }
                ForgotPasswordRequestFailure(
                    message = msg,
                    retryAfterSeconds = safeRetry,
                )
            }

            ApiErrorCodes.APP_UPDATE_REQUIRED,
            "HTTP_426" -> ForgotPasswordRequestFailure(
                message = "Versi aplikasi sudah tidak didukung. Perbarui aplikasi untuk melanjutkan."
            )

            ApiErrorCodes.PAYLOAD_TOO_LARGE,
            "HTTP_413" -> ForgotPasswordRequestFailure(
                message = "Ukuran data terlalu besar untuk dikirim ke server."
            )

            ApiErrorCodes.INVALID_REQUEST,
            ApiErrorCodes.VALIDATION_ERROR -> ForgotPasswordRequestFailure(
                message = "Permintaan tidak valid. Periksa kembali email kamu."
            )

            else -> ForgotPasswordRequestFailure(message = FAILURE_SEND_CODE)
        }
    }

    /**
     * Memetakan kegagalan `POST /api/v1/auth/password/reset` murni dari `error.code` & `Retry-After`.
     */
    fun mapResetPasswordFailure(
        code: String,
        retryAfterSeconds: Long? = null,
    ): ForgotPasswordResetFailure {
        val normalized = code.trim().uppercase(Locale.ROOT)
        return when (normalized) {
            ApiErrorCodes.RESET_CODE_INVALID ->
                ForgotPasswordResetFailure.ReturnToCodeStep(ERROR_CODE_INVALID_OR_EXPIRED)

            ApiErrorCodes.DEFAULT_CREDENTIAL_FORBIDDEN ->
                ForgotPasswordResetFailure.NewPasswordFieldError(ERROR_DEFAULT_PASSWORD_FORBIDDEN)

            ApiErrorCodes.RATE_LIMITED,
            "TOO_MANY_REQUESTS",
            "TOO_MANY_ATTEMPTS",
            "HTTP_429" -> {
                val wait = retryAfterSeconds?.takeIf { it > 0L }
                    ?.let(UserFacingErrorMapper::formatRetryWaitDuration)
                val msg = if (wait != null) {
                    "Terlalu banyak percobaan. Coba lagi dalam $wait."
                } else {
                    "Terlalu banyak percobaan. Tunggu sebentar lalu coba lagi."
                }
                ForgotPasswordResetFailure.FailureBanner(msg)
            }

            ApiErrorCodes.APP_UPDATE_REQUIRED,
            "HTTP_426" -> ForgotPasswordResetFailure.FailureBanner(
                "Versi aplikasi sudah tidak didukung. Perbarui aplikasi untuk melanjutkan."
            )

            ApiErrorCodes.VALIDATION_ERROR,
            ApiErrorCodes.INVALID_REQUEST -> ForgotPasswordResetFailure.FailureBanner(
                "Permintaan tidak valid. Periksa kembali isian kamu."
            )

            ApiErrorCodes.FORBIDDEN -> ForgotPasswordResetFailure.FailureBanner(
                "Akses ditolak. Silakan coba lagi."
            )

            else -> ForgotPasswordResetFailure.FailureBanner(FAILURE_SAVE_PASSWORD)
        }
    }

    fun formatCountdown(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val minutes = safe / 60
        val rem = safe % 60
        return "$minutes:${rem.toString().padStart(2, '0')}"
    }
}
