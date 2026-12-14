package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.AuthDataDto
import com.tbterminal.app.data.remote.dto.CashierLoginRequestDto
import com.tbterminal.app.data.remote.dto.ChangePasswordRequestDto
import com.tbterminal.app.data.remote.dto.ChangePinRequestDto
import com.tbterminal.app.data.remote.dto.DeviceSessionDto
import com.tbterminal.app.data.remote.dto.ForgotPasswordDataDto
import com.tbterminal.app.data.remote.dto.ForgotPasswordRequestDto
import com.tbterminal.app.data.remote.dto.LogoutRequestDto
import com.tbterminal.app.data.remote.dto.MeDataDto
import com.tbterminal.app.data.remote.dto.OwnerLoginRequestDto
import com.tbterminal.app.data.remote.dto.RefreshRequestDto
import com.tbterminal.app.data.remote.dto.ResetOwnerPinRequestDto
import com.tbterminal.app.data.remote.dto.ResetPasswordOtpRequestDto
import com.tbterminal.app.data.remote.dto.SwitchTenantRequestDto
import com.tbterminal.app.data.remote.dto.TokenPairDto
import com.tbterminal.app.data.remote.dto.UnlockDataDto
import com.tbterminal.app.data.remote.dto.UnlockRequestDto
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface AuthApi {
    @POST("/api/v1/auth/owner/login")
    suspend fun ownerLogin(@Body request: OwnerLoginRequestDto): Response<ApiEnvelope<AuthDataDto>>

    @POST("/api/v1/auth/cashier/login")
    suspend fun cashierLogin(@Body request: CashierLoginRequestDto): Response<ApiEnvelope<AuthDataDto>>

    @GET("/api/v1/auth/tenants")
    suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>>

    @POST("/api/v1/auth/switch-tenant")
    suspend fun switchTenant(@Body request: SwitchTenantRequestDto): Response<ApiEnvelope<AuthDataDto>>

    @POST("/api/v1/auth/logout")
    suspend fun logout(@Body request: LogoutRequestDto = LogoutRequestDto()): Response<ApiEnvelope<JsonObject>>

    @POST("/api/v1/auth/logout-all")
    suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>>

    @GET("/api/v1/auth/me")
    suspend fun getMe(): Response<ApiEnvelope<MeDataDto>>

    @POST("/api/v1/auth/unlock")
    suspend fun unlock(@Body request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>>

    @PUT("/api/v1/auth/me/password")
    suspend fun changeMyPassword(
        @Body request: ChangePasswordRequestDto,
    ): Response<ApiEnvelope<JsonElement>>

    @PUT("/api/v1/auth/me/pin")
    suspend fun changeMyPin(
        @Body request: ChangePinRequestDto,
    ): Response<ApiEnvelope<JsonObject>>

    @POST("/api/v1/auth/me/pin/reset")
    suspend fun resetOwnerPin(
        @Body request: ResetOwnerPinRequestDto,
    ): Response<ApiEnvelope<JsonObject>>

    @POST("/api/v1/auth/password/forgot")
    suspend fun forgotPassword(
        @Body request: ForgotPasswordRequestDto,
    ): Response<ApiEnvelope<ForgotPasswordDataDto>>

    @POST("/api/v1/auth/password/reset")
    suspend fun resetPasswordWithOtp(
        @Body request: ResetPasswordOtpRequestDto,
    ): Response<ApiEnvelope<JsonObject>>

    @GET("/api/v1/auth/sessions")
    suspend fun getSessions(): Response<ApiEnvelope<List<DeviceSessionDto>>>

    @DELETE("/api/v1/auth/sessions/{familyId}")
    suspend fun revokeSession(@Path("familyId") familyId: String): Response<ApiEnvelope<JsonObject>>
}

interface TokenRefreshApi {
    @POST("/api/v1/auth/refresh")
    fun refresh(@Body request: RefreshRequestDto): Call<ApiEnvelope<TokenPairDto>>
}
