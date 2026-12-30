package id.dagara.app.ui.auth

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.validation.CredentialValidator
import java.util.Locale

internal enum class LoginFieldKey {
    TENANT_CODE,
    USERNAME,
    PASSWORD,
}

internal data class LoginFieldValidationResult(
    val tenantCodeError: String? = null,
    val usernameError: String? = null,
    val passwordError: String? = null,
    val firstInvalidField: LoginFieldKey? = null,
) {
    val isValid: Boolean
        get() = tenantCodeError == null && usernameError == null && passwordError == null
}

internal data class MappedLoginFailure(
    val message: String,
    val isNetworkError: Boolean = false,
)

internal object LoginValidatorAndErrorMapper {
    private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    const val ERROR_REQUIRED = "Wajib diisi."
    const val ERROR_INVALID_EMAIL = "Format email salah."
    const val ERROR_PASSWORD_MAX = "Maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter."

    const val FAILURE_OWNER_CREDENTIALS = "Email atau kata sandi salah."
    const val FAILURE_CASHIER_CREDENTIALS = "Kode usaha, nama pengguna, atau kata sandi tidak cocok."

    fun validateOwnerInput(email: String, password: String): LoginFieldValidationResult {
        val trimmedEmail = email.trim()
        val emailError = when {
            trimmedEmail.isEmpty() -> ERROR_REQUIRED
            !EMAIL_REGEX.matches(trimmedEmail) -> ERROR_INVALID_EMAIL
            else -> null
        }
        val passwordError = when {
            password.isBlank() -> ERROR_REQUIRED
            password.length > CredentialValidator.PASSWORD_MAX_LENGTH -> ERROR_PASSWORD_MAX
            else -> null
        }
        val firstInvalid = when {
            emailError != null -> LoginFieldKey.USERNAME
            passwordError != null -> LoginFieldKey.PASSWORD
            else -> null
        }
        return LoginFieldValidationResult(
            usernameError = emailError,
            passwordError = passwordError,
            firstInvalidField = firstInvalid,
        )
    }

    fun validateCashierInput(
        tenantCode: String,
        username: String,
        password: String,
    ): LoginFieldValidationResult {
        val trimmedCode = tenantCode.trim()
        val trimmedUsername = username.trim()
        val codeError = if (trimmedCode.isEmpty()) ERROR_REQUIRED else null
        val userError = if (trimmedUsername.isEmpty()) ERROR_REQUIRED else null
        val passwordError = when {
            password.isBlank() -> ERROR_REQUIRED
            password.length > CredentialValidator.PASSWORD_MAX_LENGTH -> ERROR_PASSWORD_MAX
            else -> null
        }
        val firstInvalid = when {
            codeError != null -> LoginFieldKey.TENANT_CODE
            userError != null -> LoginFieldKey.USERNAME
            passwordError != null -> LoginFieldKey.PASSWORD
            else -> null
        }
        return LoginFieldValidationResult(
            tenantCodeError = codeError,
            usernameError = userError,
            passwordError = passwordError,
            firstInvalidField = firstInvalid,
        )
    }

    /**
     * Maps login API / transport failure strictly from `error.code` (OpenAPI `/auth/owner/login`,
     * `/auth/cashier/login`, `x-global-error-codes`, and transport codes), never inspecting message text.
     */
    fun mapFailure(
        mode: LoginMode,
        code: String,
        retryAfterSeconds: Long? = null,
    ): MappedLoginFailure {
        val normalized = code.trim().uppercase(Locale.ROOT)
        return when (normalized) {
            ApiErrorCodes.UNAUTHORIZED,
            "HTTP_401",
            "LOGIN_FAILED" -> MappedLoginFailure(
                message = if (mode == LoginMode.CASHIER) {
                    FAILURE_CASHIER_CREDENTIALS
                } else {
                    FAILURE_OWNER_CREDENTIALS
                }
            )

            ApiErrorCodes.RATE_LIMITED,
            "TOO_MANY_REQUESTS",
            "TOO_MANY_ATTEMPTS",
            ApiErrorCodes.PIN_LOCKED,
            "HTTP_423",
            "HTTP_429" -> {
                val wait = retryAfterSeconds?.takeIf { it > 0L }
                    ?.let(UserFacingErrorMapper::formatRetryWaitDuration)
                val msg = if (wait != null) {
                    "Terlalu sering mencoba. Coba lagi dalam $wait."
                } else {
                    "Terlalu sering mencoba. Tunggu sebentar, lalu coba lagi."
                }
                MappedLoginFailure(message = msg)
            }

            ApiErrorCodes.NETWORK_UNAVAILABLE -> MappedLoginFailure(
                message = UserFacingErrorMapper.message(code = ApiErrorCodes.NETWORK_UNAVAILABLE),
                isNetworkError = true,
            )

            ApiErrorCodes.NETWORK_TIMEOUT -> MappedLoginFailure(
                message = "Internetnya lambat. Coba lagi.",
                isNetworkError = true,
            )

            ApiErrorCodes.CONNECT_TIMEOUT,
            ApiErrorCodes.CONNECTION_FAILED -> MappedLoginFailure(
                message = UserFacingErrorMapper.message(code = ApiErrorCodes.CONNECTION_FAILED),
                isNetworkError = true,
            )

            ApiErrorCodes.CONNECTION_INTERRUPTED -> MappedLoginFailure(
                message = "Internetnya putus. Periksa internet, lalu coba lagi.",
                isNetworkError = true,
            )

            ApiErrorCodes.SERVICE_UNAVAILABLE,
            "HTTP_502",
            "HTTP_503",
            "HTTP_504" -> MappedLoginFailure(
                message = "Dagara sedang gangguan. Coba lagi sebentar lagi.",
                isNetworkError = true,
            )

            ApiErrorCodes.TENANT_SUSPENDED -> MappedLoginFailure(
                message = "Usaha ini sedang dinonaktifkan sementara. Hubungi tim Dagara.",
            )

            ApiErrorCodes.MEMBERSHIP_DISABLED -> MappedLoginFailure(
                message = "Akunmu di usaha ini dinonaktifkan. Hubungi pemilik.",
            )

            ApiErrorCodes.APP_UPDATE_REQUIRED,
            "HTTP_426" -> MappedLoginFailure(
                message = "Aplikasi ini perlu diperbarui dulu.",
            )

            ApiErrorCodes.DEFAULT_CREDENTIAL_FORBIDDEN -> MappedLoginFailure(
                message = "Kata sandi bawaan tidak bisa dipakai. Minta pemilik menggantinya.",
            )

            ApiErrorCodes.FORBIDDEN -> MappedLoginFailure(
                message = "Akun ini belum boleh masuk. Hubungi pemilik.",
            )

            ApiErrorCodes.DEVICE_ID_REQUIRED -> MappedLoginFailure(
                message = "HP ini belum dikenali. Tutup aplikasi, lalu buka lagi.",
            )

            ApiErrorCodes.VALIDATION_ERROR,
            ApiErrorCodes.INVALID_REQUEST -> MappedLoginFailure(
                message = "Belum bisa masuk. Periksa isianmu, lalu coba lagi.",
            )

            ApiErrorCodes.PAYLOAD_TOO_LARGE,
            "HTTP_413" -> MappedLoginFailure(
                message = "Isiannya terlalu panjang. Pendekkan, lalu coba lagi.",
            )

            ApiErrorCodes.CONFLICT -> MappedLoginFailure(
                message = "Belum berhasil. Coba lagi.",
            )

            "UNSUPPORTED_ROLE" -> MappedLoginFailure(
                message = "Akun ini belum bisa dipakai di aplikasi. Hubungi pemilik.",
            )

            else -> MappedLoginFailure(
                message = "Belum berhasil. Coba lagi.",
            )
        }
    }
}
