package com.tbterminal.app.data.remote.v1

import kotlinx.serialization.Serializable

@Serializable
data class MemberOutletV1Dto(
    val id: String,
    val code: String = "",
    val name: String = "",
)

@Serializable
data class MemberV1Dto(
    val id: String,
    val userId: String,
    val name: String,
    val email: String? = null,
    val username: String? = null,
    val role: String = "",
    val status: String = "ACTIVE",
    val outlet: MemberOutletV1Dto? = null,
    val userActive: Boolean = true,
    val outletId: String? = null,
    val outletName: String? = null,
    val lastLoginAt: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class CreateMemberV1RequestDto(
    val name: String,
    val email: String? = null,
    val username: String? = null,
    val password: String,
    val pin: String,
    val role: String = "KASIR",
    val outletId: String? = null,
)

@Serializable
data class UpdateMemberV1RequestDto(
    val name: String,
    val role: String,
    val status: String,
    val username: String? = null,
    val email: String? = null,
    val outletId: String? = null,
)

@Serializable
data class ResetMemberPasswordV1RequestDto(
    val newPassword: String,
)

@Serializable
data class ResetMemberPinV1RequestDto(
    val newPin: String,
)

@Serializable
data class MemberResetResultV1Dto(
    val reset: Boolean = true,
)

@Serializable
data class MemberRevokeSessionResultV1Dto(
    val revoked: Boolean = true,
)
