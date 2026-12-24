package id.dagara.app.ui.produk.detail

import android.app.Application
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.LightDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class DetailProdukScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<String>()

    private fun setScreen(state: DetailProdukUiState = sampleDetailProdukState()) = composeRule.setContent {
        DetailProdukScreen(
            state = state,
            actions = DetailProdukActions(
                onBack = { events += "kembali" },
                onEdit = { events += "edit" },
                onPrintLabel = { events += "label" },
                onStockCard = { events += "mutasi-stok" },
                onRecordPurchase = { events += "barang-masuk" },
                onAdjustStock = { events += "sesuaikan" },
                onEditPrice = { events += "edit-harga" },
                onPriceHistory = { events += "riwayat" },
                onActiveChange = { events += "aktif:$it" },
                onRetry = { events += "coba-lagi" },
            ),
            colors = LightDagaraColors,
        )
    }

    @Test
    fun everyActionIsReachable() {
        setScreen()
        composeRule.onNodeWithTag("produk-kembali").performClick()
        listOf(
            "detail-produk-label",
            "detail-produk-barang-masuk",
            "detail-produk-sesuaikan",
            "detail-produk-edit-harga",
            "detail-produk-riwayat-harga",
            "detail-produk-mutasi-stok",
            "detail-produk-sakelar",
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        }
        composeRule.onNodeWithTag("detail-produk-edit").performClick()
        assertEquals(
            listOf(
                "kembali", "label", "barang-masuk", "sesuaikan", "edit-harga",
                "riwayat", "mutasi-stok", "aktif:false", "edit",
            ),
            events,
        )
    }

    @Test
    fun switchExplainsWhatHappensInBothPositions() {
        setScreen()
        composeRule.onNodeWithTag("detail-produk-sakelar").performScrollTo().assertIsOn()
        composeRule.onNodeWithText(ACTIVE_HINT, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun inactiveProductSaysSoAndCanBeTurnedOnAgain() {
        val sample = sampleDetailProdukState()
        setScreen(sample.copy(detail = sample.detail?.copy(product = sample.detail.product.copy(isActive = false))))
        composeRule.onNodeWithTag("detail-produk-nonaktif", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("detail-produk-sakelar").performScrollTo().assertIsOff().performClick()
        composeRule.onNodeWithText(INACTIVE_HINT, useUnmergedTree = true).assertIsDisplayed()
        assertEquals(listOf("aktif:true"), events)
    }

    @Test
    fun offlineLocksSwitchAndPriceHistory() {
        setScreen(sampleDetailProdukState().copy(isOffline = true, isFromCache = true, note = "Tidak tersambung."))
        composeRule.onNodeWithText("Tidak tersambung.").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-produk-riwayat-harga").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("detail-produk-sakelar").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun withoutManageAccessOnlyReadingActionsRemain() {
        setScreen(
            sampleDetailProdukState().copy(
                access = DetailProdukAccess(canSeeCost = false, canManage = false, canOpenStockCard = false),
            ),
        )
        composeRule.onNodeWithTag("detail-produk-label").assertHasClickAction()
        listOf(
            "detail-produk-barang-masuk",
            "detail-produk-sesuaikan",
            "detail-produk-edit-harga",
            "detail-produk-riwayat-harga",
            "detail-produk-mutasi-stok",
            "detail-produk-sakelar",
            "detail-produk-edit",
        ).forEach { composeRule.onNodeWithTag(it).assertDoesNotExist() }
        composeRule.onNodeWithText("Harga beli (HPP)", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Nilai stok", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun failedFirstLoadOffersRetry() {
        setScreen(DetailProdukUiState(isLoading = false, error = "Produk tidak ditemukan."))
        composeRule.onNodeWithTag("detail-produk-coba-lagi").performClick()
        assertEquals(listOf("coba-lagi"), events)
    }

    @Test
    fun photoOpensFullScreenAndCanBeClosed() {
        val sample = sampleDetailProdukState()
        val withPhoto = sample.detail?.copy(product = sample.detail.product.copy(photoUrl = "https://contoh.id/foto.jpg"))
        setScreen(sample.copy(detail = withPhoto))
        composeRule.onNodeWithTag("detail-produk-foto").performClick()
        composeRule.onNodeWithTag("detail-produk-foto-penuh").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-produk-foto-tutup").performClick()
        composeRule.onNodeWithTag("detail-produk-foto-penuh").assertDoesNotExist()
    }
}
