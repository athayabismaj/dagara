package id.dagara.app.ui.transaksi

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseItemDetail
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianScreen
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianUiState
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianViewModel
import java.lang.reflect.Proxy
import java.math.BigDecimal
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class DetailNotaPembelianTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 22)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun dpThenOneInstallmentShowsTotalMinusRemainingInsteadOfInitialAmountPaid() = runTest {
        // Skenario backend: total 1.000.000, DP awal (amountPaid) 300.000, 1 cicilan 200.000 -> remainingAmount 500.000
        val detail = purchaseDetail(
            id = "pur-dp-cicil",
            total = 1_000_000L,
            amountPaid = 300_000L,
            status = "sebagian",
            payableStatus = "sebagian",
            remainingAmount = 500_000L,
            payableId = "payb-1",
            dueDate = "2026-12-30",
        )
        val vm = DetailNotaPembelianViewModel(
            purchasingRepository = fakeRepo(detailResult = RepositoryResult.Success(detail)),
            purchaseId = detail.id,
            todayProvider = { today },
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("sebagian", state.status)
        assertEquals(BigDecimal("500000"), state.remainingAmount)
        assertEquals("payb-1", state.payableId)

        composeRule.setContent {
            DetailNotaPembelianScreen(
                state = state,
                canManagePayables = true,
                toastMessage = null,
                onBack = {},
                onRetry = {},
                onCopyInvoice = {},
                onSupplierClick = { _, _ -> },
                onPayDebtClick = { _, _ -> },
                colors = LightDagaraColors,
            )
        }

        // Harus total - remainingAmount = Rp 500.000 (BUKAN amountPaid Rp 300.000)
        composeRule.onNodeWithText("Dibayar Rp 500.000 · sisa Rp 500.000").assertIsDisplayed()
        composeRule.onNodeWithText("Dibayar Rp 300.000", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Sebagian").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun dpWithoutInstallmentUsesTopLevelPartialEvenWhenPayableStatusIsUnpaid() = runTest {
        val detail = purchaseDetail(
            id = "pur-dp-only",
            total = 1_000_000L,
            amountPaid = 400_000L,
            status = "sebagian",
            payableStatus = "belum_lunas",
            remainingAmount = 600_000L,
            payableId = "payb-2",
            dueDate = "2026-12-30",
        )
        val vm = DetailNotaPembelianViewModel(
            purchasingRepository = fakeRepo(detailResult = RepositoryResult.Success(detail)),
            purchaseId = detail.id,
            todayProvider = { today },
        )
        advanceUntilIdle()

        composeRule.setContent {
            DetailNotaPembelianScreen(
                state = vm.uiState.value,
                canManagePayables = true,
                toastMessage = null,
                onBack = {},
                onRetry = {},
                onCopyInvoice = {},
                onSupplierClick = { _, _ -> },
                onPayDebtClick = { _, _ -> },
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithText("Sebagian").assertIsDisplayed()
        composeRule.onNodeWithText("Dibayar Rp 400.000 · sisa Rp 600.000").assertIsDisplayed()
    }

    @Test
    fun fallsBackToPayablesEndpointWhenServerOmitsPayableIdAndRemaining() = runTest {
        val detail = purchaseDetail(
            id = "pur-legacy",
            total = 800_000L,
            amountPaid = 200_000L,
            status = null,
            payableStatus = null,
            remainingAmount = null,
            payableId = null,
            dueDate = null,
        )
        val payable = SupplierPayable(
            id = "payb-legacy",
            supplierId = "sup-1",
            supplierName = "PT Sumber Makmur",
            purchaseId = "pur-legacy",
            amount = BigDecimal("600000"),
            paidAmount = BigDecimal("100000"),
            remainingAmount = BigDecimal("500000"),
            dueDate = "2026-12-28",
            status = "sebagian",
            createdAt = "2026-12-20T08:00:00Z",
        )
        val vm = DetailNotaPembelianViewModel(
            purchasingRepository = fakeRepo(
                detailResult = RepositoryResult.Success(detail),
                payablesResult = RepositoryResult.Success(SupplierPayablePage(listOf(payable), 1L, 1, 50, 1)),
            ),
            purchaseId = detail.id,
            todayProvider = { today },
        )
        advanceUntilIdle()

        assertEquals("payb-legacy", vm.uiState.value.payableId)
        assertEquals("sebagian", vm.uiState.value.status)
        assertEquals(BigDecimal("500000"), vm.uiState.value.remainingAmount)
        assertEquals("2026-12-28", vm.uiState.value.dueDate)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun errorStateShowsRetryButtonAndCallsCallback() {
        var retried = false
        composeRule.setContent {
            DetailNotaPembelianScreen(
                state = DetailNotaPembelianUiState(
                    purchase = null,
                    isLoading = false,
                    errorMessage = "Koneksi terputus",
                    today = today,
                ),
                canManagePayables = true,
                toastMessage = null,
                onBack = {},
                onRetry = { retried = true },
                onCopyInvoice = {},
                onSupplierClick = { _, _ -> },
                onPayDebtClick = { _, _ -> },
                colors = LightDagaraColors,
            )
        }

        composeRule.onNodeWithText("Detail nota gagal dimuat").assertIsDisplayed()
        composeRule.onNodeWithText("Koneksi terputus").assertIsDisplayed()
        composeRule.onNodeWithTag("detail-nota-retry-btn").performClick()
        assertTrue(retried)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun overdueManyItemsLongNotesAndLargeFontRenderCleanly() {
        val manyItems = (1..8).map { idx ->
            PurchaseItemDetail(
                productId = "p-$idx",
                productName = "Semen Portland Composite 50kg Mutu Tinggi #$idx",
                quantity = BigDecimal("10"),
                priceAtTransaction = BigDecimal("60000"),
                subtotal = BigDecimal("600000"),
                unitSymbol = "sak",
            )
        }
        val base = samplePurchaseDetailState(isUnpaid = true)
        val detail = base.purchase!!.copy(
            items = manyItems,
            total = BigDecimal("4800000"),
            notes = "Pengiriman dibagi dua tahap ke gudang utara; hubungi Pak Budi sebelum bongkar muatan.",
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                DetailNotaPembelianScreen(
                    state = base.copy(purchase = detail, remainingAmount = BigDecimal("3000000"), dueDate = "2026-12-10"),
                    canManagePayables = true,
                    toastMessage = null,
                    onBack = {},
                    onRetry = {},
                    onCopyInvoice = {},
                    onSupplierClick = { _, _ -> },
                    onPayDebtClick = { _, _ -> },
                    colors = LightDagaraColors,
                )
            }
        }

        composeRule.onNodeWithText("Lewat tempo").assertIsDisplayed()
        composeRule.onNodeWithText("Jatuh tempo 10 Des 2026").assertIsDisplayed()
        composeRule.onNodeWithText("8 macam").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pengiriman dibagi dua tahap", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail-nota-pay-debt-btn").assertIsDisplayed()
    }

    private fun purchaseDetail(
        id: String,
        total: Long,
        amountPaid: Long,
        status: String?,
        payableStatus: String?,
        remainingAmount: Long?,
        payableId: String?,
        dueDate: String?,
    ) = PurchaseDetail(
        id = id,
        supplierId = "sup-1",
        supplierName = "PT Sumber Makmur",
        invoiceNo = "INV-$id",
        purchaseNumber = "PB-$id",
        paymentMethod = "tunai",
        total = BigDecimal.valueOf(total),
        amountPaid = BigDecimal.valueOf(amountPaid),
        notes = null,
        receivedAt = "2026-12-22T08:00:00+07:00",
        createdAt = "2026-12-22T08:00:00+07:00",
        items = emptyList(),
        payableId = payableId,
        payableStatus = payableStatus,
        payableRemaining = remainingAmount?.let(BigDecimal::valueOf),
        status = status,
        remainingAmount = remainingAmount?.let(BigDecimal::valueOf),
        dueDate = dueDate,
    )

    private fun fakeRepo(
        detailResult: RepositoryResult<PurchaseDetail>,
        payablesResult: RepositoryResult<SupplierPayablePage> = RepositoryResult.Success(SupplierPayablePage(emptyList(), 0L, 1, 50, 1)),
    ): PurchasingRepository {
        val proxy = Proxy.newProxyInstance(
            PurchasingRepository::class.java.classLoader,
            arrayOf(PurchasingRepository::class.java),
        ) { _, method, _ -> error("Unexpected call: ${method.name}") } as PurchasingRepository
        return object : PurchasingRepository by proxy {
            override suspend fun getPurchaseById(id: String): RepositoryResult<PurchaseDetail> = detailResult
            override suspend fun getPayables(
                page: Int,
                limit: Int,
                supplierId: String?,
                status: String?,
            ): RepositoryResult<SupplierPayablePage> = payablesResult
        }
    }
}
