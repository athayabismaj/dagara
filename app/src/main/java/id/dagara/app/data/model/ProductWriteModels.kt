package id.dagara.app.data.model

import java.math.BigDecimal

data class SecondaryUnit(val unitId: String, val factor: BigDecimal)

/**
 * Isi produk tanpa grosir. `PUT /inventory/products/{id}` menganggap diskon, satuan kedua, dan harga kontraktor yang
 * tidak dikirim sebagai dihapus, jadi semuanya selalu diisi dari data yang ada.
 */
data class ProductContent(
    val name: String,
    /** Kosong hanya saat menambah: server memberi `PRD-…`. */
    val sku: String,
    val categoryId: String,
    val baseUnitId: String,
    val priceRetail: Long,
    /** `null` = ikut harga retail. */
    val priceContractor: Long?,
    val discount: CatalogDiscount?,
    val minStock: BigDecimal,
    val secondaryUnit: SecondaryUnit?,
)

/** Jawaban server setelah produk atau fotonya tersimpan. */
data class SavedProduct(
    val id: String,
    val sku: String,
    val name: String,
    /** Dikirim balik apa adanya sebagai `expectedUpdatedAt`. */
    val updatedAt: String,
    val photoUrl: String?,
)

/** Stok awal produk baru; [userId] dipakai mengenali catatan yang dibuat akun ini. */
data class OpeningStock(
    val productId: String,
    /** `YYYY-MM-DD` menurut zona waktu toko. */
    val date: String,
    val quantity: BigDecimal,
    val unitCost: Long,
    val note: String,
    val userId: String?,
)
