package id.dagara.app.ui.checkout.components

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.SplitPaymentLineUi
import id.dagara.app.ui.checkout.StoreQrisStatus
import id.dagara.app.ui.checkout.storeQrisStatus
import id.dagara.app.ui.checkout.withStoreQris
import id.dagara.app.ui.common.ReceiptIdentityUi
import id.dagara.app.ui.theme.DagaraTheme
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class StoreQrisStatusTest {
    @Test fun `tidak ada nomor merchant contoh di aplikasi`() {
        val offenders = File("src/main/java").walkTopDown()
            .filter { it.extension == "kt" && it.readText().contains("1020038829101") }
            .map { it.name }.toList()
        assertEquals(emptyList<String>(), offenders)
    }

    @Test fun `belum diunggah dibedakan dari belum terunduh`() {
        val file = File("qris.img")
        fun status(outlet: String?, url: String?, image: File?) =
            ReceiptIdentityUi(outletId = outlet, qrisUrl = url, qrisFile = image).storeQrisStatus()
        assertEquals(StoreQrisStatus.NOT_UPLOADED, status("o1", null, null))
        assertEquals(StoreQrisStatus.NOT_DOWNLOADED, status("o1", "/qris", null))
        assertEquals(StoreQrisStatus.READY, status("o1", "/qris", file))
        assertEquals("pengaturan belum pernah termuat", StoreQrisStatus.NOT_DOWNLOADED, status(null, null, null))
    }

    @Test fun `draf lama yang memilih QRIS pindah ke Tunai dan Bayar campur ke Transfer`() {
        val draft = CheckoutUiState(
            selectedPaymentMethod = PaymentMethod.QRIS,
            splitPaymentLines = listOf(SplitPaymentLineUi(method = PaymentMethod.TUNAI), SplitPaymentLineUi(method = PaymentMethod.QRIS)),
        )
        val state = draft.withStoreQris(StoreQrisStatus.NOT_UPLOADED)
        assertEquals(PaymentMethod.TUNAI, state.selectedPaymentMethod)
        assertEquals(listOf(PaymentMethod.TUNAI, PaymentMethod.TRANSFER), state.splitPaymentLines.map { it.method })
        assertEquals(PaymentMethod.QRIS, draft.withStoreQris(StoreQrisStatus.NOT_DOWNLOADED).selectedPaymentMethod)
    }

    @Test fun `pesanan QRIS yang belum pasti tidak diubah metodenya`() {
        val state = CheckoutUiState(activeOrderId = "a", uncertainOrderIds = setOf("a"), selectedPaymentMethod = PaymentMethod.QRIS)
        assertEquals(PaymentMethod.QRIS, state.withStoreQris(StoreQrisStatus.NOT_UPLOADED).selectedPaymentMethod)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class QrisPaymentDialogTest {
    @get:Rule val composeRule = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private var downloads = 0
    private var paid = 0

    private fun storedImage() = folder.newFile("qris.img").also { file ->
        file.outputStream().use { Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun showDialog(image: File?, dark: Boolean = false) {
        composeRule.setContent {
            DagaraTheme(darkTheme = dark) {
                QrisPaymentDialog(
                    amount = BigDecimal("150000"), storeName = "Toko Maju", imageFile = image, isDownloading = false,
                    onDownload = { downloads++ }, onConfirmPayment = { paid++ }, onDismissRequest = {},
                )
            }
        }
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun `gambar tersimpan terbuka tanpa mengunduh dan kasir diingatkan memeriksa uang`() {
        showDialog(storedImage())
        waitForTag("qris-image")
        composeRule.onNodeWithText(QRIS_CHECK_MONEY_REMINDER).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qris-paid-button").assertIsEnabled().performClick()
        assertEquals(listOf(0, 1), listOf(downloads, paid))
    }

    @Test fun `gambar bisa diperbesar lalu ditutup`() {
        showDialog(storedImage(), dark = true)
        waitForTag("qris-enlarge")
        composeRule.onNodeWithTag("qris-enlarge").performScrollTo().performClick()
        composeRule.onNodeWithTag("qris-enlarged").assertIsDisplayed()
        composeRule.onNodeWithTag("qris-enlarged-close").performClick()
        composeRule.onNodeWithTag("qris-enlarged").assertDoesNotExist()
    }

    @Test fun `gambar belum terunduh bisa dicoba lagi dan belum bisa ditandai lunas`() {
        showDialog(null)
        waitForTag("qris-retry")
        composeRule.onNodeWithText("Gambar QRIS belum terunduh di HP ini").assertIsDisplayed()
        composeRule.onNodeWithTag("qris-paid-button").assertIsNotEnabled()
        composeRule.onNodeWithTag("qris-retry").performScrollTo().performClick()
        assertEquals("sekali otomatis dan sekali dari tombol", 2, downloads)
    }

    private fun showMethods(status: StoreQrisStatus) = composeRule.setContent {
        DagaraTheme { PaymentMethodSectionCard(CheckoutUiState(storeQris = status), onSelectMethod = {}, onToggleSplitPayment = {}) }
    }

    @Test fun `metode QRIS tidak tampil dan alasannya dijelaskan bila toko belum mengunggah`() {
        showMethods(StoreQrisStatus.NOT_UPLOADED)
        composeRule.onNodeWithTag("payment-method-qris").assertDoesNotExist()
        composeRule.onNodeWithTag("payment-method-transfer").assertExists()
        composeRule.onNodeWithTag("qris-not-uploaded").assertExists()
    }

    @Test fun `metode QRIS tetap tampil bila gambarnya hanya belum terunduh`() {
        showMethods(StoreQrisStatus.NOT_DOWNLOADED)
        composeRule.onNodeWithTag("payment-method-qris").assertExists()
        composeRule.onNodeWithTag("qris-not-uploaded").assertDoesNotExist()
    }
}
