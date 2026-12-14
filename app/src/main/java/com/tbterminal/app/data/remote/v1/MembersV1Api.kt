package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import com.tbterminal.app.data.remote.dto.DeviceSessionDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface MembersV1Api {
    @GET("/api/v1/members")
    suspend fun listMembers(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("search") search: String? = null,
        @Query("role") role: String? = null,
        @Query("status") status: String? = null,
    ): Response<ApiEnvelope<List<MemberV1Dto>>>

    @GET("/api/v1/members")
    suspend fun listMembersTyped(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 100,
    ): Response<ApiEnvelope<List<MemberV1Dto>>>

    @GET("/api/v1/members/{id}")
    suspend fun getMember(
        @Path("id") id: String,
    ): Response<ApiEnvelope<MemberV1Dto>>

    @POST("/api/v1/members")
    suspend fun createMember(
        @Body request: CreateMemberV1RequestDto,
    ): Response<ApiEnvelope<MemberV1Dto>>

    @PUT("/api/v1/members/{id}")
    suspend fun updateMember(
        @Path("id") id: String,
        @Body request: UpdateMemberV1RequestDto,
    ): Response<ApiEnvelope<MemberV1Dto>>

    @POST("/api/v1/members/{id}/reset-password")
    suspend fun resetMemberPassword(
        @Path("id") id: String,
        @Body request: ResetMemberPasswordV1RequestDto,
    ): Response<ApiEnvelope<MemberResetResultV1Dto>>

    @POST("/api/v1/members/{id}/reset-pin")
    suspend fun resetMemberPin(
        @Path("id") id: String,
        @Body request: ResetMemberPinV1RequestDto,
    ): Response<ApiEnvelope<MemberResetResultV1Dto>>

    @GET("/api/v1/members/{id}/sessions")
    suspend fun listMemberSessions(
        @Path("id") id: String,
    ): Response<ApiEnvelope<List<DeviceSessionDto>>>

    @DELETE("/api/v1/members/{id}/sessions/{familyId}")
    suspend fun revokeMemberSession(
        @Path("id") id: String,
        @Path("familyId") familyId: String,
    ): Response<ApiEnvelope<MemberRevokeSessionResultV1Dto>>
}
