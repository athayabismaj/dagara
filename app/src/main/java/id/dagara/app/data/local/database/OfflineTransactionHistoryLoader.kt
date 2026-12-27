package id.dagara.app.data.local.database

import id.dagara.app.data.remote.v1.SyncCheckoutRequestDto
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.local.retention.LocalRetentionPolicy
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.matchesReceiptNumber
import id.dagara.app.data.repository.v1.CheckoutV1PaymentMapper
import id.dagara.app.data.repository.v1.toDeviceOffsetIso
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.components.offline.formatOfflineTimestamp
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val OFFLINE_WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")
private val REFUNDED = setOf("refunded", "refund", "direfund", "dikembalikan")

object LocalTransactionRouteId {
    const val PREFIX = "local:"

    fun encode(localId: Long): String = "$PREFIX$localId"

    fun isLocalUnsyncedId(id: String): Boolean = id.trim().startsWith(PREFIX)

    fun parseLocalIdOrNull(id: String): Long? {
        val trimmed = id.trim()
        if (!trimmed.startsWith(PREFIX)) return null
        return trimmed.removePrefix(PREFIX).toLongOrNull()
    }
}

fun formatOfflineDataLabel(timestampMillis: Long): String {
    return "Data offline per ${formatOfflineTimestamp(timestampMillis)}"
}

/**
 * Appends a concise 30-day retention note to [baseLabel] when the user views a range
 * that can exceed local offline history retention ("Semua" or > 30 days ago).
 */
fun decorateOfflineHistoryLabelForRange(
    baseLabel: String?,
    selectedPreset: String?,
    startDate: String?,
    nowMillis: Long = System.currentTimeMillis(),
): String? {
    val label = baseLabel?.takeIf(String::isNotBlank) ?: return null
    val isAllPreset = selectedPreset.equals("Semua", ignoreCase = true)
    val earliestRetainedDate = Instant.ofEpochMilli(nowMillis)
        .atZone(OFFLINE_WIB_ZONE)
        .toLocalDate()
        .minusDays(LocalRetentionPolicy.OFFLINE_REPORT_MAX_LOOKBACK_DAYS)
    val parsedStart = startDate?.trim()?.take(10)?.let { raw ->
        runCatching { LocalDate.parse(raw) }.getOrNull()
    }
    val exceedsRetentionWindow = isAllPreset || (parsedStart != null && parsedStart.isBefore(earliestRetainedDate))
    return if (exceedsRetentionWindow) "$label · Maks. 30 hari terakhir" else label
}

enum class OfflineHistorySortOrder {
    NEWEST,
    HIGHEST_AMOUNT,
    RECEIPT_ASC,
}

data class OfflineHistoryFilter(
    val query: String = "",
    val statusFilter: String = "Semua",
    val paymentMethodFilter: String = "Semua",
    val startDate: String? = null,
    val endDate: String? = null,
    val selectedPreset: String? = "Hari ini",
    val sortOrder: OfflineHistorySortOrder = OfflineHistorySortOrder.NEWEST,
    val page: Int = 1,
    val limit: Int = 50,
)

data class OfflineHistoryListResult(
    val page: CashTransactionPage,
    val offlineDataLabel: String?,
    val hasAnyLocalOrCachedData: Boolean,
    val latestCachedAtMillis: Long?,
)

sealed interface OfflineReceiptDetailResult {
    data class Found(
        val detail: CashTransactionDetail,
        val refundResult: TransactionRefundResult?,
        val offlineDataLabel: String,
        val isLocalUnsynced: Boolean,
        val dataCachedAtMillis: Long? = null,
    ) : OfflineReceiptDetailResult

    data class DetailNotCached(
        val message: String,
        val offlineDataLabel: String?,
    ) : OfflineReceiptDetailResult

    data class NotFound(
        val message: String,
    ) : OfflineReceiptDetailResult
}

class OfflineTransactionHistoryLoader(
    private val database: TbTerminalDatabase,
    private val ownerUserIdProvider: () -> String?,
    private val ownerNameProvider: () -> String? = { null },
    /** Zona waktu usaha untuk saringan tanggal; jam yang tampil mengikuti zona HP, sama dengan transaksi dari server. */
    private val businessZoneProvider: () -> ZoneId = { OFFLINE_WIB_ZONE },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun loadList(
        filter: OfflineHistoryFilter,
        ownerUserIdOverride: String? = null,
    ): OfflineHistoryListResult = withContext(ioDispatcher) {
        val ownerUserId = (ownerUserIdOverride ?: ownerUserIdProvider())?.trim()?.takeIf(String::isNotBlank)
            ?: return@withContext OfflineHistoryListResult(
                page = CashTransactionPage(
                    data = emptyList(),
                    total = 0L,
                    page = 1,
                    limit = filter.limit.coerceAtLeast(1),
                    totalPages = 1,
                ),
                offlineDataLabel = null,
                hasAnyLocalOrCachedData = false,
                latestCachedAtMillis = null,
            )

        val cachedRows = runSuspendCatching {
            database.cachedServerTransactionDao().getAllForOwner(ownerUserId)
        }.getOrDefault(emptyList())

        val localRows = runSuspendCatching {
            database.transactionDao().getNonDeletedForCashier(ownerUserId)
        }.getOrDefault(emptyList())

        val hasAnyData = cachedRows.isNotEmpty() || localRows.isNotEmpty()
        val latestTimestamp = cachedRows.maxOfOrNull { it.cachedAt }
            ?: localRows.maxOfOrNull { maxOf(it.updatedAt, it.occurredAt) }
        val offlineLabel = latestTimestamp?.let(::formatOfflineDataLabel)

        val cachedServerIds = cachedRows.map { it.serverId }.toSet()
        val cachedClientIds = cachedRows.mapNotNull { it.clientGeneratedId?.trim()?.takeIf(String::isNotBlank) }.toSet()

        val dedupedLocalRows = localRows.filter { local ->
            if (local.syncStatus == SyncStatus.DISMISSED) return@filter false
            val serverId = local.serverId?.trim()?.takeIf(String::isNotBlank)
            val clientId = local.clientGeneratedId.trim()
            val matchesServerId = serverId != null && serverId in cachedServerIds
            val matchesClientId = clientId.isNotBlank() && clientId in cachedClientIds
            !matchesServerId && !matchesClientId
        }

        val cachedTransactions = cachedRows.map { it.toCashTransaction() }
        val localTransactions = dedupedLocalRows.map { local ->
            summaryOf(local)
        }

        val merged = (localTransactions + cachedTransactions)
            .filter { tx -> matches(tx, filter) }

        val sorted = when (filter.sortOrder) {
            OfflineHistorySortOrder.NEWEST -> merged.sortedByDescending { it.createdAt }
            OfflineHistorySortOrder.HIGHEST_AMOUNT -> merged.sortedByDescending { it.total }
            OfflineHistorySortOrder.RECEIPT_ASC -> merged.sortedBy { it.receiptId.ifBlank { it.id }.lowercase() }
        }

        val safeLimit = filter.limit.coerceAtLeast(1)
        val total = sorted.size.toLong()
        val totalPages = if (total == 0L) 1 else ((total + safeLimit - 1) / safeLimit).toInt()
        val safePage = filter.page.coerceIn(1, totalPages)
        val fromIndex = ((safePage - 1) * safeLimit).coerceAtMost(sorted.size)
        val toIndex = (fromIndex + safeLimit).coerceAtMost(sorted.size)
        val pageItems = sorted.subList(fromIndex, toIndex)

        OfflineHistoryListResult(
            page = CashTransactionPage(
                data = pageItems,
                total = total,
                page = safePage,
                limit = safeLimit,
                totalPages = totalPages,
            ),
            offlineDataLabel = offlineLabel,
            hasAnyLocalOrCachedData = hasAnyData,
            latestCachedAtMillis = latestTimestamp,
        )
    }

    suspend fun loadDetail(
        transactionId: String,
        ownerUserIdOverride: String? = null,
    ): OfflineReceiptDetailResult = withContext(ioDispatcher) {
        val ownerUserId = (ownerUserIdOverride ?: ownerUserIdProvider())?.trim()?.takeIf(String::isNotBlank)
            ?: return@withContext OfflineReceiptDetailResult.NotFound("Sesi pengguna tidak ditemukan.")

        val cleanId = transactionId.trim()
        if (cleanId.isBlank()) {
            return@withContext OfflineReceiptDetailResult.NotFound("ID transaksi tidak valid.")
        }

        if (LocalTransactionRouteId.isLocalUnsyncedId(cleanId)) {
            val localId = LocalTransactionRouteId.parseLocalIdOrNull(cleanId)
                ?: return@withContext OfflineReceiptDetailResult.NotFound("ID transaksi lokal tidak valid.")
            val localTx = runSuspendCatching {
                database.transactionDao().getByLocalId(localId)
            }.getOrNull()
            if (localTx == null || localTx.deletedAt != null || localTx.cashierUserId != ownerUserId) {
                return@withContext OfflineReceiptDetailResult.NotFound("Transaksi lokal tidak ditemukan.")
            }
            val detail = buildDetailFromLocalEntity(
                localTx = localTx,
                routeTransactionId = cleanId,
                cachedOverride = null,
            )
            val label = formatOfflineDataLabel(maxOf(localTx.updatedAt, localTx.occurredAt))
            return@withContext OfflineReceiptDetailResult.Found(
                detail = detail,
                refundResult = null,
                offlineDataLabel = label,
                isLocalUnsynced = true,
                dataCachedAtMillis = null,
            )
        }

        val cached = runSuspendCatching {
            database.cachedServerTransactionDao().getByOwnerAndServerId(ownerUserId, cleanId)
        }.getOrNull()

        if (cached != null && cached.hasDetail && !cached.detailJson.isNullOrBlank()) {
            val detail = cached.toCashTransactionDetail()
            if (detail != null) {
                val cachedAtMillis = cached.detailCachedAt ?: cached.cachedAt
                return@withContext OfflineReceiptDetailResult.Found(
                    detail = detail,
                    refundResult = cached.decodeRefundResult(),
                    offlineDataLabel = formatOfflineDataLabel(cachedAtMillis),
                    isLocalUnsynced = false,
                    dataCachedAtMillis = cachedAtMillis,
                )
            }
        }

        val localTx = runSuspendCatching {
            database.transactionDao().getByServerIdForCashier(cleanId, ownerUserId)
        }.getOrNull()

        if (localTx != null) {
            val detail = buildDetailFromLocalEntity(
                localTx = localTx,
                routeTransactionId = cleanId,
                cachedOverride = cached,
            )
            val cachedAtMillis = cached?.detailCachedAt ?: cached?.cachedAt
            val label = formatOfflineDataLabel(cachedAtMillis ?: maxOf(localTx.updatedAt, localTx.occurredAt))
            return@withContext OfflineReceiptDetailResult.Found(
                detail = detail,
                refundResult = cached?.decodeRefundResult(),
                offlineDataLabel = label,
                isLocalUnsynced = false,
                dataCachedAtMillis = cachedAtMillis,
            )
        }

        if (cached != null) {
            return@withContext OfflineReceiptDetailResult.DetailNotCached(
                message = "Detail struk ini belum tersimpan untuk mode offline. Buka kembali saat terhubung ke server.",
                offlineDataLabel = formatOfflineDataLabel(cached.cachedAt),
            )
        }

        OfflineReceiptDetailResult.NotFound(
            message = "Koneksi bermasalah dan detail struk belum tersimpan secara offline.",
        )
    }

    internal suspend fun summaryOf(local: LocalTransactionEntity): CashTransaction {
        val payments = runSuspendCatching {
            database.paymentDao().getByTransaction(local.localId)
        }.getOrDefault(emptyList())
        val paymentMethods = resolveLocalPaymentMethods(local, payments)
        val syncPayload = readLocalSyncPayload(local.localId)
        val customerName = resolveLocalCustomerName(local, syncPayload)
        val cashierName = ownerNameProvider()?.trim()?.takeIf(String::isNotBlank)
        return CashTransaction(
            id = local.serverId?.takeIf(String::isNotBlank) ?: LocalTransactionRouteId.encode(local.localId),
            receiptId = local.transactionCode,
            sessionId = local.cashSessionServerId ?: local.cashSessionLocalId?.let { "local-session:$it" }.orEmpty(),
            customerId = local.customerServerId,
            customerName = customerName,
            cashierId = local.cashierUserId.orEmpty(),
            cashierName = cashierName,
            paymentMethods = paymentMethods,
            type = "PENJUALAN",
            status = if (local.serverId.isNullOrBlank() && local.remainingAmount.isPositive && local.paidAmount.isPositive) "PARTIAL" else local.status,
            total = local.total.toBigDecimal(),
            paidAmount = local.paidAmount.toBigDecimal(),
            remainingAmount = local.remainingAmount.toBigDecimal(),
            createdAt = local.occurredAt.toDeviceOffsetString(),
            voidedAt = null,
            voidReason = null,
        )
    }

    private suspend fun buildDetailFromLocalEntity(
        localTx: LocalTransactionEntity,
        routeTransactionId: String,
        cachedOverride: id.dagara.app.data.local.entity.CachedServerTransactionEntity?,
    ): CashTransactionDetail {
        val localItems = runSuspendCatching {
            database.transactionItemDao().getByTransaction(localTx.localId)
        }.getOrDefault(emptyList())
        val localPayments = runSuspendCatching {
            database.paymentDao().getByTransaction(localTx.localId)
        }.getOrDefault(emptyList())
        val syncPayload = readLocalSyncPayload(localTx.localId)
        val customerName = cachedOverride?.customerName ?: resolveLocalCustomerName(localTx, syncPayload)
        val cashierName = cachedOverride?.cashierName ?: ownerNameProvider()?.trim()?.takeIf(String::isNotBlank)
        val localMethods = syncPayload?.serverPaymentMethods() ?: resolveLocalPaymentMethods(localTx, localPayments)
        val effectiveMethods = cachedOverride?.decodePaymentMethods()?.takeIf { it.isNotEmpty() } ?: localMethods
        val occurredAtIso = cachedOverride?.createdAtIso ?: localTx.occurredAt.toDeviceOffsetString()

        val mappedItems = localItems.map { item -> item.toCashTransactionItem() }
        val itemDiscountTotal = localItems.fold(BigDecimal.ZERO) { acc, item ->
            acc.add(item.discount.toBigDecimal())
        }
        // `discount` pada penjualan lokal sudah memuat diskon barang.
        val totalDiscountAmount = localTx.discount.toBigDecimal().max(itemDiscountTotal)
        val transactionDiscountAmount = totalDiscountAmount.subtract(itemDiscountTotal)
        val changeAmount = BigDecimal.valueOf(syncPayload?.totals?.changeAmount ?: 0L)

        val mappedPayments = localPayments.mapIndexed { index, p ->
            TransactionPaymentDetail(
                id = p.serverId ?: LocalTransactionRouteId.encode(p.localId),
                method = syncPayload?.payments?.getOrNull(index)?.method?.lowercase(Locale.ROOT) ?: p.method,
                amount = p.amount.toBigDecimal(),
                reference = p.reference,
                paymentSource = "CHECKOUT",
                paidAt = p.paidAt.toDeviceOffsetString(),
            )
        }

        val total = cachedOverride?.total?.toBigDecimal() ?: localTx.total.toBigDecimal()
        val paidAmount = cachedOverride?.paidAmount?.toBigDecimal() ?: localTx.paidAmount.toBigDecimal()
        // Sisa piutang hanya pasti selama belum terkirim; sesudahnya bisa sudah dicicil di tempat lain.
        val receivable = localTx.remainingAmount.toBigDecimal()
            .takeIf { it > BigDecimal.ZERO && cachedOverride == null && localTx.serverId.isNullOrBlank() }
        val localStatus = if (receivable != null && paidAmount > BigDecimal.ZERO) "PARTIAL" else localTx.status

        return CashTransactionDetail(
            id = cachedOverride?.serverId ?: localTx.serverId?.takeIf(String::isNotBlank) ?: routeTransactionId,
            receiptId = cachedOverride?.receiptId ?: localTx.transactionCode,
            sessionId = cachedOverride?.sessionId ?: localTx.cashSessionServerId ?: "",
            customerId = cachedOverride?.customerId ?: localTx.customerServerId,
            customerName = customerName,
            userId = cachedOverride?.cashierId ?: localTx.cashierUserId.orEmpty(),
            cashierName = cashierName,
            paymentMethods = effectiveMethods,
            payments = mappedPayments,
            type = cachedOverride?.type ?: "PENJUALAN",
            status = cachedOverride?.status ?: localStatus,
            grossSubtotal = localTx.subtotal.toBigDecimal(),
            itemDiscountTotal = itemDiscountTotal,
            transactionDiscountAmount = transactionDiscountAmount,
            totalDiscountAmount = totalDiscountAmount,
            taxEnabled = localTx.taxEnabled,
            taxMode = localTx.taxMode,
            taxRate = localTx.taxRate.toBigDecimal(),
            taxLabel = localTx.taxLabel,
            taxableBase = localTx.taxableBase.toBigDecimal(),
            taxAmount = localTx.taxAmount.toBigDecimal(),
            roundingAmount = localTx.roundingAmount.toBigDecimal(),
            total = total,
            paidAmount = paidAmount,
            amountTendered = localTx.paidAmount.toBigDecimal().add(changeAmount),
            changeAmount = changeAmount,
            createdAt = occurredAtIso,
            voidedAt = cachedOverride?.voidedAt,
            voidedByName = cachedOverride?.voidedByName,
            voidReason = cachedOverride?.voidReason,
            notes = syncPayload?.notes,
            items = mappedItems,
            receivableStatus = receivable?.let { localStatus },
            receivableTotal = receivable,
            receivableRemainingAmount = receivable,
            receivableDueDate = syncPayload?.dueDays?.takeIf { receivable != null }?.let { days ->
                Instant.ofEpochMilli(localTx.occurredAt).atZone(businessZoneProvider()).toLocalDate().plusDays(days.toLong()).toString()
            },
        )
    }

    /** Nama metode yang sama dengan jawaban server, supaya struknya tidak berbeda sebelum dan sesudah terkirim. */
    private fun SyncCheckoutRequestDto.serverPaymentMethods(): List<String> {
        val methods = payments.map { it.method.lowercase(Locale.ROOT) }.distinct()
        return if (paymentType.equals(CheckoutV1PaymentMapper.CREDIT, ignoreCase = true)) methods + "credit" else methods
    }

    private fun resolveLocalPaymentMethods(
        local: LocalTransactionEntity,
        payments: List<LocalPaymentEntity>,
    ): List<String> {
        val methods = payments.mapNotNull { it.method.trim().takeIf(String::isNotBlank) }.distinct()
        if (methods.isNotEmpty()) return methods
        return if (local.remainingAmount.isPositive) listOf("hutang") else listOf("tunai")
    }

    private suspend fun readLocalSyncPayload(transactionLocalId: Long): SyncCheckoutRequestDto? {
        val queue = runSuspendCatching {
            database.syncQueueDao().getLatestForEntity(transactionLocalId, SyncEntityType.TRANSACTION)
        }.getOrNull() ?: return null
        return SyncPayloads.decodeCheckout(queue.payloadJson)
    }

    private suspend fun resolveLocalCustomerName(
        local: LocalTransactionEntity,
        @Suppress("UNUSED_PARAMETER") syncPayload: SyncCheckoutRequestDto?,
    ): String? {
        val byLocal = local.customerLocalId?.let { id ->
            runSuspendCatching { database.customerDao().getByLocalId(id)?.name }.getOrNull()
        }?.takeIf(String::isNotBlank)
        if (byLocal != null) return byLocal

        val byServer = local.customerServerId?.takeIf(String::isNotBlank)?.let { id ->
            runSuspendCatching { database.customerDao().getByServerId(id)?.name }.getOrNull()
        }?.takeIf(String::isNotBlank)
        if (byServer != null) return byServer

        return null
    }

    private suspend fun LocalTransactionItemEntity.toCashTransactionItem(): CashTransactionItem {
        // Server mencetak simbol satuan ("ds"), sedangkan keranjang memakai namanya ("Dus isi 12").
        val symbol = unitServerId?.takeIf(String::isNotBlank)
            ?.let { id -> runSuspendCatching { database.unitDao().getByServerId(id)?.symbol }.getOrNull() }
        return CashTransactionItem(
            productId = productServerId ?: productLocalId?.toString().orEmpty(),
            productName = productNameSnapshot,
            unitId = unitServerId.orEmpty(),
            unitName = (symbol?.takeIf(String::isNotBlank) ?: unitNameSnapshot)?.trim()?.takeIf(String::isNotBlank),
            quantity = quantity.toBigDecimal(),
            priceAtTransaction = priceAtTransaction.toBigDecimal(),
            subtotal = subtotal.toBigDecimal(),
            discountAmount = discount.toBigDecimal(),
            note = note,
        )
    }

    fun matches(transaction: CashTransaction, filter: OfflineHistoryFilter): Boolean = transaction.matchesFilter(filter)

    private fun CashTransaction.matchesFilter(filter: OfflineHistoryFilter): Boolean {
        val query = filter.query.trim()
        if (query.isNotBlank()) {
            val matchesQuery = matchesReceiptNumber(query) ||
                (customerName?.contains(query, ignoreCase = true) == true) ||
                (cashierName?.contains(query, ignoreCase = true) == true)
            if (!matchesQuery) return false
        }

        if (!filter.statusFilter.equals("Semua", ignoreCase = true) && filter.statusFilter.isNotBlank()) {
            val target = filter.statusFilter.trim().lowercase()
            val normalized = status.trim().lowercase()
            val matchesStatus = normalized == target ||
                (target == "lunas" && normalized in setOf("lunas", "paid", "success", "completed")) ||
                (target == "dp" && normalized in setOf("dp", "partial")) ||
                (target in setOf("hutang", "tempo", "belum lunas") && normalized in setOf("hutang", "tempo", "unpaid", "belum lunas")) ||
                (target in setOf("voided", "void", "dibatalkan", "cancelled", "batal") && normalized in setOf("voided", "void", "dibatalkan", "cancelled", "batal")) ||
                (target in REFUNDED && normalized in REFUNDED)
            if (!matchesStatus) return false
        }

        if (!filter.paymentMethodFilter.equals("Semua", ignoreCase = true) && filter.paymentMethodFilter.isNotBlank()) {
            val targetMethod = filter.paymentMethodFilter.trim().lowercase()
            val matchesMethod = paymentMethods.any { method ->
                val m = method.trim().lowercase()
                when (targetMethod) {
                    "tunai", "cash" -> m in setOf("tunai", "cash")
                    "transfer" -> m in setOf("transfer", "bank", "transfer bank", "bank_transfer")
                    "qris" -> m in setOf("qris", "qr")
                    "hutang", "bon", "tempo" -> m in setOf("hutang", "tempo", "credit", "bon")
                    "dp" -> m in setOf("dp", "down_payment")
                    else -> m == targetMethod
                }
            } || (targetMethod in setOf("hutang", "bon", "tempo") && (status.trim().lowercase() in setOf("hutang", "tempo", "unpaid") ||
                remainingAmount?.let { it > BigDecimal.ZERO } == true))
            if (!matchesMethod) return false
        }

        if (filter.selectedPreset != "Semua") {
            val start = filter.startDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val end = filter.endDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (start != null || end != null) {
                val txDate = createdAt.toBusinessDateOrNull() ?: return false
                if (start != null && txDate.isBefore(start)) return false
                if (end != null && txDate.isAfter(end)) return false
            }
        }

        return true
    }

    private fun Long.toDeviceOffsetString(): String = Instant.ofEpochMilli(this).toString().toDeviceOffsetIso()

    private fun String.toBusinessDateOrNull(): LocalDate? {
        val value = trim()
        val zone = businessZoneProvider()
        return runCatching { OffsetDateTime.parse(value).atZoneSameInstant(zone).toLocalDate() }.getOrNull()
            ?: runCatching { Instant.parse(value).atZone(zone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(value).atZone(zone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(value.take(10)) }.getOrNull()
    }
}
