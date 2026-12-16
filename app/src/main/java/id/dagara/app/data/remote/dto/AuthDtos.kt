package id.dagara.app.data.remote.dto

import id.dagara.app.data.remote.TenantOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class OwnerLoginRequestDto(
    val email: String,
    val password: String,
    val tenantCode: String? = null,
    val deviceId: String,
    val clientType: String = "MOBILE",
)

@Serializable
data class CashierLoginRequestDto(
    val tenantCode: String,
    val username: String,
    val password: String,
    val deviceId: String,
    val clientType: String = "MOBILE",
)

@Serializable
data class RefreshRequestDto(
    val refreshToken: String,
)

@Serializable
data class SwitchTenantRequestDto(
    val tenantCode: String,
    val deviceId: String? = null,
    val clientType: String = "MOBILE",
)

@Serializable
data class LogoutRequestDto(
    val refreshToken: String? = null,
)

@Serializable
data class UnlockRequestDto(
    val pin: String,
    val deviceId: String? = null,
)

@Serializable
data class ChangePasswordRequestDto(
    val oldPassword: String,
    val newPassword: String,
)

@Serializable
data class ChangePinRequestDto(
    val oldPin: String,
    val newPin: String,
)

@Serializable
data class ResetOwnerPinRequestDto(
    val password: String,
    val newPin: String,
)

@Serializable
data class ForgotPinDataDto(
    val maskedEmail: String = "",
    val recipient: String = "SELF",
    val expiresAt: String? = null,
    val resendAfterSeconds: Int = 59,
)

@Serializable
data class VerifyPinResetCodeRequestDto(
    val code: String,
)

@Serializable
data class VerifyPinResetCodeDataDto(
    val resetToken: String = "",
    val expiresAt: String? = null,
)

@Serializable
data class ResetPinWithCodeRequestDto(
    val resetToken: String,
    val newPin: String,
)

@Serializable
data class ResetPinWithCodeDataDto(
    val updated: Boolean = false,
)

@Serializable
data class ForgotPasswordRequestDto(
    val email: String,
)

@Serializable
data class ResetPasswordOtpRequestDto(
    val email: String,
    val code: String,
    val newPassword: String,
)

@Serializable
data class TokenPairDto(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresIn: Long = 0L,
)

@Serializable
data class AuthUserDto(
    val id: String,
    val email: String? = null,
    val name: String,
    val isActive: Boolean = true,
    val mustChangePassword: Boolean = false,
    val lastLoginAt: String? = null,
)

@Serializable
data class OutletSummaryDto(
    val id: String,
    val code: String,
    val name: String,
)

@Serializable
data class AuthMembershipDto(
    val id: String,
    val role: String,
    val username: String? = null,
    val status: String = "ACTIVE",
    val outlet: OutletSummaryDto? = null,
)

@Serializable
data class AuthTenantDto(
    val id: String,
    val code: String,
    val name: String,
    val timezone: String = "Asia/Jakarta",
    val status: String = "ACTIVE",
)

@Serializable
data class MeDataDto(
    val user: AuthUserDto,
    val membership: AuthMembershipDto,
    val tenant: AuthTenantDto,
    val capabilities: List<String> = emptyList(),
)

@Serializable
data class AuthDataDto(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresIn: Long = 0L,
    val user: AuthUserDto,
    val membership: AuthMembershipDto,
    val tenant: AuthTenantDto,
    val capabilities: List<String> = emptyList(),
)

@Serializable
data class UnlockDataDto(
    val valid: Boolean,
    val attemptsLeft: Int = 0,
    val lockedUntil: String? = null,
    val forceLogout: Boolean = false,
)

@Serializable
data class ForgotPasswordDataDto(
    val message: String? = null,
)

@Serializable
data class DeviceSessionDto(
    val familyId: String,
    val deviceId: String,
    val clientType: String,
    val terminalCode: String? = null,
    val terminalLabel: String? = null,
    val createdAt: String,
    val lastUsedAt: String,
    val expiresAt: String,
    val current: Boolean = false,
)

object AuthDtoMapper {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun extractTokenPairOrNull(data: JsonElement?): TokenPairDto? {
        val obj = data as? JsonObject ?: return null
        val access = obj["accessToken"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: return null
        val refresh = obj["refreshToken"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: return null
        return runCatching { json.decodeFromJsonElement<TokenPairDto>(obj) }
            .getOrElse {
                TokenPairDto(accessToken = access, refreshToken = refresh)
            }
    }

    fun extractOwnerTenants(data: JsonElement?): List<TenantOption> {
        val array: JsonArray = when (data) {
            is JsonArray -> data
            is JsonObject -> {
                (data["items"] as? JsonArray)
                    ?: (data["tenants"] as? JsonArray)
                    ?: return emptyList()
            }
            else -> return emptyList()
        }
        return array.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val code = obj["code"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (code.isBlank() && name.isBlank()) return@mapNotNull null
            TenantOption(
                id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank),
                code = code,
                name = name.ifBlank { code },
                status = obj["status"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank),
            )
        }
    }
}
