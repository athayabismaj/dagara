package id.dagara.app.ui.produk.daftar

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.CatalogPriceCondition
import id.dagara.app.data.model.CatalogPromoFilter
import id.dagara.app.data.model.CatalogSort
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockFilter
import id.dagara.app.data.model.ProductCatalogFacets
import id.dagara.app.data.model.ProductCatalogItem
import id.dagara.app.data.model.ProductCatalogQuery
import id.dagara.app.data.model.ProductCatalogSummary
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.transaksi.components.FilterPreviewState

/** Tab Daftar produk; masing-masing menyimpan filternya sendiri, kata cari berlaku untuk keduanya. */
internal enum class DaftarProdukTab(val key: String, val label: String) {
    SEMUA("semua", "Semua produk"),
    HARGA("harga", "Harga & margin"),
}

@Immutable
internal data class ProdukFilter(
    val status: CatalogStatusFilter = CatalogStatusFilter.ALL,
    val stock: CatalogStockFilter = CatalogStockFilter.ALL,
    val categoryId: String? = null,
    /** Dipakai supaya kategori terpilih tetap punya nama saat jumlahnya 0. */
    val categoryName: String? = null,
    val sort: CatalogSort = CatalogSort.NAME_ASC,
    val priceCondition: CatalogPriceCondition = CatalogPriceCondition.ALL,
    val promo: CatalogPromoFilter = CatalogPromoFilter.ALL,
) {
    val isDefault: Boolean get() = this == ProdukFilter()

    /** Sudah menampilkan produk perlu restok saja, jadi baris pintasan tidak perlu tampil. */
    val isRestock: Boolean get() = stock == CatalogStockFilter.RESTOCK

    fun toRestock(): ProdukFilter = copy(status = CatalogStatusFilter.ACTIVE, stock = CatalogStockFilter.RESTOCK)

    fun toQuery(search: String): ProductCatalogQuery =
        ProductCatalogQuery(
            search = search,
            categoryId = categoryId,
            status = status,
            stock = stock,
            sort = sort,
            priceCondition = priceCondition,
            promo = promo,
        )

    companion object {
        val RESTOCK = ProdukFilter().toRestock()
    }
}

internal val CatalogStatusFilter.label: String
    get() = when (this) {
        CatalogStatusFilter.ALL -> "Semua"
        CatalogStatusFilter.ACTIVE -> "Aktif"
        CatalogStatusFilter.INACTIVE -> "Nonaktif"
    }

internal val CatalogStockFilter.label: String
    get() = when (this) {
        CatalogStockFilter.ALL -> "Semua"
        CatalogStockFilter.RESTOCK -> "Perlu restok"
        CatalogStockFilter.SAFE -> "Stok aman"
    }

internal val CatalogPriceCondition.label: String
    get() = when (this) {
        CatalogPriceCondition.ALL -> "Semua"
        CatalogPriceCondition.NO_COST -> "Tanpa HPP"
        CatalogPriceCondition.LOW_MARGIN -> "Margin di bawah 10%"
    }

internal val CatalogPromoFilter.label: String
    get() = when (this) {
        CatalogPromoFilter.ALL -> "Semua"
        CatalogPromoFilter.DISCOUNT -> "Ada diskon"
        CatalogPromoFilter.TIER -> "Harga grosir"
    }

internal val CatalogSort.label: String
    get() = when (this) {
        CatalogSort.NAME_ASC -> "Nama A-Z"
        CatalogSort.NAME_DESC -> "Nama Z-A"
        CatalogSort.PRICE_DESC -> "Harga tertinggi"
        CatalogSort.PRICE_ASC -> "Harga terendah"
        CatalogSort.STOCK_RATIO_ASC -> "Stok paling tipis"
        CatalogSort.MARGIN_ASC -> "Margin terendah"
        CatalogSort.MARGIN_DESC -> "Margin tertinggi"
    }

internal val DaftarProdukTab.sorts: List<CatalogSort>
    get() = when (this) {
        DaftarProdukTab.SEMUA -> listOf(
            CatalogSort.NAME_ASC,
            CatalogSort.NAME_DESC,
            CatalogSort.PRICE_DESC,
            CatalogSort.PRICE_ASC,
            CatalogSort.STOCK_RATIO_ASC,
        )
        DaftarProdukTab.HARGA -> listOf(
            CatalogSort.NAME_ASC,
            CatalogSort.PRICE_DESC,
            CatalogSort.PRICE_ASC,
            CatalogSort.MARGIN_ASC,
            CatalogSort.MARGIN_DESC,
        )
    }

/** Pintasan tab Harga & margin ke produk yang perlu dibetulkan. */
internal data class PriceShortcut(val condition: CatalogPriceCondition, val count: Long)

/** Persiapan label massal: semua produk aktif harus termuat utuh sebelum pemilih label dibuka. */
@Immutable
internal sealed interface LabelMassalState {
    data object Closed : LabelMassalState
    data class Loading(val loaded: Int, val total: Long?) : LabelMassalState
    data class Failed(val message: String) : LabelMassalState
    data class Ready(val products: List<ProductStock>) : LabelMassalState
}

@Immutable
internal data class DaftarProdukUiState(
    val tab: DaftarProdukTab = DaftarProdukTab.SEMUA,
    val items: List<ProductCatalogItem> = emptyList(),
    /** Kata cari yang sedang berlaku pada [items], bukan huruf yang sedang diketik. */
    val appliedSearch: String = "",
    val filter: ProdukFilter = ProdukFilter(),
    val summary: ProductCatalogSummary? = null,
    val hasMore: Boolean = false,
    /** Memuat isi baru; kerangka tampil karena [items] milik filter lama. */
    val isLoading: Boolean = true,
    /** Ditarik manual; isi lama tetap tampil. */
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val error: String? = null,
    /** Isi berasal dari data tersimpan: hanya pencarian yang berlaku. */
    val isOffline: Boolean = false,
    val note: String? = null,
    val preview: FilterPreviewState = FilterPreviewState.Idle,
    val facets: ProductCatalogFacets? = null,
    val labelMassal: LabelMassalState = LabelMassalState.Closed,
    /** Naik setiap isi diganti karena filter atau pencarian; daftar digulir ke atas. */
    val contentToken: Int = 0,
) {
    /** Pintasan Perlu restok sembunyi bila 0, sudah terpasang, atau angkanya bukan dari server. */
    val restockShortcutCount: Long?
        get() = summary?.restockCount
            ?.takeIf { it > 0L && !filter.isRestock && !isOffline && tab == DaftarProdukTab.SEMUA }

    /** Produk tanpa harga beli didahulukan; sembunyi bila kondisi harga sudah disaring. */
    val priceShortcut: PriceShortcut?
        get() {
            val pricing = summary?.pricing
            if (tab != DaftarProdukTab.HARGA || pricing == null || isOffline) return null
            return when {
                filter.priceCondition != CatalogPriceCondition.ALL -> null
                pricing.noCostCount > 0L -> PriceShortcut(CatalogPriceCondition.NO_COST, pricing.noCostCount)
                pricing.lowMarginCount > 0L -> PriceShortcut(CatalogPriceCondition.LOW_MARGIN, pricing.lowMarginCount)
                else -> null
            }
        }
}
