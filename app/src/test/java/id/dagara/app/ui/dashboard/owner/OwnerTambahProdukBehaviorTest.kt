package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import id.dagara.app.ui.products.ProductFormInput
import id.dagara.app.ui.products.ProductFormUiState
import id.dagara.app.ui.products.ProductPhotoUploadStatus
import id.dagara.app.ui.theme.TbterminalappTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerTambahProdukBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun classifyProductFormErrorMapsFieldsCorrectly() {
        assertEquals(TambahProdukErrorTarget.NAME, classifyProductFormError("Nama produk tidak boleh kosong."))
        assertEquals(TambahProdukErrorTarget.SKU, classifyProductFormError("SKU produk tidak boleh kosong."))
        assertEquals(TambahProdukErrorTarget.CATEGORY, classifyProductFormError("Kategori wajib dipilih."))
        assertEquals(TambahProdukErrorTarget.BASE_UNIT, classifyProductFormError("Satuan wajib dipilih."))
        assertEquals(TambahProdukErrorTarget.SECONDARY_UNIT, classifyProductFormError("Satuan kedua wajib dipilih."))
        assertEquals(TambahProdukErrorTarget.SECONDARY_FACTOR, classifyProductFormError("Faktor konversi harus lebih dari nol."))
        assertEquals(TambahProdukErrorTarget.PRICE_BUY, classifyProductFormError("Harga beli harus berupa angka valid."))
        assertEquals(TambahProdukErrorTarget.PRICE_RETAIL, classifyProductFormError("Harga retail tidak boleh negatif."))
        assertEquals(TambahProdukErrorTarget.PRICE_CONTRACTOR, classifyProductFormError("Harga kontraktor tidak boleh negatif."))
        assertEquals(TambahProdukErrorTarget.MIN_STOCK, classifyProductFormError("Stok minimum harus berupa angka valid."))
        assertEquals(TambahProdukErrorTarget.TOP_BANNER, classifyProductFormError("Produk gagal disimpan karena koneksi bermasalah."))
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun phoneFormSupportsSkuGenerationCategoryPickerSecondaryToggleMarginSaveAndDiscardGuard() {
        var state by mutableStateOf(
            sampleOwnerFormUiState(isEditMode = false).copy(
                input = ProductFormInput(categoryId = "k1", baseUnitId = "u1")
            )
        )
        var saveClicks = 0
        var backClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerTambahProdukRoute(
                    uiState = state,
                    onInputChanged = { next -> state = state.copy(input = next) },
                    onPhotoPicked = { _, _ -> },
                    onPhotoSelectionError = {},
                    onRemovePhoto = {},
                    onRetryPhotoUpload = {},
                    onSave = { saveClicks++ },
                    onBack = { backClicks++ },
                    onStockClick = {},
                    onDashboardClick = {}
                )
            }
        }

        composeRule.onNodeWithText("Tambah produk").assertIsDisplayed()
        composeRule.onNodeWithTag("product-form-save").assertIsNotEnabled()

        // Fill name & generate SKU
        composeRule.onNodeWithTag("product-form-name").performTextReplacement("Cat Avian")
        composeRule.onNodeWithTag("product-form-generate-sku").performScrollTo().performClick()
        assertTrue(state.input.sku.startsWith("CAT-"))

        // Open category picker & select k3
        composeRule.onNodeWithTag("product-form-category").performScrollTo().performClick()
        composeRule.onNodeWithTag("product-category-picker-modal").assertIsDisplayed()
        composeRule.onNodeWithTag("product-category-picker-item-k3").performClick()
        assertEquals("k3", state.input.categoryId)

        // Enable secondary unit & fill factor
        composeRule.onNodeWithTag("product-form-secondary-toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("product-form-secondary-unit").performScrollTo().performClick()
        composeRule.onNodeWithTag("product-unit-picker-item-u3").performClick()
        assertEquals("u3", state.input.secondaryUnitId)

        // Fill prices and verify inline save validation then success callback
        composeRule.onNodeWithTag("product-form-save").performClick()
        assertTrue(saveClicks == 1)

        composeRule.onNodeWithTag("product-form-price-buy").performScrollTo().performTextReplacement("50000")
        composeRule.onNodeWithTag("product-form-price-retail").performScrollTo().performTextReplacement("60000")
        composeRule.onNodeWithText("Margin 20%").assertExists()
        composeRule.onNodeWithTag("product-form-price-contractor").performScrollTo().performTextReplacement("55000")
        composeRule.onNodeWithTag("product-form-min-stock").performScrollTo().performTextReplacement("5")

        // Back button with unsaved changes opens discard confirmation dialog
        composeRule.onNodeWithTag("product-form-back-btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("discard-product-dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("discard-product-confirm").performClick()
        assertEquals(1, backClicks)
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun tabletEditFormLocksSkuShowsNavRailOfflinePhotoStateAndDirtySaveEnablement() {
        var state by mutableStateOf(
            sampleOwnerFormUiState(isEditMode = true).copy(
                isOnline = false,
                createdProductId = "p1",
                photoStatus = ProductPhotoUploadStatus.Error("Upload gagal")
            )
        )
        var retryPhotoClicks = 0

        composeRule.setContent {
            TbterminalappTheme {
                OwnerTambahProdukRoute(
                    uiState = state,
                    onInputChanged = { next -> state = state.copy(input = next) },
                    onPhotoPicked = { _, _ -> },
                    onPhotoSelectionError = {},
                    onRemovePhoto = {},
                    onRetryPhotoUpload = { retryPhotoClicks++ },
                    onSave = {},
                    onBack = {},
                    onStockClick = {},
                    onDashboardClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("nav-STOCK").assertIsDisplayed()
        composeRule.onNodeWithText("Edit produk").assertIsDisplayed()
        composeRule.onNodeWithTag("product-form-sku").assertIsNotEnabled()
        composeRule.onNodeWithTag("product-photo-gallery-btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("product-photo-camera-btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("product-photo-offline-hint").assertIsDisplayed()

        // Retry photo upload works
        composeRule.onNodeWithTag("product-photo-retry").performClick()
        assertEquals(1, retryPhotoClicks)

        // Modifying retail price enables save button in edit mode
        composeRule.onNodeWithTag("product-form-price-retail").performScrollTo().performTextReplacement("65000")
        composeRule.onNodeWithTag("product-form-save").assertIsEnabled()
    }
}
