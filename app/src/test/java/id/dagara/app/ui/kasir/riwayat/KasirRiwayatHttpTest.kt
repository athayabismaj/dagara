package id.dagara.app.ui.kasir.riwayat

import androidx.lifecycle.viewModelScope
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.remote.NetworkModule
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.TransactionV1Api
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.V1CashReconciliationRepository
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.transaksi.SalesHistoryFilterDraft
import id.dagara.app.ui.transaksi.SalesHistorySort
import id.dagara.app.ui.transaksi.SalesPaymentMethodFilter
import id.dagara.app.ui.transaksi.SalesStatusFilter
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Riwayat penjualan kasir lewat HTTP: yang dikirim ke server dan jawaban yang dibaca. */
@OptIn(ExperimentalCoroutinesApi::class)
class KasirRiwayatHttpTest {
    private val http = MockWebServer()
    private var vm: KasirRiwayatViewModel? = null

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        http.start()
    }

    @After fun tearDown() {
        vm?.viewModelScope?.cancel()
        http.shutdown()
        Dispatchers.resetMain()
    }

    private val repository by lazy {
        val api = Retrofit.Builder().baseUrl(http.url("/"))
            .addConverterFactory(NetworkModule.NETWORK_JSON.asConverterFactory("application/json".toMediaType()))
            .build().create(TransactionV1Api::class.java)
        val noSessions = Proxy.newProxyInstance(CashSessionV1Api::class.java.classLoader, arrayOf(CashSessionV1Api::class.java)) { _, method, _ ->
            throw AssertionError("tidak dipakai: ${method.name}")
        } as CashSessionV1Api
        V1CashReconciliationRepository({ noSessions }, { "dev-1" }, { "kasir-1" }, transactionApiProvider = { api })
    }

    private suspend fun history() = KasirRiwayatViewModel(
        KasirRiwayatSources(repository, phone = null, { CashierShift.None }, { false }, { emptyList() }, { LocalDate.parse("2026-12-22") }),
    ).also { vm = it; it.awaitLoaded() }

    private suspend fun KasirRiwayatViewModel.awaitLoaded() = withTimeout(5_000) { uiState.first { !it.list.isLoading && it.list.items.isNotEmpty() } }.list

    private fun answer(body: String) = http.enqueue(MockResponse().setResponseCode(200).setBody(body))

    private fun nextUrl(): HttpUrl = checkNotNull(http.takeRequest(5, TimeUnit.SECONDS)?.requestUrl)

    @Test fun `saringan dan urutan dikirim ke server, dan urutan jawabannya tidak diacak`() = runBlocking {
        repeat(3) { answer(THREE_SALES) }
        val vm = history()
        nextUrl().let { url ->
            assertEquals("/api/v1/sales/transactions", url.encodedPath)
            assertEquals(listOf("1", "2026-12-22", "2026-12-22", "newest", "true"), listOf("page", "startDate", "endDate", "sort", "includeSummary").map(url::queryParameter))
            // Server sudah membatasi kasir pada notanya sendiri.
            assertNull(url.queryParameter("cashierId"))
            assertNull(url.queryParameter("flags"))
        }

        vm.applyFilter(SalesHistoryFilterDraft(sort = SalesHistorySort.NO_STRUK))
        val list = vm.awaitLoaded()
        assertEquals("receipt_number", nextUrl().queryParameter("sort"))
        assertEquals(listOf("STR-22122026-001", "STR-22122026-002", "STR-01122026-001"), list.items.map { it.receiptId })
        assertEquals(listOf(300_000L, 2L, 1L), list.summary?.let { listOf(it.totalAmount, it.transactionCount, it.voidedCount) })
        assertEquals(100_000L, list.dailyTotals["2026-12-22"]?.totalAmount)

        vm.applyFilter(SalesHistoryFilterDraft(status = SalesStatusFilter.DIREFUND, paymentMethod = SalesPaymentMethodFilter.TEMPO, sort = SalesHistorySort.NOMINAL_TERBESAR))
        vm.awaitLoaded()
        assertEquals(listOf("REFUNDED", "TEMPO", "amount_desc"), nextUrl().let { url -> listOf("status", "paymentMethod", "sort").map(url::queryParameter) })
    }

    @Test fun `semua tanggal tidak mengirim batas tanggal`() = runBlocking {
        repeat(2) { answer(THREE_SALES) }
        val vm = history()
        nextUrl()
        vm.applyPeriod(KeuanganPeriodPreset.SEMUA, LocalDate.MIN, LocalDate.MIN)
        vm.awaitLoaded()
        nextUrl().let { url -> assertEquals(listOf(null, null), listOf("startDate", "endDate").map(url::queryParameter)) }
    }

    @Test fun `kasir dan pemilik membaca nota yang sama dari jawaban server`() = runBlocking {
        repeat(2) { answer(LIVE_ANSWER) }
        val mine = history().uiState.value.list.items.single()
        nextUrl()
        assertEquals("01a26eb6-0f00-7750-89ad-4ef71f26b404", mine.cashierId)
        assertEquals("TRX-13122026-01-002", mine.receiptId)
        assertEquals(BigDecimal.valueOf(6_233_760), mine.total)

        val forOwner = repository.getTransactions(page = 1, limit = 50, sessionId = null, cashierId = mine.cashierId) as RepositoryResult.Success
        assertEquals(mine.cashierId, nextUrl().queryParameter("cashierId"))
        assertEquals(mine, forOwner.data.data.single())
    }

    private companion object {
        val LIVE_ANSWER = """
    {
      "data": [
        {
          "id": "01a26eb6-308a-7229-ae03-070dc039a424",
          "outletId": "01a26eb6-0c0b-7dfb-9238-b09bcba4ce12",
          "outletName": "Terminal Barokah Jaya",
          "terminalId": "01a26eb6-0f0c-7db6-ad0f-5962cc03da3e",
          "terminalCode": "01",
          "cashSessionId": "01a26eb6-305c-7f65-8f5f-dab492d5e57b",
          "receiptNumber": "TRX-13122026-01-002",
          "cashierUserId": "01a26eb6-0f00-7750-89ad-4ef71f26b404",
          "cashierName": "Budi Santoso",
          "customerId": null,
          "customerName": null,
          "status": "PAID",
          "paymentType": "PAID",
          "paymentMethods": ["QRIS"],
          "priceTierBasis": "RETAIL",
          "grossSubtotal": 5616000,
          "totalDiscount": 0,
          "taxAmount": 617760,
          "roundingAmount": 0,
          "total": 6233760,
          "paidAmount": 6233760,
          "remainingAmount": 0,
          "dueDate": null,
          "occurredAt": "2026-12-13T03:20:00Z",
          "finalizedAt": null,
          "quotationId": null,
          "pricingSource": "CATALOG",
          "notes": "Penjualan harian demo",
          "createdAt": "2026-12-13T09:22:43Z"
        }
      ],
      "meta": { "page": 1, "limit": 50, "total": 1, "totalPages": 1 }
    }
        """.trimIndent()

        val THREE_SALES = """
    {
      "data": [
        {
          "id": "tx-1",
          "receiptNumber": "STR-22122026-001",
          "cashSessionId": "sess-1",
          "cashierUserId": "u-kasir",
          "cashierName": "Rina",
          "status": "PAID",
          "paymentType": "PAID",
          "paymentMethods": ["CASH"],
          "total": 100000,
          "paidAmount": 100000,
          "remainingAmount": 0,
          "occurredAt": "2026-12-22T10:00:00Z",
          "createdAt": "2026-12-22T10:00:00Z"
        },
        {
          "id": "tx-2",
          "receiptNumber": "STR-22122026-002",
          "cashSessionId": "sess-1",
          "cashierUserId": "u-kasir",
          "cashierName": "Rina",
          "status": "VOIDED",
          "paymentType": "PAID",
          "paymentMethods": ["QRIS"],
          "total": 50000,
          "paidAmount": 50000,
          "remainingAmount": 0,
          "occurredAt": "2026-12-22T09:00:00Z",
          "createdAt": "2026-12-22T09:00:00Z"
        },
        {
          "id": "tx-3",
          "receiptNumber": "STR-01122026-001",
          "cashSessionId": "sess-0",
          "cashierUserId": "u-kasir",
          "cashierName": "Rina",
          "status": "UNPAID",
          "paymentType": "TEMPO",
          "paymentMethods": ["TEMPO"],
          "total": 200000,
          "paidAmount": 0,
          "remainingAmount": 200000,
          "occurredAt": "2026-12-01T08:00:00Z",
          "createdAt": "2026-12-01T08:00:00Z"
        }
      ],
      "meta": {
        "page": 1,
        "limit": 50,
        "total": 3,
        "totalPages": 1,
        "summary": {
          "totalAmount": 300000,
          "transactionCount": 2,
          "voidedCount": 1,
          "unpaidAmount": 200000,
          "unpaidCount": 1
        },
        "dailyTotals": [
          {"date": "2026-12-22", "totalAmount": 100000, "transactionCount": 1, "voidedCount": 1},
          {"date": "2026-12-01", "totalAmount": 200000, "transactionCount": 1, "voidedCount": 0}
        ]
      }
    }
        """.trimIndent()
    }
}
