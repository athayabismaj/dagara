package id.dagara.app.ui.products

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.ui.dashboard.owner.OwnerDetailProdukRoute
import id.dagara.app.ui.dashboard.owner.OwnerTambahProdukRoute
import id.dagara.app.ui.theme.TbterminalappTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ProductPhotoUiBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h1064dp-mdpi")
    fun offlineFormDisablesPhotoButtonsAndShowsRetryWhenUploadFailed() {
        var retried = false
        val uiState = ProductFormUiState(
            categories = listOf(ProductCategory("c1", "Semen", "")),
            units = listOf(ProductUnit("u1", "Sak", "sak", "")),
            isLoading = false,
            isOnline = false,
            createdProductId = "p-1",
            photoStatus = ProductPhotoUploadStatus.Error("Upload gagal")
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerTambahProdukRoute(
                    uiState = uiState,
                    onInputChanged = {},
                    onPhotoPicked = { _, _ -> },
                    onPhotoSelectionError = {},
                    onRemovePhoto = {},
                    onRetryPhotoUpload = { retried = true },
                    onSave = {},
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("product-photo-gallery-btn").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("product-photo-camera-btn").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("product-photo-offline-hint").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("product-photo-retry").performScrollTo().performClick()
        assertTrue(retried)
    }

    @Test
    @Config(qualifiers = "w390dp-h1064dp-mdpi")
    fun detailPhotoOpensFullscreenZoomDialogOnTap() {
        val product = Product(
            id = "p-1",
            categoryId = "c1",
            baseUnitId = "u1",
            sku = "SKU-1",
            name = "Semen Gresik",
            priceBuy = BigDecimal("50000"),
            priceRetail = BigDecimal("60000"),
            priceContractor = BigDecimal("55000"),
            discount = BigDecimal.ZERO,
            minStock = BigDecimal("10"),
            photoUrl = "https://res.cloudinary.com/demo/image/upload/v1/semen.jpg",
            isActive = true
        )

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailProdukRoute(
                    uiState = ProductDetailUiState(
                        detail = ProductDetail(product = product, stock = null),
                        isLoading = false
                    ),
                    thermalPrinterManager = null,
                    onBack = {},
                    onRetry = {},
                    onEditProductClick = {},
                    onStockClick = {},
                    onDashboardClick = {}
                )
            }
        }

        composeRule.onNodeWithText("Semen Gresik").assertIsDisplayed()
        composeRule.onNodeWithTag("product-detail-photo").performClick()
        composeRule.onNodeWithTag("product-detail-photo-zoom").assertIsDisplayed()
    }
}
