package id.dagara.app.ui.cash

import androidx.lifecycle.viewModelScope
import id.dagara.app.data.cash.FakeShiftServer
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.CheckoutPhone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

/** Satu HP kasir dengan halaman Kas shift dan Kasir yang memakai penyimpanan serta server yang sama. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ShiftPhone(private val test: TestScope) {
    private var clock = 1_800_000_000_000L
    val server = FakeShiftServer { clock }
    val kasir = CheckoutPhone(test, now = clock, shiftServer = server)
    val database get() = kasir.database
    var drawerOpened = 0
    lateinit var shift: CashReconciliationViewModel

    suspend fun open() {
        kasir.open()
        openShiftPage()
    }

    /** Halaman Kas shift dibuka; ViewModel lama sudah tidak dipakai. */
    fun openShiftPage() {
        if (::shift.isInitialized) shift.viewModelScope.cancel()
        shift = CashReconciliationViewModel(
            repository = kasir.shiftRepository,
            cashSessionLocalDataSource = kasir.sessions,
            localCashSessionService = kasir.shiftService,
            localCashExpenseService = LocalCashExpenseService(database, "device-test", { clock }),
            offlineStatusRepository = kasir.offlineStatus,
            cashierUserId = "kasir-1",
            cashierNameFallback = "Sari",
            clockMillis = { clock },
            onCashMoved = { drawerOpened++ },
            terminalReceiptSequenceManager = kasir.receipts,
            shiftSender = kasir.shiftSender,
            cashOuts = kasir.cashOuts,
        )
        test.advanceUntilIdle()
    }

    /** Aplikasi ditutup lalu dibuka lagi. */
    fun restart() {
        kasir.restart()
        openShiftPage()
    }

    fun pass(minutes: Int) {
        clock += minutes * 60_000L
        kasir.now = clock
    }

    fun openShift(cash: String) {
        shift.onOpeningCashChanged(cash)
        shift.openSession()
        test.advanceUntilIdle()
    }

    fun closeShift(counted: String, note: String = "") {
        shift.onClosingCashChanged(counted)
        shift.onClosingNotesChanged(note)
        shift.closeSession()
        test.advanceUntilIdle()
    }

    fun cashOut(amount: String, note: String = "Air galon") {
        shift.showPettyCashDialog()
        shift.onPettyCashAmountChanged(amount)
        shift.onPettyCashDescriptionChanged(note)
        shift.addPettyCash()
        test.advanceUntilIdle()
    }

    /** Kasir membuka halaman Kasir lalu menjual satu sak semen tunai, Rp 70.000. */
    fun sellCash() {
        kasir.app.refreshCashSessionOnResume()
        test.advanceUntilIdle()
        kasir.sell(PaymentMethod.TUNAI, amount = "100000")
    }

    fun reconnect() {
        server.isDown = false
        kasir.connectivity.online = true
        test.advanceUntilIdle()
    }

    fun loseConnection() {
        server.isDown = true
        kasir.connectivity.online = false
        test.advanceUntilIdle()
    }

    /** Putaran sinkron di latar sampai tidak ada lagi yang bisa dikirim. */
    suspend fun syncAll() {
        repeat(6) {
            kasir.engine!!.runOnce("kasir-1")
            pass(minutes = 61)
        }
    }

    suspend fun openLocalShifts() = database.cashSessionDao().getUnsyncedOrOpenSessions().filter { it.status == "OPEN" }

    suspend fun unsent(type: SyncEntityType? = null) =
        database.syncQueueDao().getAllNonSynced().filter { type == null || it.entityType == type }

    /** Penjualan yang langsung ke server; di sini shift penerimanya adalah yang terbuka di server. */
    val onlineSales get() = kasir.server.sales.size

    fun close() {
        shift.viewModelScope.cancel()
        kasir.close()
    }
}
