package id.dagara.app.data.repository.v1

import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.AcceptSyncReviewV1Request
import id.dagara.app.data.remote.v1.DismissSyncReviewV1Request
import id.dagara.app.data.remote.v1.OwnerSyncReviewV1Dto
import id.dagara.app.data.remote.v1.ProductDataDto
import id.dagara.app.data.remote.v1.ResolveReviewNoteV1Request
import id.dagara.app.data.remote.v1.SyncReviewCashImpactV1Dto
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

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
    /** Hanya diisi di detail: harga yang dibayar cocok dengan harga kontraktor (lihat [ContractorOriginCheck]). */
    val customerMadeAsContractor: Boolean = false,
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
    val receiptNumber: String? = null,
    /** Hanya terisi bila nomor nota diganti karena sudah dipakai atau tidak terbaca. */
    val originalReceiptNumber: String? = null,
    /** Hanya terisi bila datanya masuk ke shift susulan. */
    val recoveredSessionNumber: String? = null,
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

    /** [customerId] hanya diisi setelah server menjawab `SYNC_REVIEW_INPUT_REQUIRED`. */
    suspend fun acceptReview(id: String, note: String, customerId: String? = null): RepositoryResult<OwnerSyncReviewActionResult>

    suspend fun retryReview(id: String): RepositoryResult<OwnerSyncReviewActionResult>

    suspend fun acceptClientValues(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult>

    suspend fun acceptAdjustedTime(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult>

    suspend fun dismissReview(id: String, reason: String): RepositoryResult<OwnerSyncReviewActionResult>
}

class V1OwnerSyncReviewRepository(
    private val syncApiProvider: () -> SyncV1Api,
    private val deviceIdProvider: () -> String,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.of("Asia/Jakarta") },
    private val productLoader: suspend (String) -> ProductDataDto? = { null },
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
            val zoneId = zoneIdProvider()
            val items = envelope.data.orEmpty().map { it.toDomain(zoneId) }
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
        val loaded = safeApiCall {
            syncApiProvider().getOwnerReview(deviceId = deviceIdProvider(), id = id)
        }.toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", "Detail tinjauan kosong.")
            RepositoryResult.Success(dto)
        }
        return when (loaded) {
            is RepositoryResult.Success -> RepositoryResult.Success(
                loaded.data.toDomain(zoneIdProvider())
                    .copy(customerMadeAsContractor = wasCustomerMadeAsContractor(loaded.data))
            )
            is RepositoryResult.Error -> loaded
            is RepositoryResult.Exception -> loaded
        }
    }

    /** Penjelasan tambahan saja: bila harga produk tidak termuat, detail tetap tampil tanpa penjelasan ini. */
    private suspend fun wasCustomerMadeAsContractor(review: OwnerSyncReviewV1Dto): Boolean {
        val lines = ContractorOriginCheck.linesToCheck(review)
        if (lines.isEmpty()) return false
        return withTimeoutOrNull(PRODUCT_LOOKUP_TIMEOUT_MILLIS) {
            lines.groupBy { it.productId }.entries.take(MAX_PRODUCTS_TO_CHECK).all { (productId, productLines) ->
                val product = runSuspendCatching { productLoader(productId) }.getOrNull()
                product != null && productLines.all { ContractorOriginCheck.isContractorPrice(it, product) }
            }
        } ?: false
    }

    override suspend fun acceptReview(
        id: String,
        note: String,
        customerId: String?,
    ): RepositoryResult<OwnerSyncReviewActionResult> = executeReviewAction("Respons penerimaan tinjauan kosong.") {
        syncApiProvider().acceptReview(id, AcceptSyncReviewV1Request(note = note.trim(), customerId = customerId))
    }

    override suspend fun retryReview(id: String): RepositoryResult<OwnerSyncReviewActionResult> =
        executeReviewAction("Respons coba ulang kosong.") { syncApiProvider().retryReview(id) }

    override suspend fun acceptClientValues(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult> =
        executeReviewAction("Respons persetujuan nilai kosong.") {
            syncApiProvider().acceptClientValues(id, ResolveReviewNoteV1Request(note = note.trim()))
        }

    override suspend fun acceptAdjustedTime(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult> =
        executeReviewAction("Respons penyesuaian waktu kosong.") {
            syncApiProvider().acceptAdjustedTime(id, ResolveReviewNoteV1Request(note = note.trim()))
        }

    override suspend fun dismissReview(id: String, reason: String): RepositoryResult<OwnerSyncReviewActionResult> =
        executeReviewAction("Respons pengabaian tinjauan kosong.") {
            syncApiProvider().dismissReview(id, DismissSyncReviewV1Request(reason = reason.trim()))
        }

    private suspend fun executeReviewAction(
        emptyMessage: String,
        call: suspend () -> retrofit2.Response<id.dagara.app.data.remote.ApiEnvelope<id.dagara.app.data.remote.v1.SyncReviewActionV1Dto>>,
    ): RepositoryResult<OwnerSyncReviewActionResult> {
        val result = safeApiCall(call).toRepositoryResult { envelope ->
            val dto = envelope.data
                ?: return@toRepositoryResult RepositoryResult.Error("EMPTY_BODY", emptyMessage)
            RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = dto.review.toDomain(zoneIdProvider()),
                    resultingResourceId = dto.resultingResourceId,
                    flags = dto.flags,
                    cashImpact = dto.cashImpact?.toDomain(),
                    receiptNumber = dto.receiptNumber,
                    originalReceiptNumber = dto.originalReceiptNumber,
                    recoveredSessionNumber = dto.recoveredSessionNumber,
                )
            )
        }
        if (result is RepositoryResult.Error && result.code.trim().uppercase() == ApiErrorCodes.TERMINAL_INACTIVE) {
            return result.copy(message = MSG_RETRY_TERMINAL_INACTIVE)
        }
        if (result is RepositoryResult.Success && !result.data.review.status.equals("PENDING", ignoreCase = true)) {
            _pendingCountFlow.update { current -> current?.let { (it - 1).coerceAtLeast(0) } }
        }
        return result
    }

    companion object {
        const val MSG_RETRY_TERMINAL_INACTIVE = "Aktifkan perangkat kasirnya dulu di Perangkat kasir, lalu proses lagi"
        private const val MAX_PRODUCTS_TO_CHECK = 5
        private const val PRODUCT_LOOKUP_TIMEOUT_MILLIS = 5_000L
    }
}

private fun OwnerSyncReviewV1Dto.toDomain(zoneId: ZoneId) = OwnerSyncReviewItem(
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
    summary = SyncReviewDetailsParser.parse(this, zoneId = zoneId),
)

private fun SyncReviewCashImpactV1Dto.toDomain() = SyncReviewCashImpact(
    cashSalesImpact = cashSalesImpact,
    cashExpenseImpact = cashExpenseImpact,
    netCashImpact = netCashImpact,
    note = note,
)
