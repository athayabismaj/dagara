package id.dagara.app.ui.checkout

import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.model.ProductStockPage
import id.dagara.app.data.printer.label.LabelBarcode
import id.dagara.app.data.repository.RepositoryResult

/** Hasil mencari satu kode. Hanya [Found] yang boleh masuk keranjang. */
internal sealed interface BarcodeMatch {
    data class Found(val product: Product) : BarcodeMatch
    data class Inactive(val name: String) : BarcodeMatch

    /** Lebih dari satu produk aktif bisa dimaksud; kasir yang memilih. */
    data class Ambiguous(val names: List<String>) : BarcodeMatch
    data object NotFound : BarcodeMatch

    /** Server menolak atau tidak menjawab, jadi belum diketahui ada atau tidaknya. */
    data object Failed : BarcodeMatch
}

/** SKU tidak pernah memuat spasi, jadi spasi dan Enter hanya bisa berasal dari pemindai atau cara mengetiknya. */
internal fun cleanBarcode(raw: String): String = raw.filterNot { it.isWhitespace() || it.isISOControl() }

/**
 * Bentuk lain dari barcode yang sama: UPC-A 12 angka adalah EAN-13 berawalan nol, dan pemindai boleh mengirim yang mana
 * saja. `null` bila angka pemeriksanya salah, karena itu berarti kodenya bukan UPC-A.
 */
internal fun upcTwin(code: String): String? = when {
    code.length == 12 && LabelBarcode.isEan13("0$code") -> "0$code"
    code.length == 13 && code[0] == '0' && LabelBarcode.isEan13(code) -> code.drop(1)
    else -> null
}

/** Mencari produk yang SKU-nya sama persis dengan kode. Besar kecil huruf diabaikan karena server juga menganggapnya satu SKU. */
internal class BarcodeProductLookup(
    /** Cari di data HP; `null` bila datanya belum lengkap. */
    private val findLocal: suspend (code: String, twin: String?) -> List<ProductStock>? = { _, _ -> null },
    private val loadPage: suspend (page: Int, limit: Int, search: String) -> RepositoryResult<ProductStockPage>,
) {
    /** [acceptsTwin] = `false` untuk ketikan tangan: hanya SKU persis seperti yang diketik. */
    suspend fun find(code: String, loaded: List<Product>, acceptsTwin: Boolean = true): BarcodeMatch {
        val twin = if (acceptsTwin) upcTwin(code) else null
        if (twin == null) {
            loaded.filter { it.sku.equals(code, ignoreCase = true) }.singleOrNull()?.let { return BarcodeMatch.Found(it) }
        }
        // Produk baru atau yang baru diaktifkan mungkin belum sampai ke HP, jadi server ditanya bila tidak ada yang aktif.
        val local = findLocal(code, twin).orEmpty()
        val matches = if (local.any { it.isActive }) {
            local
        } else {
            searchExact(code, twin) ?: return if (local.isEmpty()) BarcodeMatch.Failed else local.toMatch()
        }
        return matches.toMatch()
    }

    private fun List<ProductStock>.toMatch(): BarcodeMatch {
        val matches = this
        val active = matches.filter { it.isActive }
        return when {
            active.size == 1 -> BarcodeMatch.Found(active.single().toCheckoutProduct())
            active.size > 1 -> BarcodeMatch.Ambiguous(active.map { it.productName })
            matches.isNotEmpty() -> BarcodeMatch.Inactive(matches.first().productName)
            else -> BarcodeMatch.NotFound
        }
    }

    /**
     * Server mencocokkan sebagian nama atau SKU dan mengurutkannya menurut nama, jadi produk yang persis sama bisa berada
     * di halaman mana pun. `null` bila salah satu halaman gagal dimuat.
     */
    private suspend fun searchExact(code: String, twin: String?): List<ProductStock>? {
        val search = if (twin != null && twin.length < code.length) twin else code
        val matches = mutableListOf<ProductStock>()
        var page = 1
        do {
            val result = (loadPage(page, PAGE_LIMIT, search) as? RepositoryResult.Success)?.data ?: return null
            matches += result.data.filter { it.sku.equals(code, ignoreCase = true) || it.sku == twin }
            val isComplete = twin == null && matches.isNotEmpty()
        } while (!isComplete && page++ < result.totalPages)
        return matches.distinctBy { it.productId }
    }

    private companion object {
        const val PAGE_LIMIT = 100
    }
}

/** Pesan untuk kasir; `null` bila produknya ditemukan. */
internal fun BarcodeMatch.problemMessage(code: String): String? = when (this) {
    is BarcodeMatch.Found -> null
    is BarcodeMatch.Inactive -> "$name nonaktif, jadi tidak bisa dijual."
    is BarcodeMatch.Ambiguous -> "Barcode \"$code\" cocok dengan ${names.joinToString(" dan ")}. Cari namanya, lalu pilih sendiri."
    BarcodeMatch.NotFound -> "Barcode \"$code\" tidak ditemukan."
    BarcodeMatch.Failed -> "Barcode \"$code\" belum bisa dicari. Periksa internet, lalu pindai lagi."
}

/** Sebab yang sama dengan [problemMessage], sependek judul dan satu keterangan notif. */
internal fun BarcodeMatch.problemNotice(code: String): Notif? = when (this) {
    is BarcodeMatch.Found -> null
    is BarcodeMatch.Inactive -> CheckoutNotices.scanProblem("Barang nonaktif", name)
    is BarcodeMatch.Ambiguous -> CheckoutNotices.scanProblem("Barcode cocok dua barang", "Cari namanya, lalu pilih")
    BarcodeMatch.NotFound -> CheckoutNotices.scanProblem("Barcode tidak ditemukan", code)
    BarcodeMatch.Failed -> CheckoutNotices.scanProblem("Barcode belum bisa dicari", "Periksa internet, pindai lagi")
}

internal fun ProductStock.toCheckoutProduct(): Product = Product(
    productId = productId,
    name = productName,
    unitPrice = priceRetail,
    sku = sku,
    barcode = sku,
    unitName = unitName,
    categoryName = categoryName,
    stockQty = quantity,
    secondaryUnitId = secondaryUnitId,
    secondaryUnitName = secondaryUnitName,
    secondaryUnitFactor = secondaryUnitFactor,
    contractorPrice = priceContractor,
    priceTiers = priceTiers,
    masterDiscount = discount,
    photoUrl = photoUrl,
    baseUnitId = baseUnitId,
    catalogDiscountType = catalogDiscountType,
    catalogDiscountValue = catalogDiscountValue,
    minStock = minStock,
    isStockKnown = isStockKnown,
)
