package id.dagara.app.data.local.checkout

import androidx.room.withTransaction
import id.dagara.app.data.local.database.LocalTransactionRouteId
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalReceivableEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.id.LocalIdGenerator
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.local.receipt.ReceiptAllocationResult
import id.dagara.app.data.local.receipt.ReceiptNumberFormatter
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.remote.v1.SyncCheckoutRequestDto
import id.dagara.app.data.remote.v1.SyncEntityRefDto
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.sync.v1.SyncPayloads
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class LocalCheckoutService(
    private val database: TbTerminalDatabase,
    private val deviceId: String? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val receiptSequenceManager: TerminalReceiptSequenceManager? = null,
    private val businessZoneProvider: () -> ZoneId = { ReceiptNumberFormatter.WIB_ZONE },
) {
    /** Penjualan dengan kunci ini sudah tersimpan di HP dan punya antrean kirimnya sendiri. */
    suspend fun findSaved(clientGeneratedId: String): SavedOfflineSale? {
        val sale = database.transactionDao().getByClientGeneratedId(clientGeneratedId) ?: return null
        val payload = database.syncQueueDao().getLatestForEntity(sale.localId, SyncEntityType.TRANSACTION)
            ?.payloadJson?.let(SyncPayloads::decodeCheckout) ?: return null
        val issuedOn = Instant.ofEpochMilli(sale.occurredAt).atZone(businessZoneProvider()).toLocalDate()
        return SavedOfflineSale(sale.localId, payload, dueDate = payload.dueDays?.let { issuedOn.plusDays(it.toLong()) })
    }

    /** Lebih longgar daripada [findSaved]: `true` juga bila rincian kirimannya sudah tidak ada. */
    suspend fun isSaved(clientGeneratedId: String): Boolean =
        database.transactionDao().countByClientGeneratedId(clientGeneratedId) > 0

    /** [alongside] ditulis dalam transaksi yang sama, setelah penjualannya; bila gagal, penjualannya ikut batal. */
    suspend fun saveCheckout(command: LocalCheckoutCommand, alongside: suspend (SavedOfflineSale) -> Unit = {}): LocalCheckoutResult {
        val validationError = validate(command)
        if (validationError != null) {
            return LocalCheckoutResult.Failed(validationError)
        }

        return runSuspendCatching {
            database.withTransaction {
                val rawNow = trustedOfflineClock?.nowMillis() ?: clockMillis()
                val cashSessionLocalId = command.cashSessionLocalId
                val now = if (cashSessionLocalId != null) {
                    val session = database.cashSessionDao().getByLocalId(cashSessionLocalId)
                        ?: return@withTransaction LocalCheckoutResult.Failed("Sesi kas lokal tidak ditemukan.")
                    if (!session.status.equals(CASH_SESSION_OPEN, ignoreCase = true)) {
                        return@withTransaction LocalCheckoutResult.Failed("Sesi kas lokal sudah ditutup.")
                    }
                    if (session.serverId.isNullOrBlank()) {
                        val ageAlert = OfflineSessionAgePolicy.evaluateOpenedAt(
                            openedAtMillis = session.openedAt,
                            nowMillis = rawNow,
                        )
                        if (ageAlert?.isExpired == true) {
                            return@withTransaction LocalCheckoutResult.Failed(ageAlert.message)
                        }
                    }
                    val maxTx = database.transactionDao().getMaxOccurredAtByCashSession(cashSessionLocalId) ?: 0L
                    val maxExp = database.cashExpenseDao().getMaxOccurredAtByCashSession(cashSessionLocalId) ?: 0L
                    val sessionFloor = maxOf(session.openedAt, maxTx, maxExp)
                    maxOf(rawNow, sessionFloor)
                } else {
                    rawNow
                }
                trustedOfflineClock?.advanceLastTrustedFloor(now)
                val effectiveOccurredAt = command.occurredAt ?: now
                val remainingAmount = (command.remainingAmount ?: command.total.subtract(command.paidAmount))
                    .coerceAtLeast(BigDecimal.ZERO)
                val remainingScaled = ScaledDecimal2.ofExact(remainingAmount)
                val totalScaled = ScaledDecimal2.ofExact(command.total)
                val paidScaled = ScaledDecimal2.ofExact(command.paidAmount)
                val transactionClientId = command.preAllocatedClientGeneratedId
                    ?.trim()
                    ?.takeIf(String::isNotBlank)
                    ?: SyncPayloads.newClientGeneratedId()
                val transactionCode = when {
                    !command.preAllocatedReceiptNumber.isNullOrBlank() ->
                        command.preAllocatedReceiptNumber.trim()
                    receiptSequenceManager != null -> {
                        when (val alloc = receiptSequenceManager.allocateInsideCurrentTransaction(effectiveOccurredAt)) {
                            is ReceiptAllocationResult.Success -> alloc.allocation.receiptNumber
                            is ReceiptAllocationResult.TerminalNotRegistered ->
                                return@withTransaction LocalCheckoutResult.Failed(alloc.message)
                            is ReceiptAllocationResult.TerminalInactive ->
                                return@withTransaction LocalCheckoutResult.Failed(alloc.message)
                            is ReceiptAllocationResult.Failed ->
                                return@withTransaction LocalCheckoutResult.Failed(alloc.message)
                        }
                    }
                    else -> localTransactionCode(effectiveOccurredAt)
                }

                val transactionLocalId = database.transactionDao().upsert(
                    LocalTransactionEntity(
                        clientGeneratedId = transactionClientId,
                        deviceId = deviceId,
                        transactionCode = transactionCode,
                        customerLocalId = command.customerLocalId,
                        customerServerId = command.customerServerId,
                        cashSessionLocalId = command.cashSessionLocalId,
                        cashSessionServerId = command.cashSessionServerId,
                        cashierUserId = command.cashierUserId,
                        status = transactionStatus(remainingScaled),
                        subtotal = ScaledDecimal2.ofExact(command.subtotal),
                        discount = ScaledDecimal2.ofExact(command.discount),
                        taxEnabled = command.taxEnabled,
                        taxMode = command.taxMode,
                        taxRate = ScaledDecimal2.ofExact(command.taxRate),
                        taxLabel = command.taxLabel,
                        taxableBase = ScaledDecimal2.ofExact(command.taxableBase),
                        taxAmount = ScaledDecimal2.ofExact(command.taxAmount),
                        roundingAmount = ScaledDecimal2.ofExact(command.roundingAmount),
                        total = totalScaled,
                        paidAmount = paidScaled,
                        remainingAmount = remainingScaled,
                        syncStatus = SyncStatus.PENDING,
                        createdAt = now,
                        updatedAt = now,
                        occurredAt = effectiveOccurredAt
                    )
                )

                command.items.forEach { item ->
                    database.transactionItemDao().upsert(item.toEntity(transactionLocalId, now))
                    item.productLocalId?.let { productLocalId ->
                        database.productDao().decrementStock(
                            localId = productLocalId,
                            quantity = ScaledDecimal2.ofExact(item.resolvedBaseQuantity),
                            status = SyncStatus.PENDING,
                            updatedAt = now
                        )
                    }
                }

                val paymentLines = command.payments?.filter { it.amount > BigDecimal.ZERO }.orEmpty()
                val paymentLocalId = if (paymentLines.isNotEmpty()) {
                    var firstId: Long? = null
                    paymentLines.forEach { line ->
                        val id = database.paymentDao().upsert(
                            LocalPaymentEntity(
                                clientGeneratedId = LocalIdGenerator.clientGeneratedId("PAY"),
                                deviceId = deviceId,
                                transactionLocalId = transactionLocalId,
                                method = line.method,
                                amount = ScaledDecimal2.ofExact(line.amount),
                                reference = line.reference,
                                paidAt = effectiveOccurredAt,
                                syncStatus = SyncStatus.PENDING,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                        if (firstId == null) firstId = id
                    }
                    firstId
                } else if (command.paidAmount > BigDecimal.ZERO) {
                    database.paymentDao().upsert(command.toPaymentEntity(transactionLocalId, effectiveOccurredAt, now))
                } else {
                    null
                }

                val receivableLocalId = if (shouldCreateReceivable(command.paymentMethod, remainingScaled)) {
                    database.receivableDao().upsert(command.toReceivableEntity(transactionLocalId, remainingScaled, effectiveOccurredAt, now))
                } else {
                    null
                }

                val syncQueueId = database.syncQueueDao().enqueue(
                    SyncQueueEntity(
                        entityType = SyncEntityType.TRANSACTION,
                        entityLocalId = transactionLocalId,
                        operation = SyncOperation.CREATE,
                        payloadJson = command.toSyncPayloadJson(
                            transactionClientGeneratedId = transactionClientId,
                            transactionCode = transactionCode,
                            occurredAt = effectiveOccurredAt,
                        ),
                        clientGeneratedId = transactionClientId,
                        ownerUserId = command.cashierUserId,
                        eventAt = effectiveOccurredAt,
                        status = SyncStatus.PENDING,
                        createdAt = now,
                        updatedAt = now
                    )
                )

                alongside(checkNotNull(findSaved(transactionClientId)) { "Penjualan tidak terbaca setelah disimpan." })

                LocalCheckoutResult.Success(
                    transactionLocalId = transactionLocalId,
                    transactionClientGeneratedId = transactionClientId,
                    transactionCode = transactionCode,
                    paymentLocalId = paymentLocalId,
                    receivableLocalId = receivableLocalId,
                    syncQueueId = syncQueueId
                )
            }
        }.getOrElse { error ->
            LocalCheckoutResult.Failed(error.message ?: "Gagal menyimpan checkout lokal")
        }
    }

    private fun validate(command: LocalCheckoutCommand): String? {
        if (command.cashierUserId.isBlank()) return "Kasir wajib diisi"
        if (command.paymentMethod.isBlank()) return "Metode pembayaran wajib diisi"
        if (command.total < BigDecimal.ZERO) return "Total transaksi tidak boleh negatif"
        if (command.subtotal < BigDecimal.ZERO) return "Subtotal transaksi tidak boleh negatif"
        if (command.discount < BigDecimal.ZERO) return "Diskon tidak boleh negatif"
        if (command.paidAmount < BigDecimal.ZERO) return "Nominal bayar tidak boleh negatif"
        if (exceedsMaxBaseQuantityScale(command.subtotal) ||
            exceedsMaxBaseQuantityScale(command.discount) ||
            exceedsMaxBaseQuantityScale(command.taxRate) ||
            exceedsMaxBaseQuantityScale(command.taxableBase) ||
            exceedsMaxBaseQuantityScale(command.taxAmount) ||
            exceedsMaxBaseQuantityScale(command.roundingAmount) ||
            exceedsMaxBaseQuantityScale(command.total) ||
            exceedsMaxBaseQuantityScale(command.paidAmount) ||
            command.remainingAmount?.let(::exceedsMaxBaseQuantityScale) == true
        ) {
            return "Nominal transaksi lokal melebihi 2 angka desimal"
        }
        if (command.payments?.any { it.amount < BigDecimal.ZERO || exceedsMaxBaseQuantityScale(it.amount) } == true) {
            return "Nominal baris pembayaran tidak valid"
        }
        if (command.items.isEmpty()) return "Item transaksi wajib diisi"

        command.items.forEach { item ->
            if (item.productNameSnapshot.isBlank()) return "Nama produk wajib diisi"
            if (item.quantity <= BigDecimal.ZERO) return "Qty item harus lebih dari 0"
            if (exceedsMaxBaseQuantityScale(item.quantity)) {
                return "Qty item ${item.productNameSnapshot} melebihi 2 angka desimal"
            }
            if (item.resolvedBaseQuantity <= BigDecimal.ZERO) return "Qty satuan dasar harus lebih dari 0"
            if (item.resolvedConversionFactor <= BigDecimal.ZERO) return "Faktor konversi satuan harus lebih dari 0"
            if (item.resolvedConversionFactor.compareTo(BigDecimal.ONE) != 0 &&
                exceedsMaxBaseQuantityScale(item.resolvedBaseQuantity)
            ) {
                return "Jumlah satuan dasar ${item.productNameSnapshot} melebihi 2 angka desimal"
            }
            if (exceedsMaxBaseQuantityScale(item.resolvedBaseQuantity)) {
                return "Jumlah satuan dasar ${item.productNameSnapshot} melebihi 2 angka desimal"
            }
            if (item.priceAtTransaction < BigDecimal.ZERO) return "Harga item tidak boleh negatif"
            if (item.cogsAtTransaction < BigDecimal.ZERO) return "HPP item tidak boleh negatif"
            if (item.discount < BigDecimal.ZERO) return "Diskon item tidak boleh negatif"
            if (item.subtotal < BigDecimal.ZERO) return "Subtotal item tidak boleh negatif"
            if (exceedsMaxBaseQuantityScale(item.priceAtTransaction) ||
                exceedsMaxBaseQuantityScale(item.cogsAtTransaction) ||
                exceedsMaxBaseQuantityScale(item.discount) ||
                exceedsMaxBaseQuantityScale(item.subtotal)
            ) {
                return "Nominal item ${item.productNameSnapshot} melebihi 2 angka desimal"
            }
        }

        return null
    }

    private fun LocalCheckoutItemCommand.toEntity(
        transactionLocalId: Long,
        now: Long
    ): LocalTransactionItemEntity {
        return LocalTransactionItemEntity(
            transactionLocalId = transactionLocalId,
            productLocalId = productLocalId,
            productServerId = productServerId,
            productNameSnapshot = productNameSnapshot,
            skuSnapshot = skuSnapshot,
            unitNameSnapshot = unitNameSnapshot,
            unitServerId = unitServerId?.trim()?.takeIf(String::isNotBlank),
            quantity = ScaledDecimal2.ofExact(quantity),
            baseQuantity = resolvedBaseQuantity,
            conversionFactor = resolvedConversionFactor,
            priceAtTransaction = ScaledDecimal2.ofExact(priceAtTransaction),
            cogsAtTransaction = ScaledDecimal2.ofExact(cogsAtTransaction),
            discount = ScaledDecimal2.ofExact(discount),
            subtotal = ScaledDecimal2.ofExact(subtotal),
            note = note,
            syncStatus = SyncStatus.PENDING,
            createdAt = now,
            updatedAt = now
        )
    }

    private fun LocalCheckoutCommand.toPaymentEntity(
        transactionLocalId: Long,
        occurredAt: Long,
        now: Long
    ): LocalPaymentEntity {
        return LocalPaymentEntity(
            clientGeneratedId = LocalIdGenerator.clientGeneratedId("PAY"),
            deviceId = deviceId,
            transactionLocalId = transactionLocalId,
            method = paymentMethod,
            amount = ScaledDecimal2.ofExact(paidAmount),
            paidAt = occurredAt,
            syncStatus = SyncStatus.PENDING,
            createdAt = now,
            updatedAt = now
        )
    }

    private fun LocalCheckoutCommand.toReceivableEntity(
        transactionLocalId: Long,
        remainingAmount: ScaledDecimal2,
        occurredAt: Long,
        now: Long
    ): LocalReceivableEntity {
        return LocalReceivableEntity(
            clientGeneratedId = LocalIdGenerator.clientGeneratedId("RCV"),
            deviceId = deviceId,
            transactionLocalId = transactionLocalId,
            customerLocalId = customerLocalId,
            customerServerId = customerServerId,
            totalAmount = ScaledDecimal2.ofExact(total),
            paidAmount = ScaledDecimal2.ofExact(paidAmount),
            remainingAmount = remainingAmount,
            status = if (!remainingAmount.isPositive) "PAID" else "UNPAID",
            syncStatus = SyncStatus.PENDING,
            createdAt = now,
            updatedAt = now,
            occurredAt = occurredAt,
            dueDate = v1?.dueDate?.atStartOfDay(businessZoneProvider())?.toInstant()?.toEpochMilli(),
        )
    }

    /** Body v1 `/sync/checkouts` (beku di antrean; tidak pernah dibangun ulang saat retry). */
    internal suspend fun LocalCheckoutCommand.toSyncPayloadJson(
        transactionClientGeneratedId: String,
        transactionCode: String,
        occurredAt: Long,
    ): String {
        val session = cashSessionLocalId?.let { database.cashSessionDao().getByLocalId(it) }
        val sessionRef = session?.let(SyncPayloads::sessionRef)
            ?: cashSessionServerId?.takeIf(String::isNotBlank)?.let { SyncEntityRefDto(serverId = it) }
            ?: throw IllegalStateException("Checkout offline wajib berada dalam sesi kas.")
        val customerRef = customerLocalId?.let { database.customerDao().getByLocalId(it) }?.let(SyncPayloads::customerRef)
            ?: customerServerId?.takeIf(String::isNotBlank)?.let { SyncEntityRefDto(serverId = it) }
        return SyncPayloads.checkout(
            LocalCheckoutSyncPayloadMapper.build(
                command = this,
                clientGeneratedId = transactionClientGeneratedId,
                receiptNumber = transactionCode,
                occurredAtMillis = occurredAt,
                sessionRef = sessionRef,
                customerRef = customerRef,
                zone = businessZoneProvider(),
            )
        )
    }

    private fun shouldCreateReceivable(paymentMethod: String, remainingAmount: ScaledDecimal2): Boolean {
        val normalizedMethod = paymentMethod.trim().uppercase()
        return remainingAmount.isPositive || normalizedMethod == "HUTANG" || normalizedMethod == "DP"
    }

    private fun transactionStatus(remainingAmount: ScaledDecimal2): String {
        return if (remainingAmount.isPositive) "UNPAID" else "PAID"
    }

    private fun localTransactionCode(occurredAt: Long): String {
        val dateKey = Instant.ofEpochMilli(occurredAt)
            .atZone(businessZoneProvider())
            .toLocalDate()
            .format(DATE_FORMATTER)
        val suffix = LocalIdGenerator.clientGeneratedId("LCL")
            .substringAfter("-")
            .take(8)
            .uppercase()
        return "TRX-$dateKey-$suffix"
    }

    internal companion object {
        private const val CASH_SESSION_OPEN = "OPEN"
        val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    }
}

/** Penjualan offline yang sudah tersimpan, dengan isi yang akan (atau sudah) dikirim. */
data class SavedOfflineSale(val localId: Long, val payload: SyncCheckoutRequestDto, val dueDate: LocalDate?) {
    /** Untuk membuka struknya selama belum terkirim. */
    val routeId: String get() = LocalTransactionRouteId.encode(localId)
}
