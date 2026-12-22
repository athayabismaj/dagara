package id.dagara.app.data.repository.v1

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.document.DocumentSessionStore
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.data.local.isolation.TenantLocalIsolationManager
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.remote.NetworkModule
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.repository.RepositoryResult
import java.io.File
import java.math.BigDecimal
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class DocumentSettingsRepositoryAndIsolationTest {

    private lateinit var server: MockWebServer
    private lateinit var settingsApi: SettingsV1Api
    private lateinit var outletApi: OutletV1Api
    private lateinit var db: TbTerminalDatabase
    private lateinit var localSettings: LocalAppSettingsDataSource
    private lateinit var cacheRoot: File
    private lateinit var isolationManager: TenantLocalIsolationManager
    private var activeTenantId: String? = "tenant-a"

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
        cacheRoot = createTempDirectory("doc-isolation-test").toFile()
        activeTenantId = "tenant-a"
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
    fun getDocumentSettingsHandlesUpdatedAtNullAnd404Error() = runBlocking {
        val repo = V1DocumentSettingsRepository(
            settingsApiProvider = { settingsApi },
            localAppSettingsDataSource = localSettings,
            tenantIdProvider = { activeTenantId },
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":{"invoiceTerms":[],"invoiceFooter":null,"fleetOptions":[],"driverInstructions":[],"updatedAt":null}}""",
            ),
        )
        val ok = repo.getDocumentSettings()
        assertTrue(ok is RepositoryResult.Success)
        assertNull((ok as RepositoryResult.Success).data.updatedAt)

        server.enqueue(
            MockResponse().setResponseCode(404).setBody(
                """{"error":{"code":"NOT_FOUND","message":"Belum tersedia"}}""",
            ),
        )
        val missing = repo.getDocumentSettings()
        assertTrue(missing is RepositoryResult.Error)
    }

    @Test
    fun putDocumentSettingsAlwaysSendsAllFourFieldsIncludingNullFooter() = runBlocking {
        val repo = V1DocumentSettingsRepository(
            settingsApiProvider = { settingsApi },
            localAppSettingsDataSource = localSettings,
            tenantIdProvider = { activeTenantId },
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":{"invoiceTerms":["Retur 3 hari"],"invoiceFooter":null,"fleetOptions":[],"driverInstructions":[],"updatedAt":"2026-12-22T10:00:00Z"}}""",
            ),
        )
        val res = repo.updateDocumentSettings(
            DocumentSettings(
                invoiceTerms = listOf("Retur 3 hari"),
                invoiceFooter = null,
                fleetOptions = emptyList(),
                driverInstructions = emptyList(),
            ),
        )
        assertTrue(res is RepositoryResult.Success)

        val recorded = server.takeRequest()
        assertEquals("PUT", recorded.method)
        assertEquals("/api/v1/settings/documents", recorded.path)
        val bodyJson = Json.parseToJsonElement(recorded.body.readUtf8()).jsonObject
        assertTrue(bodyJson.containsKey("invoiceTerms"))
        assertTrue(bodyJson.containsKey("invoiceFooter"))
        assertTrue(bodyJson.containsKey("fleetOptions"))
        assertTrue(bodyJson.containsKey("driverInstructions"))
        assertEquals(JsonNull, bodyJson["invoiceFooter"])
    }

    @Test
    fun branchLabelOmittedWhenNotLoadedAndEmptyStringWhenCleared() = runBlocking {
        val storeRepo = V1StoreSettingsRepository(
            settingsApiProvider = { settingsApi },
            outletApiProvider = { outletApi },
            localAppSettingsDataSource = localSettings,
        )

        val settingsJson = """
            {"data":{"tenantId":"tenant-a","updatedAt":"2026-12-22T09:00:00Z","outlet":{
                "id":"out-1","code":"OUT-1","name":"Toko A","branchLabel":"Cabang Utara"
            }}}
        """.trimIndent()
        val outletJson = """
            {"data":{"id":"out-1","code":"OUT-1","name":"Toko A","branchLabel":"Cabang Utara"}}
        """.trimIndent()

        // Kasus 1: branchLabelSet = false (belum termuat) -> key "branchLabel" tidak boleh dikirim.
        server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(outletJson))
        val resOmit = storeRepo.updateStoreSettings(
            UpdateStoreSettingsCommand(
                storeName = "Toko A",
                address = null,
                phone = null,
                receiptHeader = null,
                receiptFooter = null,
                printerSize = "58mm",
                cashierDiscountLimitPercent = BigDecimal("10"),
                branchLabel = null,
                branchLabelSet = false,
            ),
        )
        assertTrue(resOmit is RepositoryResult.Success)
        server.takeRequest() // GET settings
        server.takeRequest() // PUT settings
        val outletPutOmit = server.takeRequest()
        assertEquals("PUT", outletPutOmit.method)
        val omitObj = Json.parseToJsonElement(outletPutOmit.body.readUtf8()).jsonObject
        assertFalse("branchLabel harus dihilangkan saat belum termuat", omitObj.containsKey("branchLabel"))

        // Kasus 2: branchLabelSet = true dan "" -> server harus menerima "branchLabel": "".
        val clearedOutletJson = """
            {"data":{"id":"out-1","code":"OUT-1","name":"Toko A","branchLabel":null}}
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(settingsJson))
        server.enqueue(MockResponse().setResponseCode(200).setBody(clearedOutletJson))
        val resClear = storeRepo.updateStoreSettings(
            UpdateStoreSettingsCommand(
                storeName = "Toko A",
                address = null,
                phone = null,
                receiptHeader = null,
                receiptFooter = null,
                printerSize = "58mm",
                cashierDiscountLimitPercent = BigDecimal("10"),
                branchLabel = "",
                branchLabelSet = true,
            ),
        )
        assertTrue(resClear is RepositoryResult.Success)
        server.takeRequest()
        server.takeRequest()
        val outletPutClear = server.takeRequest()
        val clearObj = Json.parseToJsonElement(outletPutClear.body.readUtf8()).jsonObject
        assertTrue("branchLabel harus dikirim saat dikosongkan pemilik", clearObj.containsKey("branchLabel"))
        assertEquals("", clearObj["branchLabel"]?.jsonPrimitive?.content)
    }

    @Test
    fun tenantSwitchClearsDocumentSettingsBranchLabelDraftsAndTempPdfs() = runBlocking {
        // Usaha A menyimpan pengaturan dokumen, cabang, draf surat jalan, dan PDF sementara.
        localSettings.setActiveTenant("tenant-a", "TA", "Usaha A")
        localSettings.setCachedDocumentSettings(
            tenantId = "tenant-a",
            settings = DocumentSettings(
                invoiceTerms = listOf("Syarat khusus A"),
                invoiceFooter = "Footer A",
                fleetOptions = listOf("Truk A"),
                driverInstructions = listOf("Instruksi A"),
                updatedAt = "2026-12-22T08:00:00Z",
            ),
        )
        localSettings.setCachedStoreConfig(
            id.dagara.app.data.model.StoreSettings(
                id = "tenant-a",
                storeName = "Toko A",
                branchLabel = "Cabang A",
            ),
        )
        DocumentSessionStore.putDraft("tenant-a", "TRX-001", "Draf surat jalan A")
        val tempPdf = File(File(cacheRoot, DocumentSessionStore.TEMP_DOCUMENTS_DIR), "faktur-a.pdf").apply {
            parentFile?.mkdirs()
            writeText("pdf-a")
        }
        assertTrue(tempPdf.exists())
        assertNotNull(localSettings.getCachedDocumentSettings("tenant-a"))

        // Sebelum wipe pun, pembacaan dengan tenant-b tidak boleh mengembalikan data tenant-a.
        assertNull(localSettings.getCachedDocumentSettings("tenant-b"))
        assertNull(DocumentSessionStore.getDraft<String>("tenant-b", "TRX-001"))

        // Pindah ke usaha B -> seluruh data dokumen, cabang, draf, dan PDF sementara usaha A bersih.
        val result = isolationManager.prepareForTenant(
            targetTenantId = "tenant-b",
            targetTenantCode = "TB",
            targetTenantName = "Usaha B",
        )
        assertTrue(result is TenantIsolationResult.ClearedAndAllowed)
        assertNull(localSettings.getCachedDocumentSettings("tenant-a"))
        assertNull(localSettings.getCachedDocumentSettings("tenant-b"))
        assertEquals("", localSettings.getCachedStoreConfig().storeName)
        assertNull(localSettings.getCachedStoreConfig().branchLabel)
        assertNull(DocumentSessionStore.getDraft<String>("tenant-a", "TRX-001"))
        assertFalse(tempPdf.exists())
    }
}
