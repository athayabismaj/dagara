package id.dagara.app.data.local.isolation

import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.database.PendingSubmissionScopes
import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TenantRecoveryEscapeHatchControllerTest {
    private lateinit var db: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private lateinit var verifierStore: InMemoryOfflinePinVerifierStore
    private lateinit var cacheRoot: File
    private lateinit var isolationManager: TenantLocalIsolationManager
    private lateinit var pinVerifier: TenantRecoveryPinVerifier
    private lateinit var exporter: LocalTenantEmergencyExporter

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = LocalAppSettingsDataSource(db.appSettingDao())
        verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 50)
        cacheRoot = createTempDirectory("escape-hatch-test").toFile()
        isolationManager = TenantLocalIsolationManager(
            database = db,
            localAppSettingsDataSource = settings,
            offlinePinVerifierStore = verifierStore,
            cacheDirectoriesProvider = { listOf(cacheRoot) },
            filesDirProvider = { cacheRoot },
            ioDispatcher = Dispatchers.Unconfined,
        )
        pinVerifier = TenantRecoveryPinVerifier(
            verifierStore = verifierStore,
            ioDispatcher = Dispatchers.Unconfined,
            cryptoDispatcher = Dispatchers.Unconfined,
        )
        exporter = LocalTenantEmergencyExporter(
            database = db,
            appVersionProvider = { "1.0.0" },
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        db.close()
        cacheRoot.deleteRecursively()
    }

    private suspend fun seedBlockedOldTenant(withOwnerVerifier: Boolean): TenantIsolationResult.Blocked {
        settings.setActiveTenant("tenant-old", "TOKO-LAMA", "Toko Lama")
        db.productDao().upsert(LocalProductEntity(clientGeneratedId = "p-1", name = "Cat Tembok"))
        db.cashSessionDao().upsert(
            LocalCashSessionEntity(
                tenantId = "tenant-old",
                clientGeneratedId = "cs-1",
                cashierUserId = "kasir-1",
                status = "OPEN",
                syncStatus = SyncStatus.PENDING,
            )
        )
        db.syncQueueDao().enqueue(
            SyncQueueEntity(
                tenantId = "tenant-old",
                entityType = SyncEntityType.CASH_SESSION,
                entityLocalId = 1L,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.PENDING,
            )
        )
        if (withOwnerVerifier) {
            val ownerRecord = verifierStore.deriveVerifierRecord(
                userId = "tenant-old:owner-1",
                pin = "246810",
                verifiedAtMillis = 1_800_000_000_000L,
                verifiedAtElapsedMillis = 10_000L,
                verifiedAtBootCount = 1L,
            )!!.copy(tenantId = "tenant-old", role = "OWNER", displayName = "Pemilik Lama")
            verifierStore.saveTenantRecoveryVerifier(ownerRecord)
        }
        return isolationManager.prepareForTenant("tenant-new", "TOKO-BARU", "Toko Baru") as TenantIsolationResult.Blocked
    }

    private suspend fun exportAs(role: String): String {
        val blocked = seedBlockedOldTenant(withOwnerVerifier = false)
        db.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "owner-1",
                scope = PendingSubmissionScopes.purchaseCreate("tenant-old"),
                idempotencyKey = "k-beli",
                intentJson = """{"price":46500}""",
                payloadJson = """{"supplier":"PT Rahasia"}""",
                status = "AMBIGUOUS",
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        db.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "owner-1",
                scope = PendingSubmissionScopes.stockAdjust("tenant-old", "o-1", "p-1"),
                idempotencyKey = "k-stok",
                intentJson = """{"unitCost":77123}""",
                payloadJson = """{"stock":{"avgCost":77123}}""",
                status = "AMBIGUOUS",
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        verifierStore.saveTenantRecoveryVerifier(
            verifierStore.deriveVerifierRecord(
                userId = "tenant-old:u-1",
                pin = "246810",
                verifiedAtMillis = 1_800_000_000_000L,
                verifiedAtElapsedMillis = 10_000L,
                verifiedAtBootCount = 1L,
            )!!.copy(tenantId = "tenant-old", role = role),
        )
        val controller = TenantRecoveryEscapeHatchController(blocked, pinVerifier, exporter, isolationManager)
        controller.initialize()
        assertTrue(controller.submitPin("246810"))
        val bytes = ByteArrayOutputStream()
        assertTrue(controller.exportTo(bytes, "x.json"))
        return bytes.toString(Charsets.UTF_8.name())
    }

    @Test
    fun cashierExportHidesPurchasePricesAndSupplier() = runBlocking {
        val json = exportAs("KASIR")
        assertTrue(json.contains("k-beli") && json.contains("k-stok"))
        assertFalse(json.contains("77123"))
        assertFalse(json.contains("PT Rahasia"))
        assertFalse(json.contains("46500"))
    }

    @Test
    fun ownerExportKeepsPurchaseContent() = runBlocking {
        val json = exportAs("OWNER")
        assertTrue(json.contains("PT Rahasia") && json.contains("46500") && json.contains("77123"))
    }

    @Test
    fun noVerifierBlocksBothExportAndDeleteAndShowsLastResortGuidance() = runBlocking {
        val blocked = seedBlockedOldTenant(withOwnerVerifier = false)
        val controller = TenantRecoveryEscapeHatchController(blocked, pinVerifier, exporter, isolationManager)

        controller.initialize()
        val state = controller.uiState.value
        assertEquals(TenantRecoveryStep.NO_VERIFIER, state.step)
        assertFalse(state.canTriggerExport)
        assertFalse(state.canConfirmDelete)
        assertEquals(TenantRecoveryEscapeHatchController.LAST_RESORT_GUIDANCE, state.lastResortGuidance)

        // Cannot bypass export or delete without verifier
        assertFalse(controller.submitPin("123456"))
        assertFalse(controller.exportTo(ByteArrayOutputStream()))
        assertFalse(controller.confirmDelete())
        assertTrue(isolationManager.hasBlockingLocalData())
    }

    @Test
    fun mandatorySequenceCannotBeBypassedAndSafCancelOrWrongKeywordBlocksWipe() = runBlocking {
        val blocked = seedBlockedOldTenant(withOwnerVerifier = true)
        val controller = TenantRecoveryEscapeHatchController(blocked, pinVerifier, exporter, isolationManager)
        controller.initialize()
        assertEquals(TenantRecoveryStep.VERIFY_PIN, controller.uiState.value.step)

        // Step 1 not complete -> export & delete blocked (Adjustment #2: no export without PIN)
        assertFalse(controller.exportTo(ByteArrayOutputStream()))
        assertFalse(controller.confirmDelete())

        // Wrong PIN keeps step at VERIFY_PIN
        assertFalse(controller.submitPin("000000"))
        assertEquals(TenantRecoveryStep.VERIFY_PIN, controller.uiState.value.step)

        // Correct PIN moves to EXPORT_REQUIRED
        assertTrue(controller.submitPin("246810"))
        assertEquals(TenantRecoveryStep.EXPORT_REQUIRED, controller.uiState.value.step)
        assertTrue(controller.uiState.value.canTriggerExport)
        assertFalse(controller.confirmDelete())

        // SAF cancelled -> stays at EXPORT_REQUIRED
        controller.onSafCancelled()
        assertEquals(TenantRecoveryStep.EXPORT_REQUIRED, controller.uiState.value.step)
        assertFalse(controller.uiState.value.exportCompleted)

        // SAF write failure -> stays at EXPORT_REQUIRED
        val failingStream = object : OutputStream() {
            override fun write(b: Int) {
                throw IOException("Disk penuh")
            }
        }
        assertFalse(controller.exportToSafStream("test.json", { null }) { failingStream })
        assertEquals(TenantRecoveryStep.EXPORT_REQUIRED, controller.uiState.value.step)
        assertFalse(controller.confirmDelete())

        // Successful SAF export -> moves to CONFIRM_DELETE
        val exportedBytes = ByteArrayOutputStream()
        val exportName = controller.suggestedExportFileName()
        assertTrue(controller.exportTo(exportedBytes, exportName))
        assertEquals(TenantRecoveryStep.CONFIRM_DELETE, controller.uiState.value.step)
        assertTrue(exportedBytes.toString(Charsets.UTF_8.name()).contains("TOKO-LAMA"))

        // Anything other than exact "HAPUS" keeps delete disabled & rejected
        for (wrongKeyword in listOf("", "hapus", "HAPUS ", "DELETE")) {
            controller.onConfirmationInputChanged(wrongKeyword)
            assertFalse(controller.uiState.value.canConfirmDelete)
            assertFalse(controller.confirmDelete())
        }
        assertTrue(isolationManager.hasBlockingLocalData())

        // Exact "HAPUS" performs complete wipe and unblocks switching to the new tenant
        controller.onConfirmationInputChanged("HAPUS")
        assertTrue(controller.uiState.value.canConfirmDelete)
        assertTrue(controller.confirmDelete())
        assertEquals(TenantRecoveryStep.COMPLETED, controller.uiState.value.step)

        assertFalse(isolationManager.hasBlockingLocalData())
        assertNull(settings.getActiveTenantId())
        assertEquals(0L, db.productDao().countCachedProducts(null))
        assertTrue(verifierStore.readTenantRecoveryVerifiers("tenant-old").isEmpty())

        val switchOutcome = isolationManager.prepareForTenant("tenant-new", "TOKO-BARU", "Toko Baru")
        assertEquals(TenantIsolationResult.Allowed, switchOutcome)
        assertEquals("tenant-new", settings.getActiveTenantId())
    }

    @Test
    fun copyThatCannotBeReadBackNeverUnlocksDelete() = runBlocking {
        val controller = verifiedController()

        val truncated = { ByteArrayInputStream("{".toByteArray()) }
        listOf<() -> InputStream?>({ null }, truncated, { throw IOException("Berkas tidak ada") }).forEach { reader ->
            assertFalse(controller.exportToSafStream("test.json", reader) { ByteArrayOutputStream() })
            assertEquals(TenantRecoveryStep.EXPORT_REQUIRED, controller.uiState.value.step)
            controller.onConfirmationInputChanged("HAPUS")
            assertFalse(controller.confirmDelete())
        }
        assertTrue(isolationManager.hasBlockingLocalData())
    }

    @Test
    fun fileDeletedBeforeConfirmationStopsTheWipe() = runBlocking {
        val controller = verifiedController()
        val bytes = ByteArrayOutputStream()
        assertTrue(controller.exportTo(bytes))
        bytes.reset()
        controller.onConfirmationInputChanged("HAPUS")

        assertFalse(controller.confirmDelete())
        assertEquals(TenantRecoveryStep.EXPORT_REQUIRED, controller.uiState.value.step)
        assertTrue(isolationManager.hasBlockingLocalData())
    }

    @Test
    fun dataAddedAfterExportMustBeSavedAgainBeforeDelete() = runBlocking {
        val controller = verifiedController()
        assertTrue(controller.exportTo(ByteArrayOutputStream()))
        db.syncQueueDao().enqueue(
            SyncQueueEntity(
                tenantId = "tenant-old",
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = 9L,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.PENDING,
            ),
        )
        controller.onConfirmationInputChanged("HAPUS")
        assertFalse(controller.confirmDelete())
        assertTrue(isolationManager.hasBlockingLocalData())

        assertTrue(controller.exportTo(ByteArrayOutputStream()))
        controller.onConfirmationInputChanged("HAPUS")
        assertTrue(controller.confirmDelete())
        assertFalse(isolationManager.hasBlockingLocalData())
    }

    @Test
    fun guidanceNeverSuggestsClearingTheApp() {
        assertTrue(TenantRecoveryEscapeHatchController.LAST_RESORT_GUIDANCE.contains("Jangan hapus aplikasi"))
        assertFalse(TenantRecoveryEscapeHatchController.LAST_RESORT_GUIDANCE.contains("Penyimpanan"))
    }

    private suspend fun verifiedController(): TenantRecoveryEscapeHatchController {
        val blocked = seedBlockedOldTenant(withOwnerVerifier = true)
        return TenantRecoveryEscapeHatchController(blocked, pinVerifier, exporter, isolationManager).also {
            it.initialize()
            assertTrue(it.submitPin("246810"))
        }
    }

    private suspend fun TenantRecoveryEscapeHatchController.exportTo(
        bytes: ByteArrayOutputStream,
        fileName: String = "test.json",
    ): Boolean = exportToSafStream(fileName, { ByteArrayInputStream(bytes.toByteArray()) }) { bytes }
}
