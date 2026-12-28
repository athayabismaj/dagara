package id.dagara.app.ui.piutang

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.CustomerReceivableSummaryPage
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.ReceivablePage
import id.dagara.app.data.model.ReceivablePaymentHistoryPage
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.repository.ReceivableRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.AgingBuckets
import id.dagara.app.data.repository.v1.AgingReport
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.theme.DagaraTheme
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class PiutangSingleLoadTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 28)

    private val ownerUser = SessionUser(
        userId = "owner-1",
        tenantId = "tenant-1",
        name = "Pemilik",
        role = "OWNER",
        isActive = true,
        capabilities = ServerCapability.OWNER_DEFAULT_SET,
    )

    @Before
    fun setUp() {
        PiutangTabMemory.lastTab = PiutangTab.TAGIHAN
    }

    @Test
    fun membukaHalamanPiutangPemilikHanyaMengirimPermintaanSatuKali() {
        val counters = CallCounters()
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)

        composeRule.setContent {
            DagaraTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                    PiutangRoute(
                        sessionUser = ownerUser,
                        receivableRepository = fakeReceivableRepo(counters),
                        reportsRepository = fakeReportsRepo(counters),
                        userRepository = fakeUserRepo(counters),
                        initialTab = PiutangTab.TAGIHAN,
                        today = { today },
                        onBack = {},
                        onCustomerDetailClick = {},
                        onAddAdjustmentClick = {},
                        onAddOpeningBalanceClick = {},
                    )
                }
            }
        }

        // Simulasi respons jaringan selesai sebelum transisi NavHost berakhir (STARTED -> RESUMED).
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()

        println(
            "PiutangSingleLoadTest (owner open): " +
                "summary=${counters.summaryCalls}, " +
                "aging=${counters.agingCalls}, " +
                "payments=${counters.paymentsCalls}, " +
                "users=${counters.usersCalls}"
        )

        assertEquals("summary/customers harus 1x", 1, counters.summaryCalls)
        assertEquals("reports/receivables/aging harus 1x", 1, counters.agingCalls)
        assertEquals("receivable-payments belum boleh dimuat sebelum tab dibuka", 0, counters.paymentsCalls)
        assertEquals("users belum boleh dimuat sebelum tab Pembayaran dibuka", 0, counters.usersCalls)
    }

    private class CallCounters {
        var summaryCalls = 0
        var agingCalls = 0
        var paymentsCalls = 0
        var usersCalls = 0
    }

    private class ControlledLifecycleOwner(initial: Lifecycle.State) : LifecycleOwner {
        val registry = LifecycleRegistry(this).apply { currentState = initial }
        override val lifecycle: Lifecycle get() = registry
    }

    private fun fakeReceivableRepo(counters: CallCounters): ReceivableRepository {
        val proxy = Proxy.newProxyInstance(
            ReceivableRepository::class.java.classLoader,
            arrayOf(ReceivableRepository::class.java),
        ) { _, method, _ -> error("Unexpected ReceivableRepository.${method.name}") } as ReceivableRepository
        val customer = CustomerReceivableSummary(
            customerId = "cust-1",
            customerName = "CV Maju",
            totalAmount = BigDecimal(500_000L),
            totalPaid = BigDecimal.ZERO,
            totalRemaining = BigDecimal(500_000L),
            unpaidCount = 1L,
            overdueCount = 0L,
            nearestDueDate = "2027-01-10",
        )
        return object : ReceivableRepository by proxy {
            override suspend fun getCustomerSummaries(page: Int, limit: Int, dueFilter: String?) =
                RepositoryResult.Success(
                    CustomerReceivableSummaryPage(listOf(customer), 1L, page, limit, 1)
                ).also { counters.summaryCalls++ }

            override suspend fun getReceivables(
                page: Int,
                limit: Int,
                customerId: String?,
                status: String?,
                dueFilter: String?,
                dueFrom: String?,
                dueTo: String?,
            ) = RepositoryResult.Success(ReceivablePage(emptyList(), 0L, page, limit, 1))

            override suspend fun getReceivablePaymentsFiltered(
                page: Int,
                limit: Int,
                receivableId: String?,
                customerId: String?,
                method: String?,
                userId: String?,
                entryType: String?,
                search: String?,
                dateFrom: String?,
                dateTo: String?,
            ) = RepositoryResult.Success(
                ReceivablePaymentHistoryPage(emptyList(), 0L, page, limit, 1)
            ).also { counters.paymentsCalls++ }
        }
    }

    private fun fakeReportsRepo(counters: CallCounters): ReportsRepository =
        Proxy.newProxyInstance(
            ReportsRepository::class.java.classLoader,
            arrayOf(ReportsRepository::class.java),
        ) { _, method, _ ->
            if (method.name == "getReceivablesAgingReport") {
                counters.agingCalls++
                RepositoryResult.Success(
                    AgingReport(
                        asOfDate = today.toString(),
                        timezone = "Asia/Jakarta",
                        totals = AgingBuckets(current = 500_000L, totalOutstanding = 500_000L, documentCount = 1L),
                        parties = emptyList(),
                    )
                )
            } else {
                error("Unexpected ReportsRepository.${method.name}")
            }
        } as ReportsRepository

    private fun fakeUserRepo(counters: CallCounters): UserRepository =
        Proxy.newProxyInstance(
            UserRepository::class.java.classLoader,
            arrayOf(UserRepository::class.java),
        ) { _, method, _ ->
            if (method.name == "getUsers") {
                counters.usersCalls++
                RepositoryResult.Success(
                    UserPage(
                        data = listOf(
                            ManagedUser(
                                id = "owner-1",
                                roleId = "r1",
                                roleName = "OWNER",
                                name = "Pemilik",
                                username = "pemilik",
                                email = null,
                                isActive = true,
                                lastLogin = null,
                                createdAt = "2026-01-01T00:00:00Z",
                                userId = "owner-1",
                            )
                        ),
                        total = 1L,
                        page = 1,
                        limit = 100,
                        totalPages = 1,
                    )
                )
            } else {
                error("Unexpected UserRepository.${method.name}")
            }
        } as UserRepository
}
