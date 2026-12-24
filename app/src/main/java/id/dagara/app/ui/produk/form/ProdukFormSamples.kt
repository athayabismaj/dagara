package id.dagara.app.ui.produk.form

import id.dagara.app.ui.produk.harga.sampleEditHargaState

/** Contoh dari desain, untuk preview, screenshot, dan test. */
internal fun sampleProdukBase(): ProdukBase {
    val price = requireNotNull(sampleEditHargaState().base)
    return ProdukBase(
        price = price,
        form = ProdukForm(
            name = price.name,
            sku = price.sku,
            category = FormOption("cat-pasir", price.category),
            unit = FormOption("unit-pcs", price.unit),
            hasSecondUnit = true,
            secondUnit = FormOption("unit-palet", "palet"),
            secondFactor = "500",
            price = price.form,
            minStock = "20",
        ),
        isUnitLocked = true,
    )
}

internal fun sampleEditProdukState(): ProdukFormUiState {
    val base = sampleProdukBase()
    return ProdukFormUiState(isNew = false, base = base, form = base.form)
}

/** Produk baru yang sudah lengkap diisi. */
internal fun sampleNewProdukForm() = ProdukForm(
    name = "Semen Tiga Roda 50kg",
    category = FormOption("cat-semen", "Semen"),
    unit = FormOption("unit-sak", "sak"),
    price = EMPTY_PRICES.copy(cost = "52000", retail = "60000"),
    minStock = "10",
    openingStock = "12,5",
)
