package id.dagara.app.data.local.database

import androidx.room.withTransaction
import id.dagara.app.data.local.entity.CachedServerTransactionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.remote.BigDecimalStringSerializer
import id.dagara.app.data.sync.runSuspendCatching
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val CACHE_WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

internal val HistoryCacheJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
internal data class CachedTransactionPaymentPayload(
    val id: String,
    val method: String,
    @Serializable(with = BigDecimalStringSerializer::class) val amount: BigDecimal,
    val reference: String? = null,
    val paymentSource: String = "CHECKOUT",
    val paidAt: String,
)

@Serializable
internal data class CachedTransactionItemPayload(
    val productId: String,
    val productName: String,
    val unitId: String,
    val unitName: String? = null,
    @Serializable(with = BigDecimalStringSerializer::class) val quantity: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val priceAtTransaction: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val subtotal: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val discountAmount: BigDecimal? = null,
    val note: String? = null,
)

@Serializable
internal data class CachedTransactionDetailPayload(
    @Serializable(with = BigDecimalStringSerializer::class) val grossSubtotal: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val itemDiscountTotal: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val transactionDiscountAmount: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val totalDiscountAmount: BigDecimal = BigDecimal.ZERO,
    val taxEnabled: Boolean = false,
    val taxMode: String? = null,
    @Serializable(with = BigDecimalStringSerializer::class) val taxRate: BigDecimal = BigDecimal.ZERO,
    val taxLabel: String? = null,
    @Serializable(with = BigDecimalStringSerializer::class) val taxableBase: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val taxAmount: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val roundingAmount: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val amountTendered: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val changeAmount: BigDecimal = BigDecimal.ZERO,
    val notes: String? = null,
    val payments: List<CachedTransactionPaymentPayload> = emptyList(),
    val items: List<CachedTransactionItemPayload> = emptyList(),
    val originalReceiptId: String? = null,
)

@Serializable
internal data class CachedRefundInfoPayload(
    val refundId: String,
    val refundNumber: String,
    val transactionId: String,
    val status: String,
    @Serializable(with = BigDecimalStringSerializer::class) val transactionAmount: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val refundedAmount: BigDecimal,
    val returnDispositionName: String,
    val reason: String,
    val createdAt: String,
)

interface TransactionHistoryCacheStore {
    suspend fun upsertSummaries(
        transactions: List<CashTransaction>,
        ownerUserIdOverride: String? = null,
    )

    suspend fun upsertDetail(
        detail: CashTransactionDetail,
        ownerUserIdOverride: String? = null,
    )

    suspend fun markVoided(
        serverId: String,
        voidedAt: String?,
        voidReason: String?,
        voidedByName: String? = null,
        ownerUserIdOverride: String? = null,
    )

    suspend fun markRefunded(
        serverId: String,
        refundResult: TransactionRefundResult?,
        ownerUserIdOverride: String? = null,
    )

    suspend fun updateStatus(
        serverId: String,
        status: String,
        ownerUserIdOverride: String? = null,
    )

    suspend fun getCandidatesNeedingDetailPrefetch(
        activeSessionId: String?,
        sinceEpochMillis: Long,
        limit: Int = 100,
        ownerUserIdOverride: String? = null,
    ): List<CachedServerTransactionEntity>

    suspend fun enforceRetentionForOwner(
        ownerUserId: String,
        nowMillis: Long,
    )

    suspend fun enforceRetentionAllUsers(nowMillis: Long)

    suspend fun runThrottledRetentionIfDue(nowMillis: Long? = null): Boolean
}

class RoomTransactionHistoryCacheStore(
    private val database: TbTerminalDatabase,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
    private val ownerUserIdProvider: () -> String?,
    private val skipWhenOwnerBlank: Boolean = true,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : TransactionHistoryCacheStore {

    override suspend fun upsertSummaries(
        transactions: List<CashTransaction>,
        ownerUserIdOverride: String?,
    ) {
        if (transactions.isEmpty()) return
        withContext(ioDispatcher) {
            val ownerUserId = resolveOwnerUserId(ownerUserIdOverride) ?: return@withContext
            val now = clockMillis()
            val dao = database.cachedServerTransactionDao()
            val txDao = database.transactionDao()
            runSuspendCatching {
                database.withTransaction {
                    val serverIds = transactions.map { it.id.trim() }.filter(String::isNotBlank).distinct()
                    if (serverIds.isEmpty()) return@withTransaction
                    val existingById = mutableMapOf<String, CachedServerTransactionEntity>()
                    for (chunk in serverIds.chunked(SQLITE_BIND_CHUNK_SIZE)) {
                        dao.getByOwnerAndServerIds(ownerUserId, chunk).forEach { entity ->
                            existingById[entity.serverId] = entity
                        }
                    }

                    val entities = transactions.mapNotNull { tx ->
                        val serverId = tx.id.trim().takeIf(String::isNotBlank) ?: return@mapNotNull null
                        val existing = existingById[serverId]
                        val clientGeneratedId = existing?.clientGeneratedId?.takeIf(String::isNotBlank)
                            ?: txDao.getByServerIdForCashier(serverId, ownerUserId)?.clientGeneratedId
                        val remaining = (tx.remainingAmount ?: tx.total.subtract(tx.paidAmount))
                            .coerceAtLeast(BigDecimal.ZERO)
                        val isVoided = tx.status.trim().equals("VOIDED", ignoreCase = true)
                        val isRefunded = tx.status.trim().equals("REFUNDED", ignoreCase = true)
                        val paymentMethodsJson = if (tx.paymentMethods.isNotEmpty() || existing == null) {
                            HistoryCacheJson.encodeToString(tx.paymentMethods)
                        } else {
                            existing.paymentMethodsJson
                        }

                        CachedServerTransactionEntity(
                            ownerUserId = ownerUserId,
                            serverId = serverId,
                            clientGeneratedId = clientGeneratedId,
                            receiptId = tx.receiptId.ifBlank { existing?.receiptId ?: "TRX-${serverId.take(8).uppercase()}" },
                            sessionId = tx.sessionId,
                            customerId = tx.customerId,
                            customerName = tx.customerName ?: existing?.customerName,
                            cashierId = tx.cashierId.ifBlank { existing?.cashierId.orEmpty() },
                            cashierName = tx.cashierName ?: existing?.cashierName,
                            paymentMethodsJson = paymentMethodsJson,
                            type = tx.type,
                            status = tx.status,
                            total = ScaledDecimal2.ofRounded(tx.total),
                            paidAmount = ScaledDecimal2.ofRounded(tx.paidAmount),
                            remainingAmount = ScaledDecimal2.ofRounded(remaining),
                            createdAtIso = tx.createdAt,
                            transactionEpochMillis = parseServerTimestampToEpochMillis(tx.createdAt, now),
                            voidedAt = tx.voidedAt ?: existing?.voidedAt?.takeIf { isVoided },
                            voidReason = tx.voidReason ?: existing?.voidReason?.takeIf { isVoided },
                            voidedByName = existing?.voidedByName?.takeIf { isVoided },
                            refundInfoJson = existing?.refundInfoJson?.takeIf { isRefunded },
                            detailJson = existing?.detailJson,
                            hasDetail = existing?.hasDetail == true && !existing.detailJson.isNullOrBlank(),
                            detailStatus = existing?.detailStatus,
                            detailCachedAt = existing?.detailCachedAt,
                            cachedAt = now,
                        )
                    }
                    if (entities.isNotEmpty()) {
                        dao.upsertAll(entities)
                    }
                }
            }
        }
    }

    override suspend fun upsertDetail(
        detail: CashTransactionDetail,
        ownerUserIdOverride: String?,
    ) {
        withContext(ioDispatcher) {
            val ownerUserId = resolveOwnerUserId(ownerUserIdOverride) ?: return@withContext
            val serverId = detail.id.trim().takeIf(String::isNotBlank) ?: return@withContext
            val now = clockMillis()
            val dao = database.cachedServerTransactionDao()
            val txDao = database.transactionDao()
            runSuspendCatching {
                database.withTransaction {
                    val existing = dao.getByOwnerAndServerId(ownerUserId, serverId)
                    val clientGeneratedId = existing?.clientGeneratedId?.takeIf(String::isNotBlank)
                        ?: txDao.getByServerIdForCashier(serverId, ownerUserId)?.clientGeneratedId
                    val isRefunded = detail.status.trim().equals("REFUNDED", ignoreCase = true)
                    val isVoided = detail.status.trim().equals("VOIDED", ignoreCase = true)
                    val payload = CachedTransactionDetailPayload(
                        grossSubtotal = detail.grossSubtotal,
                        itemDiscountTotal = detail.itemDiscountTotal,
                        transactionDiscountAmount = detail.transactionDiscountAmount,
                        totalDiscountAmount = detail.totalDiscountAmount,
                        taxEnabled = detail.taxEnabled,
                        taxMode = detail.taxMode,
                        taxRate = detail.taxRate,
                        taxLabel = detail.taxLabel,
                        taxableBase = detail.taxableBase,
                        taxAmount = detail.taxAmount,
                        roundingAmount = detail.roundingAmount,
                        amountTendered = detail.amountTendered,
                        changeAmount = detail.changeAmount,
                        notes = detail.notes,
                        payments = detail.payments.map { p ->
                            CachedTransactionPaymentPayload(
                                id = p.id,
                                method = p.method,
                                amount = p.amount,
                                reference = p.reference,
                                paymentSource = p.paymentSource,
                                paidAt = p.paidAt,
                            )
                        },
                        items = detail.items.map { item ->
                            CachedTransactionItemPayload(
                                productId = item.productId,
                                productName = item.productName,
                                unitId = item.unitId,
                                unitName = item.unitName,
                                quantity = item.quantity,
                                priceAtTransaction = item.priceAtTransaction,
                                subtotal = item.subtotal,
                                discountAmount = item.discountAmount,
                                note = item.note,
                            )
                        },
                        originalReceiptId = detail.originalReceiptId,
                    )
                    val remaining = detail.remainingAmount()
                    val normalizedStatus = detail.status.trim().uppercase()
                    dao.upsert(
                        CachedServerTransactionEntity(
                            ownerUserId = ownerUserId,
                            serverId = serverId,
                            clientGeneratedId = clientGeneratedId,
                            receiptId = detail.receiptId.ifBlank { existing?.receiptId ?: "TRX-${serverId.take(8).uppercase()}" },
                            sessionId = detail.sessionId,
                            customerId = detail.customerId,
                            customerName = detail.customerName ?: existing?.customerName,
                            cashierId = detail.userId.ifBlank { existing?.cashierId.orEmpty() },
                            cashierName = detail.cashierName ?: existing?.cashierName,
                            paymentMethodsJson = HistoryCacheJson.encodeToString(detail.paymentMethods),
                            type = detail.type,
                            status = detail.status,
                            total = ScaledDecimal2.ofRounded(detail.total),
                            paidAmount = ScaledDecimal2.ofRounded(detail.paidAmount),
                            remainingAmount = ScaledDecimal2.ofRounded(remaining),
                            createdAtIso = detail.createdAt,
                            transactionEpochMillis = parseServerTimestampToEpochMillis(detail.createdAt, now),
                            voidedAt = detail.voidedAt ?: existing?.voidedAt?.takeIf { isVoided },
                            voidReason = detail.voidReason ?: existing?.voidReason?.takeIf { isVoided },
                            voidedByName = detail.voidedByName ?: existing?.voidedByName?.takeIf { isVoided },
                            refundInfoJson = existing?.refundInfoJson?.takeIf { isRefunded },
                            detailJson = HistoryCacheJson.encodeToString(payload),
                            hasDetail = true,
                            detailStatus = normalizedStatus,
                            detailCachedAt = now,
                            cachedAt = now,
                        )
                    )
                }
            }
        }
    }

    override suspend fun markVoided(
        serverId: String,
        voidedAt: String?,
        voidReason: String?,
        voidedByName: String?,
        ownerUserIdOverride: String?,
    ) {
        withContext(ioDispatcher) {
            val ownerUserId = resolveOwnerUserId(ownerUserIdOverride) ?: return@withContext
            val cleanId = serverId.trim().takeIf(String::isNotBlank) ?: return@withContext
            val now = clockMillis()
            val dao = database.cachedServerTransactionDao()
            runSuspendCatching {
                database.withTransaction {
                    val existing = dao.getByOwnerAndServerId(ownerUserId, cleanId) ?: return@withTransaction
                    dao.upsert(
                        existing.copy(
                            status = "VOIDED",
                            voidedAt = voidedAt ?: existing.voidedAt,
                            voidReason = voidReason ?: existing.voidReason,
                            voidedByName = voidedByName ?: existing.voidedByName,
                            detailStatus = if (existing.hasDetail) "VOIDED" else existing.detailStatus,
                            cachedAt = now,
                        )
                    )
                }
            }
        }
    }

    override suspend fun markRefunded(
        serverId: String,
        refundResult: TransactionRefundResult?,
        ownerUserIdOverride: String?,
    ) {
        withContext(ioDispatcher) {
            val ownerUserId = resolveOwnerUserId(ownerUserIdOverride) ?: return@withContext
            val cleanId = serverId.trim().takeIf(String::isNotBlank) ?: return@withContext
            val now = clockMillis()
            val dao = database.cachedServerTransactionDao()
            runSuspendCatching {
                database.withTransaction {
                    val existing = dao.getByOwnerAndServerId(ownerUserId, cleanId) ?: return@withTransaction
                    val refundJson = refundResult?.let { res ->
                        HistoryCacheJson.encodeToString(
                            CachedRefundInfoPayload(
                                refundId = res.refundId,
                                refundNumber = res.refundNumber,
                                transactionId = res.transactionId,
                                status = res.status,
                                transactionAmount = res.transactionAmount,
                                refundedAmount = res.refundedAmount,
                                returnDispositionName = res.returnDisposition.name,
                                reason = res.reason,
                                createdAt = res.createdAt,
                            )
                        )
                    } ?: existing.refundInfoJson
                    dao.upsert(
                        existing.copy(
                            status = "REFUNDED",
                            refundInfoJson = refundJson,
                            detailStatus = if (existing.hasDetail) "REFUNDED" else existing.detailStatus,
                            cachedAt = now,
                        )
                    )
                }
            }
        }
    }

    override suspend fun updateStatus(
        serverId: String,
        status: String,
        ownerUserIdOverride: String?,
    ) {
        withContext(ioDispatcher) {
            val ownerUserId = resolveOwnerUserId(ownerUserIdOverride) ?: return@withContext
            val cleanId = serverId.trim().takeIf(String::isNotBlank) ?: return@withContext
            val normalizedStatus = status.trim().uppercase().takeIf(String::isNotBlank) ?: return@withContext
            val now = clockMillis()
            val dao = database.cachedServerTransactionDao()
            runSuspendCatching {
                database.withTransaction {
                    val existing = dao.getByOwnerAndServerId(ownerUserId, cleanId) ?: return@withTransaction
                    dao.upsert(
                        existing.copy(
                            status = normalizedStatus,
                            detailStatus = if (existing.hasDetail) normalizedStatus else existing.detailStatus,
                            cachedAt = now,
                        )
                    )
                }
            }
        }
    }

    override suspend fun getCandidatesNeedingDetailPrefetch(
        activeSessionId: String?,
        sinceEpochMillis: Long,
        limit: Int,
        ownerUserIdOverride: String?,
    ): List<CachedServerTransactionEntity> = withContext(ioDispatcher) {
        val ownerUserId = resolveOwnerUserId(ownerUserIdOverride) ?: return@withContext emptyList()
        val boundedLimit = limit.coerceAtLeast(1)
        runSuspendCatching {
            database.cachedServerTransactionDao().getCandidatesNeedingDetailPrefetch(
                ownerUserId = ownerUserId,
                activeSessionId = activeSessionId?.trim()?.takeIf(String::isNotBlank),
                sinceEpochMillis = sinceEpochMillis,
                limit = boundedLimit,
            )
        }.getOrDefault(emptyList())
    }

    override suspend fun enforceRetentionForOwner(
        ownerUserId: String,
        nowMillis: Long,
    ) {
        val resolvedOwner = ownerUserId.trim().takeIf(String::isNotBlank) ?: return
        withContext(ioDispatcher) {
            val dao = database.cachedServerTransactionDao()
            val cutoff = nowMillis - RETENTION_MAX_AGE_MILLIS
            runSuspendCatching {
                database.withTransaction {
                    dao.deleteOlderThan(resolvedOwner, cutoff)
                    dao.trimToCapForOwner(resolvedOwner, RETENTION_MAX_ROWS_PER_USER)
                }
            }
        }
    }

    override suspend fun enforceRetentionAllUsers(nowMillis: Long) {
        withContext(ioDispatcher) {
            val dao = database.cachedServerTransactionDao()
            val cutoff = nowMillis - RETENTION_MAX_AGE_MILLIS
            runSuspendCatching {
                database.withTransaction {
                    dao.deleteOlderThanAllOwners(cutoff)
                    val owners = dao.getDistinctOwnerUserIds()
                    for (owner in owners) {
                        dao.trimToCapForOwner(owner, RETENTION_MAX_ROWS_PER_USER)
                    }
                }
            }
        }
    }

    override suspend fun runThrottledRetentionIfDue(nowMillis: Long?): Boolean = withContext(ioDispatcher) {
        val effectiveNow = nowMillis ?: clockMillis()
        val lastRun = runSuspendCatching {
            localAppSettingsDataSource?.getHistoryCacheLastRetentionAt()
        }.getOrNull()
        if (lastRun != null && effectiveNow >= lastRun && (effectiveNow - lastRun) < RETENTION_THROTTLE_MILLIS) {
            return@withContext false
        }
        enforceRetentionAllUsers(effectiveNow)
        runSuspendCatching {
            localAppSettingsDataSource?.setHistoryCacheLastRetentionAt(effectiveNow)
        }
        true
    }

    private fun resolveOwnerUserId(override: String?): String? {
        val candidate = (override ?: ownerUserIdProvider())?.trim()
        if (!candidate.isNullOrBlank()) return candidate
        return if (skipWhenOwnerBlank) null else DEFAULT_OWNER_USER_ID
    }

    companion object {
        const val RETENTION_MAX_AGE_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L
        const val RETENTION_MAX_ROWS_PER_USER: Int = 2_000
        const val RETENTION_THROTTLE_MILLIS: Long = 6L * 60L * 60L * 1000L
        private const val SQLITE_BIND_CHUNK_SIZE: Int = 500
        private const val DEFAULT_OWNER_USER_ID: String = "anonymous"
    }
}

internal fun parseServerTimestampToEpochMillis(
    raw: String,
    fallbackMillis: Long,
): Long {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return fallbackMillis
    return runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(trimmed).atZone(CACHE_WIB_ZONE).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { LocalDate.parse(trimmed.take(10)).atStartOfDay(CACHE_WIB_ZONE).toInstant().toEpochMilli() }.getOrNull()
        ?: fallbackMillis
}

internal fun CachedServerTransactionEntity.decodePaymentMethods(): List<String> {
    return runCatching {
        HistoryCacheJson.decodeFromString<List<String>>(paymentMethodsJson)
    }.getOrDefault(emptyList())
}

internal fun CachedServerTransactionEntity.decodeDetailPayload(): CachedTransactionDetailPayload? {
    val raw = detailJson?.takeIf(String::isNotBlank) ?: return null
    return runCatching {
        HistoryCacheJson.decodeFromString<CachedTransactionDetailPayload>(raw)
    }.getOrNull()
}

internal fun CachedServerTransactionEntity.decodeRefundResult(): TransactionRefundResult? {
    val raw = refundInfoJson?.takeIf(String::isNotBlank) ?: return null
    val dto = runCatching {
        HistoryCacheJson.decodeFromString<CachedRefundInfoPayload>(raw)
    }.getOrNull() ?: return null
    val disposition = RefundDisposition.entries.firstOrNull {
        it.name.equals(dto.returnDispositionName, ignoreCase = true) ||
            it.apiValue.equals(dto.returnDispositionName, ignoreCase = true)
    } ?: RefundDisposition.RETURN_TO_STOCK
    return TransactionRefundResult(
        refundId = dto.refundId,
        refundNumber = dto.refundNumber,
        transactionId = dto.transactionId,
        status = dto.status,
        transactionAmount = dto.transactionAmount,
        refundedAmount = dto.refundedAmount,
        returnDisposition = disposition,
        reason = dto.reason,
        createdAt = dto.createdAt,
        idempotentReplay = false,
    )
}

internal fun CachedServerTransactionEntity.toCashTransaction(): CashTransaction {
    return CashTransaction(
        id = serverId,
        receiptId = receiptId,
        sessionId = sessionId,
        customerId = customerId,
        customerName = customerName,
        cashierId = cashierId,
        cashierName = cashierName,
        paymentMethods = decodePaymentMethods(),
        type = type,
        status = status,
        total = total.toBigDecimal(),
        paidAmount = paidAmount.toBigDecimal(),
        remainingAmount = remainingAmount.toBigDecimal(),
        createdAt = createdAtIso,
        voidedAt = voidedAt,
        voidReason = voidReason,
        // Hampir semua nota tidak punya nomor lama; rinciannya hanya dibaca bila memang ada.
        originalReceiptId = detailJson?.takeIf { "\"originalReceiptId\":\"" in it }?.let { decodeDetailPayload()?.originalReceiptId },
    )
}

internal fun CachedServerTransactionEntity.toCashTransactionDetail(): CashTransactionDetail? {
    val payload = decodeDetailPayload() ?: return null
    return CashTransactionDetail(
        id = serverId,
        receiptId = receiptId,
        sessionId = sessionId,
        customerId = customerId,
        customerName = customerName,
        userId = cashierId,
        cashierName = cashierName,
        paymentMethods = decodePaymentMethods(),
        payments = payload.payments.map { p ->
            TransactionPaymentDetail(
                id = p.id,
                method = p.method,
                amount = p.amount,
                reference = p.reference,
                paymentSource = p.paymentSource,
                paidAt = p.paidAt,
            )
        },
        type = type,
        status = status,
        grossSubtotal = payload.grossSubtotal,
        itemDiscountTotal = payload.itemDiscountTotal,
        transactionDiscountAmount = payload.transactionDiscountAmount,
        totalDiscountAmount = payload.totalDiscountAmount,
        taxEnabled = payload.taxEnabled,
        taxMode = payload.taxMode,
        taxRate = payload.taxRate,
        taxLabel = payload.taxLabel,
        taxableBase = payload.taxableBase,
        taxAmount = payload.taxAmount,
        roundingAmount = payload.roundingAmount,
        total = total.toBigDecimal(),
        paidAmount = paidAmount.toBigDecimal(),
        amountTendered = payload.amountTendered,
        changeAmount = payload.changeAmount,
        createdAt = createdAtIso,
        voidedAt = voidedAt,
        voidedByName = voidedByName,
        voidReason = voidReason,
        notes = payload.notes,
        items = payload.items.map { item ->
            CashTransactionItem(
                productId = item.productId,
                productName = item.productName,
                unitId = item.unitId,
                unitName = item.unitName,
                quantity = item.quantity,
                priceAtTransaction = item.priceAtTransaction,
                subtotal = item.subtotal,
                discountAmount = item.discountAmount,
                note = item.note,
            )
        },
        originalReceiptId = payload.originalReceiptId,
    )
}
