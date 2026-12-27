package id.dagara.app.data.repository.v1

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.remote.v1.ProductDataDto
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.kasir.pelanggan.TambahPelangganSheet
import id.dagara.app.ui.syncreviews.SyncReviewDetailState
import id.dagara.app.ui.syncreviews.components.SyncReviewDetailSheet
import id.dagara.app.ui.syncreviews.components.SyncReviewSheetActions
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LightDagaraColors
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Pemilik harus tahu bahwa nota tertahan karena pelanggannya dibuat kasir sebagai kontraktor. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h920dp-mdpi")
class ContractorOriginReviewTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var server: MockWebServer
    private val semen = ProductDataDto(
        id = "semen", name = "Semen", baseUnitId = "sak", priceRetail = 65_000, priceContractor = 60_000,
        secondaryUnitId = "palet", secondaryUnitFactor = "40",
    )
    private val paku = ProductDataDto(id = "paku", name = "Paku", baseUnitId = "kg", priceRetail = 20_000, priceContractor = 18_000)
    private var productError = false

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() = server.shutdown()

    private fun load(diffs: String, customerRef: String = """{"clientGeneratedId":"cust-local"}""", reason: String = "OFFLINE_PRICE_CONFLICT"): OwnerSyncReviewItem {
        server.enqueue(
            MockResponse().setBody(
                """{"data":{"id":"rev-1","kind":"CHECKOUT","status":"PENDING","reasonCode":"$reason",
                   "createdAt":"2026-12-24T03:00:00Z","cashierName":"Rani",
                   "payload":{"receiptNumber":"TRX-1","customerRef":$customerRef},"details":{"diffs":[$diffs]}}}"""
            )
        )
        val api = Retrofit.Builder().baseUrl(server.url("/"))
            .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
            .build().create(SyncV1Api::class.java)
        val repository = V1OwnerSyncReviewRepository(
            syncApiProvider = { api },
            deviceIdProvider = { "owner-hp" },
            productLoader = { id ->
                if (productError) error("server terputus")
                listOf(semen, paku).find { it.id == id }
            },
        )
        return (runBlocking { repository.getReviewDetail("rev-1") } as RepositoryResult.Success).data
    }

    private fun diff(product: String, unit: String, qty: String, paid: Long, serverAmount: Long) =
        """{"productId":"$product","unitId":"$unit","quantity":"$qty","clientGrossAmount":$paid,"serverGrossAmount":$serverAmount}"""

    @Test
    fun everyLinePaidAtContractorPrice_isExplained_includingSecondaryUnitAndFraction() {
        val review = load(
            diff("semen", "sak", "2.0000", 120_000, 130_000) + "," +
                diff("semen", "palet", "1.0000", 2_400_000, 2_600_000) + "," +
                diff("paku", "kg", "0.5000", 9_000, 10_000)
        )
        assertTrue(review.customerMadeAsContractor)

        composeRule.setContent { DagaraTheme { Dialog(review) } }
        composeRule.onNodeWithTag("sync-review-contractor-note", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pelanggan ini aslinya dibuat sebagai kontraktor").assertIsDisplayed()
    }

    @Test
    fun ordinaryPriceChange_isNotCalledContractor() {
        val review = load(diff("semen", "sak", "2.0000", 120_000, 130_000) + "," + diff("paku", "kg", "1.0000", 19_000, 20_000))
        assertFalse(review.customerMadeAsContractor)

        composeRule.setContent { DagaraTheme { Dialog(review) } }
        composeRule.onNodeWithTag("sync-review-contractor-note", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun customerKnownByServer_otherReason_orMissingPrices_isNotGuessed() {
        val paidContractor = diff("semen", "sak", "2.0000", 120_000, 130_000)
        assertFalse(load(paidContractor, customerRef = """{"serverId":"cust-1"}""").customerMadeAsContractor)
        assertFalse(load(paidContractor, reason = "OFFLINE_STOCK_INSUFFICIENT").customerMadeAsContractor)
        assertFalse(load(diff("lain", "sak", "2.0000", 120_000, 130_000)).customerMadeAsContractor)
        productError = true
        val review = load(paidContractor)
        assertFalse(review.customerMadeAsContractor)
        assertEquals("rev-1", review.id)
    }

    @Test
    fun quickAddCustomer_doesNotOfferContractor() {
        composeRule.setContent { DagaraTheme { TambahPelangganSheet(initialQuery = "", isSaving = false, error = null, onSave = { _, _, _ -> }, onDismiss = {}) } }
        composeRule.onNodeWithText("Tambah pelanggan").assertIsDisplayed()
        composeRule.onNodeWithText("Pelanggan proyek / kontraktor").assertDoesNotExist()
        composeRule.onNodeWithText("Disimpan sebagai pelanggan biasa. Kontraktor hanya bisa ditambahkan pemilik.").assertExists()
    }

    @androidx.compose.runtime.Composable
    private fun Dialog(review: OwnerSyncReviewItem) = SyncReviewDetailSheet(
        state = SyncReviewDetailState(review, isLoading = false),
        isTablet = false,
        colors = LightDagaraColors,
        actions = SyncReviewSheetActions(),
    )
}
