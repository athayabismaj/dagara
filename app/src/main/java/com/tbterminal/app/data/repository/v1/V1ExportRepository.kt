package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.CsvDelimiterOption
import com.tbterminal.app.data.model.DataExportJob
import com.tbterminal.app.data.model.DataExportPage
import com.tbterminal.app.data.model.DataExportStatus
import com.tbterminal.app.data.model.ExportCsvType
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.remote.ApiErrorParser
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.DataExportV1Dto
import com.tbterminal.app.data.remote.v1.ExportsV1Api
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.Response

data class CsvExportFilter(
    val startDate: String? = null,
    val endDate: String? = null,
    val outletId: String? = null,
    val cashierId: String? = null,
    val customerId: String? = null,
    val supplierId: String? = null,
    val productId: String? = null,
    val categoryId: String? = null,
    val paymentMethod: String? = null,
    val status: String? = null,
    val search: String? = null,
)

interface ExportRepository {
    suspend fun exportCsv(
        type: ExportCsvType,
        filter: CsvExportFilter,
        delimiter: CsvDelimiterOption = CsvDelimiterOption.SEMICOLON,
        output: OutputStream,
    ): RepositoryResult<Unit>

    suspend fun requestDataExport(): RepositoryResult<DataExportJob>

    suspend fun listDataExports(
        page: Int = 1,
        limit: Int = 20,
    ): RepositoryResult<DataExportPage>

    suspend fun getDataExportStatus(id: String): RepositoryResult<DataExportJob>

    suspend fun downloadDataExport(
        id: String,
        output: OutputStream,
    ): RepositoryResult<Unit>
}

class V1ExportRepository(
    private val exportsApiProvider: () -> ExportsV1Api,
) : ExportRepository {

    override suspend fun exportCsv(
        type: ExportCsvType,
        filter: CsvExportFilter,
        delimiter: CsvDelimiterOption,
        output: OutputStream,
    ): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        if (type.supportsDateRange) {
            V1ReportsRepository.validateMaxReportRange(filter.startDate, filter.endDate)?.let { err ->
                runCatching { output.close() }
                return@withContext err
            }
        }
        streamToOutput(output) {
            exportsApiProvider().exportCsv(
                type = type.slug,
                startDate = if (type.supportsDateRange) filter.startDate?.takeIf(String::isNotBlank) else null,
                endDate = if (type.supportsDateRange) filter.endDate?.takeIf(String::isNotBlank) else null,
                delimiter = delimiter.queryValue,
                outletId = filter.outletId?.takeIf(String::isNotBlank),
                cashierId = filter.cashierId?.takeIf(String::isNotBlank),
                customerId = filter.customerId?.takeIf(String::isNotBlank),
                supplierId = filter.supplierId?.takeIf(String::isNotBlank),
                productId = filter.productId?.takeIf(String::isNotBlank),
                categoryId = filter.categoryId?.takeIf(String::isNotBlank),
                paymentMethod = filter.paymentMethod?.takeIf(String::isNotBlank),
                status = filter.status?.takeIf(String::isNotBlank),
                search = filter.search?.takeIf(String::isNotBlank),
            )
        }
    }

    override suspend fun requestDataExport(): RepositoryResult<DataExportJob> {
        return safeApiCall { exportsApiProvider().requestDataExport() }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = ApiErrorCodes.EMPTY_BODY,
                message = UserFacingErrorMapper.message(code = ApiErrorCodes.EMPTY_BODY),
            )
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun listDataExports(
        page: Int,
        limit: Int,
    ): RepositoryResult<DataExportPage> {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            exportsApiProvider().listDataExports(page = safePage, limit = safeLimit)
        }.toRepositoryResult { envelope ->
            val items = envelope.data.orEmpty().map { it.toDomain() }
            val meta = envelope.paginationMeta()
            val total = meta?.total ?: items.size.toLong()
            val currentPage = meta?.page ?: safePage
            val pageLimit = meta?.limit ?: safeLimit
            val totalPages = meta?.totalPages ?: 1
            RepositoryResult.Success(
                DataExportPage(
                    items = items,
                    total = total,
                    page = currentPage,
                    limit = pageLimit,
                    totalPages = totalPages,
                )
            )
        }
    }

    override suspend fun getDataExportStatus(id: String): RepositoryResult<DataExportJob> {
        return safeApiCall {
            exportsApiProvider().getDataExportStatus(id)
        }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = ApiErrorCodes.EMPTY_BODY,
                message = UserFacingErrorMapper.message(code = ApiErrorCodes.EMPTY_BODY),
            )
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun downloadDataExport(
        id: String,
        output: OutputStream,
    ): RepositoryResult<Unit> = withContext(Dispatchers.IO) {
        streamToOutput(output) {
            exportsApiProvider().downloadDataExport(id)
        }
    }

    private suspend fun streamToOutput(
        output: OutputStream,
        call: suspend () -> Response<ResponseBody>,
    ): RepositoryResult<Unit> {
        return try {
            val response = call()
            if (!response.isSuccessful) {
                runCatching { output.close() }
                val rawBody = runCatching { response.errorBody()?.string() }.getOrNull()
                val parsed = ApiErrorParser.parse(
                    httpStatus = response.code(),
                    rawBody = rawBody,
                    retryAfterHeader = response.headers()["Retry-After"],
                )
                return RepositoryResult.Error(
                    code = parsed.code,
                    message = UserFacingErrorMapper.message(
                        httpStatus = response.code(),
                        code = parsed.code,
                        backendMessage = parsed.message,
                        retryAfterSeconds = parsed.retryAfterSeconds,
                        parsedError = parsed,
                    ),
                    httpStatus = response.code(),
                )
            }
            val body = response.body()
            if (body == null) {
                runCatching { output.close() }
                return RepositoryResult.Error(
                    code = ApiErrorCodes.EMPTY_BODY,
                    message = UserFacingErrorMapper.message(code = ApiErrorCodes.EMPTY_BODY),
                    httpStatus = response.code(),
                )
            }
            body.byteStream().use { input ->
                output.use { dest ->
                    input.copyTo(dest)
                    dest.flush()
                }
            }
            RepositoryResult.Success(Unit)
        } catch (cancelled: CancellationException) {
            runCatching { output.close() }
            throw cancelled
        } catch (t: Throwable) {
            runCatching { output.close() }
            RepositoryResult.Exception(t)
        }
    }
}

private fun DataExportV1Dto.toDomain() = DataExportJob(
    id = id,
    requestedBy = requestedBy,
    requestedByName = requestedByName,
    format = format,
    status = DataExportStatus.fromRaw(status),
    sizeBytes = sizeBytes,
    sha256 = sha256,
    expiresAt = expiresAt,
    completedAt = completedAt,
    errorMessage = errorMessage,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
