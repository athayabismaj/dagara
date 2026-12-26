package id.dagara.app.data.local.isolation

import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalReceivableEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.remote.AppVersionInfo
import java.io.InputStream
import java.io.OutputStream
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class LocalTenantEmergencyExportPayload(
    val formatVersion: Int = 1,
    val exportedAtIso: String,
    val appVersion: String,
    val tenantId: String? = null,
    val tenantCode: String? = null,
    val tenantName: String? = null,
    val summary: ExportSummary,
    val unsyncedCashSessions: List<ExportCashSession>,
    val unsyncedTransactions: List<ExportTransaction>,
    val unsyncedCashExpenses: List<ExportCashExpense>,
    val unsyncedCustomers: List<ExportCustomer>,
    val unsyncedQueueItems: List<ExportSyncQueueItem>,
    val pendingSubmissions: List<ExportPendingSubmission>,
    val checkoutDrafts: List<ExportCheckoutDraft>,
) {
    @Serializable
    data class ExportSummary(
        val cashSessionsCount: Int,
        val transactionsCount: Int,
        val cashExpensesCount: Int,
        val customersCount: Int,
        val syncQueueCount: Int,
        val pendingSubmissionsCount: Int,
        val checkoutDraftsCount: Int,
    )

    @Serializable
    data class ExportCashSession(
        val localId: Long,
        val tenantId: String,
        val serverId: String?,
        val clientGeneratedId: String,
        val deviceId: String?,
        val cashierUserId: String,
        val status: String,
        val openedAt: Long,
        val closedAt: Long?,
        val startingCash: String,
        val expectedCash: String?,
        val actualCash: String?,
        val difference: String?,
        val openingNote: String?,
        val closingNote: String?,
        val syncStatus: String,
        val sessionNumber: String?,
        val createdAt: Long,
        val updatedAt: Long,
        val deletedAt: Long?,
    )

    @Serializable
    data class ExportTransactionItem(
        val localId: Long,
        val productLocalId: Long?,
        val productServerId: String?,
        val productNameSnapshot: String,
        val skuSnapshot: String?,
        val unitNameSnapshot: String?,
        val unitServerId: String?,
        val quantity: String,
        val baseQuantity: String?,
        val conversionFactor: String?,
        val priceAtTransaction: String,
        val cogsAtTransaction: String,
        val discount: String,
        val subtotal: String,
        val note: String?,
        val syncStatus: String,
    )

    @Serializable
    data class ExportPayment(
        val localId: Long,
        val serverId: String?,
        val clientGeneratedId: String,
        val deviceId: String?,
        val method: String,
        val amount: String,
        val reference: String?,
        val paidAt: Long,
        val syncStatus: String,
    )

    @Serializable
    data class ExportReceivable(
        val localId: Long,
        val serverId: String?,
        val clientGeneratedId: String,
        val customerLocalId: Long?,
        val customerServerId: String?,
        val totalAmount: String,
        val paidAmount: String,
        val remainingAmount: String,
        val status: String,
        val dueDate: Long?,
        val occurredAt: Long,
        val syncStatus: String,
    )

    @Serializable
    data class ExportTransaction(
        val localId: Long,
        val serverId: String?,
        val clientGeneratedId: String,
        val deviceId: String?,
        val transactionCode: String,
        val customerLocalId: Long?,
        val customerServerId: String?,
        val cashSessionLocalId: Long?,
        val cashSessionServerId: String?,
        val cashierUserId: String?,
        val status: String,
        val subtotal: String,
        val discount: String,
        val taxEnabled: Boolean,
        val taxMode: String?,
        val taxRate: String,
        val taxLabel: String?,
        val taxableBase: String,
        val taxAmount: String,
        val roundingAmount: String,
        val total: String,
        val paidAmount: String,
        val remainingAmount: String,
        val syncStatus: String,
        val occurredAt: Long,
        val createdAt: Long,
        val updatedAt: Long,
        val deletedAt: Long?,
        val items: List<ExportTransactionItem>,
        val payments: List<ExportPayment>,
        val receivables: List<ExportReceivable>,
    )

    @Serializable
    data class ExportCashExpense(
        val localId: Long,
        val serverId: String?,
        val clientGeneratedId: String,
        val deviceId: String?,
        val cashSessionLocalId: Long?,
        val cashSessionServerId: String?,
        val category: String?,
        val description: String?,
        val amount: String,
        val occurredAt: Long,
        val syncStatus: String,
        val expenseNumber: String?,
        val createdAt: Long,
        val updatedAt: Long,
        val deletedAt: Long?,
    )

    @Serializable
    data class ExportCustomer(
        val localId: Long,
        val serverId: String?,
        val clientGeneratedId: String,
        val deviceId: String?,
        val code: String?,
        val name: String,
        val phone: String?,
        val address: String?,
        val isContractor: Boolean,
        val creditAllowed: Boolean,
        val creditLimit: String,
        val paymentTermDays: Int,
        val isActive: Boolean,
        val syncStatus: String,
        val createdAt: Long,
        val updatedAt: Long,
        val deletedAt: Long?,
    )

    @Serializable
    data class ExportSyncQueueItem(
        val id: Long,
        val tenantId: String,
        val entityType: String,
        val entityLocalId: Long,
        val operation: String,
        val status: String,
        val retryCount: Int,
        val lastError: String?,
        val lastErrorCode: String?,
        val reviewId: String?,
        val reviewReasonCode: String?,
        val clientGeneratedId: String?,
        val ownerUserId: String?,
        val eventAt: Long,
        val createdAt: Long,
        val updatedAt: Long,
        val payloadJson: String,
    )

    @Serializable
    data class ExportPendingSubmission(
        val ownerUserId: String,
        val scope: String,
        val idempotencyKey: String,
        val status: String,
        val schemaVersion: Int,
        val createdAt: Long,
        val updatedAt: Long,
        val intentJson: String,
        val payloadJson: String?,
    )

    @Serializable
    data class ExportCheckoutDraft(
        val ownerUserId: String,
        val schemaVersion: Int,
        val updatedAt: Long,
        val activeCartJson: String?,
        val heldCartsJson: String?,
    )
}

/**
 * Exports all unsynced local business data for a stuck tenant into readable JSON for SAF export.
 * Never reads or includes session tokens, PINs, passwords, or PIN verifier hashes.
 */
class LocalTenantEmergencyExporter(
    private val database: TbTerminalDatabase,
    private val appVersionProvider: () -> String = { AppVersionInfo.versionName },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun buildExportJson(
        tenantId: String?,
        tenantCode: String?,
        tenantName: String?,
        now: ZonedDateTime = ZonedDateTime.now(WIB_ZONE),
        /** Hanya untuk pemilik: harga beli dan supplier di kiriman barang masuk ikut ditulis. */
        includesPurchaseContent: Boolean = false,
    ): String = withContext(ioDispatcher) {
        val sessions = database.cashSessionDao().getUnsyncedOrOpenSessions()
        val transactions = database.transactionDao().getUnsyncedTransactionsForExport()
        val txItemDao = database.transactionItemDao()
        val paymentDao = database.paymentDao()
        val receivableDao = database.receivableDao()

        val exportTransactions = transactions.map { tx ->
            val items = txItemDao.getByTransaction(tx.localId)
            val payments = paymentDao.getByTransaction(tx.localId)
            val receivables = receivableDao.getByTransaction(tx.localId)
            tx.toExportDto(items, payments, receivables)
        }
        val expenses = database.cashExpenseDao().getUnsyncedExpensesForExport()
        val customers = database.customerDao().getUnsyncedCustomersForExport()
        val queueItems = database.syncQueueDao().getAllNonSynced()
        val pendingSubmissions = database.pendingSubmissionDao().getAll().filterNot {
            it.scope == PendingSubmissionScopes.LAST_SALE || it.scope.startsWith(PendingSubmissionScopes.SHIFT_COPY_PREFIX)
        }
        val checkoutDrafts = database.checkoutDraftDao().getAll()

        val payload = LocalTenantEmergencyExportPayload(
            exportedAtIso = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            appVersion = appVersionProvider(),
            tenantId = tenantId?.trim()?.takeIf(String::isNotBlank),
            tenantCode = tenantCode?.trim()?.takeIf(String::isNotBlank),
            tenantName = tenantName?.trim()?.takeIf(String::isNotBlank),
            summary = LocalTenantEmergencyExportPayload.ExportSummary(
                cashSessionsCount = sessions.size,
                transactionsCount = exportTransactions.size,
                cashExpensesCount = expenses.size,
                customersCount = customers.size,
                syncQueueCount = queueItems.size,
                pendingSubmissionsCount = pendingSubmissions.size,
                checkoutDraftsCount = checkoutDrafts.size,
            ),
            unsyncedCashSessions = sessions.map { it.toExportDto() },
            unsyncedTransactions = exportTransactions,
            unsyncedCashExpenses = expenses.map { it.toExportDto() },
            unsyncedCustomers = customers.map { it.toExportDto() },
            unsyncedQueueItems = queueItems.map { it.toExportDto() },
            pendingSubmissions = pendingSubmissions.map { it.toExportDto(includesPurchaseContent) },
            checkoutDrafts = checkoutDrafts.map { it.toExportDto() },
        )

        PRETTY_JSON.encodeToString(payload)
    }

    suspend fun writeToOutputStream(
        json: String,
        outputStream: OutputStream,
    ) = withContext(ioDispatcher) {
        outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(json)
            writer.flush()
        }
    }

    suspend fun readFromInputStream(inputStream: InputStream): String = withContext(ioDispatcher) {
        inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    companion object {
        private val WIB_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")
        private val FILE_TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        private val PRETTY_JSON = Json {
            prettyPrint = true
            encodeDefaults = true
        }
        private val COMPACT_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
        private val SENSITIVE_EMBEDDED_KEYS = setOf(
            "accesstoken",
            "refreshtoken",
            "token",
            "authorization",
            "password",
            "passwd",
            "pin",
            "managerpin",
            "oldpin",
            "newpin",
            "secret",
            "salt",
            "saltbase64",
            "hash",
            "hashbase64",
        )

        fun buildExportFileName(
            tenantCode: String?,
            tenantName: String?,
            now: ZonedDateTime = ZonedDateTime.now(WIB_ZONE),
        ): String {
            val rawLabel = tenantCode?.trim()?.takeIf(String::isNotBlank)
                ?: tenantName?.trim()?.takeIf(String::isNotBlank)
                ?: "usaha"
            val sanitized = rawLabel
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9_-]+"), "-")
                .trim('-')
                .ifBlank { "usaha" }
                .take(40)
            val timestamp = now.format(FILE_TIMESTAMP_FORMAT)
            return "dagara-backup-lokal-$sanitized-$timestamp.json"
        }

        internal fun scrubEmbeddedJsonSecrets(rawJson: String): String {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return rawJson
            val parsed = runCatching { COMPACT_JSON.parseToJsonElement(trimmed) }.getOrNull()
                ?: return rawJson
            return COMPACT_JSON.encodeToString(JsonElement.serializer(), scrubJsonElement(parsed))
        }

        private fun scrubJsonElement(element: JsonElement): JsonElement = when (element) {
            is JsonObject -> JsonObject(
                element.mapValues { (key, value) ->
                    val normalized = key.replace("_", "").lowercase(Locale.ROOT)
                    if (normalized in SENSITIVE_EMBEDDED_KEYS) {
                        JsonPrimitive("[REDACTED]")
                    } else {
                        scrubJsonElement(value)
                    }
                }
            )
            is JsonArray -> JsonArray(element.map(::scrubJsonElement))
            else -> element
        }
    }
}

private fun LocalCashSessionEntity.toExportDto() = LocalTenantEmergencyExportPayload.ExportCashSession(
    localId = localId,
    tenantId = tenantId,
    serverId = serverId,
    clientGeneratedId = clientGeneratedId,
    deviceId = deviceId,
    cashierUserId = cashierUserId,
    status = status,
    openedAt = openedAt,
    closedAt = closedAt,
    startingCash = startingCash.toBigDecimal().toPlainString(),
    expectedCash = expectedCash?.toBigDecimal()?.toPlainString(),
    actualCash = actualCash?.toBigDecimal()?.toPlainString(),
    difference = difference?.toBigDecimal()?.toPlainString(),
    openingNote = openingNote,
    closingNote = closingNote,
    syncStatus = syncStatus.name,
    sessionNumber = sessionNumber,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

private fun LocalTransactionItemEntity.toExportDto() = LocalTenantEmergencyExportPayload.ExportTransactionItem(
    localId = localId,
    productLocalId = productLocalId,
    productServerId = productServerId,
    productNameSnapshot = productNameSnapshot,
    skuSnapshot = skuSnapshot,
    unitNameSnapshot = unitNameSnapshot,
    unitServerId = unitServerId,
    quantity = quantity.toBigDecimal().toPlainString(),
    baseQuantity = baseQuantity?.toPlainString(),
    conversionFactor = conversionFactor?.toPlainString(),
    priceAtTransaction = priceAtTransaction.toBigDecimal().toPlainString(),
    cogsAtTransaction = cogsAtTransaction.toBigDecimal().toPlainString(),
    discount = discount.toBigDecimal().toPlainString(),
    subtotal = subtotal.toBigDecimal().toPlainString(),
    note = note,
    syncStatus = syncStatus.name,
)

private fun LocalPaymentEntity.toExportDto() = LocalTenantEmergencyExportPayload.ExportPayment(
    localId = localId,
    serverId = serverId,
    clientGeneratedId = clientGeneratedId,
    deviceId = deviceId,
    method = method,
    amount = amount.toBigDecimal().toPlainString(),
    reference = reference,
    paidAt = paidAt,
    syncStatus = syncStatus.name,
)

private fun LocalReceivableEntity.toExportDto() = LocalTenantEmergencyExportPayload.ExportReceivable(
    localId = localId,
    serverId = serverId,
    clientGeneratedId = clientGeneratedId,
    customerLocalId = customerLocalId,
    customerServerId = customerServerId,
    totalAmount = totalAmount.toBigDecimal().toPlainString(),
    paidAmount = paidAmount.toBigDecimal().toPlainString(),
    remainingAmount = remainingAmount.toBigDecimal().toPlainString(),
    status = status,
    dueDate = dueDate,
    occurredAt = occurredAt,
    syncStatus = syncStatus.name,
)

private fun LocalTransactionEntity.toExportDto(
    items: List<LocalTransactionItemEntity>,
    payments: List<LocalPaymentEntity>,
    receivables: List<LocalReceivableEntity>,
) = LocalTenantEmergencyExportPayload.ExportTransaction(
    localId = localId,
    serverId = serverId,
    clientGeneratedId = clientGeneratedId,
    deviceId = deviceId,
    transactionCode = transactionCode,
    customerLocalId = customerLocalId,
    customerServerId = customerServerId,
    cashSessionLocalId = cashSessionLocalId,
    cashSessionServerId = cashSessionServerId,
    cashierUserId = cashierUserId,
    status = status,
    subtotal = subtotal.toBigDecimal().toPlainString(),
    discount = discount.toBigDecimal().toPlainString(),
    taxEnabled = taxEnabled,
    taxMode = taxMode,
    taxRate = taxRate.toBigDecimal().toPlainString(),
    taxLabel = taxLabel,
    taxableBase = taxableBase.toBigDecimal().toPlainString(),
    taxAmount = taxAmount.toBigDecimal().toPlainString(),
    roundingAmount = roundingAmount.toBigDecimal().toPlainString(),
    total = total.toBigDecimal().toPlainString(),
    paidAmount = paidAmount.toBigDecimal().toPlainString(),
    remainingAmount = remainingAmount.toBigDecimal().toPlainString(),
    syncStatus = syncStatus.name,
    occurredAt = occurredAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    items = items.map { it.toExportDto() },
    payments = payments.map { it.toExportDto() },
    receivables = receivables.map { it.toExportDto() },
)

private fun LocalCashExpenseEntity.toExportDto() = LocalTenantEmergencyExportPayload.ExportCashExpense(
    localId = localId,
    serverId = serverId,
    clientGeneratedId = clientGeneratedId,
    deviceId = deviceId,
    cashSessionLocalId = cashSessionLocalId,
    cashSessionServerId = cashSessionServerId,
    category = category,
    description = description,
    amount = amount.toBigDecimal().toPlainString(),
    occurredAt = occurredAt,
    syncStatus = syncStatus.name,
    expenseNumber = expenseNumber,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

private fun LocalCustomerEntity.toExportDto() = LocalTenantEmergencyExportPayload.ExportCustomer(
    localId = localId,
    serverId = serverId,
    clientGeneratedId = clientGeneratedId,
    deviceId = deviceId,
    code = code,
    name = name,
    phone = phone,
    address = address,
    isContractor = isContractor,
    creditAllowed = creditAllowed,
    creditLimit = creditLimit.toBigDecimal().toPlainString(),
    paymentTermDays = paymentTermDays,
    isActive = isActive,
    syncStatus = syncStatus.name,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

private fun SyncQueueEntity.toExportDto() = LocalTenantEmergencyExportPayload.ExportSyncQueueItem(
    id = id,
    tenantId = tenantId,
    entityType = entityType.name,
    entityLocalId = entityLocalId,
    operation = operation.name,
    status = status.name,
    retryCount = retryCount,
    lastError = lastError,
    lastErrorCode = lastErrorCode,
    reviewId = reviewId,
    reviewReasonCode = reviewReasonCode,
    clientGeneratedId = clientGeneratedId,
    ownerUserId = ownerUserId,
    eventAt = eventAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    payloadJson = LocalTenantEmergencyExporter.scrubEmbeddedJsonSecrets(payloadJson),
)

private const val HIDDEN_PURCHASE_CONTENT = "{\"keterangan\":\"Isi barang masuk hanya diekspor oleh pemilik\"}"
private const val HIDDEN_ADJUSTMENT_CONTENT = "{\"keterangan\":\"Isi penyesuaian stok hanya diekspor oleh pemilik\"}"

private fun PendingSubmissionEntity.toExportDto(
    includesPurchaseContent: Boolean,
): LocalTenantEmergencyExportPayload.ExportPendingSubmission {
    // Keduanya memuat harga beli.
    val hiddenContent = when {
        includesPurchaseContent -> null
        PendingSubmissionScopes.isPurchase(scope) -> HIDDEN_PURCHASE_CONTENT
        PendingSubmissionScopes.isStockAdjust(scope) -> HIDDEN_ADJUSTMENT_CONTENT
        else -> null
    }
    return toExportDto(
        intentJson = hiddenContent ?: intentJson,
        payloadJson = payloadJson.takeIf { hiddenContent == null },
    )
}

private fun PendingSubmissionEntity.toExportDto(
    intentJson: String,
    payloadJson: String?,
) = LocalTenantEmergencyExportPayload.ExportPendingSubmission(
    ownerUserId = ownerUserId,
    scope = scope,
    idempotencyKey = idempotencyKey,
    status = status,
    schemaVersion = schemaVersion,
    createdAt = createdAt,
    updatedAt = updatedAt,
    intentJson = LocalTenantEmergencyExporter.scrubEmbeddedJsonSecrets(intentJson),
    payloadJson = payloadJson?.let { LocalTenantEmergencyExporter.scrubEmbeddedJsonSecrets(it) },
)

private fun CheckoutDraftEntity.toExportDto() = LocalTenantEmergencyExportPayload.ExportCheckoutDraft(
    ownerUserId = ownerUserId,
    schemaVersion = schemaVersion,
    updatedAt = updatedAt,
    activeCartJson = activeCartJson?.let { LocalTenantEmergencyExporter.scrubEmbeddedJsonSecrets(it) },
    heldCartsJson = heldCartsJson?.let { LocalTenantEmergencyExporter.scrubEmbeddedJsonSecrets(it) },
)
