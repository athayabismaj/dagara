package id.dagara.app.ui.produk.stok

import id.dagara.app.data.model.CatalogCategoryFacet
import id.dagara.app.data.model.CatalogStatusFilter
import id.dagara.app.data.model.CatalogStockStatus
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.StockCondition
import id.dagara.app.data.model.StockListFacets
import id.dagara.app.data.model.StockListItem
import id.dagara.app.data.model.StockListSummary
import id.dagara.app.data.model.StockOpnameFilter
import id.dagara.app.data.model.StockOpnameResult
import id.dagara.app.data.model.StockOpnameStatus
import id.dagara.app.data.model.StockOpnameSummary
import java.math.BigDecimal
import java.time.LocalDate

/** Contoh dari desain, untuk preview dan screenshot. */
internal val sampleStokToday: LocalDate = LocalDate.of(2026, 12, 19)

internal val sampleStokOutlets = listOf(
    OutletSummary("outlet-1", "PST", "Pusat"),
    OutletSummary("outlet-2", "CBT", "Cabang Timur"),
)

private val sampleItems = listOf(
    sampleStock("Acian Instan MU-301 40kg", "SMN-005", "40", "sak", "15", 3_520_000),
    sampleStock("Asbes Gelombang Kecil 180x105", "ATP-005", "9", "lembar", "20", 414_000, CatalogStockStatus.LOW),
    sampleStock("Baja Ringan Kanal C75 0.75mm 6m", "BSI-004", "174", "batang", "25", 14_790_000, counted = "174", difference = "0", day = 18),
    sampleStock("Balok Meranti 6x12 4m", "KYU-005", "0", "batang", "15", 0, CatalogStockStatus.OUT),
    sampleStock("Bata Ringan Hebel 10cm", "PSR-005", "1883", "pcs", "100", 13_934_200),
    sampleStock("Batu Belah Pondasi", "PSR-004", "8.5", "m³", "4", 1_955_000, counted = "8.5", difference = "0", day = 13),
    sampleStock("Batu Split Cor 1/2", "PSR-003", "8", "m³", "5", 2_120_000, counted = "7", difference = "-1", day = 12),
    sampleStock("Besi Beton Ulir 10mm SNI 12m", "BSI-002", "213", "batang", "50", 16_188_000, counted = "215", difference = "2", day = 16),
)

private val sampleSummary = StockListSummary(
    totalCount = 57,
    restockCount = 7,
    lowCount = 6,
    outCount = 1,
    stockValue = 283_120_000,
    opname = StockOpnameSummary(countedCount = 45, differenceCount = 21, shortageValue = 1_430_000, surplusValue = 0),
)

internal fun sampleKartuStokState() = StokUiState(
    tab = StokTab.KARTU,
    canSeeValue = true,
    shownOutletId = "outlet-1",
    items = sampleItems,
    summary = sampleSummary,
    hasMore = true,
    isLoading = false,
)

internal fun sampleOpnameState() = sampleKartuStokState().copy(tab = StokTab.OPNAME)

internal fun sampleStokFacets() = StockListFacets(
    status = mapOf(CatalogStatusFilter.ALL to 60, CatalogStatusFilter.ACTIVE to 57, CatalogStatusFilter.INACTIVE to 3),
    conditions = mapOf(
        StockCondition.ALL to 57, StockCondition.RESTOCK to 7, StockCondition.LOW to 6,
        StockCondition.OUT to 1, StockCondition.SAFE to 50,
    ),
    opname = mapOf(
        StockOpnameFilter.ALL to 57, StockOpnameFilter.UNCOUNTED to 12,
        StockOpnameFilter.MATCHED to 24, StockOpnameFilter.DIFFERENCE to 21,
    ),
    categories = listOf("Alat Tukang", "Atap & Seng", "Besi & Baja", "Cat & Pelapis", "Kayu & Triplek", "Semen & Perekat")
        .mapIndexed { index, name -> CatalogCategoryFacet("k$index", name, 10) },
)

private fun sampleStock(
    name: String,
    sku: String,
    quantity: String,
    unit: String,
    minStock: String,
    value: Long,
    status: CatalogStockStatus = CatalogStockStatus.SAFE,
    counted: String? = null,
    difference: String? = null,
    day: Int = 1,
) = StockListItem(
    productId = sku,
    outletId = "outlet-1",
    sku = sku,
    name = name,
    categoryName = "Semen & Perekat",
    unitName = unit,
    minStock = BigDecimal(minStock),
    quantity = BigDecimal(quantity),
    isActive = true,
    status = status,
    stockValue = value,
    opname = StockOpnameResult(
        status = when {
            difference == null -> StockOpnameStatus.UNCOUNTED
            BigDecimal(difference).signum() == 0 -> StockOpnameStatus.MATCHED
            else -> StockOpnameStatus.DIFFERENCE
        },
        lastCountedAt = LocalDate.of(2026, 12, day).takeIf { counted != null },
        countedQty = counted?.let(::BigDecimal),
        difference = difference?.let(::BigDecimal),
    ),
)
