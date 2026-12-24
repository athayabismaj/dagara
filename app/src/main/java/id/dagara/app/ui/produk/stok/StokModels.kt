package id.dagara.app.ui.produk.stok

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockListFacets
import id.dagara.app.data.model.StockListItem
import id.dagara.app.data.model.StockListQuery
import id.dagara.app.data.model.StockListSummary
import id.dagara.app.data.model.StockOpnameFilter
import id.dagara.app.data.model.StockOpnameStatus
import id.dagara.app.data.model.StockSort
import id.dagara.app.ui.keuangan.shared.formatDateShort
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.produk.shared.RowStatus
import id.dagara.app.ui.produk.shared.RowTone
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import id.dagara.app.ui.produk.shared.formatRupiahRingkas
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import id.dagara.app.ui.transaksi.formatCountId
import java.time.LocalDate

/** Tab halaman Stok; masing-masing menyimpan filternya sendiri, kata cari dan outlet berlaku untuk keduanya. */
internal enum class StokTab(val key: String, val label: String) {
    KARTU("kartu", "Kartu stok"),
    OPNAME("opname", "Opname"),
}

@Immutable
internal data class StokFilter(
    val status: CatalogStatusFilter = CatalogStatusFilter.ACTIVE,
    val condition: StockCondition = StockCondition.ALL,
    val opname: StockOpnameFilter = StockOpnameFilter.ALL,
    val categoryId: String? = null,
    /** Dipakai supaya kategori terpilih tetap punya nama saat jumlahnya 0. */
    val categoryName: String? = null,
    val sort: StockSort = StockSort.NAME_ASC,
) {
    val isDefault: Boolean get() = this == StokFilter()

    /** Ada saringan yang mengubah angka ringkasan; urutan tidak dihitung. */
    val narrowsResult: Boolean get() = copy(sort = StockSort.NAME_ASC) != StokFilter()

    fun toRestock() = copy(status = CatalogStatusFilter.ACTIVE, condition = StockCondition.RESTOCK)

    fun toQuery(search: String, outletId: String?) = StockListQuery(
        outletId = outletId,
        search = search,
        categoryId = categoryId,
        status = status,
        condition = condition,
        opname = opname,
        sort = sort,
    )
}

/** Urutan yang boleh diminta; urutan khusus pemilik ditolak server untuk peran lain. */
internal fun StokTab.sorts(canSeeValue: Boolean): List<StockSort> = when (this) {
    StokTab.KARTU -> listOf(StockSort.NAME_ASC, StockSort.STOCK_RATIO_ASC, StockSort.STOCK_DESC, StockSort.VALUE_DESC)
    StokTab.OPNAME -> listOf(
        StockSort.NAME_ASC,
        StockSort.DIFFERENCE_DESC,
        StockSort.STOCK_RATIO_ASC,
        StockSort.COUNT_PRIORITY,
    )
}.filter { canSeeValue || !it.ownerOnly }

internal val StockSort.label: String
    get() = when (this) {
        StockSort.NAME_ASC -> "Nama A-Z"
        StockSort.STOCK_RATIO_ASC -> "Stok paling tipis"
        StockSort.STOCK_DESC -> "Stok tertinggi"
        StockSort.VALUE_DESC -> "Nilai tertinggi"
        StockSort.DIFFERENCE_DESC -> "Selisih terbesar"
        StockSort.COUNT_PRIORITY -> "Prioritas hitung"
    }

internal val StockCondition.label: String
    get() = when (this) {
        StockCondition.ALL -> "Semua"
        StockCondition.RESTOCK -> "Perlu restok"
        StockCondition.LOW -> "Menipis"
        StockCondition.OUT -> "Habis"
        StockCondition.SAFE -> "Aman"
    }

internal val StockOpnameFilter.label: String
    get() = when (this) {
        StockOpnameFilter.ALL -> "Semua"
        StockOpnameFilter.UNCOUNTED -> "Belum dihitung"
        StockOpnameFilter.MATCHED -> "Sesuai"
        StockOpnameFilter.DIFFERENCE -> "Ada selisih"
    }

@Immutable
internal data class StokUiState(
    val tab: StokTab = StokTab.KARTU,
    /** Pemilik: nilai stok, nilai selisih, dan urutan menurut nilai boleh diminta dan ditampilkan. */
    val canSeeValue: Boolean = false,
    /** Outlet yang dipilih pengguna; `null` = bawaan server. */
    val outletId: String? = null,
    /** Outlet asal baris yang sedang tampil, menurut server. */
    val shownOutletId: String? = null,
    val items: List<StockListItem> = emptyList(),
    val appliedSearch: String = "",
    val filter: StokFilter = StokFilter(),
    val summary: StockListSummary? = null,
    val hasMore: Boolean = false,
    /** Memuat isi baru; kerangka tampil karena [items] milik filter lama. */
    val isLoading: Boolean = true,
    /** Ditarik manual; isi lama tetap tampil. */
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val error: String? = null,
    /** Umur data saat tidak tersambung. */
    val note: String? = null,
    val preview: FilterPreviewState = FilterPreviewState.Idle,
    val facets: StockListFacets? = null,
    /** Naik setiap isi diganti karena filter, pencarian, atau outlet; daftar digulir ke atas. */
    val contentToken: Int = 0,
    /** Tab Opname: barang yang kodenya baru dipindai; formnya langsung dibuka. */
    val scanned: StockListItem? = null,
) {
    val effectiveOutletId: String? get() = outletId ?: shownOutletId
}

/** Angka di atas daftar beserta pintasannya. */
internal data class StokSummaryText(
    val title: String,
    val caption: String,
    val value: String,
    val unit: String?,
    val note: String,
    val shortcut: StokShortcut? = null,
)

internal data class StokShortcut(val title: String, val description: String, val count: Long)

internal fun stokSummary(state: StokUiState): StokSummaryText? {
    val summary = state.summary ?: return null
    return when (state.tab) {
        StokTab.KARTU -> stockValueSummary(state, summary)
        StokTab.OPNAME -> opnameSummary(state, summary)
    }
}

private fun stockValueSummary(state: StokUiState, summary: StockListSummary): StokSummaryText {
    val products = scopeLabel(state, summary.totalCount)
    val shortcut = StokShortcut(
        title = "Perlu restok",
        description = "${formatCountId(summary.lowCount)} menipis · ${formatCountId(summary.outCount)} habis",
        count = summary.restockCount,
    ).takeIf { summary.restockCount > 0L && state.filter.condition == StockCondition.ALL }
    val value = summary.stockValue?.takeIf { state.canSeeValue }
    return if (value == null) {
        StokSummaryText(
            title = "Jumlah produk",
            caption = scopeCaption(state) ?: "Sisa stok per produk",
            value = formatCountId(summary.totalCount),
            unit = "produk",
            note = products,
            shortcut = shortcut,
        )
    } else {
        StokSummaryText(
            title = "Nilai stok",
            caption = scopeCaption(state)?.let { "$it, dari harga beli" } ?: "Dihitung dari harga beli",
            value = formatRupiahRingkas(value),
            unit = null,
            note = products,
            shortcut = shortcut,
        )
    }
}

private fun opnameSummary(state: StokUiState, summary: StockListSummary): StokSummaryText {
    val opname = summary.opname
    return StokSummaryText(
        title = "Opname bulan ini",
        caption = scopeCaption(state) ?: "Dari ${scopeLabel(state, summary.totalCount)}",
        value = formatCountId(opname.countedCount),
        unit = "dari ${formatCountId(summary.totalCount)}",
        note = "sudah dihitung",
        shortcut = StokShortcut("Ada selisih", differenceDescription(state, summary), opname.differenceCount)
            .takeIf { opname.differenceCount > 0L && state.filter.opname == StockOpnameFilter.ALL },
    )
}

private fun differenceDescription(state: StokUiState, summary: StockListSummary): String {
    val shortage = summary.opname.shortageValue?.takeIf { state.canSeeValue && it > 0L }
    val surplus = summary.opname.surplusValue?.takeIf { state.canSeeValue && it > 0L }
    return when {
        shortage != null && surplus != null ->
            "Kurang ${formatRupiahRingkas(shortage)} · lebih ${formatRupiahRingkas(surplus)}"
        shortage != null -> "Kurang senilai ${formatRupiahRingkas(shortage)}"
        surplus != null -> "Lebih senilai ${formatRupiahRingkas(surplus)}"
        else -> "Hasil hitung berbeda dari stok sistem"
    }
}

/** Angka ringkasan mengikuti pencarian dan filter; tulisannya harus mengatakan itu. */
private fun scopeCaption(state: StokUiState): String? = when {
    state.appliedSearch.isNotEmpty() -> "Hasil pencarian"
    state.filter.narrowsResult -> "Hasil filter"
    else -> null
}

private fun scopeLabel(state: StokUiState, count: Long): String {
    val kind = when (state.filter.status) {
        CatalogStatusFilter.ALL -> "produk"
        CatalogStatusFilter.ACTIVE -> "produk aktif"
        CatalogStatusFilter.INACTIVE -> "produk nonaktif"
    }
    return "${formatCountId(count)} $kind"
}

internal fun stokCaption(item: StockListItem, tab: StokTab, canSeeValue: Boolean, today: LocalDate): String = when (tab) {
    StokTab.KARTU -> listOfNotNull(
        "Minimum ${formatProdukQtyUnit(item.minStock, item.unitName)}",
        item.stockValue?.takeIf { canSeeValue }?.let { "nilai ${formatRupiahRingkas(it)}" },
    ).joinToString(" · ")
    StokTab.OPNAME -> opnameCaption(item, today)
}

private fun opnameCaption(item: StockListItem, today: LocalDate): String {
    val opname = item.opname
    val date = opname?.lastCountedAt?.let { if (it.year == today.year) formatDateShort(it) else formatDateWithYear(it) }
    val counted = opname?.countedQty
    return when {
        date == null -> listOf(item.sku, "belum pernah dihitung").filter(String::isNotBlank).joinToString(" · ")
        opname.status == StockOpnameStatus.UNCOUNTED || counted == null -> "Terakhir dihitung $date"
        else -> "Fisik ${formatProdukQtyUnit(counted, item.unitName)} · dihitung $date"
    }
}

internal fun stokStatus(item: StockListItem, tab: StokTab): RowStatus = when (tab) {
    StokTab.KARTU -> if (!item.isActive) RowStatus("Nonaktif") else stockStatusLabel(item.status)
    StokTab.OPNAME -> opnameStatus(item)
}

internal fun stockStatusLabel(status: CatalogStockStatus): RowStatus = when (status) {
    CatalogStockStatus.OUT -> RowStatus("Habis", RowTone.DANGER)
    CatalogStockStatus.LOW -> RowStatus("Menipis", RowTone.WARNING)
    CatalogStockStatus.SAFE -> RowStatus("Aman")
}

/** Selisih dari server (dibekukan saat dihitung), bukan hitungan dari stok sekarang. */
private fun opnameStatus(item: StockListItem): RowStatus {
    val opname = item.opname
    val difference = opname?.difference
    return when {
        opname == null || opname.status == StockOpnameStatus.UNCOUNTED -> RowStatus("Belum dihitung")
        opname.status == StockOpnameStatus.MATCHED || difference == null || difference.signum() == 0 -> RowStatus("Sesuai")
        difference.signum() > 0 -> RowStatus("Lebih ${formatProdukQtyUnit(difference, item.unitName)}", RowTone.WARNING)
        else -> RowStatus("Kurang ${formatProdukQtyUnit(difference.abs(), item.unitName)}", RowTone.DANGER)
    }
}
