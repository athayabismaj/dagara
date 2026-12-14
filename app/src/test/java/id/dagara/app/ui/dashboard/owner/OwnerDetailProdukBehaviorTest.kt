package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.ui.products.ProductDetailUiState
import id.dagara.app.ui.theme.TbterminalappTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerDetailProdukBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneDetailShowsProductPricesStockUnitsAndTriggersCallbacks() {
        val sample = sampleReferenceOwnerProductDetail()
        var backClicks = 0
        val editedIds = mutableListOf<String>()

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailProdukRoute(
                    uiState = ProductDetailUiState(detail = sample, isLoading = false),
                    thermalPrinterManager = null,
                    onBack = { backClicks++ },
                    onRetry = {},
                    onEditProductClick = { editedIds.add(it) },
                    onStockClick = {},
                    onDashboardClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-STOCK").assertDoesNotExist()
        composeRule.onNodeWithText("Detail produk").assertIsDisplayed()
        composeRule.onNodeWithTag("product-detail-name").assertTextEquals("Besi Beton Ulir 10mm")
        composeRule.onNodeWithTag("product-detail-subtitle").assertTextEquals("BSI-10 \u00B7 Besi & Baja")
        composeRule.onNodeWithTag("product-detail-status-pill").assertTextEquals("Perlu restok")

        composeRule.onNodeWithTag("detail-produk-price-retail").assertTextEquals("Rp 85.000 / Btg")
        composeRule.onNodeWithTag("detail-produk-price-buy").assertTextEquals("Rp 72.000")
        composeRule.onNodeWithTag("detail-produk-price-contractor").assertTextEquals("Rp 81.000")
        composeRule.onNodeWithTag("detail-produk-tier-0").performScrollTo().assertTextEquals("Rp 79.000")
        composeRule.onNodeWithTag("detail-produk-stock-qty").performScrollTo().assertTextEquals("4 Btg")
        composeRule.onNodeWithTag("detail-produk-min-stock").performScrollTo().assertTextEquals("15 Btg")
        composeRule.onNodeWithTag("detail-produk-secondary-unit").performScrollTo().assertTextEquals("1 Ikat = 10 Btg")
        composeRule.onNodeWithTag("detail-produk-status").performScrollTo().assertTextEquals("Aktif")

        composeRule.onNodeWithTag("product-detail-edit").performScrollTo().performClick()
        assertEquals(listOf("p2"), editedIds)

        composeRule.onNodeWithTag("product-detail-back-btn").performScrollTo().performClick()
        assertEquals(1, backClicks)

        composeRule.onNodeWithTag("product-detail-print-tag").performScrollTo()
        composeRule.onNodeWithText("Cetak label").assertIsDisplayed()
        composeRule.onNodeWithTag("product-detail-print-tag").performClick()
        composeRule.onNodeWithTag("single-label-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("single-label-preview-card").assertIsDisplayed()
        composeRule.onNodeWithText("Jumlah").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletDetailShowsNavRailLoadingErrorRetryAndFullscreenPhotoZoom() {
        val sample = sampleReferenceOwnerProductDetail()
        val withPhoto = sample.copy(
            product = sample.product.copy(photoUrl = "https://example.com/besi.jpg")
        )
        var retryClicks = 0
        var uiState by mutableStateOf(ProductDetailUiState(detail = null, isLoading = true))

        composeRule.setContent {
            TbterminalappTheme {
                OwnerDetailProdukRoute(
                    uiState = uiState,
                    thermalPrinterManager = null,
                    onBack = {},
                    onRetry = { retryClicks++ },
                    onEditProductClick = {},
                    onStockClick = {},
                    onDashboardClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-HOME").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-STOCK").assertIsDisplayed()
        composeRule.onNodeWithTag("nav-MENU").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-produk-loading-skeleton").assertIsDisplayed()

        uiState = ProductDetailUiState(detail = null, isLoading = false, errorMessage = "Server timeout")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail-produk-error-block").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-produk-retry-btn").performClick()
        assertEquals(1, retryClicks)

        uiState = ProductDetailUiState(detail = withPhoto, isLoading = false)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("product-detail-photo").performClick()
        composeRule.onNodeWithTag("product-detail-photo-zoom").assertIsDisplayed()
    }
}
