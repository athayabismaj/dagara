package id.dagara.app.ui.produk.detail

import id.dagara.app.data.model.CatalogDiscount
import id.dagara.app.data.model.CatalogPriceChange
import id.dagara.app.data.model.CatalogPriceField
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.formatTimeDot
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import id.dagara.app.ui.produk.shared.formatProdukQty
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit

internal enum class RiwayatHargaFilter(val label: String, val fields: Set<CatalogPriceField>) {
    ALL("Semua", emptySet()),
    RETAIL("Retail", setOf(CatalogPriceField.RETAIL)),
    CONTRACTOR("Kontraktor", setOf(CatalogPriceField.CONTRACTOR)),
    TIER("Grosir", setOf(CatalogPriceField.TIER)),
    DISCOUNT("Diskon", setOf(CatalogPriceField.DISCOUNT)),
    COST("Harga beli", setOf(CatalogPriceField.COST)),
}

internal data class RiwayatHargaUiState(
    val isOpen: Boolean = false,
    val filter: RiwayatHargaFilter = RiwayatHargaFilter.ALL,
    val items: List<CatalogPriceChange> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
)

internal data class RiwayatHargaRow(
    val title: String,
    val meta: String,
    /** Hanya harga beli: peristiwa stok yang mengubahnya dan nomor dokumennya. */
    val origin: String?,
    val value: String,
    val previous: String,
)

internal fun CatalogPriceChange.toRow(unitName: String): RiwayatHargaRow {
    val time = parseLocalDateTime(changedAt)
    val moment = if (time == null) "Waktu tidak diketahui" else "${formatDateWithYear(time.toLocalDate())}, ${formatTimeDot(changedAt)}"
    val isDiscount = field == CatalogPriceField.DISCOUNT
    val hasPrevious = if (isDiscount) oldDiscount != null else (oldValue ?: 0L) > 0L
    return RiwayatHargaRow(
        title = when (field) {
            CatalogPriceField.RETAIL -> "Harga retail"
            CatalogPriceField.CONTRACTOR -> "Harga kontraktor"
            CatalogPriceField.TIER ->
                tierMinQty?.let { "Grosir mulai ${formatProdukQtyUnit(it, unitName)}" } ?: "Harga grosir"
            CatalogPriceField.DISCOUNT -> "Diskon"
            CatalogPriceField.COST -> "Harga beli"
            CatalogPriceField.UNKNOWN -> "Perubahan harga"
        },
        meta = "$moment · ${changedByName.trim().ifEmpty { "Sistem" }}",
        origin = if (field == CatalogPriceField.COST) {
            listOfNotNull(costSourceLabel(source), documentNumber).joinToString(" · ")
        } else {
            null
        },
        value = when {
            isDiscount -> newDiscount?.label() ?: "Tanpa diskon"
            (newValue ?: 0L) > 0L -> formatRupiahFull(newValue ?: 0L)
            field == CatalogPriceField.COST -> "Belum diisi"
            field == CatalogPriceField.CONTRACTOR -> "Ikut harga retail"
            newValue == null -> "Dihapus"
            else -> formatRupiahFull(0L)
        },
        previous = when {
            !hasPrevious -> "Baru diatur"
            isDiscount -> "dari ${oldDiscount?.label()}"
            else -> "dari ${formatRupiahFull(oldValue ?: 0L)}"
        },
    )
}

private fun CatalogDiscount.label(): String =
    if (type == "PERCENTAGE") "${formatProdukQty(value)}%" else formatRupiahFull(value.toLong())

/** Istilah untuk kode mutasi stok yang mengubah harga beli; kode baru dari server tidak ditampilkan mentah. */
internal fun costSourceLabel(source: String?): String = when (source) {
    "PURCHASE" -> "Barang masuk"
    "PURCHASE_VOID" -> "Pembatalan pembelian"
    "OPENING_BALANCE" -> "Saldo awal"
    "OPNAME" -> "Opname"
    "CORRECTION" -> "Koreksi stok"
    "DAMAGE" -> "Rusak atau retur"
    "COST_ADJUSTMENT" -> "Koreksi harga beli"
    "VOID" -> "Pembatalan transaksi"
    "REFUND" -> "Refund"
    "LEGACY_IMPORT" -> "Impor data lama"
    "SALE" -> "Penjualan"
    else -> "Perubahan lain"
}
