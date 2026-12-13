package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.csv.CSV_MAX_CHARACTERS
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.remote.ApiErrorParser
import com.tbterminal.app.data.remote.NetworkResult
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.data.remote.csvImportRowErrors
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.ImportV1Api
import com.tbterminal.app.data.remote.v1.OnboardingCsvImportV1Request
import com.tbterminal.app.data.remote.v1.ProductCsvImportV1Request
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class CsvImportType(
    val apiSlug: String,
    val templateSlug: String,
    val label: String,
    val defaultTemplateFilename: String,
) {
    PRODUCTS("products", "products", "Produk & Stok Awal", "template-produk.csv"),
    CUSTOMERS("customers", "customers", "Pelanggan", "template-pelanggan.csv"),
    SUPPLIERS("suppliers", "suppliers", "Supplier", "template-supplier.csv"),
    RECEIVABLES_OPENING("receivables-opening", "receivables-opening", "Saldo Awal Piutang", "template-saldo-awal-piutang.csv"),
    PAYABLES_OPENING("payables-opening", "payables-opening", "Saldo Awal Hutang", "template-saldo-awal-hutang.csv"),
}

data class CsvImportRowError(
    val row: Int,
    val identifier: String,
    val message: String,
)

data class CsvImportPreviewData(
    val totalRows: Int,
    val validRows: Int,
    val invalidRows: Int,
    val allValid: Boolean,
    val openingCount: Int = 0,
    val errors: List<CsvImportRowError>,
)

data class CsvImportCommitResult(
    val importedCount: Int,
    val restoredCount: Int = 0,
    val createdCategoryCount: Int = 0,
    val openingBalancesCount: Int = 0,
)

interface ImportRepository {
    suspend fun downloadTemplate(type: CsvImportType): RepositoryResult<ByteArray>
    suspend fun previewCsv(type: CsvImportType, csv: String, outletId: String? = null): RepositoryResult<CsvImportPreviewData>
    suspend fun commitCsv(type: CsvImportType, csv: String, outletId: String? = null): RepositoryResult<CsvImportCommitResult>
}

class V1ImportRepository(
    private val importApiProvider: () -> ImportV1Api,
) : ImportRepository {

    override suspend fun downloadTemplate(type: CsvImportType): RepositoryResult<ByteArray> {
        return try {
            val response = withContext(Dispatchers.IO) {
                importApiProvider().downloadTemplate(type.templateSlug)
            }
            if (response.isSuccessful) {
                val bytes = withContext(Dispatchers.IO) { response.body()?.bytes() }
                if (bytes != null && bytes.isNotEmpty()) {
                    RepositoryResult.Success(bytes)
                } else {
                    RepositoryResult.Error("EMPTY_BODY", "Template CSV kosong.")
                }
            } else {
                val rawBody = runCatching { response.errorBody()?.string() }.getOrNull()
                val parsed = ApiErrorParser.parse(httpStatus = response.code(), rawBody = rawBody)
                val code = parsed.code
                val message = UserFacingErrorMapper.message(
                    httpStatus = response.code(),
                    code = code,
                    backendMessage = parsed.message,
                    parsedError = parsed,
                )
                RepositoryResult.Error(code, message)
            }
        } catch (t: Throwable) {
            RepositoryResult.Exception(t)
        }
    }

    override suspend fun previewCsv(
        type: CsvImportType,
        csv: String,
        outletId: String?,
    ): RepositoryResult<CsvImportPreviewData> {
        validatePayloadLength(csv)?.let { return it }
        return if (type == CsvImportType.PRODUCTS) {
            val res = safeApiCall {
                importApiProvider().previewProductsCsv(ProductCsvImportV1Request(csv = csv, outletId = outletId))
            }
            mapPreviewResult(res) { dto ->
                CsvImportPreviewData(
                    totalRows = dto.totalRows,
                    validRows = dto.validRows,
                    invalidRows = dto.invalidRows,
                    allValid = dto.allValid,
                    openingCount = dto.openingCount,
                    errors = dto.errors.map { CsvImportRowError(it.row, it.sku, it.message) },
                )
            }
        } else {
            val res = safeApiCall {
                importApiProvider().previewOnboardingCsv(type.apiSlug, OnboardingCsvImportV1Request(csv = csv))
            }
            mapPreviewResult(res) { dto ->
                CsvImportPreviewData(
                    totalRows = dto.totalRows,
                    validRows = dto.validRows,
                    invalidRows = dto.invalidRows,
                    allValid = dto.allValid,
                    openingCount = 0,
                    errors = dto.errors.map { CsvImportRowError(it.row, it.identifier, it.message) },
                )
            }
        }
    }

    override suspend fun commitCsv(
        type: CsvImportType,
        csv: String,
        outletId: String?,
    ): RepositoryResult<CsvImportCommitResult> {
        validatePayloadLength(csv)?.let { return it }
        return if (type == CsvImportType.PRODUCTS) {
            safeApiCall {
                importApiProvider().commitProductsCsv(ProductCsvImportV1Request(csv = csv, outletId = outletId))
            }.toRepositoryResult { envelope ->
                val dto = envelope.data
                    ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons impor produk kosong.")
                RepositoryResult.Success(
                    CsvImportCommitResult(
                        importedCount = dto.importedProducts,
                        restoredCount = dto.restoredProducts,
                        createdCategoryCount = dto.createdCategory,
                        openingBalancesCount = dto.openingBalances,
                    )
                )
            }
        } else {
            safeApiCall {
                importApiProvider().commitOnboardingCsv(type.apiSlug, OnboardingCsvImportV1Request(csv = csv))
            }.toRepositoryResult { envelope ->
                val dto = envelope.data
                    ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons impor CSV kosong.")
                RepositoryResult.Success(CsvImportCommitResult(importedCount = dto.imported))
            }
        }
    }

    private fun <T> mapPreviewResult(
        result: NetworkResult<com.tbterminal.app.data.remote.ApiEnvelope<T>>,
        mapper: (T) -> CsvImportPreviewData,
    ): RepositoryResult<CsvImportPreviewData> {
        if (result is NetworkResult.Error) {
            val rowErrors = result.parsedError?.csvImportRowErrors().orEmpty()
            if (result.code == ApiErrorCodes.CSV_IMPORT_INVALID && rowErrors.isNotEmpty()) {
                return RepositoryResult.Success(
                    CsvImportPreviewData(
                        totalRows = rowErrors.size,
                        validRows = 0,
                        invalidRows = rowErrors.size,
                        allValid = false,
                        errors = rowErrors.map { CsvImportRowError(it.row, it.identifier, it.message) },
                    )
                )
            }
        }
        return result.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pratinjau CSV kosong.")
            RepositoryResult.Success(mapper(dto))
        }
    }

    private fun validatePayloadLength(csv: String): RepositoryResult.Error? {
        if (csv.length > CSV_MAX_CHARACTERS) {
            return RepositoryResult.Error(
                ApiErrorCodes.PAYLOAD_TOO_LARGE,
                "Berkas CSV terlalu besar (${csv.length} karakter). Maksimal $CSV_MAX_CHARACTERS karakter.",
            )
        }
        return null
    }
}
