package id.dagara.app.data.model

import java.math.BigDecimal
import java.time.LocalDate

/** Posisi stok satu produk di satu outlet. [version] naik satu pada setiap mutasi, termasuk penjualan. */
data class StockPosition(
    val productId: String,
    val outletId: String,
    val sku: String,
    val name: String,
    val categoryName: String,
    val unitName: String,
    val quantity: BigDecimal,
    val version: Long,
    /** Hanya dikirim kepada yang berhak; 0 = belum diisi. */
    val avgCost: Long?,
    /** Mutasi terbaru lebih dulu, tidak harus semuanya. */
    val mutations: List<StockMutation>,
    val mutationCount: Long,
)

/** Isi penyesuaian yang dikirim. Server selalu menerima **stok akhir** ([quantity]), juga untuk barang rusak. */
data class StockAdjustmentCommand(
    val productId: String,
    val outletId: String,
    val type: String,
    val quantity: BigDecimal,
    /** Versi stok yang dilihat pengguna; `null` hanya untuk saldo awal. */
    val expectedVersion: Long?,
    val unitCost: Long?,
    val notes: String,
    /** Hanya untuk saldo awal. */
    val date: LocalDate?,
) {
    companion object {
        const val OPENING_BALANCE = "OPENING_BALANCE"
    }
}

/** Satu penyesuaian yang sudah tercatat di server. */
data class StockAdjustmentRecord(
    val number: String,
    val type: String,
    val quantityAfter: BigDecimal,
    /** `null` pada saldo awal dan impor. */
    val expectedVersion: Long?,
    val unitCost: Long?,
    val occurredOn: LocalDate?,
    val createdBy: String,
)

data class StockAdjustmentRecordPage(val records: List<StockAdjustmentRecord>, val hasMore: Boolean)
