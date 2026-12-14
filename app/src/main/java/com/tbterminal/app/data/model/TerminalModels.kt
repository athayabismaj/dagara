package com.tbterminal.app.data.model

import kotlinx.serialization.Serializable

@Serializable
data class PosTerminalDto(
    val id: String,
    val terminalCode: String,
    val deviceId: String,
    val label: String? = null,
    val isActive: Boolean = true,
    val createdBy: String? = null,
    val updatedBy: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val outletId: String? = null,
    val lastSeenAt: String? = null,
    val appVersion: String? = null,
)

@Serializable
data class RegisterTerminalRequestDto(
    val terminalCode: String,
    val deviceId: String,
    val label: String? = null,
)

@Serializable
data class UpdateTerminalRequestDto(
    val label: String? = null,
    val isActive: Boolean? = null,
)

@Serializable
data class ReassignTerminalRequestDto(
    val deviceId: String,
    val label: String? = null,
)

@Serializable
data class ReassignTerminalResponseDto(
    val terminal: PosTerminalDto,
    val previousDeviceId: String? = null,
    val warning: String = "",
)
