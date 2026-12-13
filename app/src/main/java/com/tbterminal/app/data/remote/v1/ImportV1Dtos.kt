package com.tbterminal.app.data.remote.v1

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ProductCsvImportV1Request(
    val csv: String,
    val outletId: String? = null,
)

@Serializable
data class ProductCsvRowErrorDto(
    val row: Int,
    val sku: String = "",
    val message: String,
)

@Serializable
data class ProductCsvPreviewV1Dto(
    val totalRows: Int = 0,
    val validRows: Int = 0,
    val invalidRows: Int = 0,
    val allValid: Boolean = false,
    val openingCount: Int = 0,
    val rows: List<JsonObject> = emptyList(),
    val errors: List<ProductCsvRowErrorDto> = emptyList(),
)

@Serializable
data class ProductCsvCommitV1Dto(
    val importedProducts: Int = 0,
    val restoredProducts: Int = 0,
    val createdCategory: Int = 0,
    val openingBalances: Int = 0,
)

@Serializable
data class OnboardingCsvImportV1Request(
    val csv: String,
)

@Serializable
data class OnboardingCsvRowErrorDto(
    val row: Int,
    val identifier: String = "",
    val message: String,
)

@Serializable
data class OnboardingCsvPreviewV1Dto(
    val totalRows: Int = 0,
    val validRows: Int = 0,
    val invalidRows: Int = 0,
    val allValid: Boolean = false,
    val rows: List<JsonObject> = emptyList(),
    val errors: List<OnboardingCsvRowErrorDto> = emptyList(),
)

@Serializable
data class OnboardingCsvCommitV1Dto(
    val imported: Int = 0,
)
