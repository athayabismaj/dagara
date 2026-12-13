package com.tbterminal.app.data.model

enum class CsvDelimiterOption(
    val queryValue: String,
    val label: String,
    val shortLabel: String,
) {
    SEMICOLON("semicolon", "Titik koma (;) — Excel Indonesia", ";"),
    COMMA("comma", "Koma (,) — Standar internasional", ","),
}

enum class ExportCsvType(
    val slug: String,
    val label: String,
    val description: String,
    val supportsDateRange: Boolean,
) {
    TRANSACTIONS(
        slug = "transactions",
        label = "Transaksi penjualan",
        description = "Ringkasan nota penjualan pada periode terpilih",
        supportsDateRange = true,
    ),
    TRANSACTION_ITEMS(
        slug = "transaction-items",
        label = "Detail item penjualan",
        description = "Rincian barang terjual, harga, dan margin per item",
        supportsDateRange = true,
    ),
    PAYMENTS(
        slug = "payments",
        label = "Pembayaran penjualan",
        description = "Riwayat pembayaran, metode bayar, dan posisi laci",
        supportsDateRange = true,
    ),
    STOCK(
        slug = "stock",
        label = "Posisi stok saat ini",
        description = "Saldo stok per produk, outlet, dan stok minimum",
        supportsDateRange = false,
    ),
    STOCK_MOVEMENTS(
        slug = "stock-movements",
        label = "Kartu & mutasi stok",
        description = "Riwayat keluar masuk stok pada periode terpilih",
        supportsDateRange = true,
    ),
    RECEIVABLES(
        slug = "receivables",
        label = "Piutang pelanggan",
        description = "Daftar tagihan piutang pelanggan dan status jatuh tempo",
        supportsDateRange = true,
    ),
    RECEIVABLE_PAYMENTS(
        slug = "receivable-payments",
        label = "Pembayaran piutang",
        description = "Riwayat pelunasan dan reversal piutang pelanggan",
        supportsDateRange = true,
    ),
    PURCHASES(
        slug = "purchases",
        label = "Pembelian barang masuk",
        description = "Daftar penerimaan barang dari supplier pada periode terpilih",
        supportsDateRange = true,
    ),
    PAYABLES(
        slug = "payables",
        label = "Hutang supplier",
        description = "Daftar tagihan hutang supplier dan status jatuh tempo",
        supportsDateRange = true,
    ),
    SUPPLIER_PAYMENTS(
        slug = "supplier-payments",
        label = "Pembayaran supplier",
        description = "Riwayat pembayaran hutang ke supplier",
        supportsDateRange = true,
    ),
    CUSTOMERS(
        slug = "customers",
        label = "Data pelanggan",
        description = "Master pelanggan, termin kredit, dan kode CUS",
        supportsDateRange = false,
    ),
    PRODUCTS(
        slug = "products",
        label = "Katalog produk",
        description = "Master produk, SKU, satuan dasar, dan harga jual",
        supportsDateRange = false,
    );

    val path: String get() = slug
}

enum class DataExportStatus {
    PENDING,
    PROCESSING,
    READY,
    FAILED,
    EXPIRED;

    val isInProgress: Boolean
        get() = this == PENDING || this == PROCESSING

    companion object {
        fun fromRaw(raw: String): DataExportStatus = when (raw.trim().uppercase()) {
            "PENDING" -> PENDING
            "PROCESSING" -> PROCESSING
            "READY" -> READY
            "FAILED" -> FAILED
            "EXPIRED" -> EXPIRED
            else -> PENDING
        }
    }
}

data class DataExportJob(
    val id: String,
    val requestedBy: String = "",
    val requestedByName: String? = null,
    val format: String = "ZIP_CSV",
    val status: DataExportStatus = DataExportStatus.PENDING,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val expiresAt: String? = null,
    val completedAt: String? = null,
    val errorMessage: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

data class DataExportPage(
    val items: List<DataExportJob>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int,
)
