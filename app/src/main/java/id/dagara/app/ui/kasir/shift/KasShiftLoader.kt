package id.dagara.app.ui.kasir.shift

import id.dagara.app.data.cash.ActiveShift
import id.dagara.app.data.cash.ActiveShiftFinder
import id.dagara.app.data.cash.CashEntryRecorder
import id.dagara.app.data.cash.LastShiftReader
import id.dagara.app.data.cash.ShiftActivityReader
import id.dagara.app.data.cash.ShiftCloser
import id.dagara.app.data.cash.ShiftMatcher
import id.dagara.app.data.cash.ShiftOpener
import id.dagara.app.data.cash.PhoneShift
import id.dagara.app.data.cash.isCashIn
import id.dagara.app.data.hours.ShopHours
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.database.CashSessionLocalDataSource
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.UnsentShiftData
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isMatching
import id.dagara.app.data.model.withFiguresOf
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import id.dagara.app.data.sync.OfflineSessionAgePolicy
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.submit.CheckoutConnection
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

/** Yang dipakai halaman Kas shift dari lapisan data, untuk satu kasir. */
internal class KasShiftSources(
    val cashierId: String,
    /** Shift dari versi lama bisa tersimpan dengan nama kasir, bukan id-nya. */
    val cashierName: String,
    val finder: ActiveShiftFinder,
    val opener: ShiftOpener,
    val closer: ShiftCloser,
    val matcher: ShiftMatcher?,
    val recorder: CashEntryRecorder,
    val activities: ShiftActivityReader,
    val lastShift: LastShiftReader,
    val shifts: LocalCashSessionService,
    val sessions: CashSessionLocalDataSource,
    val connection: CheckoutConnection,
    val terminalCode: suspend () -> String?,
    /** `null`: jam buka toko tidak dipakai di sini. */
    val hours: ShopHours? = null,
)

internal data class LoadedPage(val page: KasShiftPage, val isOffline: Boolean)

/** Memuat halaman Kas shift: yang ada di HP dulu, lalu angka server, lalu data yang jawabannya pernah hilang. */
internal class KasShiftLoader(private val sources: KasShiftSources) {
    /** [isQuiet]: halamannya sudah tampil, jadi angka HP tidak ditampilkan dulu sebelum angka server. */
    fun load(isQuiet: Boolean): Flow<LoadedPage> = flow {
        val onPhone = openShiftOnPhone()
        val isOffline = sources.connection.isOffline()
        if (onPhone != null && (isOffline || !isQuiet)) running(onPhone)?.let { emit(LoadedPage(it, isOffline)) }
        if (isOffline) {
            if (onPhone == null) emit(LoadedPage(closed(), isOffline = true))
            return@flow
        }
        when (val found = sources.finder.find(sources.cashierId)) {
            is ActiveShift.OnServer -> loadServerShift(found)
            is ActiveShift.OnPhone -> emit(LoadedPage(running(found.session.localId) ?: failed(), isOffline = false))
            ActiveShift.None -> {
                emit(LoadedPage(closed(), isOffline = false))
                sources.lastShift.refresh(sources.cashierId)
                emit(LoadedPage(closed(), isOffline = false))
            }
            is ActiveShift.Unknown -> {
                val isUnreachable = ServerUnavailabilityClassifier.isServerUnavailable(found.failure)
                if (isUnreachable) sources.connection.markServerUnreachable()
                val page = onPhone?.let { running(it) } ?: failed((found.failure as? RepositoryResult.Error)?.message.takeUnless { isUnreachable })
                emit(LoadedPage(page, isUnreachable))
            }
        }
    }

    private suspend fun FlowCollector<LoadedPage>.loadServerShift(found: ActiveShift.OnServer) {
        val localId = found.local?.localId ?: return emit(LoadedPage(failed(), isOffline = false))
        suspend fun show(isActivityStale: Boolean = false, hasMatchingFailed: Boolean = false) = emit(
            LoadedPage(running(localId, found.session, isActivityStale, hasMatchingFailed) ?: failed(), isOffline = false)
        )
        show()
        val isActivityLoaded = sources.activities.refresh(localId)
        if (isActivityLoaded) show()
        val isSettled = sources.matcher?.settle(localId) ?: true
        show(isActivityStale = !isActivityLoaded, hasMatchingFailed = !isSettled)
    }

    private suspend fun openShiftOnPhone(): Long? =
        (sources.shifts.openShiftOf(sources.cashierId) ?: sources.shifts.openShiftOf(sources.cashierName))?.localId

    /** [server]: shift yang baru saja diambil dari server. */
    private suspend fun running(
        localId: Long, server: CashSession? = null, isActivityStale: Boolean = false, hasMatchingFailed: Boolean = false,
    ): KasShiftPage.Running? {
        val phone = sources.shifts.readShift(localId, isServerCopyCurrent = server != null) ?: return null
        val session = named(server?.withFiguresOf(phone.session) ?: phone.session)
        return KasShiftPage.Running(
            RunningShift(
                localId = localId,
                session = session,
                activities = sources.activities.read(localId, sources.recorder.uncertain()),
                drawerLimit = session.expectedCash?.takeUnless { phone.hasPendingReviews }?.toLong(),
                unsent = phone.count { it.isUnsent && it != SyncStatus.IN_REVIEW },
                inReview = phone.count { it == SyncStatus.IN_REVIEW },
                isActivityStale = isActivityStale,
                hasMatchingFailed = hasMatchingFailed && session.isMatching,
            )
        )
    }

    /** Shift yang sudah ditutup, dengan angka terbaru yang diketahui HP. */
    suspend fun closedSession(localId: Long): CashSession? = sources.shifts.readShift(localId)?.session?.let { named(it) }

    suspend fun named(session: CashSession): CashSession = session.copy(
        userName = session.userName?.takeIf(String::isNotBlank) ?: sources.cashierName,
        terminalCode = session.terminalCode?.takeIf(String::isNotBlank) ?: sources.terminalCode(),
    )

    private suspend fun closed() = KasShiftPage.Closed(sources.lastShift.read(sources.cashierId))

    private fun failed(message: String? = null) = KasShiftPage.Failed(message ?: "Periksa internet, lalu coba lagi.")

    /** Shift yang dibuka di HP dan sudah lama belum terkirim. */
    suspend fun ageAlert(now: Long): OfflineSessionAgeAlert? {
        val mine = setOf(sources.cashierId, sources.cashierName)
        val waiting = runSuspendCatching { sources.sessions.getUnsyncedOfflineSessions() }.getOrDefault(emptyList()).filter { it.cashierUserId in mine }
        return OfflineSessionAgePolicy.evaluateUnsyncedSessions(sessions = waiting, nowMillis = now)
    }
}

private fun PhoneShift.count(matches: (SyncStatus) -> Boolean) = UnsentShiftData(
    saleCount = sales.count { matches(it.syncStatus) },
    saleTotal = sales.filter { matches(it.syncStatus) }.fold(BigDecimal.ZERO) { sum, sale -> sum + sale.total.toBigDecimal() },
    cashInCount = entries.count { matches(it.syncStatus) && it.isCashIn },
    cashOutCount = entries.count { matches(it.syncStatus) && !it.isCashIn },
)
