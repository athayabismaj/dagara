package id.dagara.app.ui.produk.harga

/** Contoh dari desain, untuk preview, screenshot, dan test. */
internal fun sampleEditHargaState(): EditHargaUiState {
    val form = PriceForm(
        cost = "7400",
        retail = "9500",
        contractor = "9000",
        discountKind = DiscountKind.NONE,
        discountValue = "",
        tiers = listOf(TierInput(1, "100", "9000"), TierInput(2, "500", "8600")),
    )
    val base = PriceBase(
        updatedAt = "2026-12-22T03:32:00Z",
        name = "Bata Ringan Hebel 10cm",
        sku = "PSR-005",
        category = "Pasir & Agregat",
        unit = "pcs",
        currentPrice = 9_500,
        cost = 7_400,
        form = form,
    )
    return EditHargaUiState(base = base, form = form, isLoading = false)
}
