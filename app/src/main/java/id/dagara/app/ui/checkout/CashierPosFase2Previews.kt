package id.dagara.app.ui.checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.checkout.components.PosPrinterOffBadge
import id.dagara.app.ui.checkout.components.PosStatusPill
import id.dagara.app.ui.checkout.components.PosTypography
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal

private val sampleProducts = listOf(
    Product(
        productId = "P01",
        name = "Semen Gresik PPC 40kg",
        unitPrice = BigDecimal("65000"),
        sku = "SMN-40",
        unitName = "Sak",
        categoryName = "Semen",
        stockQty = BigDecimal("150")
    ),
    Product(
        productId = "P02",
        name = "Besi Beton Polos 10mm SNI",
        unitPrice = BigDecimal("72000"),
        sku = "BSI-10",
        unitName = "Btg",
        categoryName = "Besi",
        stockQty = BigDecimal("4")
    ),
    Product(
        productId = "P03",
        name = "Cat Tembok Avitex White 5kg",
        unitPrice = BigDecimal("115000"),
        sku = "CAT-05",
        unitName = "Pail",
        categoryName = "Cat",
        stockQty = BigDecimal("30")
    ),
    Product(
        productId = "P04",
        name = "Thinner Super High Gloss Cobra 1L",
        unitPrice = BigDecimal("32000"),
        sku = "THN-01",
        unitName = "Klg",
        categoryName = "Cat",
        stockQty = BigDecimal("45")
    ),
    Product(
        productId = "P05",
        name = "Paku Kayu 5cm (2 Inci)",
        unitPrice = BigDecimal("18000"),
        sku = "PKU-05",
        unitName = "Kg",
        categoryName = "Alat",
        stockQty = BigDecimal("200")
    ),
    Product(
        productId = "P06",
        name = "Bata Ringan Hebel Standard 10cm",
        unitPrice = BigDecimal("12500"),
        sku = "BTA-10",
        unitName = "Pcs",
        categoryName = "Batu & Bata",
        stockQty = BigDecimal("0")
    )
)

private val sampleCartItems = listOf(
    CartItem(
        productId = "P01",
        productName = "Semen Gresik PPC 40kg",
        unitPrice = BigDecimal("65000"),
        quantity = 2,
        sku = "SMN-40",
        unitName = "Sak"
    ),
    CartItem(
        productId = "P04",
        productName = "Thinner Super High Gloss Cobra 1L",
        unitPrice = BigDecimal("32000"),
        quantity = 1,
        sku = "THN-01",
        unitName = "Klg"
    )
)

@Preview(name = "POS HP - Shift Belum Dibuka", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun PreviewPosScreenEmptyCart() {
    TbterminalappTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = OwnerPageBg
        ) {
            CashierPosScreen(
                state = CheckoutUiState(
                    products = sampleProducts,
                    productTotal = sampleProducts.size.toLong(),
                    cartItems = emptyList()
                ),
                cashierName = "Andi",
                onSearchChanged = {},
                onRefreshProducts = {},
                onProductClick = {},
                onCustomerSearchChanged = {},
                onSelectCustomer = {},
                onClearCustomer = {},
                onUseCustomerName = {},
                onRefreshCustomers = {},
                onUpdateQty = { _, _ -> },
                onSelectPayment = {},
                onAmountPaidChanged = {},
                onStartingCashChanged = {},
                onOpenCashSession = {},
                onRefreshCashSession = {},
                onCheckout = {},
                onNavigateToCart = {}
            )
        }
    }
}

@Preview(name = "POS HP - Keranjang Berisi", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun PreviewPosScreenWithCart() {
    TbterminalappTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = OwnerPageBg
        ) {
            CashierPosScreen(
                state = CheckoutUiState(
                    products = sampleProducts,
                    productTotal = sampleProducts.size.toLong(),
                    cartItems = sampleCartItems,
                    hasActiveCashSession = true,
                    activeCashSession = ActiveCashSessionUi(
                        serverId = "sess-1",
                        cashierUserId = "usr-1",
                        openedAt = "2026-12-07T08:00:00+07:00",
                        startingCash = BigDecimal("500000"),
                        status = "OPEN"
                    ),
                    heldCarts = listOf(
                        HeldCart(
                            note = "Pak Budi",
                            items = sampleCartItems,
                            subtotal = BigDecimal("162000"),
                            finalTotal = BigDecimal("162000")
                        )
                    )
                ),
                cashierName = "Andi",
                onSearchChanged = {},
                onRefreshProducts = {},
                onProductClick = {},
                onCustomerSearchChanged = {},
                onSelectCustomer = {},
                onClearCustomer = {},
                onUseCustomerName = {},
                onRefreshCustomers = {},
                onUpdateQty = { _, _ -> },
                onSelectPayment = {},
                onAmountPaidChanged = {},
                onStartingCashChanged = {},
                onOpenCashSession = {},
                onRefreshCashSession = {},
                onCheckout = {},
                onNavigateToCart = {}
            )
        }
    }
}

@Preview(name = "POS - Status Pill Header (Semua Varian)", showBackground = true, widthDp = 390)
@Composable
fun PreviewPosStatusPills() {
    TbterminalappTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(OwnerHeroGreen)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Varian Status Alert Header",
                style = PosTypography.caption(OwnerTextMuted)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PosStatusPill(isOnline = false, pendingSyncCount = 0)
                PosStatusPill(isOnline = false, pendingSyncCount = 3)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PosStatusPill(isOnline = true, pendingSyncCount = 2)
                PosPrinterOffBadge()
            }
        }
    }
}
