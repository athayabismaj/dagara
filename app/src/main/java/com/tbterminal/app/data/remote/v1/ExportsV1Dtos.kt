package com.tbterminal.app.data.remote.v1

import kotlinx.serialization.Serializable

@Serializable
data class DataExportV1Dto(
    val id: String,
    val requestedBy: String = "",
    val requestedByName: String? = null,
    val format: String = "ZIP_CSV",
    val status: String = "PENDING",
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val expiresAt: String? = null,
    val completedAt: String? = null,
    val errorMessage: String? = null,
    val downloadUrl: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)
