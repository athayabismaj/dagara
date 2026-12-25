package id.dagara.app.ui.kasir.jual

import androidx.compose.runtime.Immutable
import id.dagara.app.data.repository.PosCatalogSort
import id.dagara.app.ui.checkout.Product
import java.math.BigDecimal

/** Semua yang bisa dilakukan dari layar Kasir. */
@Immutable
internal data class KasirJualActions(
    val onMenuClick: () -> Unit = {},
    val onPrinterClick: () -> Unit = {},
    val onSearchOpenChange: (Boolean) -> Unit = {},
    val onSearchChanged: (String) -> Unit = {},
    val onSubmitSearch: () -> Unit = {},
    val onCategorySelected: (String?) -> Unit = {},
    val onFilterApplied: (onlyInStock: Boolean, sort: PosCatalogSort) -> Unit = { _, _ -> },
    val onRefresh: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onProductClick: (Product) -> Unit = {},
    /** Produk diketuk atau dipindai sebelum shift dibuka. */
    val onShiftRequired: () -> Unit = {},
    val onScan: (String) -> Unit = {},
    val onOpenScanner: () -> Unit = {},
    val onCloseScanner: () -> Unit = {},
    val onOpenHeldCarts: () -> Unit = {},
    val onHoldCart: () -> Unit = {},
    val onOpenCalculator: () -> Unit = {},
    val onUpdateQty: (cartItemId: String, quantity: BigDecimal) -> Unit = { _, _ -> },
    val onToggleUnit: (cartItemId: String, useSecondary: Boolean) -> Unit = { _, _ -> },
    val onPickCustomer: () -> Unit = {},
    val onClearCustomer: () -> Unit = {},
    val onCartClick: () -> Unit = {},
    val onPayClick: () -> Unit = {},
    val onRecheckClick: () -> Unit = {},
    val onOpenShift: () -> Unit = {},
    val onCloseShift: () -> Unit = {},
    val onOtherUsersUnsentClick: () -> Unit = {},
)
