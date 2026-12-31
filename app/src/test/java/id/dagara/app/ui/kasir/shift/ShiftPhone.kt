package id.dagara.app.ui.kasir.shift

import androidx.lifecycle.viewModelScope
import id.dagara.app.data.cash.ActiveShiftFinder
import id.dagara.app.data.cash.FakeShiftServer
import id.dagara.app.data.cash.LastShiftReader
import id.dagara.app.data.cash.ShiftCloser
import id.dagara.app.data.cash.ShiftOpener
import id.dagara.app.data.hours.BusinessHoursStore
import id.dagara.app.data.hours.ShopHours
import id.dagara.app.data.hours.V1BusinessHoursRepository
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.navigation.observeUncertainInstallmentCount
import id.dagara.app.navigation.observeUncertainOrderCount
import id.dagara.app.ui.checkout.submit.CheckoutConnection
import kotlinx.coroutines.flow.MutableStateFlow
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.CheckoutPhone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

/** Satu HP kasir dengan halaman Kas shift dan Kasir yang memakai penyimpanan serta server yang sama. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ShiftPhone(private val test: TestScope, storage: TbTerminalDatabase? = null) {
    private var clock = 1_800_000_000_000L
    val server = FakeShiftServer { clock }
    val kasir = if (storage == null) {
        CheckoutPhone(test, now = clock, shiftServer = server)
    } else {
        CheckoutPhone(test, now = clock, shiftServer = server, database = storage)
    }
    val database get() = kasir.database
    val hoursStore = BusinessHoursStore(kasir.database.appSettingDao()) { clock }
    val shopHours = ShopHours({ "outlet-1" }, V1BusinessHoursRepository({ server.hoursApi }, hoursStore, Dispatchers.Main), hoursStore, { clock })
    var drawerOpened = 0
    val printed = mutableListOf<CashSession>()
    var printResult: PrinterResult = PrinterResult.Success
    val areAmountsHidden = MutableStateFlow(false)
    lateinit var shift: KasShiftViewModel
    lateinit var opener: ShiftOpener

    val state get() = shift.uiState.value
    val running get() = state.running?.session
    val isShiftOpen get() = running != null

    /** Shift yang baru ditutup dari halaman ini. */
    val closed get() = (state.sheet as? KasShiftSheet.Result)?.session

    /** Kabar buruk yang sedang dibaca kasir. */
    val problem
        get() = state.error ?: state.failure
            ?: (state.sheet as? KasShiftSheet.Entry)?.form?.problem(state.running?.drawerLimit, isHidden = false)?.takeIf(String::isNotEmpty)

    suspend fun open() {
        kasir.open()
        openShiftPage()
    }

    /** Halaman Kas shift dibuka; ViewModel lama sudah tidak dipakai. */
    fun openShiftPage(cashierId: String = "kasir-1", canOpenShift: Boolean = true) {
        if (::shift.isInitialized) shift.viewModelScope.cancel()
        val sender = kasir.shiftSender!!
        val finder = ActiveShiftFinder(kasir.shiftRepository, kasir.sessions, sender::sendOpening, { "01" }, "Sari")
        opener = ShiftOpener(
            finder, kasir.shiftService, sender::sendOpening, terminalProblem = { null },
            hoursGate = ShiftOpener.HoursGate(shopHours, kasir.onlineOpenings!!) { kasir.engine!!.runOnce(cashierId) },
            shopZone = { kasir.zone },
        )
        shift = KasShiftViewModel(
            sources = KasShiftSources(
                cashierId = cashierId,
                cashierName = "Sari",
                finder = finder,
                opener = opener,
                closer = ShiftCloser(kasir.shiftRepository, kasir.sessions, kasir.shiftService, sender::sendClosing, kasir.shiftMatcher),
                matcher = kasir.shiftMatcher,
                recorder = kasir.cashEntryRecorder!!,
                activities = kasir.shiftActivities!!,
                lastShift = LastShiftReader(database, kasir.shiftRepository, kasir.sessions),
                shifts = kasir.shiftService,
                sessions = kasir.sessions,
                connection = CheckoutConnection(kasir.offlineStatus),
                terminalCode = { "01" },
                hours = shopHours,
            ),
            signals = KasShiftSignals(
                offlineStatus = kasir.offlineStatus.status,
                queuedCount = database.syncQueueDao().observePendingCount(),
                uncertainSaleCount = database.pendingSubmissionDao().observeUncertainOrderCount(cashierId),
                uncertainInstallmentCount = database.pendingSubmissionDao().observeUncertainInstallmentCount(cashierId),
            ),
            canOpenShift = canOpenShift,
            areAmountsHidden = areAmountsHidden,
            zone = { kasir.zone },
            clockMillis = { clock },
            onCashMoved = { drawerOpened++ },
            onQueued = {},
            printSlip = { printed += it; printResult },
        )
        settle()
    }

    /** Menunggu semuanya selesai; Room mengabarkan perubahan lewat utas sendiri. */
    fun settle() = test.advanceUntilIdle()

    fun act(vararg actions: KasShiftAction) {
        actions.forEach(shift::onAction)
        settle()
    }

    /** Tidak ada halaman Kas shift yang ikut mencocokkan data. */
    fun closeShiftPage() = shift.viewModelScope.cancel()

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
        act(KasShiftAction.OpeningCash(cash), KasShiftAction.OpenShift)
        if (state.question == KasShiftQuestion.OPEN_WITHOUT_CASH) act(KasShiftAction.Answer)
    }

    /** Mengisi lembar Tutup shift; yang belum beres dibaca lalu dilewati. */
    fun fillClosing(counted: String, note: String = "Sudah dihitung ulang") {
        act(KasShiftAction.CloseShift)
        if (state.sheet is KasShiftSheet.Unfinished) act(KasShiftAction.CloseAnyway)
        act(KasShiftAction.EditClose(CloseForm(counted, note)))
    }

    fun closeShift(counted: String, note: String = "Sudah dihitung ulang") {
        fillClosing(counted, note)
        act(KasShiftAction.ConfirmClose)
    }

    /** Selama masih ada yang belum pasti, satu-satunya tombol adalah Periksa lagi. */
    fun cashOut(amount: String, note: String = "", type: CashMovementType = CashMovementType.CASH_OUT) {
        if (state.uncertain != null) return act(KasShiftAction.CheckUncertain)
        fillEntry(amount, note, type)
        act(KasShiftAction.SaveEntry)
    }

    fun fillEntry(amount: String, note: String = "", type: CashMovementType = CashMovementType.CASH_OUT) =
        act(KasShiftAction.ShowEntry, KasShiftAction.EditEntry(EntryForm().withType(type).copy(amount = amount, note = note)))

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
