package id.dagara.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import java.math.BigDecimal

@Entity(
    tableName = "local_products",
    indices = [
        Index("serverId"),
        Index(value = ["clientGeneratedId"], unique = true),
        Index("categoryLocalId"),
        Index("unitLocalId")
    ]
)
data class LocalProductEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val serverId: String? = null,
    val clientGeneratedId: String,
    val deviceId: String? = null,
    val name: String,
    val sku: String? = null,
    val barcode: String? = null,
    val categoryLocalId: Long? = null,
    val categoryServerId: String? = null,
    val unitLocalId: Long? = null,
    val unitServerId: String? = null,
    val unitName: String? = null,
    val secondaryUnitServerId: String? = null,
    val secondaryUnitName: String? = null,
    val secondaryUnitFactor: BigDecimal? = null,
    val priceSell: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val priceBuy: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val priceRetail: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val priceContractor: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val discount: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val stock: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val minimumStock: ScaledDecimal2 = ScaledDecimal2.ZERO,
    val photoFilename: String? = null,
    val isActive: Boolean = true,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val remoteCreatedAt: String? = null,
    val remoteUpdatedAt: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    // v13 (Fase 11b-1, katalog Go /api/v1): data untuk mesin harga lokal.
    val categoryName: String? = null,
    val baseUnitSymbol: String? = null,
    val secondaryUnitSymbol: String? = null,
    /** `PERCENTAGE` | `FIXED_AMOUNT` | null. Nilai di [catalogDiscountValue]. */
    val catalogDiscountType: String? = null,
    val catalogDiscountValue: BigDecimal? = null,
    /** JSON `[{"minQty":"10.00","unitPrice":9000}]` (tier berbasis satuan dasar). */
    val priceTiersJson: String? = null,
    val photoUrl: String? = null,
    /** Timestamp `updatedAt` terakhir dari `/api/v1/inventory/stock` untuk delta sync stok. */
    val stockUpdatedAt: String? = null,
)

/** Barang tanpa catatan stok yang terjual saat offline menjadi minus; itu tetap belum tercatat, bukan habis. */
internal val LocalProductEntity.isStockKnown: Boolean get() = stockUpdatedAt != null || stock.toBigDecimal().signum() > 0
