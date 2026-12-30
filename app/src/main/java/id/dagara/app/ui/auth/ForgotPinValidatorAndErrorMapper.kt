package id.dagara.app.ui.auth

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.validation.CredentialValidator
import java.util.Locale

enum class ForgotPinStep {
    CODE,
    NEW_PIN,
}

internal data class NewPinValidationResult(
    val newPinError: String? = null,
    val confirmPinError: String? = null,
) {
    val isValid: Boolean
        get() = newPinError == null && confirmPinError == null
}

internal data class ForgotPinRequestFailure(
    val message: String,
    val retryAfterSeconds: Long? = null,
    val isUnauthorized: Boolean = false,
)

internal sealed interface ForgotPinVerifyFailure {
    data class CodeFieldError(val message: String) : ForgotPinVerifyFailure
    data class FailureBanner(
        val message: String,
        val retryAfterSeconds: Long? = null,
        val isUnauthorized: Boolean = false,
    ) : ForgotPinVerifyFailure
}

internal sealed interface ForgotPinResetFailure {
    data class ReturnToCodeStep(val message: String) : ForgotPinResetFailure
    data class NewPinFieldError(val message: String) : ForgotPinResetFailure
    data class FailureBanner(
        val message: String,
        val retryAfterSeconds: Long? = null,
        val isUnauthorized: Boolean = false,
    ) : ForgotPinResetFailure
}

internal object ForgotPinValidatorAndErrorMapper {
    private val CODE_REGEX = Regex("^\\d{6}$")

    const val ERROR_INCOMPLETE = "Masukkan 6 angka."
    const val ERROR_CODE_INVALID = "Kode salah. Periksa lagi emailmu."
    const val ERROR_CODE_INVALID_CASHIER = "Kode salah. Cek lagi ke pemilik."
    const val ERROR_CODE_EXPIRED = "Kode sudah kedaluwarsa. Kirim ulang kode."
    const val ERROR_CODE_EXHAUSTED = "Kode sudah terlalu sering salah. Kirim ulang kode."
    const val ERROR_TOKEN_INVALID = "Sesi kode sudah kedaluwarsa. Minta kode baru."
    const val ERROR_PIN_WEAK = CredentialValidator.WEAK_PIN_MESSAGE
    const val ERROR_PIN_MISMATCH = "PIN tidak sama."

    const val FAILURE_OFFLINE = "Butuh koneksi internet untuk mengatur ulang PIN."
    const val FAILURE_SEND_CODE = "Kode belum terkirim. Periksa koneksi, lalu coba lagi."
    const val FAILURE_VERIFY_CODE = "Kode belum dapat diperiksa. Periksa koneksi, lalu coba lagi."
    const val FAILURE_SAVE_PIN = "PIN belum tersimpan. Coba lagi."
    const val FAILURE_SESSION_EXPIRED = "Sesi Anda telah habis. Silakan login kembali."

    fun validateCode(code: String): String? {
        val trimmed = code.trim()
        return if (CODE_REGEX.matches(trimmed)) null else ERROR_INCOMPLETE
    }

    fun validateNewPins(
        newPin: String,
        confirmPin: String,
    ): NewPinValidationResult {
        val newPinError = when {
            !CredentialValidator.isExactSixDigitPin(newPin) -> ERROR_INCOMPLETE
            CredentialValidator.isWeakPin(newPin) -> ERROR_PIN_WEAK
            else -> null
        }
        val confirmPinError = when {
            !CredentialValidator.isExactSixDigitPin(confirmPin) -> ERROR_INCOMPLETE
            newPinError == null && confirmPin != newPin -> ERROR_PIN_MISMATCH
            else -> null
        }
        return NewPinValidationResult(
            newPinError = newPinError,
            confirmPinError = confirmPinError,
        )
    }

    fun mapForgotCodeFailure(
        code: String,
        retryAfterSeconds: Long? = null,
        httpStatus: Int? = null,
    ): ForgotPinRequestFailure {
        val normalized = code.trim().uppercase(Locale.ROOT)
        return when {
            httpStatus == 401 || normalized == ApiErrorCodes.UNAUTHORIZED || normalized == "HTTP_401" ->
                ForgotPinRequestFailure(
                    message = FAILURE_SESSION_EXPIRED,
                    isUnauthorized = true,
                )

            UserFacingErrorMapper.isNetworkErrorCode(normalized) ->
                ForgotPinRequestFailure(message = FAILURE_OFFLINE)

            normalized == ApiErrorCodes.RATE_LIMITED ||
                normalized == "TOO_MANY_REQUESTS" ||
                normalized == "TOO_MANY_ATTEMPTS" ||
                normalized == "HTTP_429" ||
                httpStatus == 429 -> {
                val safeRetry = retryAfterSeconds?.takeIf { it > 0L }
                ForgotPinRequestFailure(
                    message = formatRateLimitMessage(safeRetry),
                    retryAfterSeconds = safeRetry,
                )
            }

            normalized == ApiErrorCodes.APP_UPDATE_REQUIRED || httpStatus == 426 || normalized == "HTTP_426" ->
                ForgotPinRequestFailure("Versi aplikasi sudah tidak didukung. Perbarui aplikasi untuk melanjutkan.")

            else -> ForgotPinRequestFailure(message = FAILURE_SEND_CODE)
        }
    }

    /** [isSentToOwner]: kode kasir dikirim ke email pemilik, jadi kasir diminta memeriksanya ke pemilik. */
    fun mapVerifyCodeFailure(
        code: String,
        retryAfterSeconds: Long? = null,
        httpStatus: Int? = null,
        isSentToOwner: Boolean = false,
    ): ForgotPinVerifyFailure {
        val normalized = code.trim().uppercase(Locale.ROOT)
        return when {
            httpStatus == 401 || normalized == ApiErrorCodes.UNAUTHORIZED || normalized == "HTTP_401" ->
                ForgotPinVerifyFailure.FailureBanner(
                    message = FAILURE_SESSION_EXPIRED,
                    isUnauthorized = true,
                )

            UserFacingErrorMapper.isNetworkErrorCode(normalized) ->
                ForgotPinVerifyFailure.FailureBanner(FAILURE_OFFLINE)

            normalized == ApiErrorCodes.PIN_RESET_CODE_INVALID ->
                ForgotPinVerifyFailure.CodeFieldError(if (isSentToOwner) ERROR_CODE_INVALID_CASHIER else ERROR_CODE_INVALID)

            normalized == ApiErrorCodes.PIN_RESET_CODE_EXPIRED ->
                ForgotPinVerifyFailure.FailureBanner(ERROR_CODE_EXPIRED)

            normalized == ApiErrorCodes.PIN_RESET_CODE_EXHAUSTED ->
                ForgotPinVerifyFailure.FailureBanner(ERROR_CODE_EXHAUSTED)

            normalized == ApiErrorCodes.VALIDATION_ERROR || normalized == ApiErrorCodes.INVALID_REQUEST ->
                ForgotPinVerifyFailure.CodeFieldError(ERROR_INCOMPLETE)

            normalized == ApiErrorCodes.RATE_LIMITED ||
                normalized == "TOO_MANY_REQUESTS" ||
                normalized == "TOO_MANY_ATTEMPTS" ||
                normalized == "HTTP_429" ||
                httpStatus == 429 -> {
                val safeRetry = retryAfterSeconds?.takeIf { it > 0L }
                ForgotPinVerifyFailure.FailureBanner(
                    message = formatRateLimitMessage(safeRetry),
                    retryAfterSeconds = safeRetry,
                )
            }

            else -> ForgotPinVerifyFailure.FailureBanner(FAILURE_VERIFY_CODE)
        }
    }

    fun mapResetWithCodeFailure(
        code: String,
        retryAfterSeconds: Long? = null,
        httpStatus: Int? = null,
    ): ForgotPinResetFailure {
        val normalized = code.trim().uppercase(Locale.ROOT)
        return when {
            httpStatus == 401 || normalized == ApiErrorCodes.UNAUTHORIZED || normalized == "HTTP_401" ->
                ForgotPinResetFailure.FailureBanner(
                    message = FAILURE_SESSION_EXPIRED,
                    isUnauthorized = true,
                )

            UserFacingErrorMapper.isNetworkErrorCode(normalized) ->
                ForgotPinResetFailure.FailureBanner(FAILURE_OFFLINE)

            normalized == ApiErrorCodes.PIN_RESET_TOKEN_INVALID ->
                ForgotPinResetFailure.ReturnToCodeStep(ERROR_TOKEN_INVALID)

            normalized == ApiErrorCodes.PIN_TOO_WEAK ->
                ForgotPinResetFailure.NewPinFieldError(ERROR_PIN_WEAK)

            normalized == ApiErrorCodes.VALIDATION_ERROR || normalized == ApiErrorCodes.INVALID_REQUEST ->
                ForgotPinResetFailure.FailureBanner("Permintaan tidak valid. Periksa kembali isian kamu.")

            normalized == ApiErrorCodes.RATE_LIMITED ||
                normalized == "TOO_MANY_REQUESTS" ||
                normalized == "TOO_MANY_ATTEMPTS" ||
                normalized == "HTTP_429" ||
                httpStatus == 429 -> {
                val safeRetry = retryAfterSeconds?.takeIf { it > 0L }
                ForgotPinResetFailure.FailureBanner(
                    message = formatRateLimitMessage(safeRetry),
                    retryAfterSeconds = safeRetry,
                )
            }

            else -> ForgotPinResetFailure.FailureBanner(FAILURE_SAVE_PIN)
        }
    }

    fun formatRateLimitMessage(retryAfterSeconds: Long?): String {
        val safeRetry = retryAfterSeconds?.takeIf { it > 0L }
        return if (safeRetry != null) {
            val wait = UserFacingErrorMapper.formatRetryWaitDuration(safeRetry)
            "Terlalu banyak percobaan. Coba lagi dalam $wait."
        } else {
            "Terlalu banyak percobaan. Tunggu sebentar lalu coba lagi."
        }
    }
}
