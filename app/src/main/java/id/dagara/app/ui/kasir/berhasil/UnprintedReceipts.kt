package id.dagara.app.ui.kasir.berhasil

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Struk yang gagal dicetak setelah halamannya ditinggal. Ditulis menetap di halaman Kasir sampai dicetak ulang atau ditutup,
 * hanya dengan nomor notanya: tanpa nama pelanggan dan jumlah uang.
 */
class UnprintedReceipts {
    private val _items = MutableStateFlow<List<SalePrintNotice>>(emptyList())
    val items: StateFlow<List<SalePrintNotice>> = _items.asStateFlow()

    fun add(notice: SalePrintNotice) {
        _items.update { items -> items.filterNot { it.sale.orderId == notice.sale.orderId } + notice }
    }

    fun remove(orderId: String) {
        _items.update { items -> items.filterNot { it.sale.orderId == orderId } }
    }
}

/** Daftar struk yang tertinggal beserta cara mencetaknya lagi. */
internal class UnprintedReceiptsHandle(val receipts: UnprintedReceipts, val printAgain: (SalePrintNotice) -> Unit)

/** `null` di pratinjau dan test yang tidak memasang printer. */
internal val LocalUnprintedReceipts = staticCompositionLocalOf<UnprintedReceiptsHandle?> { null }
