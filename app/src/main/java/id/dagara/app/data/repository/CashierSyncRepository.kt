package id.dagara.app.data.repository

import id.dagara.app.BuildConfig
import id.dagara.app.data.cash.UncertainCashEntry
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.dao.CashExpenseDao
import id.dagara.app.data.local.dao.CashSessionDao
import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.dao.SyncQueueDao
import id.dagara.app.data.local.dao.TransactionDao
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.UncertainDebtPayment
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.data.remote.v1.CreateCustomerRequestDto
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.data.sync.OfflineStatusRepository
import id.dagara.app.data.sync.OfflineTimeConflictPolicy
import id.dagara.app.data.sync.OtherUserUncertain
import id.dagara.app.data.sync.TrustedClockReading
import id.dagara.app.data.sync.TrustedClockStatus
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.ageInDays
import id.dagara.app.data.sync.isCashierPendingSubmissionScope
import id.dagara.app.data.sync.isPendingSubmissionActive
import id.dagara.app.data.sync.isUserPendingSubmissionScope
import id.dagara.app.data.sync.otherUsersUncertain
import id.dagara.app.data.sync.partitionSyncQueueByUser
import id.dagara.app.data.sync.v1.GeneralCustomerFallback
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.UncertainReversal
import id.dagara.app.ui.cashier.sync.CashierSyncErrorFormatter
import id.dagara.app.ui.common.toRupiahText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class CashierSyncItemKind {
    TRANSACTION,
    OPEN_CASH_SESSION,
    CLOSE_CASH_SESSION,
    CASH_EXPENSE,
    CASH_IN,
    CUSTOMER,
    ONLINE_CHECKOUT,
    PAY_DEBT,
    VOID_TRANSACTION,
    REFUND_TRANSACTION,
    RECEIVABLE_PAYMENT,
    PURCHASE,
    STOCK_ADJUSTMENT,
    SUPPLIER_PAYMENT,
    OTHER_SUBMISSION,
}

enum class CashierSyncItemStatus {
    PENDING,
    SENDING,
    FAILED,
    NEEDS_CHECK,
    /** 202 IN_REVIEW: menunggu keputusan pemilik di server. */
    WAITING_OWNER,
    /** Pemilik memutuskan data ini tidak dicatat; tidak dihitung belum terkirim. */
    NOT_RECORDED,
    /** Tersinkron (ditampilkan sementara agar nomor dokumen server terlihat). */
    SYNCED,
}

enum class CashierClockWarningKind {
    DEVICE_CLOCK_SKEWED,
    UNCALIBRATED_AFTER_REBOOT,
    NOT_CALIBRATED_ONLINE,
}

data class CashierClockWarning(
    val kind: CashierClockWarningKind,
    val message: String,
)

data class CashierSyncItemUi(
    val id: String,
    val kind: CashierSyncItemKind,
    val title: String,
    val summary: String,
    val createdAtMillis: Long,
    val status: CashierSyncItemStatus,
    val failureReason: String? = null,
    val isPendingSubmission: Boolean = false,
    val isConflict: Boolean = false,
    val isDeferredByClock: Boolean = false,
    val blockingCount: Int = 0,
    val blockedByLabel: String? = null,
    /** Id baris `sync_queue` (null untuk pending submission online). */
    val queueId: Long? = null,
    val errorCode: String? = null,
    /** Nomor nota/sesi/pengeluaran (dari server bila sudah tersinkron). */
    val documentNumber: String? = null,
    val amountText: String? = null,
    /** Isi kiriman beku; hanya dipakai alat pengembang di build debug. */
    val payloadJson: String? = null,
    /** Umur catatan belum pasti dalam hari; 0 bila belum lewat sehari. */
    val ageDays: Int = 0,
)

data class CashierSyncSnapshot(
    val isServerOnline: Boolean = false,
    val isInternetOnline: Boolean = true,
    val backendStatus: BackendStatus = BackendStatus.UNKNOWN,
    val lastSuccessfulSyncAtMillis: Long? = null,
    val pendingCount: Int = 0,
    val sendingCount: Int = 0,
    val failedCount: Int = 0,
    val needsCheckCount: Int = 0,
    val blockedCount: Int = 0,
    val deferredClockCount: Int = 0,
    val items: List<CashierSyncItemUi> = emptyList(),
    val offlineSessionAgeAlert: OfflineSessionAgeAlert? = null,
    val clockWarning: CashierClockWarning? = null,
    val debugClockInfo: String? = null,
    val otherUsersPendingSyncCount: Int = 0,
    val otherUsersUncertain: List<OtherUserUncertain> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class CashierSyncRepository(
    private val offlineStatusRepository: OfflineStatusRepository,
    private val syncQueueDao: SyncQueueDao,
    private val cashSessionDao: CashSessionDao,
    private val transactionDao: TransactionDao,
    private val cashExpenseDao: CashExpenseDao,
    private val pendingSubmissionDao: PendingSubmissionDao,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val activeUserIdFlow: Flow<String?>,
    private val activeUserIdProvider: () -> String?,
    private val activeTenantIdProvider: () -> String? = { null },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val monotonicClockMillis: () -> Long = clockMillis,
    private val bootCountProvider: () -> Long? = { 1L },
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val isDebugBuild: Boolean = BuildConfig.DEBUG,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private data class UserScopedData(
        val ownerUserId: String?,
        val pendingSubmissions: List<PendingSubmissionEntity>,
        val lastSuccessfulSyncAtMillis: Long?,
        /** Semua akun di HP ini; hanya untuk menghitung milik akun lain. */
        val allSubmissions: List<PendingSubmissionEntity> = emptyList(),
        val userNames: Map<String, String> = emptyMap(),
    )

    private val userScopedFlow: Flow<UserScopedData> = activeUserIdFlow
        .distinctUntilChanged()
        .flatMapLatest { rawUserId ->
            val resolvedId = (rawUserId ?: activeUserIdProvider())
                ?.trim()
                ?.takeIf(String::isNotBlank)
            if (resolvedId == null) {
                flowOf(
                    UserScopedData(
                        ownerUserId = null,
                        pendingSubmissions = emptyList(),
                        lastSuccessfulSyncAtMillis = null,
                    )
                )
            } else {
                combine(
                    pendingSubmissionDao.observeForOwner(resolvedId),
                    localAppSettingsDataSource.observeLastSuccessfulSyncAt(resolvedId),
                    pendingSubmissionDao.observeAll(),
                    localAppSettingsDataSource.userNames.observe(),
                ) { submissions, lastSyncAt, all, names ->
                    UserScopedData(
                        ownerUserId = resolvedId,
                        pendingSubmissions = submissions,
                        lastSuccessfulSyncAtMillis = lastSyncAt,
                        allSubmissions = all,
                        userNames = names,
                    )
                }
            }
        }

    fun notifyClockCheck() {
        trustedOfflineClock?.notifySystemTimeChanged()
    }

    suspend fun refreshClockCheck() {
        trustedOfflineClock?.refreshAndNotifyClockCheck()
    }

    fun observeSnapshot(): Flow<CashierSyncSnapshot> {
        val clockChangesFlow = trustedOfflineClock?.clockChanges ?: flowOf(0L)
        return combine(
            offlineStatusRepository.status,
            syncQueueDao.observeQueue(),
            cashSessionDao.observeSessions(),
            userScopedFlow,
            clockChangesFlow,
        ) { status, queue, sessions, userScoped, _ ->
            buildSnapshot(
                status = status,
                queue = queue,
                sessions = sessions,
                userScoped = userScoped,
            )
        }.flowOn(ioDispatcher)
    }

    private suspend fun buildSnapshot(
        status: OfflineStatus,
        queue: List<SyncQueueEntity>,
        sessions: List<LocalCashSessionEntity>,
        userScoped: UserScopedData,
    ): CashierSyncSnapshot {
        val activeUserId = userScoped.ownerUserId ?: activeUserIdProvider()?.trim()?.takeIf(String::isNotBlank)
        val partitioned = partitionSyncQueueByUser(
            queue = queue,
            activeUserId = activeUserId,
            sessions = sessions,
            cashSessionDao = cashSessionDao,
            transactionDao = transactionDao,
            cashExpenseDao = cashExpenseDao,
            applyIsolationFilter = true,
        )

        val sessionsById = sessions.associateBy { it.localId }
        val recentSyncedCutoff = clockMillis() - RECENT_SYNCED_WINDOW_MILLIS
        val supportedQueueItems = partitioned.ownItems
            .filter { it.entityType.isSupported }
            .filter {
                when (it.status) {
                    SyncStatus.SYNCED -> (it.syncedAt ?: 0L) >= recentSyncedCutoff
                    SyncStatus.DISMISSED -> it.updatedAt >= clockMillis() - RECENT_DISMISSED_WINDOW_MILLIS
                    else -> true
                }
            }
        val resolvedItems = supportedQueueItems.map { item ->
            resolveQueueItemMeta(item, sessionsById)
        }
        val blockingByQueueId = CashierSyncBlockingAnalyzer.analyze(
            resolvedItems.filter { it.queue.status.isUnsent }.map { resolved ->
                SyncBlockingNode(
                    queueId = resolved.queue.id,
                    entityType = resolved.queue.entityType,
                    entityLocalId = resolved.queue.entityLocalId,
                    operation = resolved.queue.operation,
                    status = resolved.queue.status,
                    lastErrorCode = resolved.queue.lastErrorCode,
                    sessionLocalId = resolved.sessionLocalId,
                    sessionServerId = resolved.sessionServerId,
                    sessionOpenedAtMillis = resolved.sessionOpenedAtMillis,
                    createdAtMillis = resolved.meta.createdAtMillis,
                    displayLabel = resolved.displayLabel,
                )
            }
        )
        val queueUiItems = resolvedItems.map { resolved ->
            mapResolvedQueueItem(
                resolved = resolved,
                blockingInfo = blockingByQueueId[resolved.queue.id],
            )
        }

        val wallNow = clockMillis()
        val elapsedNow = monotonicClockMillis()
        val bootNow = bootCountProvider()
        val activeTenantId = activeTenantIdProvider()
        val isActive = { entity: PendingSubmissionEntity -> isPendingSubmissionActive(entity, wallNow, elapsedNow, bootNow) }
        val submissionUiItems = userScoped.pendingSubmissions
            .filter { isUserPendingSubmissionScope(it.scope, activeTenantId) && isActive(it) }
            .map { mapPendingSubmissionItem(it, ageInDays(it.createdAt, wallNow)) }

        val allItems = (queueUiItems + submissionUiItems)
            .sortedWith(
                compareBy<CashierSyncItemUi> { it.status.sortPriority() }
                    .thenByDescending { it.createdAtMillis }
            )

        val ownUnsyncedSessions = sessions.filter { session ->
            session.deletedAt == null &&
                session.serverId.isNullOrBlank() &&
                session.syncStatus.isUnsent &&
                activeUserId != null &&
                session.cashierUserId.trim() == activeUserId
        }
        val isServerOnline = status.isInternetOnline && status.backendStatus == BackendStatus.CONNECTED
        val clockReading = trustedOfflineClock?.readNow()
        val ageAlert = if (ownUnsyncedSessions.isEmpty()) {
            null
        } else {
            OfflineSessionAgePolicy.evaluateUnsyncedSessions(
                sessions = ownUnsyncedSessions,
                nowMillis = clockReading?.millis ?: wallNow,
            )
        }
        val clockWarning = buildClockWarning(
            isServerOnline = isServerOnline,
            reading = clockReading,
        )
        val debugClockInfo = buildDebugClockInfo(reading = clockReading)

        return CashierSyncSnapshot(
            isServerOnline = isServerOnline,
            isInternetOnline = status.isInternetOnline,
            backendStatus = status.backendStatus,
            lastSuccessfulSyncAtMillis = userScoped.lastSuccessfulSyncAtMillis,
            pendingCount = allItems.count { it.status == CashierSyncItemStatus.PENDING },
            sendingCount = allItems.count { it.status == CashierSyncItemStatus.SENDING },
            failedCount = allItems.count { it.status == CashierSyncItemStatus.FAILED },
            needsCheckCount = allItems.count {
                it.status == CashierSyncItemStatus.NEEDS_CHECK || it.status == CashierSyncItemStatus.WAITING_OWNER
            },
            blockedCount = queueUiItems.count { !it.blockedByLabel.isNullOrBlank() },
            deferredClockCount = queueUiItems.count { it.isDeferredByClock },
            items = allItems,
            offlineSessionAgeAlert = ageAlert,
            clockWarning = clockWarning,
            debugClockInfo = debugClockInfo,
            otherUsersPendingSyncCount = partitioned.otherUsersPendingSyncCount,
            otherUsersUncertain = otherUsersUncertain(
                userScoped.allSubmissions, userScoped.ownerUserId, activeTenantId, userScoped.userNames, wallNow, isActive,
            ),
        )
    }

    private fun buildClockWarning(
        isServerOnline: Boolean,
        reading: TrustedClockReading?,
    ): CashierClockWarning? {
        if (reading == null) return null
        return when (reading.status) {
            TrustedClockStatus.DEVICE_CLOCK_SKEWED -> {
                val skewMillis = reading.skewMillis ?: 0L
                val diffMinutes = max(1L, abs(skewMillis / 60_000.0).roundToLong())
                val direction = if (skewMillis >= 0L) "lebih cepat" else "lebih lambat"
                CashierClockWarning(
                    kind = CashierClockWarningKind.DEVICE_CLOCK_SKEWED,
                    message = "Jam HP ini $direction $diffMinutes menit. Yang dicatat tanpa internet tetap memakai jam yang benar. Betulkan jam HP ini.",
                )
            }
            TrustedClockStatus.UNCALIBRATED_AFTER_REBOOT -> CashierClockWarning(
                kind = CashierClockWarningKind.UNCALIBRATED_AFTER_REBOOT,
                message = "Jam HP ini belum dicocokkan sejak dinyalakan ulang. Sambungkan internet untuk mencocokkannya.",
            )
            TrustedClockStatus.NO_ANCHOR -> {
                if (isServerOnline) {
                    CashierClockWarning(
                        kind = CashierClockWarningKind.NOT_CALIBRATED_ONLINE,
                        message = "Jam HP ini belum dicocokkan. Sambungkan internet.",
                    )
                } else {
                    null
                }
            }
            TrustedClockStatus.CALIBRATED -> null
        }
    }

    private fun buildDebugClockInfo(reading: TrustedClockReading?): String? {
        if (!isDebugBuild || reading == null) return null
        val skew = reading.skewMillis
        val calibratedAt = reading.lastCalibratedAtMillis
        return if (reading.isAnchorValid && skew != null && calibratedAt != null) {
            val signedMinutes = (skew / 60_000.0).roundToLong()
            val signedText = if (signedMinutes >= 0L) "+$signedMinutes menit" else "$signedMinutes menit"
            "Selisih jam HP vs server: $signedText · kalibrasi ${formatShortTime(calibratedAt)}"
        } else {
            "Selisih jam HP vs server: belum terkalibrasi"
        }
    }

    private suspend fun resolveQueueItemMeta(
        item: SyncQueueEntity,
        sessionsById: Map<Long, LocalCashSessionEntity>,
    ): ResolvedQueueItem {
        return when (item.entityType) {
            SyncEntityType.TRANSACTION -> {
                val tx = transactionDao.getByLocalId(item.entityLocalId)
                val code = tx?.transactionCode?.takeIf(String::isNotBlank) ?: "Transaksi #${item.entityLocalId}"
                val totalText = tx?.total?.toBigDecimal()?.toRupiahText() ?: "-"
                val paymentStatus = if (tx != null && tx.remainingAmount.isPositive) "Belum lunas" else "Lunas"
                val session = tx?.cashSessionLocalId?.let { sid ->
                    sessionsById[sid] ?: cashSessionDao.getByLocalId(sid)
                }
                val occurredAt = tx?.occurredAt ?: item.createdAt
                ResolvedQueueItem(
                    queue = item,
                    meta = ItemMeta(
                        kind = CashierSyncItemKind.TRANSACTION,
                        title = "Penjualan",
                        summary = "$code · $totalText ($paymentStatus)",
                        createdAtMillis = occurredAt,
                        amountText = tx?.total?.toBigDecimal()?.toRupiahText(),
                    ),
                    sessionLocalId = tx?.cashSessionLocalId,
                    sessionServerId = session?.serverId ?: tx?.cashSessionServerId,
                    sessionOpenedAtMillis = session?.openedAt,
                    displayLabel = "Penjualan · $code",
                    localDocumentNumber = tx?.transactionCode?.takeIf(String::isNotBlank),
                )
            }

            SyncEntityType.CASH_SESSION -> {
                val session = sessionsById[item.entityLocalId] ?: cashSessionDao.getByLocalId(item.entityLocalId)
                if (item.operation == SyncOperation.UPDATE) {
                    val actualText = (session?.actualCash ?: ScaledDecimal2.ZERO).toBigDecimal().toRupiahText()
                    val closedAt = session?.closedAt ?: item.createdAt
                    ResolvedQueueItem(
                        queue = item,
                        meta = ItemMeta(
                            kind = CashierSyncItemKind.CLOSE_CASH_SESSION,
                            title = "Tutup shift",
                            summary = "Kas fisik akhir $actualText",
                            createdAtMillis = closedAt,
                            amountText = actualText,
                        ),
                        sessionLocalId = item.entityLocalId,
                        sessionServerId = session?.serverId,
                        sessionOpenedAtMillis = session?.openedAt,
                        displayLabel = "Tutup shift (${formatShortTime(closedAt)})",
                        localDocumentNumber = session?.sessionNumber,
                    )
                } else {
                    val openingText = (session?.startingCash ?: ScaledDecimal2.ZERO).toBigDecimal().toRupiahText()
                    val openedAt = session?.openedAt ?: item.createdAt
                    ResolvedQueueItem(
                        queue = item,
                        meta = ItemMeta(
                            kind = CashierSyncItemKind.OPEN_CASH_SESSION,
                            title = "Buka shift",
                            summary = "Modal awal $openingText",
                            createdAtMillis = openedAt,
                            amountText = openingText,
                        ),
                        sessionLocalId = item.entityLocalId,
                        sessionServerId = session?.serverId,
                        sessionOpenedAtMillis = session?.openedAt,
                        displayLabel = "Buka shift (${formatShortTime(openedAt)})",
                        localDocumentNumber = session?.sessionNumber,
                    )
                }
            }

            SyncEntityType.CASH_EXPENSE, SyncEntityType.CASH_IN -> {
                val expense = cashExpenseDao.getByLocalId(item.entityLocalId)
                val isCashIn = item.entityType == SyncEntityType.CASH_IN
                val amountText = (expense?.amount ?: ScaledDecimal2.ZERO).toBigDecimal().toRupiahText()
                val note = expense?.description?.trim()?.takeIf(String::isNotBlank)
                val fallbackLabel = if (isCashIn) "Kas masuk" else "Pengeluaran kas"
                val title = if (isCashIn) "Kas masuk" else "Pengeluaran kas"
                val session = expense?.cashSessionLocalId?.let { sid ->
                    sessionsById[sid] ?: cashSessionDao.getByLocalId(sid)
                }
                val occurredAt = expense?.occurredAt ?: item.createdAt
                ResolvedQueueItem(
                    queue = item,
                    meta = ItemMeta(
                        kind = if (isCashIn) CashierSyncItemKind.CASH_IN else CashierSyncItemKind.CASH_EXPENSE,
                        title = title,
                        summary = "${note ?: fallbackLabel} · $amountText",
                        createdAtMillis = occurredAt,
                        amountText = amountText,
                    ),
                    sessionLocalId = expense?.cashSessionLocalId,
                    sessionServerId = session?.serverId ?: expense?.cashSessionServerId,
                    sessionOpenedAtMillis = session?.openedAt,
                    displayLabel = "$title · ${note ?: fallbackLabel}",
                    localDocumentNumber = expense?.expenseNumber,
                )
            }

            SyncEntityType.CUSTOMER -> {
                val name = runCatching {
                    SyncPayloads.json.decodeFromString<CreateCustomerRequestDto>(item.payloadJson).name
                }.getOrNull()?.trim()?.takeIf(String::isNotBlank) ?: "Pelanggan #${item.entityLocalId}"
                ResolvedQueueItem(
                    queue = item,
                    meta = ItemMeta(
                        kind = CashierSyncItemKind.CUSTOMER,
                        title = "Pelanggan baru",
                        summary = name,
                        createdAtMillis = item.eventAt.takeIf { it > 0 } ?: item.createdAt,
                    ),
                    sessionLocalId = null,
                    sessionServerId = null,
                    sessionOpenedAtMillis = null,
                    displayLabel = "Pelanggan baru · $name",
                )
            }
        }
    }

    private fun mapResolvedQueueItem(
        resolved: ResolvedQueueItem,
        blockingInfo: SyncBlockingInfo?,
    ): CashierSyncItemUi {
        val item = resolved.queue
        val status = when (item.status) {
            SyncStatus.PENDING -> CashierSyncItemStatus.PENDING
            SyncStatus.SYNCING -> CashierSyncItemStatus.SENDING
            SyncStatus.FAILED -> CashierSyncItemStatus.FAILED
            SyncStatus.CONFLICT -> CashierSyncItemStatus.NEEDS_CHECK
            SyncStatus.IN_REVIEW -> CashierSyncItemStatus.WAITING_OWNER
            SyncStatus.DISMISSED -> CashierSyncItemStatus.NOT_RECORDED
            SyncStatus.SYNCED -> CashierSyncItemStatus.SYNCED
        }

        val isDeferredByClock = item.status == SyncStatus.PENDING &&
            OfflineTimeConflictPolicy.isOccurredAtInvalidCode(item.lastErrorCode)
        val deferredUntilMillis = if (isDeferredByClock) {
            OfflineTimeConflictPolicy.eligibleAtMillis(resolved.meta.createdAtMillis)
        } else {
            null
        }

        val failureReason = if (item.status == SyncStatus.SYNCED && GeneralCustomerFallback.wasSentAsGeneral(item)) {
            CashierSyncErrorFormatter.SENT_AS_GENERAL_CUSTOMER
        } else {
            CashierSyncErrorFormatter.formatReason(
                syncStatus = item.status,
                lastError = item.lastError,
                lastErrorCode = item.lastErrorCode,
                deferredUntilMillis = deferredUntilMillis,
            )
        }

        return CashierSyncItemUi(
            id = "queue-${item.id}",
            kind = resolved.meta.kind,
            title = resolved.meta.title,
            summary = resolved.meta.summary,
            createdAtMillis = resolved.meta.createdAtMillis,
            status = status,
            failureReason = failureReason,
            isPendingSubmission = false,
            isConflict = item.status == SyncStatus.CONFLICT,
            isDeferredByClock = isDeferredByClock,
            blockingCount = blockingInfo?.blockingCount ?: 0,
            blockedByLabel = blockingInfo?.blockedByRootLabel,
            queueId = item.id,
            errorCode = item.lastErrorCode?.takeIf { item.status != SyncStatus.SYNCED },
            documentNumber = item.documentNumber?.takeIf(String::isNotBlank) ?: resolved.localDocumentNumber,
            amountText = resolved.meta.amountText,
            payloadJson = item.payloadJson,
        )
    }

    private fun formatShortTime(timestampMillis: Long): String {
        return Instant.ofEpochMilli(timestampMillis)
            .atZone(ZoneId.systemDefault())
            .format(SHORT_TIME_FORMATTER)
    }

    private fun mapPendingSubmissionItem(entity: PendingSubmissionEntity, ageDays: Int): CashierSyncItemUi {
        // Aplikasi yang mati di tengah kiriman meninggalkan IN_FLIGHT; setelah sehari itu jelas bukan kiriman yang sedang jalan.
        val isSending = PendingSubmissionStatus.fromRaw(entity.status) == PendingSubmissionStatus.IN_FLIGHT && ageDays == 0
        val status = if (isSending) CashierSyncItemStatus.SENDING else CashierSyncItemStatus.NEEDS_CHECK
        val intentObj = parseJsonObjectOrNull(entity.intentJson)
        val payloadObj = entity.payloadJson?.let(::parseJsonObjectOrNull)
        val debtPaymentType = DebtPaymentType.ofScope(entity.scope)
        val reversalType = ReversalType.ofScope(entity.scope)
        val reversal = UncertainReversal.from(entity.scope, entity.idempotencyKey, entity.intentJson, entity.createdAt)?.reversal

        val (kind, title, summary) = when {
            PendingSubmissionScopes.isCheckout(entity.scope) -> {
                val cmdObj = payloadObj?.get("command")?.jsonObjectOrNull()
                val cartCount = payloadObj?.get("cartItems")?.jsonArrayOrNull()?.size ?: 0
                val amount = cmdObj?.stringField("amountPaid")?.toBigDecimalOrNull()?.toRupiahText()
                val summaryText = buildList {
                    if (cartCount > 0) add("$cartCount item")
                    if (amount != null) add("Bayar $amount")
                }.joinToString(" · ").ifBlank { "Penjualan online" }
                Triple(CashierSyncItemKind.ONLINE_CHECKOUT, "Penjualan", summaryText)
            }

            PendingSubmissionScopes.isCashEntry(entity.scope) -> {
                val entry = UncertainCashEntry.from(entity.scope, entity.idempotencyKey, entity.intentJson, entity.payloadJson, entity.createdAt)
                val summaryText = entry?.let { "${it.amount.toBigDecimal().toRupiahText()} · ${it.category}" } ?: "Catatan kas shift ini"
                val kind = if (entry?.type == CashMovementType.CASH_IN) CashierSyncItemKind.CASH_IN else CashierSyncItemKind.CASH_EXPENSE
                Triple(kind, entry?.title ?: "Catatan kas", summaryText)
            }

            entity.scope == PendingSubmissionScopes.CASHIER_PAY_DEBT -> {
                val amount = intentObj?.stringField("amountInput")?.toBigDecimalOrNull()?.toRupiahText()
                val method = intentObj?.stringField("method")?.uppercase()?.takeIf(String::isNotBlank)
                val summaryText = listOfNotNull(amount, method).joinToString(" · ")
                    .ifBlank { "Pembayaran piutang" }
                Triple(CashierSyncItemKind.PAY_DEBT, "Pembayaran piutang", summaryText)
            }

            reversalType != null -> {
                val summaryText = listOfNotNull(reversal?.receiptNumber, reversal?.reason).joinToString(" · ")
                when (reversalType) {
                    ReversalType.VOID ->
                        Triple(CashierSyncItemKind.VOID_TRANSACTION, "Batalkan transaksi", summaryText.ifBlank { "Pembatalan transaksi" })
                    ReversalType.REFUND ->
                        Triple(CashierSyncItemKind.REFUND_TRANSACTION, "Refund", summaryText.ifBlank { "Refund transaksi" })
                }
            }

            // Harga beli dan nama supplier tidak pernah ditulis di sini; isinya dilihat di form Barang masuk.
            entity.scope.startsWith(PendingSubmissionScopes.PURCHASE_VOID_PREFIX) ->
                Triple(CashierSyncItemKind.PURCHASE, "Batalkan pembelian", "Pembatalan nota pembelian")

            PendingSubmissionScopes.isPurchase(entity.scope) ->
                Triple(CashierSyncItemKind.PURCHASE, "Barang masuk", "Nota barang masuk")

            PendingSubmissionScopes.isStockAdjust(entity.scope) -> {
                val productName = payloadObj?.get("stock")?.jsonObjectOrNull()?.stringField("name")?.takeIf(String::isNotBlank)
                Triple(CashierSyncItemKind.STOCK_ADJUSTMENT, "Sesuaikan stok", productName ?: "Penyesuaian stok")
            }

            debtPaymentType != null -> {
                val payment = UncertainDebtPayment.from(entity.scope, entity.idempotencyKey, entity.intentJson, entity.createdAt)?.payment
                val summaryText = payment?.let {
                    "${it.amount.toBigDecimal().toRupiahText()} · ${it.method.uppercase()} · ${it.noteIds.size} nota"
                }
                when (debtPaymentType) {
                    DebtPaymentType.RECEIVABLE ->
                        Triple(CashierSyncItemKind.RECEIVABLE_PAYMENT, "Pembayaran piutang", summaryText ?: "Pembayaran piutang pelanggan")
                    DebtPaymentType.SUPPLIER ->
                        Triple(CashierSyncItemKind.SUPPLIER_PAYMENT, "Pembayaran hutang supplier", summaryText ?: "Pembayaran hutang supplier")
                }
            }

            PendingSubmissionScopes.isReceivableCancel(entity.scope) -> {
                val sent = UncertainInstallmentCancellation.from(entity.scope, entity.idempotencyKey, entity.intentJson, entity.createdAt)?.cancellation
                val summaryText = sent?.let { "${it.partyName} · ${it.amount.toBigDecimal().toRupiahText()}" }
                Triple(CashierSyncItemKind.RECEIVABLE_PAYMENT, "Batalkan pembayaran piutang", summaryText ?: "Pembatalan pembayaran piutang")
            }

            PendingSubmissionScopes.isSupplierCancel(entity.scope) -> {
                val sent = UncertainInstallmentCancellation.from(entity.scope, entity.idempotencyKey, entity.intentJson, entity.createdAt)?.cancellation
                val summaryText = sent?.let { "${it.partyName} · ${it.amount.toBigDecimal().toRupiahText()}" }
                Triple(CashierSyncItemKind.SUPPLIER_PAYMENT, "Batalkan pembayaran hutang", summaryText ?: "Pembatalan pembayaran hutang supplier")
            }

            entity.scope.startsWith(PendingSubmissionScopes.SUPPLIER_PAYMENT_PREFIX) -> {
                val amount = intentObj?.stringField("normalizedAmount")?.toBigDecimalOrNull()?.toRupiahText()
                val method = intentObj?.stringField("method")?.uppercase()?.takeIf(String::isNotBlank)
                val reference = intentObj?.stringField("reference")?.takeIf(String::isNotBlank)
                val summaryText = listOfNotNull(amount, method, reference).joinToString(" · ")
                    .ifBlank { "Pembayaran hutang supplier" }
                Triple(CashierSyncItemKind.SUPPLIER_PAYMENT, "Pembayaran hutang supplier", summaryText)
            }

            entity.scope.startsWith("receivable-pay:") -> {
                val amount = intentObj?.stringField("normalizedAmount")?.toBigDecimalOrNull()?.toRupiahText()
                val invoiceCount = intentObj?.get("invoiceIds")?.jsonArrayOrNull()?.size ?: 0
                val summaryText = buildList {
                    if (amount != null) add(amount)
                    if (invoiceCount > 0) add("$invoiceCount nota")
                }.joinToString(" · ").ifBlank { "Pembayaran piutang pelanggan" }
                Triple(CashierSyncItemKind.RECEIVABLE_PAYMENT, "Pembayaran piutang", summaryText)
            }

            else -> {
                Triple(CashierSyncItemKind.OTHER_SUBMISSION, "Data lain", "Data menunggu dipastikan")
            }
        }

        val isCashierScope = isCashierPendingSubmissionScope(entity.scope)
        val reasonText = if (PendingSubmissionScopes.isPurchase(entity.scope)) {
            purchaseCheckHint(entity.scope)
        } else if (PendingSubmissionScopes.isStockAdjust(entity.scope)) {
            "Belum pasti tersimpan karena internet sempat terputus. Buka Produk, ketuk Stok, lalu ketuk Buka di pemberitahuan atas untuk memastikannya."
        } else if (PendingSubmissionScopes.isCheckout(entity.scope)) {
            "Belum pasti tersimpan karena internet sempat terputus. Buka Kasir, ketuk Transaksi diparkir atau Bayar, lalu ketuk Periksa lagi. Jangan jual ulang barangnya."
        } else if (PendingSubmissionScopes.isCashEntry(entity.scope)) {
            "Belum pasti tersimpan karena internet sempat terputus. Buka Kas shift, lalu ketuk Periksa lagi. Jangan catat ulang."
        } else if (debtPaymentType != null) {
            val page = if (debtPaymentType == DebtPaymentType.RECEIVABLE) "Piutang" else "Hutang supplier"
            "Belum pasti tersimpan karena internet sempat terputus. Buka $page, ketuk Buka pembayaran, lalu ketuk Periksa lagi. Jangan catat ulang."
        } else if (PendingSubmissionScopes.isReceivableCancel(entity.scope)) {
            "Belum pasti tersimpan karena internet sempat terputus. Buka Piutang, ketuk Buka pembatalan, lalu ketuk Periksa lagi."
        } else if (PendingSubmissionScopes.isSupplierCancel(entity.scope)) {
            "Belum pasti tersimpan karena internet sempat terputus. Buka Hutang supplier, ketuk Buka pembatalan, lalu ketuk Periksa lagi."
        } else if (reversalType != null) {
            val note = reversal?.receiptNumber?.let { "nota $it" } ?: "notanya"
            "Belum pasti tersimpan karena internet sempat terputus. Buka $note di Riwayat penjualan, lalu ketuk Periksa lagi."
        } else if (status == CashierSyncItemStatus.NEEDS_CHECK) {
            if (isCashierScope) {
                "Belum pasti tersimpan karena internet sempat terputus. Cek dulu di riwayat transaksi sebelum kirim ulang."
            } else {
                "Belum pasti tersimpan karena internet sempat terputus. Cek dulu di riwayat terkait sebelum kirim ulang."
            }
        } else {
            "Pengiriman sebelumnya sempat terputus. Cek dulu hasilnya sebelum kirim ulang."
        }

        return CashierSyncItemUi(
            id = "pending-${entity.ownerUserId}-${entity.scope}",
            kind = kind,
            title = title,
            summary = summary,
            createdAtMillis = entity.createdAt,
            status = status,
            failureReason = reasonText,
            isPendingSubmission = true,
            ageDays = ageDays,
        )
    }

    private fun purchaseCheckHint(scope: String): String {
        val nextStep = when {
            scope.startsWith(PendingSubmissionScopes.PURCHASE_CREATE_PREFIX) ->
                "Buka Transaksi, ketuk Barang masuk, lalu ketuk Periksa lagi."
            scope.startsWith(PendingSubmissionScopes.PURCHASE_VOID_PREFIX) ->
                "Buka nota pembeliannya di Riwayat pembelian, lalu ketuk Periksa lagi."
            else -> "Cek Riwayat pembelian dulu sebelum mencatatnya lagi."
        }
        return "Belum pasti tersimpan karena internet sempat terputus. $nextStep"
    }

    private fun parseJsonObjectOrNull(raw: String): JsonObject? {
        return runCatching { jsonParser.parseToJsonElement(raw).jsonObject }.getOrNull()
    }

    private fun kotlinx.serialization.json.JsonElement.jsonObjectOrNull(): JsonObject? {
        return runCatching { jsonObject }.getOrNull()
    }

    private fun kotlinx.serialization.json.JsonElement.jsonArrayOrNull() =
        runCatching { jsonArray }.getOrNull()

    private fun JsonObject.stringField(key: String): String? {
        return this[key]?.let { element ->
            runCatching { element.jsonPrimitive.contentOrNull }.getOrNull()
        }?.trim()
    }

    private data class ItemMeta(
        val kind: CashierSyncItemKind,
        val title: String,
        val summary: String,
        val createdAtMillis: Long,
        val amountText: String? = null,
    )

    private data class ResolvedQueueItem(
        val queue: SyncQueueEntity,
        val meta: ItemMeta,
        val sessionLocalId: Long?,
        val sessionServerId: String?,
        val sessionOpenedAtMillis: Long?,
        val displayLabel: String,
        /** Nomor yang dicetak/ditampilkan di perangkat (nota TRX offline, SHF, kode pelanggan). */
        val localDocumentNumber: String? = null,
    )

    private companion object {
        const val RECENT_SYNCED_WINDOW_MILLIS = 24 * 60 * 60 * 1000L
        const val RECENT_DISMISSED_WINDOW_MILLIS = 7 * RECENT_SYNCED_WINDOW_MILLIS
        val SHORT_TIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("id-ID"))
    }
}

private fun CashierSyncItemStatus.sortPriority(): Int = when (this) {
    CashierSyncItemStatus.FAILED -> 0
    CashierSyncItemStatus.NEEDS_CHECK -> 1
    CashierSyncItemStatus.WAITING_OWNER -> 2
    CashierSyncItemStatus.SENDING -> 3
    CashierSyncItemStatus.PENDING -> 4
    CashierSyncItemStatus.NOT_RECORDED -> 5
    CashierSyncItemStatus.SYNCED -> 6
}
