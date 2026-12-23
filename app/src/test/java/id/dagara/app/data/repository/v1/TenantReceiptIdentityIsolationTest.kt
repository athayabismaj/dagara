package id.dagara.app.data.repository.v1

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.ReceiptIdentityExtras
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.document.DocumentSessionStore
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.data.local.isolation.TenantLocalIsolationManager
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.remote.NetworkModule
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.catalog.CatalogSyncRepository
import id.dagara.app.ui.common.ReceiptIdentityUi
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.piutang.WhatsAppMessageFormat
import id.dagara.app.ui.piutang.buildPiutangWhatsAppMessage
import id.dagara.app.ui.salestransactions.buildReceiptShareText
import id.dagara.app.ui.transaksi.detail.buildReceiptWhatsAppMessage
import id.dagara.app.ui.transaksi.faktur.InvoiceA5Fonts
import id.dagara.app.ui.transaksi.faktur.InvoiceA5Renderer
import id.dagara.app.ui.transaksi.faktur.InvoiceA5TextRecord
import id.dagara.app.ui.transaksi.faktur.buildInvoiceA5Data
import id.dagara.app.ui.transaksi.faktur.writeInvoiceA5VectorPdf14
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TenantReceiptIdentityIsolationTest {

    private lateinit var server: MockWebServer
    private lateinit var settingsApi: SettingsV1Api
    private lateinit var outletApi: OutletV1Api
    private lateinit var db: TbTerminalDatabase
    private lateinit var localSettings: LocalAppSettingsDataSource
    private lateinit var cacheRoot: File
    private lateinit var isolationManager: TenantLocalIsolationManager
    private var activeTenantId: String? = TENANT_A_ID

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(NetworkModule.NETWORK_JSON.asConverterFactory("application/json".toMediaType()))
            .build()
        settingsApi = retrofit.create(SettingsV1Api::class.java)
        outletApi = retrofit.create(OutletV1Api::class.java)

        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        localSettings = LocalAppSettingsDataSource(db.appSettingDao())
        cacheRoot = createTempDirectory("receipt-identity-isolation").toFile()
        activeTenantId = TENANT_A_ID
        isolationManager = TenantLocalIsolationManager(
            database = db,
            localAppSettingsDataSource = localSettings,
            offlinePinVerifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 50),
            cacheDirectoriesProvider = { listOf(cacheRoot) },
            filesDirProvider = { cacheRoot },
            clearDocumentDraftsAction = {
                DocumentSessionStore.clearAllDrafts()
                DocumentSessionStore.clearTempDocumentFiles(cacheRoot)
            },
        )
    }

    @After
    fun tearDown() {
        DocumentSessionStore.clearAllDrafts()
        server.shutdown()
        db.close()
        cacheRoot.deleteRecursively()
    }

    @Test
    fun tenantSwitchOffline_receiptIdentityStoreAndMessagesNeverLeakTenantA() = runBlocking {
        seedTenantA()

        // Pastikan sebelum switch, observer dengan tenantId usaha A memuat data A.
        assertEquals(BANK_A_NUMBER, CatalogSyncRepository.decodeBankAccounts(
            localSettings.observeReceiptIdentityExtras(TENANT_A_ID).first().bankAccountsJson
        ).first().accountNumber)
        assertEquals(ADDRESS_A, localSettings.observeCachedStoreConfig(TENANT_A_ID).first().address)
        assertEquals(PHONE_A, localSettings.observeCachedStoreConfig(TENANT_A_ID).first().phone)

        // Sebelum wipe pun, pembacaan untuk usaha B tidak boleh mengembalikan rekening/alamat/telepon A.
        assertTrue(localSettings.observeReceiptIdentityExtras(TENANT_B_ID).first().bankAccountsJson.isNullOrBlank())
        assertEquals("", localSettings.observeCachedStoreConfig(TENANT_B_ID).first().storeName)
        assertEquals(null, localSettings.observeCachedStoreConfig(TENANT_B_ID).first().address)
        assertEquals(null, localSettings.observeCachedStoreConfig(TENANT_B_ID).first().phone)

        // Pindah usaha A -> B (bersih).
        val switchRes = isolationManager.prepareForTenant(
            targetTenantId = TENANT_B_ID,
            targetTenantCode = "TB",
            targetTenantName = "Usaha B",
        )
        assertTrue(switchRes is TenantIsolationResult.ClearedAndAllowed)
        activeTenantId = TENANT_B_ID

        // Simulasikan offline: server tidak dapat dijangkau / 503.
        val storeRepo = V1StoreSettingsRepository(
            settingsApiProvider = { settingsApi },
            outletApiProvider = { outletApi },
            localAppSettingsDataSource = localSettings,
        )
        val docRepo = V1DocumentSettingsRepository(
            settingsApiProvider = { settingsApi },
            localAppSettingsDataSource = localSettings,
            tenantIdProvider = { activeTenantId },
        )
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":{"code":"SERVICE_UNAVAILABLE","message":"Offline"}}"""))
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":{"code":"SERVICE_UNAVAILABLE","message":"Offline"}}"""))
        storeRepo.getStoreSettings()
        docRepo.getDocumentSettings()

        // Bangun state yang di-provide ke LocalReceiptIdentity, LocalStoreIdentity, LocalDocumentProfile.
        val storeB = localSettings.observeCachedStoreConfig(TENANT_B_ID).first()
        val extrasB = localSettings.observeReceiptIdentityExtras(TENANT_B_ID).first()
        val docsB = localSettings.observeCachedDocumentSettings(TENANT_B_ID).first()
        val receiptIdentityB = ReceiptIdentityUi(
            outletId = extrasB.outletId,
            showLogoOnReceipt = extrasB.showLogoOnReceipt,
            bankAccounts = CatalogSyncRepository.decodeBankAccounts(extrasB.bankAccountsJson),
        )
        val profileB = DocumentBusinessProfile(
            storeName = storeB.storeName,
            branchLabel = storeB.branchLabel,
            address = storeB.address,
            phone = storeB.phone,
            bankAccounts = receiptIdentityB.bankAccounts,
            invoiceTerms = docsB?.invoiceTerms.orEmpty(),
            invoiceFooter = docsB?.invoiceFooter,
            fleetOptions = docsB?.fleetOptions.orEmpty(),
            driverInstructions = docsB?.driverInstructions.orEmpty(),
        )

        assertTrue("Rekening usaha B offline harus kosong", receiptIdentityB.bankAccounts.isEmpty())
        assertEquals(null, storeB.address)
        assertEquals(null, storeB.phone)

        assertOutputsContainNoTenantAData(
            receiptWa = buildReceiptWhatsAppMessage(sampleTx(), profileB),
            receiptShare = buildReceiptShareText(sampleTx(), storeB.displayStoreName(), receiptIdentityB.bankAccounts),
            piutangRingkas = buildPiutangWhatsAppMessage(
                customerName = "Pelanggan B",
                storeName = storeB.displayStoreName(),
                totalRemaining = 500_000L,
                unpaidInvoices = listOf(sampleReceivable()),
                nearestDueDate = "2026-12-30",
                format = WhatsAppMessageFormat.RINGKAS,
                bankAccounts = receiptIdentityB.bankAccounts,
            ),
            piutangRincian = buildPiutangWhatsAppMessage(
                customerName = "Pelanggan B",
                storeName = storeB.displayStoreName(),
                totalRemaining = 500_000L,
                unpaidInvoices = listOf(sampleReceivable()),
                nearestDueDate = "2026-12-30",
                format = WhatsAppMessageFormat.RINCIAN_NOTA,
                bankAccounts = receiptIdentityB.bankAccounts,
            ),
            invoiceA5Text = renderInvoiceA5Text(sampleTx(), profileB),
        )
    }

    @Test
    fun tenantSwitchOnline_receiptIdentityStoreAndMessagesUseOnlyTenantB() = runBlocking {
        seedTenantA()

        val switchRes = isolationManager.prepareForTenant(
            targetTenantId = TENANT_B_ID,
            targetTenantCode = "TB",
            targetTenantName = "Usaha B",
        )
        assertTrue(switchRes is TenantIsolationResult.ClearedAndAllowed)
        activeTenantId = TENANT_B_ID

        val storeRepo = V1StoreSettingsRepository(
            settingsApiProvider = { settingsApi },
            outletApiProvider = { outletApi },
            localAppSettingsDataSource = localSettings,
        )
        val docRepo = V1DocumentSettingsRepository(
            settingsApiProvider = { settingsApi },
            localAppSettingsDataSource = localSettings,
            tenantIdProvider = { activeTenantId },
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "tenantId": "$TENANT_B_ID",
                    "updatedAt": "2026-12-22T10:00:00Z",
                    "outlet": {
                      "id": "out-b",
                      "code": "OUT-B",
                      "name": "$STORE_B_NAME",
                      "address": "$ADDRESS_B",
                      "phone": "$PHONE_B",
                      "branchLabel": "Cabang Beta",
                      "bankAccounts": [
                        {
                          "id": "bank-b-1",
                          "bankName": "Mandiri",
                          "accountNumber": "$BANK_B_NUMBER",
                          "accountHolder": "$BANK_B_HOLDER",
                          "sortOrder": 1
                        }
                      ]
                    }
                  }
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "invoiceTerms": ["Garansi toko B"],
                    "invoiceFooter": "Terima kasih Usaha B",
                    "fleetOptions": [],
                    "driverInstructions": [],
                    "updatedAt": "2026-12-22T10:00:00Z"
                  }
                }
                """.trimIndent(),
            ),
        )

        assertTrue(storeRepo.getStoreSettings() is RepositoryResult.Success)
        assertTrue(docRepo.getDocumentSettings() is RepositoryResult.Success)

        val storeB = localSettings.observeCachedStoreConfig(TENANT_B_ID).first()
        val extrasB = localSettings.observeReceiptIdentityExtras(TENANT_B_ID).first()
        val docsB = localSettings.observeCachedDocumentSettings(TENANT_B_ID).first()
        val receiptIdentityB = ReceiptIdentityUi(
            outletId = extrasB.outletId,
            showLogoOnReceipt = extrasB.showLogoOnReceipt,
            bankAccounts = CatalogSyncRepository.decodeBankAccounts(extrasB.bankAccountsJson),
        )
        val profileB = DocumentBusinessProfile(
            storeName = storeB.storeName,
            branchLabel = storeB.branchLabel,
            address = storeB.address,
            phone = storeB.phone,
            bankAccounts = receiptIdentityB.bankAccounts,
            invoiceTerms = docsB?.invoiceTerms.orEmpty(),
            invoiceFooter = docsB?.invoiceFooter,
            fleetOptions = docsB?.fleetOptions.orEmpty(),
            driverInstructions = docsB?.driverInstructions.orEmpty(),
        )

        assertEquals(listOf(BANK_B_NUMBER), receiptIdentityB.bankAccounts.map { it.accountNumber })
        assertEquals(ADDRESS_B, storeB.address)
        assertEquals(PHONE_B, storeB.phone)

        val receiptWa = buildReceiptWhatsAppMessage(sampleTx(), profileB)
        val receiptShare = buildReceiptShareText(sampleTx(), storeB.displayStoreName(), receiptIdentityB.bankAccounts)
        val piutangRingkas = buildPiutangWhatsAppMessage(
            customerName = "Pelanggan B",
            storeName = storeB.displayStoreName(),
            totalRemaining = 500_000L,
            unpaidInvoices = listOf(sampleReceivable()),
            nearestDueDate = "2026-12-30",
            format = WhatsAppMessageFormat.RINGKAS,
            bankAccounts = receiptIdentityB.bankAccounts,
        )
        val piutangRincian = buildPiutangWhatsAppMessage(
            customerName = "Pelanggan B",
            storeName = storeB.displayStoreName(),
            totalRemaining = 500_000L,
            unpaidInvoices = listOf(sampleReceivable()),
            nearestDueDate = "2026-12-30",
            format = WhatsAppMessageFormat.RINCIAN_NOTA,
            bankAccounts = receiptIdentityB.bankAccounts,
        )

        val invoiceA5Text = renderInvoiceA5Text(sampleTx(), profileB)
        assertOutputsContainNoTenantAData(receiptWa, receiptShare, piutangRingkas, piutangRincian, invoiceA5Text)
        assertTrue(receiptWa.contains(STORE_B_NAME))
        assertTrue(receiptShare.contains(BANK_B_NUMBER))
        assertTrue(piutangRingkas.contains(BANK_B_NUMBER))
        assertTrue(piutangRincian.contains(BANK_B_NUMBER))
        assertTrue(invoiceA5Text.contains(BANK_B_NUMBER))
        assertTrue(invoiceA5Text.contains(ADDRESS_B))
        assertTrue(invoiceA5Text.contains(PHONE_B))
    }

    private suspend fun seedTenantA() {
        localSettings.setActiveTenant(TENANT_A_ID, "TA", STORE_A_NAME)
        localSettings.setCachedStoreConfig(
            StoreSettings(
                id = TENANT_A_ID,
                storeName = STORE_A_NAME,
                branchLabel = "Cabang Alfa",
                address = ADDRESS_A,
                phone = PHONE_A,
            ),
        )
        localSettings.setReceiptIdentityExtras(
            ReceiptIdentityExtras(
                outletId = "out-a",
                bankAccountsJson = CatalogSyncRepository.encodeBankAccounts(
                    listOf(
                        ReceiptBankAccountDto(
                            id = "bank-a-1",
                            bankName = "BCA",
                            accountNumber = BANK_A_NUMBER,
                            accountHolder = BANK_A_HOLDER,
                            sortOrder = 1,
                        ),
                    ),
                ),
            ),
        )
        localSettings.setCachedDocumentSettings(
            tenantId = TENANT_A_ID,
            settings = DocumentSettings(
                invoiceTerms = listOf("Syarat Alfa"),
                invoiceFooter = "Footer Alfa",
                fleetOptions = listOf("Truk Alfa"),
                driverInstructions = listOf("Instruksi Alfa"),
                updatedAt = "2026-12-22T08:00:00Z",
            ),
        )
    }

    private fun renderInvoiceA5Text(tx: CashTransactionDetail, profile: DocumentBusinessProfile): String {
        val data = buildInvoiceA5Data(tx, profile, printedAtText = "22 Des 2026, 17.45")
        val fonts = InvoiceA5Fonts.default()
        val plan = InvoiceA5Renderer.planDocument(data, fonts)
        val records = mutableListOf<InvoiceA5TextRecord>()
        ByteArrayOutputStream().use { baos ->
            writeInvoiceA5VectorPdf14(plan, fonts, baos) { records += it }
        }
        return records.joinToString("\n") { it.text }
    }

    private fun assertOutputsContainNoTenantAData(
        receiptWa: String,
        receiptShare: String,
        piutangRingkas: String,
        piutangRincian: String,
        invoiceA5Text: String,
    ) {
        val forbidden = listOf(STORE_A_NAME, ADDRESS_A, PHONE_A, BANK_A_NUMBER, BANK_A_HOLDER)
        listOf(
            "receiptWa" to receiptWa,
            "receiptShare" to receiptShare,
            "piutangRingkas" to piutangRingkas,
            "piutangRincian" to piutangRincian,
            "invoiceA5Pdf" to invoiceA5Text,
        ).forEach { (label, text) ->
            forbidden.forEach { secret ->
                assertFalse("$label usaha B tidak boleh memuat '$secret'", text.contains(secret))
            }
        }
    }

    private fun sampleTx() = CashTransactionDetail(
        id = "tx-b-1",
        receiptId = "TRX-22122026-01-001",
        sessionId = "ses-1",
        customerId = "cust-1",
        customerName = "Pelanggan B",
        cashierName = "Kasir B",
        paymentMethods = listOf("TEMPO"),
        type = "SALE",
        status = "COMPLETED",
        grossSubtotal = BigDecimal("500000"),
        totalDiscountAmount = BigDecimal.ZERO,
        total = BigDecimal("500000"),
        paidAmount = BigDecimal.ZERO,
        amountTendered = BigDecimal.ZERO,
        changeAmount = BigDecimal.ZERO,
        createdAt = "2026-12-22T03:00:00Z",
        receivableId = "rec-b-1",
        receivableRemainingAmount = BigDecimal("500000"),
        items = listOf(
            CashTransactionItem(
                productId = "p-1",
                productName = "Semen B",
                unitId = "u-1",
                unitName = "zak",
                quantity = BigDecimal("10"),
                priceAtTransaction = BigDecimal("50000"),
                subtotal = BigDecimal("500000"),
            ),
        ),
    )

    private fun sampleReceivable() = Receivable(
        id = "rec-b-1",
        customerId = "cust-1",
        customerName = "Pelanggan B",
        transactionId = "tx-b-1",
        source = "SALE",
        receivableNumber = "PIU-B-001",
        debtDate = "2026-12-22",
        dueDate = "2026-12-30",
        amount = BigDecimal("500000"),
        paidAmount = BigDecimal.ZERO,
        remainingAmount = BigDecimal("500000"),
        status = "UNPAID",
        legacyInvoiceNumber = null,
        notes = null,
        createdBy = "user-b",
        isActive = true,
        createdAt = "2026-12-22T03:00:00Z",
    )

    companion object {
        private const val TENANT_A_ID = "tenant-a"
        private const val TENANT_B_ID = "tenant-b"
        private const val STORE_A_NAME = "TB Alfa Utama"
        private const val ADDRESS_A = "Jl. Alfa Rahasia No. 99"
        private const val PHONE_A = "081111119999"
        private const val BANK_A_NUMBER = "111222333444"
        private const val BANK_A_HOLDER = "PT Alfa Sejahtera"

        private const val STORE_B_NAME = "TB Beta Baru"
        private const val ADDRESS_B = "Jl. Beta Terbuka No. 12"
        private const val PHONE_B = "082222228888"
        private const val BANK_B_NUMBER = "999888777666"
        private const val BANK_B_HOLDER = "CV Beta Mandiri"
    }
}
