package id.dagara.app.ui.common

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.SupplierPage
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPayablePage
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.PurchasingRepository
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.AuditLogRepository
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.ui.audit.AdminOperationalAuditViewModel
import id.dagara.app.ui.hutang.HutangCapabilities
import id.dagara.app.ui.hutang.HutangTab
import id.dagara.app.ui.hutang.HutangTabMemory
import id.dagara.app.ui.hutang.HutangViewModel
import id.dagara.app.ui.kasharian.KasHarianViewModel
import id.dagara.app.ui.keuangan.KeuanganViewModel
import id.dagara.app.ui.payables.SupplierDebtViewModel
import id.dagara.app.ui.piutang.PiutangCapabilities
import id.dagara.app.ui.piutang.PiutangTab
import id.dagara.app.ui.piutang.PiutangTabMemory
import id.dagara.app.ui.piutang.PiutangViewModel
import id.dagara.app.ui.piutang.ReceivableTestServer
import id.dagara.app.ui.receivables.ReceivableViewModel
import id.dagara.app.ui.transaksi.riwayat.RiwayatPembelianViewModel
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
import org.junit.Test

/** Pilihan di formulir, filter, dan jumlah uang harus memakai semua halaman server, bukan hanya halaman pertama. */
@OptIn(ExperimentalCoroutinesApi::class)
class CompleteListsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun supplierDebtForms_offerEverySupplierAndEveryNote() = runTest(dispatcher) {
        val vm = SupplierDebtViewModel(PagedPurchasing())
        vm.loadSupplierDebtsForAdjustment("sup-1")
        advanceUntilIdle()
        assertEquals(230, vm.uiState.value.suppliers.size)
        assertEquals(130, vm.uiState.value.supplierActiveDebts.size)
    }

    @Test
    fun purchaseHistoryFilter_offersEverySupplier() = runTest(dispatcher) {
        val vm = RiwayatPembelianViewModel(purchasingRepository = PagedPurchasing())
        advanceUntilIdle()
        assertEquals(230, vm.uiState.value.suppliers.size)
    }

    @Test
    fun receivableForms_knowEveryCustomerBalanceAndEveryNote() = runTest(dispatcher) {
        val server = ReceivableTestServer(250).apply {
            debtors += ReceivableTestServer.Debtor("cust-lama", "Lama", 10L, (1..130).map { "OLD-$it" })
        }
        val vm = ReceivableViewModel(server.repository, failing<CustomerRepository>(), role = "OWNER")
        vm.loadCustomerInvoicesForAdjustment("cust-lama")
        advanceUntilIdle()
        assertEquals(251, vm.uiState.value.customerSummaries.size)
        assertEquals(130, vm.uiState.value.customerActiveInvoices.size)
    }

    @Test
    fun peopleFilters_offerEveryUser() = runTest(dispatcher) {
        val prevPiutangTab = PiutangTabMemory.lastTab
        val prevHutangTab = HutangTabMemory.lastTab
        try {
            val users = PagedUsers()
            val piutang = PiutangViewModel(
                ReceivableTestServer(0).repository,
                null,
                users,
                PiutangCapabilities(canLoadMembers = true),
                initialTab = PiutangTab.TAGIHAN,
                todayProvider = { LocalDate.of(2026, 12, 27) },
            )
            val hutang = HutangViewModel(
                PagedPurchasing(),
                null,
                users,
                HutangCapabilities(canManagePayables = true, canLoadMembers = true),
                initialTab = HutangTab.TAGIHAN,
            )
            val kas = KasHarianViewModel(failing<CashReconciliationRepository>(), users)
            val audit = AdminOperationalAuditViewModel(failing<AuditLogRepository>(), users)
            piutang.selectTab(PiutangTab.PEMBAYARAN)
            hutang.selectTab(HutangTab.PEMBAYARAN)
            advanceUntilIdle()
            assertEquals(130, piutang.uiState.value.receivers.size)
            assertEquals(130, hutang.uiState.value.actors.size)
            assertEquals(130, kas.uiState.value.cashiers.size)
            assertEquals(130, audit.uiState.value.availableUsers.size)
        } finally {
            PiutangTabMemory.lastTab = prevPiutangTab
            HutangTabMemory.lastTab = prevHutangTab
        }
    }

    @Test
    fun cashInDrawers_isSummedOverEveryOpenShift() = runTest(dispatcher) {
        val vm = KeuanganViewModel(failing<ReportsRepository>(), PagedOpenShifts())
        advanceUntilIdle()
        assertEquals(130, vm.uiState.value.openShiftCount)
        assertEquals(1_300_000L, vm.uiState.value.openCashTotal)
    }

    private class PagedPurchasing : PurchasingRepository by failing() {
        private val suppliers = (1..230).map { Supplier("sup-$it", "Supplier $it", null, null, 30, true, "", "") }
        private val payables = (1..130).map {
            SupplierPayable("pay-$it", "sup-1", "Supplier 1", "p-$it", BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, "2027-01-10", "UNPAID", "")
        }

        override suspend fun getSuppliers(page: Int, limit: Int, search: String?, status: String?) =
            RepositoryResult.Success(SupplierPage(suppliers.page(page, limit), 230, page, limit, pages(230, limit)))

        override suspend fun getPayables(page: Int, limit: Int, supplierId: String?, status: String?) =
            RepositoryResult.Success(SupplierPayablePage(payables.page(page, limit), 130, page, limit, pages(130, limit)))
    }

    private class PagedUsers : UserRepository by failing() {
        private val users = (1..130).map { ManagedUser("mbr-$it", "KASIR", "KASIR", "Kasir $it", "kasir$it", null, true, null, "") }

        override suspend fun getUsers(page: Int, limit: Int, search: String?) =
            RepositoryResult.Success(UserPage(users.page(page, limit), 130, page, limit, pages(130, limit)))
    }

    private class PagedOpenShifts : CashReconciliationRepository by failing() {
        private val shifts = (1..130).map {
            CashSession(
                id = "s-$it", userId = "u-$it", userName = "Kasir $it", openedAt = "2026-12-27T08:00:00Z", closedAt = null,
                openingCash = BigDecimal.ZERO, closingCash = null, systemCash = BigDecimal(10_000), difference = null,
                totalExpenses = BigDecimal.ZERO, totalReceivableCash = BigDecimal.ZERO, notes = null, status = "OPEN",
            )
        }

        override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?) =
            RepositoryResult.Success(CashSessionPage(shifts.page(page, limit), 130, page, limit, pages(130, limit)))
    }

    private companion object {
        fun <T> List<T>.page(page: Int, limit: Int): List<T> {
            assertTrue("server menolak limit > 100", limit <= 100)
            return drop((page - 1) * limit).take(limit)
        }

        fun pages(total: Int, limit: Int) = (total + limit - 1) / limit

        /** Semua fungsi lain dijawab gagal. */
        inline fun <reified T : Any> failing(): T = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ ->
            RepositoryResult.Error("UNUSED", "unused")
        } as T
    }
}
