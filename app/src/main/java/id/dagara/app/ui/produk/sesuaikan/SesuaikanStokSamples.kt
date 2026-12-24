package id.dagara.app.ui.produk.sesuaikan

import java.math.BigDecimal
import java.time.LocalDate

/** Contoh dari desain, untuk preview dan screenshot. */
internal val sampleSesuaikanStock = StockBasis(
    productId = "p-1",
    outletId = "outlet-1",
    name = "Asbes Gelombang Kecil 180x105",
    sku = "ATP-005",
    category = "Atap & Seng",
    unit = "lembar",
    quantity = "9",
    version = 12,
    avgCost = 46_000,
    lastMutation = "Penjualan −2 lembar pada 09.10",
    takenAt = "10.32",
)

internal fun sampleSesuaikanState(form: AdjustForm = AdjustForm(quantity = "7")) = SesuaikanStokUiState(
    today = LocalDate.of(2026, 12, 24),
    target = AdjustTarget("p-1", "outlet-1"),
    outletId = "outlet-1",
    stock = sampleSesuaikanStock,
    form = form,
    lastCount = LastCount.Never,
)

internal fun sampleSesuaikanChangedState() = sampleSesuaikanState().copy(
    stock = sampleSesuaikanStock.copy(quantity = "7", version = 13, takenAt = "10.41"),
    change = StockChange(
        previous = sampleSesuaikanStock,
        current = BigDecimal(7),
        lines = listOf("Penjualan −2 lembar pada 10.41"),
        hiddenCount = 0,
    ),
)

internal fun sampleSesuaikanDamageState() =
    sampleSesuaikanState(AdjustForm(type = AdjustType.DAMAGE, quantity = "2", notes = "Pecah saat diturunkan"))
