package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.DismissSyncReviewV1Request
import com.tbterminal.app.data.remote.v1.OwnerSyncReviewV1Dto
import com.tbterminal.app.data.remote.v1.ResolveReviewNoteV1Request
import com.tbterminal.app.data.remote.v1.SyncReviewCashImpactV1Dto
import com.tbterminal.app.data.remote.v1.SyncV1Api
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OwnerSyncReviewItem(
    val id: String,
    val kind: String,
    val deviceId: String,
    val clientGeneratedId: String,
    val cashierUserId: String,
    val cashierName: String,
    val cashSessionId: String?,
    val reasonCode: String,
    val status: String,
    val resolutionNote: String?,
    val resolvedByName: String?,
    val resolvedAt: String?,
    val resultingResourceId: String?,
    val createdAt: String,
    val summary: SyncReviewParsedSummary,
)

data class OwnerSyncReviewPage(
    val data: List<OwnerSyncReviewItem>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
)

data class SyncReviewCashImpact(
    val cashSalesImpact: Long,
    val cashExpenseImpact: Long,
    val netCashImpact: Long,
    val note: String,
)

data class OwnerSyncReviewActionResult(
    val review: OwnerSyncReviewItem,
    val resultingResourceId: String?,
    val flags: List<String>,
    val cashImpact: SyncReviewCashImpact?,
)

interface OwnerSyncReviewRepository {
    val pendingCountFlow: StateFlow<Int?>

    suspend fun listReviews(
        page: Int = 1,
        limit: Int = 20,
        status: String? = null,
        kind: String? = null,
        cashierId: String? = null,
        startDate: String? = null,
        endDate: String? = null,
    ): RepositoryResult<OwnerSyncReviewPage>

    suspend fun getPendingCount(): RepositoryResult<Int>

    suspend fun getReviewDetail(id: String): RepositoryResult<OwnerSyncReviewItem>

    suspend fun retryReview(id: String): RepositoryResult<OwnerSyncReviewActionResult>

    suspend fun acceptClientValues(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult>

    suspend fun acceptAdjustedTime(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult>

    suspend fun dismissReview(id: String, reason: String): RepositoryResult<OwnerSyncReviewActionResult>
}

class V1OwnerSyncReviewRepository(
    private val syncApiProvider: () -> SyncV1Api,
    private val deviceIdProvider: () -> String,
) : OwnerSyncReviewRepository {

    private val _pendingCountFlow = MutableStateFlow<Int?>(null)
    override val pendingCountFlow: StateFlow<Int?> = _pendingCountFlow.asStateFlow()

    override suspend fun listReviews(
        page: Int,
        limit: Int,
        status: String?,
        kind: String?,
        cashierId: String?,
        startDate: String?,
        endDate: String?,
    ): RepositoryResult<OwnerSyncReviewPage> {
        val safeLimit = limit.coerceIn(1, 100)
        return safeApiCall {
            syncApiProvider().listOwnerReviews(
                deviceId = deviceIdProvider(),
                page = page,
                limit = safeLimit,
                status = status?.takeIf(String::isNotBlank),
                kind = kind?.takeIf(String::isNotBlank),
                cashierId = cashierId?.takeIf(String::isNotBlank),
                startDate = startDate?.takeIf(String::isNotBlank),
                endDate = endDate?.takeIf(String::isNotBlank),
            )
        }.toRepositoryResult { envelope ->
            val meta = envelope.paginationMeta()
            val items = envelope.data.orEmpty().map { it.toDomain() }
            val total = meta?.total ?: items.size.toLong()
            if (status.equals("PENDING", ignoreCase = true) && kind.isNullOrBlank() &&
                cashierId.isNullOrBlank() && startDate.isNullOrBlank() && endDate.isNullOrBlank()
            ) {
                _pendingCountFlow.value = total.toInt().coerceAtLeast(0)
            }
            RepositoryResult.Success(
                OwnerSyncReviewPage(
                    data = items,
                    total = total,
                    page = meta?.page ?: page,
                    limit = meta?.limit ?: safeLimit,
                    totalPages = meta?.totalPages?.coerceAtLeast(1) ?: 1,
                )
            )
        }
    }

    override suspend fun getPendingCount(): RepositoryResult<Int> {
        return when (val res = listReviews(page = 1, limit = 1, status = "PENDING")) {
            is RepositoryResult.Success -> {
                val count = res.data.total.toInt().coerceAtLeast(0)
                _pendingCountFlow.value = count
                RepositoryResult.Success(count)
            }
            is RepositoryResult.Error -> res
            is RepositoryResult.Exception -> res
        }
    }

    override suspend fun getReviewDetail(id: String): RepositoryResult<OwnerSyncReviewItem> {
        return safeApiCall {
            syncApiProvider().getOwnerReview(deviceId = deviceIdProvider(), id = id)
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Detail tinjauan kosong.")
            RepositoryResult.Success(dto.toDomain())
        }
    }

    override suspend fun retryReview(id: String): RepositoryResult<OwnerSyncReviewActionResult> {
        val result = safeApiCall { syncApiProvider().retryReview(id) }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons coba ulang kosong.")
            RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = dto.review.toDomain(),
                    resultingResourceId = dto.resultingResourceId,
                    flags = dto.flags,
                    cashImpact = dto.cashImpact?.toDomain(),
                )
            )
        }
        if (result is RepositoryResult.Success) {
            getPendingCount()
        }
        return result
    }

    override suspend fun acceptClientValues(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult> {
        val result = safeApiCall {
            syncApiProvider().acceptClientValues(id, ResolveReviewNoteV1Request(note = note.trim()))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons persetujuan nilai kosong.")
            RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = dto.review.toDomain(),
                    resultingResourceId = dto.resultingResourceId,
                    flags = dto.flags,
                    cashImpact = dto.cashImpact?.toDomain(),
                )
            )
        }
        if (result is RepositoryResult.Success) {
            getPendingCount()
        }
        return result
    }

    override suspend fun acceptAdjustedTime(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult> {
        val result = safeApiCall {
            syncApiProvider().acceptAdjustedTime(id, ResolveReviewNoteV1Request(note = note.trim()))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons penyesuaian waktu kosong.")
            RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = dto.review.toDomain(),
                    resultingResourceId = dto.resultingResourceId,
                    flags = dto.flags,
                    cashImpact = dto.cashImpact?.toDomain(),
                )
            )
        }
        if (result is RepositoryResult.Success) {
            getPendingCount()
        }
        return result
    }

    override suspend fun dismissReview(id: String, reason: String): RepositoryResult<OwnerSyncReviewActionResult> {
        val result = safeApiCall {
            syncApiProvider().dismissReview(id, DismissSyncReviewV1Request(reason = reason.trim()))
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Respons pengabaian tinjauan kosong.")
            RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = dto.review.toDomain(),
                    resultingResourceId = dto.resultingResourceId,
                    flags = dto.flags,
                    cashImpact = dto.cashImpact?.toDomain(),
                )
            )
        }
        if (result is RepositoryResult.Success) {
            getPendingCount()
        }
        return result
    }
}

private fun OwnerSyncReviewV1Dto.toDomain() = OwnerSyncReviewItem(
    id = id,
    kind = kind,
    deviceId = deviceId,
    clientGeneratedId = clientGeneratedId,
    cashierUserId = cashierUserId,
    cashierName = cashierName,
    cashSessionId = cashSessionId,
    reasonCode = reasonCode,
    status = status,
    resolutionNote = resolutionNote,
    resolvedByName = resolvedByName,
    resolvedAt = resolvedAt,
    resultingResourceId = resultingResourceId,
    createdAt = createdAt,
    summary = SyncReviewDetailsParser.parse(this),
)

private fun SyncReviewCashImpactV1Dto.toDomain() = SyncReviewCashImpact(
    cashSalesImpact = cashSalesImpact,
    cashExpenseImpact = cashExpenseImpact,
    netCashImpact = netCashImpact,
    note = note,
)
