package id.dagara.app.ui.keuangan

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.payments.DebtPayment
import id.dagara.app.data.payments.DebtPaymentType
import id.dagara.app.data.payments.UncertainDebtPayment
import id.dagara.app.ui.hutang.FakeHutangPurchasingRepository
import id.dagara.app.ui.hutang.HutangCapabilities
import id.dagara.app.ui.hutang.HutangViewModel
import id.dagara.app.ui.keuangan.shared.UncertainPaymentNotice
import id.dagara.app.ui.piutang.PiutangBayarScreen
import id.dagara.app.ui.piutang.PiutangCapabilities
import id.dagara.app.ui.piutang.PiutangScreen
import id.dagara.app.ui.piutang.PiutangUiState
import id.dagara.app.ui.piutang.PiutangViewModel
import id.dagara.app.ui.piutang.ReceivableTestServer
import id.dagara.app.ui.piutang.samplePiutangBayarUiState
import id.dagara.app.ui.produk.form.FakeStore
import id.dagara.app.ui.theme.LightDagaraColors
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pembayaran yang belum pasti tetap bisa dibuka dari daftar, walau pelanggan atau suppliernya sudah lunas menurut server. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp")
class UncertainPaymentNoticesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dispatcher = StandardTestDispatcher()
    private val store = FakeStore()

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun leave(scope: String, content: String) {
        store.records[scope] = PendingSubmissionRecord(
            scope = scope, idempotencyKey = "k", intentJson = content, status = PendingSubmissionStatus.IN_FLIGHT, createdAt = 1L, updatedAt = 1L,
        )
    }

    private fun leavePiutang() = leave(
        "receivable-pay:cust-2:batch",
        """{"customerId":"cust-2","amount":2000,"method":"tunai","reference":"","notes":"","receivableIds":["TRX-01120002"]}""",
    )

    @Test
    fun piutangList_namesTheCustomerThatIsAlreadyPaidOff_andForgetsItOnceSettled() {
        Dispatchers.setMain(dispatcher)
        runTest(dispatcher) {
            val server = ReceivableTestServer(3).apply { paidOff = setOf("Pelanggan 002") }
            leavePiutang()
            for (isOwner in listOf(true, false)) {
                val vm = PiutangViewModel(
                    receivableRepository = server.repository,
                    reportsRepository = null,
                    capabilities = PiutangCapabilities(canManageReceivables = isOwner),
                    todayProvider = { LocalDate.of(2026, 12, 27) },
                    pendingSubmissionStore = store,
                )
                advanceUntilIdle()
                assertTrue(vm.uiState.value.customers.none { it.customerId == "cust-2" })
                val notice = vm.uiState.value.uncertainPayments.single()
                assertEquals("Pelanggan 002", notice.partyName)
                assertEquals(2_000L, notice.payment.payment.amount)

                val saved = store.records.toMap()
                store.records.clear()
                vm.refreshOnResume()
                advanceUntilIdle()
                assertTrue(vm.uiState.value.uncertainPayments.isEmpty())
                store.records.putAll(saved)
            }
        }
    }

    @Test
    fun hutangList_namesTheSupplierThatIsAlreadyPaidOff() {
        Dispatchers.setMain(dispatcher)
        runTest(dispatcher) {
            leave(
                "supplier-pay:supplier:sup-lunas:batch",
                """{"supplierId":"sup-lunas","amount":2000,"method":"qris","reference":"","notes":"","payableIds":["x"]}""",
            )
            val vm = HutangViewModel(
                purchasingRepository = FakeHutangPurchasingRepository(),
                reportsRepository = null,
                capabilities = HutangCapabilities(canManagePayables = true),
                pendingSubmissionStore = store,
            )
            advanceUntilIdle()
            assertEquals("PT Semen Nusantara", vm.uiState.value.uncertainPayments.single().partyName)
        }
    }

    @Test
    fun noticeOpensThePayment_evenWhenNobodyOwesAnything() {
        val opened = mutableListOf<String>()
        val payment = DebtPayment(
            DebtPaymentType.RECEIVABLE, "cust-2", 2_000L, "tunai", "", "", listOf("n"),
        )
        val state = PiutangUiState(
            uncertainPayments = listOf(
                UncertainPaymentNotice(UncertainDebtPayment(payment, "k", 1L), "Pak Budi"),
            ),
        )
        compose.setContent {
            PiutangScreen(
                state = state,
                onBack = {}, onSelectTab = {}, onOpenSearch = {}, onCloseSearch = {}, onQueryChange = {},
                onApplyTagihanFilter = {}, onRemoveTagihanChip = {}, onResetTagihanFilter = {},
                onApplyPaymentFilter = {}, onRemovePaymentChip = {}, onResetPaymentFilter = {}, onShowAllPaymentDates = {},
                onRetryAging = {}, onCustomerClick = {}, onPaymentClick = {}, onClosePaymentDetail = {},
                onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
                onPrintPaymentReceipt = {}, onOpenQuickBill = {}, onCloseQuickBill = {}, onLoadQuickBillCustomer = {},
                onAddAdjustment = {}, onAddOpeningBalance = {}, onShowFeedback = {}, onDismissFeedback = {},
                onOpenPayment = { opened += it },
                colors = LightDagaraColors,
            )
        }
        compose.onNodeWithText("Pak Budi · Rp 2.000 · Tunai. Jangan dicatat ulang.").assertIsDisplayed()
        compose.onNodeWithText("Buka pembayaran").performClick()
        assertEquals(listOf("cust-2"), opened)
    }

    @Test
    fun uncertainPaymentPage_isLocked_andStillUsableWhenItsNotesAreGone() {
        var checks = 0
        compose.setContent {
            PiutangBayarScreen(
                state = samplePiutangBayarUiState(isOnline = true)
                    .copy(isUncertain = true, amountDigits = "2000", invoices = emptyList(), loadError = "Nota belum bisa dimuat."),
                onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
                onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
                onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = { checks++ }, onRetryLoad = {},
                colors = LightDagaraColors,
            )
        }
        compose.onNodeWithTag("piutang-bayar-belum-pasti").assertIsDisplayed()
        compose.onNodeWithTag("piutang-bayar-amount-input").assertIsNotEnabled()
        compose.onNodeWithTag("piutang-bayar-notes-input").assertIsNotEnabled()
        compose.onNodeWithTag("piutang-bayar-method-TRANSFER").assertIsNotEnabled()
        compose.onNodeWithText("Periksa lagi").assertIsDisplayed()
        compose.onNodeWithTag("piutang-bayar-submit-btn").assertIsEnabled().performClick()
        assertEquals(1, checks)
    }
}
