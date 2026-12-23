package id.dagara.app.ui.products

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.ui.dashboard.owner.OwnerTambahProdukRoute
import id.dagara.app.ui.theme.DagaraTheme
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
            DagaraTheme {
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
}
