package id.dagara.app.data.model

import java.math.BigDecimal
import java.time.LocalDate

/** Kondisi stok pada `GET /api/v1/inventory/stock` (`stockStatus`); `null` = tidak dikirim. */
enum class StockCondition(val apiValue: String?) {
    ALL(null),
    RESTOCK("restock"),
    LOW("low"),
    OUT("out"),
    SAFE("safe"),
}

/** Hasil opname bulan berjalan (`opnameStatus`); `null` = tidak dikirim. */
enum class StockOpnameFilter(val apiValue: String?) {
    ALL(null),
    UNCOUNTED("uncounted"),
    MATCHED("matched"),
    DIFFERENCE("difference"),
}

/** [ownerOnly] ditolak server (403) untuk KASIR karena membocorkan nilai stok. */
enum class StockSort(val apiValue: String, val ownerOnly: Boolean = false) {
    NAME_ASC("name_asc"),
    STOCK_RATIO_ASC("stock_ratio_asc"),
    STOCK_DESC("stock_desc"),
    VALUE_DESC("value_desc", ownerOnly = true),
    DIFFERENCE_DESC("difference_desc"),
    COUNT_PRIORITY("count_priority", ownerOnly = true),
}

data class StockListQuery(
    val outletId: String? = null,
    val search: String = "",
    val categoryId: String? = null,
    val status: CatalogStatusFilter = CatalogStatusFilter.ACTIVE,
    val condition: StockCondition = StockCondition.ALL,
    val opname: StockOpnameFilter = StockOpnameFilter.ALL,
    val sort: StockSort = StockSort.NAME_ASC,
)

enum class StockOpnameStatus { UNCOUNTED, MATCHED, DIFFERENCE }

/** Hasil hitung bulan berjalan; selisih dan nilainya dibekukan server saat dihitung. */
data class StockOpnameResult(
    val status: StockOpnameStatus,
    /** Tanpa batas bulan, jadi bisa terisi walau [status] belum dihitung. */
    val lastCountedAt: LocalDate? = null,
    val countedQty: BigDecimal? = null,
    val difference: BigDecimal? = null,
    /** Hanya dikirim kepada pemilik. */
    val differenceValue: Long? = null,
    val adjustmentNumber: String? = null,
)

data class StockListItem(
    val productId: String,
    val outletId: String,
    val sku: String,
    val name: String,
    val categoryName: String,
    val unitName: String,
    val minStock: BigDecimal,
    val quantity: BigDecimal,
    val isActive: Boolean,
    val status: CatalogStockStatus,
    /** Hanya dikirim kepada pemilik. */
    val stockValue: Long? = null,
    val opname: StockOpnameResult? = null,
)

data class StockOpnameSummary(
    val countedCount: Long,
    val differenceCount: Long,
    /** Keduanya positif dan hanya dikirim kepada pemilik. */
    val shortageValue: Long? = null,
    val surplusValue: Long? = null,
)

/** Agregat seluruh hasil filter, bukan hanya baris yang sudah dimuat. */
data class StockListSummary(
    val totalCount: Long,
    val restockCount: Long,
    val lowCount: Long,
    val outCount: Long,
    val stockValue: Long? = null,
    val opname: StockOpnameSummary,
)

data class StockListFacets(
    val status: Map<CatalogStatusFilter, Long>,
    val conditions: Map<StockCondition, Long>,
    val opname: Map<StockOpnameFilter, Long>,
    val categories: List<CatalogCategoryFacet>,
) {
    val categoryAll: Long get() = categories.sumOf(CatalogCategoryFacet::count)
}

data class StockListPage(
    val items: List<StockListItem>,
    val total: Long,
    val summary: StockListSummary? = null,
    val facets: StockListFacets? = null,
)

data class StockMutation(
    val id: String,
    /** Sama dengan versi stok sesudah mutasi ini. */
    val seq: Long,
    val type: String,
    val change: BigDecimal,
    val balanceAfter: BigDecimal,
    val documentNumber: String?,
    val notes: String?,
    val occurredAt: String,
    val createdByName: String?,
)

/** Jumlah seluruh mutasi pada periode yang diminta, dihitung server. */
data class StockMutationSummary(
    val inQty: BigDecimal,
    val outQty: BigDecimal,
    val netQty: BigDecimal,
    val count: Long,
)

/** Satu halaman mutasi. Posisi stok dan [reconciled] selalu keadaan sekarang, bukan mengikuti periode. */
data class StockMutationPage(
    val outletId: String,
    val sku: String,
    val productName: String,
    val categoryName: String,
    val unitName: String,
    val currentStock: BigDecimal,
    val ledgerBalance: BigDecimal,
    val reconciled: Boolean,
    val mutations: List<StockMutation>,
    val total: Long,
    val summary: StockMutationSummary?,
)

data class StockMutationQuery(
    val productId: String,
    val outletId: String? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
)
