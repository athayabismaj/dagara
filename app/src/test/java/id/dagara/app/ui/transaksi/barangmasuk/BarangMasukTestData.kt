package id.dagara.app.ui.transaksi.barangmasuk

import java.time.LocalDate

internal val TODAY: LocalDate = LocalDate.of(2026, 12, 24)

internal fun formProduct(
    id: String = "p-1",
    name: String = "Triplek 9 mm",
    stock: String? = "9",
    cost: Long? = 46_000,
    selling: Long = 60_000,
    factor: String? = null,
) = FormProduct(
    id = id,
    name = name,
    sku = "SKU-$id",
    category = "Kayu",
    baseUnitId = "u-dasar",
    baseUnit = if (factor == null) "lembar" else "pcs",
    secondUnitId = factor?.let { "u-dus" },
    secondUnit = factor?.let { "dus" },
    secondFactor = factor,
    stock = stock,
    stockOutletId = "outlet-1",
    averageCost = cost,
    sellingPrice = selling,
)

internal val SUPPLIER = FormSupplier("sup-1", "PT Sumber Makmur", termDays = 14)

internal fun filledForm(
    quantity: String = "10",
    price: String = "46500",
    product: FormProduct = formProduct(),
    unit: BuyUnit = BuyUnit.BASE,
) = BarangMasukForm(
    date = TODAY.toString(),
    items = listOf(ItemInput(1, product, unit, quantity, price)),
    supplier = SUPPLIER,
    outletId = "outlet-1",
)
