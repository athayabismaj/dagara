package id.dagara.app.ui.kasir.berhasil

import android.content.Context
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.printer.PrintedReceiptLog
import id.dagara.app.data.printer.PrinterConnection
import id.dagara.app.data.printer.PrinterConnectionType
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterOpenResult
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ReceiptEscPosFormatter
import id.dagara.app.data.printer.ReceiptPrinter
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.CompletedSale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

sealed interface PrintStatus {
    data object Idle : PrintStatus

    /** Setelan cetaknya sedang dibaca, tepat setelah pembayaran. */
    data object Checking : PrintStatus
    data object Printing : PrintStatus

    /** Terkirim ke printer. Kebanyakan printer tidak melaporkan kertas habis. */
    data object Printed : PrintStatus
    data object NotConfigured : PrintStatus

    /** Isi notanya belum bisa dimuat, jadi belum ada yang dikirim ke printer. */
    data object ReceiptMissing : PrintStatus
    data class Failed(val reason: PrinterErrorReason, val mayHavePrinted: Boolean = false) : PrintStatus

    val isBusy: Boolean get() = this == Checking || this == Printing
    val isFailure: Boolean get() = this is Failed || this == NotConfigured || this == ReceiptMissing
}

/** Cetakan satu penjualan. */
data class SalePrint(
    val status: PrintStatus = PrintStatus.Idle,
    /** Struknya mungkin sudah pernah keluar, juga sebelum aplikasi dibuka ulang. */
    val wasSent: Boolean = false,
    val drawerProblem: PrinterErrorReason? = null,
    /** Harus dibuka dari layar lewat jendela cetak Android. */
    val androidPrint: AndroidPrint? = null,
    /** Kasir sudah memulai transaksi baru, jadi kegagalannya dikabarkan di luar lembar berhasil. */
    val isLeft: Boolean = false,
    /** Kabar penjualannya sudah diterima; kabar kedua untuk pesanan yang sama diabaikan. */
    val isSold: Boolean = false,
    /** Belum sampai gilirannya: printer masih mencetak label. */
    val isWaitingForLabels: Boolean = false,
)

data class AndroidPrint(val detail: CashTransactionDetail, val isReprint: Boolean)

/** Kegagalan yang tidak lagi punya lembar untuk menampilkannya. */
data class SalePrintNotice(val sale: CompletedSale, val print: SalePrint)

/** Yang dibutuhkan lembar "Pembayaran berhasil" dari pencetak. */
interface SalePrints {
    val prints: StateFlow<Map<String, SalePrint>>
    fun watch(sale: CompletedSale)
    fun print(sale: CompletedSale, detail: CashTransactionDetail)
    fun onAndroidPrintOpened(orderId: String)
}

/**
 * Laci dan struk setelah pembayaran. Hidup selama aplikasi dan baru bekerja setelah penjualannya pasti tersimpan, jadi printer
 * yang macet tidak pernah menahan penjualan atau Transaksi baru.
 *
 * Yang otomatis terjadi paling banyak sekali per penjualan, juga setelah Periksa lagi atau aplikasi dibuka ulang. Tidak ada
 * yang dikirim ulang sendiri: setelah gagal, kasir yang memutuskan.
 */
class SalePrinter(
    private val context: Context,
    private val manager: ThermalPrinterManager,
    private val receipts: ReceiptPrinter,
    private val log: PrintedReceiptLog,
    private val scope: CoroutineScope,
    private val loadTimeout: Duration = 20.seconds,
    private val loadReceipt: suspend (receiptId: String) -> CashTransactionDetail?,
) : SalePrints {
    private val state = MutableStateFlow<Map<String, SalePrint>>(emptyMap())
    override val prints: StateFlow<Map<String, SalePrint>> = state.asStateFlow()

    private val leftBehind = Channel<SalePrintNotice>(Channel.BUFFERED)
    val notices: Flow<SalePrintNotice> = leftBehind.receiveAsFlow()

    /** Penjualan pasti tersimpan. [isActive]: pesanan di keranjang; yang diparkir tidak dicetak karena kasir melayani orang lain. */
    fun onSold(sale: CompletedSale, isActive: Boolean) {
        val before = state.getAndUpdate { prints ->
            val print = prints[sale.orderId] ?: SalePrint(isLeft = !isActive)
            val status = if (print.status.isBusy) print.status else PrintStatus.Checking
            if (print.isSold) prints else prints.with(sale.orderId, print.copy(status = status, isSold = true))
        }[sale.orderId]
        if (before?.isSold == true) return
        // Lembarnya bisa tampil sesaat sebelum kabar ini, dan kasir mungkin sudah menekan Cetak struk.
        val isAlreadyPrinting = before?.status?.isBusy == true
        scope.launch {
            val preferences = runSuspendCatching { manager.getPrinterPreferences() }.getOrNull()
            val isThermal = preferences != null && preferences.printerConnectionType != PrinterConnectionType.SYSTEM.name
            val opensDrawer = isThermal && preferences.usesCashDrawer && sale.hasCash
            val prints = isThermal && preferences.autoPrintReceipt && isActive && !isAlreadyPrinting && sale.receiptId != null
            if ((opensDrawer || prints) && log.claim(sale.orderId)) {
                automatic(sale, opensDrawer, prints)
            } else {
                finish(sale, status = null)
            }
        }
    }

    /** Membaca apakah struk ini pernah dicetak sebelum aplikasi dibuka ulang. */
    override fun watch(sale: CompletedSale) {
        scope.launch {
            if (!log.wasSent(sale.receiptNumber)) return@launch
            state.update { prints -> prints.with(sale.orderId, (prints[sale.orderId] ?: SalePrint()).copy(wasSent = true)) }
        }
    }

    /** Ditekan kasir. Ketukan kedua selama masih mencetak diabaikan. */
    override fun print(sale: CompletedSale, detail: CashTransactionDetail) {
        if (begin(sale)) scope.launch { manual(sale, detail) }
    }

    /** "Cetak ulang" dari pesan, saat lembarnya sudah ditutup. */
    fun printAgain(sale: CompletedSale) {
        if (!begin(sale)) return
        scope.launch {
            when (val detail = load(sale)) {
                null -> finish(sale, PrintStatus.ReceiptMissing)
                else -> manual(sale, detail)
            }
        }
    }

    override fun onAndroidPrintOpened(orderId: String) = state.update { prints ->
        prints[orderId]?.let { prints.with(orderId, it.copy(androidPrint = null)) } ?: prints
    }

    /** Lembar berhasil ditutup. */
    fun onLeft(orderId: String) = state.update { prints ->
        prints[orderId]?.let { prints.with(orderId, it.copy(isLeft = true, drawerProblem = null)) } ?: prints
    }

    /** Hasil yang belum selesai milik akun yang keluar tidak dikabarkan ke akun berikutnya. */
    fun onSignedOut() {
        state.value = emptyMap()
    }

    private fun begin(sale: CompletedSale): Boolean {
        while (true) {
            val current = state.value
            val print = current[sale.orderId] ?: SalePrint()
            if (print.status.isBusy) return false
            if (state.compareAndSet(current, current.with(sale.orderId, print.copy(status = PrintStatus.Printing)))) return true
        }
    }

    private suspend fun manual(sale: CompletedSale, detail: CashTransactionDetail) {
        val result = runSuspendCatching { whileWaiting(sale) { receipts.print(detail) } }.getOrElse { PrinterResult.Error("", PrinterErrorReason.OTHER) }
        if (result is PrinterResult.Error && result.reason == PrinterErrorReason.SYSTEM_ONLY) {
            val androidPrint = AndroidPrint(detail, receipts.isReprint(detail))
            finish(sale, PrintStatus.Idle) { copy(androidPrint = androidPrint) }
        } else {
            finish(sale, result.toStatus())
        }
    }

    /** Laci dulu, lalu struk di sambungan yang sama: kasir langsung bisa mengambil kembalian selagi notanya dimuat. */
    private suspend fun automatic(sale: CompletedSale, opensDrawer: Boolean, prints: Boolean) = coroutineScope {
        if (prints) change(sale) { copy(status = PrintStatus.Printing) }
        val receipt = if (prints) async { load(sale) } else null
        when (val opened = whileWaiting(sale) { manager.openConfiguredPrinter(context) }) {
            is PrinterOpenResult.Failed -> {
                receipt?.cancel()
                val reason = opened.error.reason
                finish(sale, if (prints) opened.error.toStatus() else null) { copy(drawerProblem = reason.takeIf { opensDrawer }) }
            }
            is PrinterOpenResult.Opened -> {
                val connection = opened.connection
                try {
                    val drawer = if (opensDrawer) connection.write(ReceiptEscPosFormatter.buildCashDrawerPulse()) else PrinterResult.Success
                    val status = when {
                        receipt == null -> null
                        // Sambungannya putus sebelum struk dikirim, jadi kertasnya pasti belum keluar.
                        drawer is PrinterResult.Error -> PrintStatus.Failed(drawer.reason)
                        else -> receipt.await()?.let { printTo(connection, it) } ?: PrintStatus.ReceiptMissing
                    }
                    finish(sale, status) { copy(drawerProblem = (drawer as? PrinterResult.Error)?.reason) }
                } finally {
                    receipt?.cancel()
                    withContext(NonCancellable) { connection.close() }
                }
            }
        }
    }

    /** Selama [work] menunggu giliran di belakang label, kasir diberi tahu supaya tidak mengira cetaknya gagal. */
    private suspend fun <T> whileWaiting(sale: CompletedSale, work: suspend () -> T): T = coroutineScope {
        val watching = launch { manager.isPrintingLabels.collect { change(sale) { copy(isWaitingForLabels = it) } } }
        try {
            work()
        } finally {
            withContext(NonCancellable) { watching.cancelAndJoin() }
            change(sale) { copy(isWaitingForLabels = false) }
        }
    }

    private suspend fun printTo(connection: PrinterConnection, detail: CashTransactionDetail): PrintStatus =
        runSuspendCatching { receipts.printTo(connection, detail) }
            .getOrElse { PrinterResult.Error("", PrinterErrorReason.OTHER) }
            .toStatus()

    private suspend fun load(sale: CompletedSale): CashTransactionDetail? = sale.receiptId?.let { id ->
        withTimeoutOrNull(loadTimeout) { runSuspendCatching { loadReceipt(id) }.getOrNull() }
    }

    private fun change(sale: CompletedSale, change: SalePrint.() -> SalePrint) =
        state.update { prints -> prints[sale.orderId]?.let { prints.with(sale.orderId, it.change()) } ?: prints }

    /** [status] kosong: tidak ada struk yang dicetak di langkah ini. */
    private fun finish(sale: CompletedSale, status: PrintStatus?, change: SalePrint.() -> SalePrint = { this }) {
        val print = state.updateAndGet { prints ->
            val current = prints[sale.orderId] ?: return@updateAndGet prints
            val mayBeOnPaper = status == PrintStatus.Printed || (status as? PrintStatus.Failed)?.mayHavePrinted == true
            val settled = status ?: current.status.takeUnless { it == PrintStatus.Checking } ?: PrintStatus.Idle
            prints.with(sale.orderId, current.copy(status = settled, wasSent = current.wasSent || mayBeOnPaper).change())
        }[sale.orderId] ?: return
        if (print.isLeft && ((status != null && status.isFailure) || print.drawerProblem != null)) {
            leftBehind.trySend(SalePrintNotice(sale, print))
            change(sale) { copy(drawerProblem = null) }
        }
    }

    private fun PrinterResult.toStatus(): PrintStatus = when (this) {
        PrinterResult.Success -> PrintStatus.Printed
        is PrinterResult.Error ->
            if (reason == PrinterErrorReason.NOT_CONFIGURED) PrintStatus.NotConfigured else PrintStatus.Failed(reason, mayHavePrinted)
    }

    /** Hanya beberapa penjualan terakhir yang masih bisa punya hasil cetak yang ditunggu. */
    private fun Map<String, SalePrint>.with(orderId: String, print: SalePrint): Map<String, SalePrint> {
        val next = this + (orderId to print)
        return if (next.size <= MAX_KEPT) next else next.entries.drop(next.size - MAX_KEPT).associate { it.toPair() }
    }

    private companion object {
        const val MAX_KEPT = 12
    }
}
