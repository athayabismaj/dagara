package id.dagara.app.data.local.database

import id.dagara.app.data.local.dao.ProductDao

/**
 * Harga beli hanya ada di HP selama pemilik yang masuk. Saat kasir masuk di HP yang sama, kolom biaya di katalog
 * dikosongkan; data produk lainnya dan kiriman yang belum terkirim tidak disentuh.
 */
class PurchasePriceGuard(
    private val productDao: ProductDao,
    private val settings: LocalAppSettingsDataSource,
) {
    suspend fun onSignedIn(canSeeCost: Boolean) {
        if (!canSeeCost) {
            if (productDao.clearPurchasePrices() > 0) settings.setPurchasePricesCleared(true)
        } else if (settings.arePurchasePricesCleared()) {
            // Sinkron stok berikutnya mengambil semua produk lagi, lengkap dengan harga belinya.
            settings.clearDeltaCursor(STOCK_RESOURCE)
            settings.setPurchasePricesCleared(false)
        }
    }

    private companion object {
        const val STOCK_RESOURCE = "stock"
    }
}
