package id.dagara.app.ui.checkout

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import id.dagara.app.ui.kasir.jual.KasirJualActions
import id.dagara.app.ui.kasir.jual.KasirJualScreen
import id.dagara.app.ui.kasir.jual.KasirJualSignals
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Alat pemindai yang sebenarnya hanya papan ketik: test ini menekan tombol di layar kasir dan keranjang. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PosScannerScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf(CheckoutUiState(hasActiveCashSession = true, isProductLoading = false))
    private val scans = mutableListOf<String>()
    private val submits = mutableListOf<String>()
    private var shiftWarnings = 0

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun phone_backToBackScansSurviveScreenUpdates() = backToBackScans()

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tablet_backToBackScansSurviveScreenUpdates() = backToBackScans()

    private fun backToBackScans() {
        showPos()
        press("12")
        // Jawaban pindaian sebelumnya mengubah layar di tengah pindaian ini.
        state = state.copy(scanNotification = "Ditambahkan: Paku (+1)")
        rule.waitForIdle()
        press("3\n")
        press("45\n")
        assertEquals(listOf("123", "45"), scans)
        assertTrue(submits.isEmpty())
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun scanWhileSearchIsOpen_replacesTheOldText() {
        showPos()
        openSearch()
        rule.onNodeWithTag(SEARCH).performTextInput("semen")
        press("123\n")
        assertEquals(listOf("123"), scans)
        assertEquals("123", state.searchQuery)
        press("45\n")
        assertEquals(listOf("123", "45"), scans)
        assertEquals("45", state.searchQuery)
        assertTrue(submits.isEmpty())
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun handTypingInSearch_isSubmittedAsTyping() {
        showPos()
        openSearch()
        press("12\n", gapMillis = 200)
        assertTrue(scans.isEmpty())
        assertEquals(listOf("12"), submits)

        rule.onNodeWithTag(SEARCH).performImeAction()
        assertEquals(listOf("12", "12"), submits)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun scannerStillWorksAfterSearchIsClosed() {
        showPos()
        openSearch()
        rule.onNodeWithTag("kasir-search-close").performClick()
        rule.waitForIdle()
        press("12\n")
        assertEquals(listOf("12"), scans)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun lockedScreenOrNoShift_ignoresTheScanner() {
        showPos()
        state = state.copy(isScreenLocked = true)
        press("12\n")
        state = state.copy(isScreenLocked = false, hasActiveCashSession = false)
        press("12\n")
        assertTrue(scans.isEmpty())
        // Tanpa shift pindaian tidak diam saja: kasir diberi tahu.
        assertEquals(1, shiftWarnings)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-xhdpi")
    fun phoneCart_countsEveryScan() = cartScans()

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tabletCart_countsEveryScan() = cartScans()

    private fun cartScans() {
        showCart()
        press("12")
        state = state.copy(cartItems = listOf(CartItem("p", "Paku", BigDecimal.TEN, 1)))
        rule.waitForIdle()
        press("3\n45\n")
        assertEquals(listOf("123", "45"), scans)
    }

    private fun openSearch() {
        rule.onNodeWithTag("kasir-search-open").performClick()
        rule.waitForIdle()
    }

    private var isSearchOpen by mutableStateOf(false)

    private fun press(text: String, gapMillis: Long = 10) {
        rule.waitForIdle()
        rule.onRoot().performKeyInput {
            text.forEach { pressKey(KEYS.getValue(it), pressDurationMillis = gapMillis) }
        }
        rule.waitForIdle()
    }

    private fun showPos() = rule.setContent {
        DagaraTheme {
            KasirJualScreen(
                state = state,
                signals = KasirJualSignals(),
                isSearchOpen = isSearchOpen,
                actions = KasirJualActions(
                    onSearchChanged = { state = state.copy(searchQuery = it) },
                    onSearchOpenChange = { isOpen ->
                        isSearchOpen = isOpen
                        if (!isOpen) state = state.copy(searchQuery = "")
                    },
                    onScan = scans::add,
                    onSubmitSearch = { submits += state.searchQuery },
                    onShiftRequired = { shiftWarnings++ },
                ),
            )
        }
    }

    private fun showCart() = rule.setContent {
        DagaraTheme {
            CashierCartScreen(
                name = "Kasir",
                role = "KASIR",
                state = state,
                snackbarHostState = SnackbarHostState(),
                onIncrease = {},
                onDecrease = {},
                onRemove = {},
                onCustomerSearchChanged = {},
                onSelectCustomer = {},
                onClearCustomer = {},
                onUseCustomerName = {},
                onSelectPayment = {},
                onAmountPaidChanged = {},
                onClearCart = {},
                onItemDiscountChanged = { _, _ -> },
                onTransactionDiscountChanged = {},
                onCheckout = {},
                onBackToPos = {},
                onScanBarcode = scans::add,
            )
        }
    }

    private companion object {
        const val SEARCH = "kasir-search-field"
        val KEYS = mapOf(
            '1' to Key.One, '2' to Key.Two, '3' to Key.Three, '4' to Key.Four, '5' to Key.Five, '\n' to Key.Enter,
        )
    }
}
