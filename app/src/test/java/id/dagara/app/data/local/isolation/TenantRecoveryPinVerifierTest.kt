package id.dagara.app.data.local.isolation

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.OfflinePinVerifierRecord
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TenantRecoveryPinVerifierTest {
    private lateinit var db: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource
    private lateinit var store: InMemoryOfflinePinVerifierStore
    private lateinit var isolationManager: TenantLocalIsolationManager
    private var wallNow: Long = 1_800_000_000_000L
    private var elapsedNow: Long = 100_000L
    private var bootCount: Long = 1L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = LocalAppSettingsDataSource(db.appSettingDao())
        store = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        isolationManager = TenantLocalIsolationManager(
            database = db,
            localAppSettingsDataSource = settings,
            offlinePinVerifierStore = store,
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun newVerifier() = TenantRecoveryPinVerifier(
        verifierStore = store,
        ioDispatcher = Dispatchers.Unconfined,
        cryptoDispatcher = Dispatchers.Unconfined,
        clockMillis = { wallNow },
        elapsedRealtimeMillis = { elapsedNow },
        bootCountProvider = { bootCount },
    )

    private fun deriveRecord(
        tenantId: String,
        userId: String,
        role: String,
        displayName: String,
        pin: String,
    ): OfflinePinVerifierRecord {
        return store.deriveVerifierRecord(
            userId = "$tenantId:$userId",
            pin = pin,
            verifiedAtMillis = wallNow,
            verifiedAtElapsedMillis = elapsedNow,
            verifiedAtBootCount = bootCount,
        )!!.copy(
            tenantId = tenantId,
            role = role,
            displayName = displayName,
        )
    }

    @Test
    fun prioritizesOwnerPinOverCashierWhenBothExist() = runBlocking {
        store.saveTenantRecoveryVerifier(deriveRecord("tenant-old", "kasir-1", "KASIR", "Kasir Budi", "111111"))
        store.saveTenantRecoveryVerifier(deriveRecord("tenant-old", "owner-1", "OWNER", "Pak Toko", "222222"))

        val verifier = newVerifier()
        val availability = verifier.inspectAvailability("tenant-old")
        assertEquals(TenantRecoveryVerifierMode.OWNER_REQUIRED, availability.mode)

        // Cashier PIN must be rejected while an OWNER verifier exists for old tenant
        val cashierAttempt = verifier.verifyPin("tenant-old", "111111")
        assertTrue(cashierAttempt is TenantRecoveryPinResult.InvalidPin)

        val ownerAttempt = verifier.verifyPin("tenant-old", "222222")
        assertTrue(ownerAttempt is TenantRecoveryPinResult.Verified)
        assertEquals("OWNER", (ownerAttempt as TenantRecoveryPinResult.Verified).role)
    }

    @Test
    fun fallsBackToAnyOldTenantUserWhenNoOwnerVerifierExistsAndIgnoresOtherTenants() = runBlocking {
        store.saveTenantRecoveryVerifier(deriveRecord("tenant-other", "owner-x", "OWNER", "Owner Lain", "999999"))
        store.saveTenantRecoveryVerifier(deriveRecord("tenant-old", "kasir-1", "KASIR", "Kasir Budi", "123456"))

        val verifier = newVerifier()
        val availability = verifier.inspectAvailability("tenant-old")
        assertEquals(TenantRecoveryVerifierMode.ANY_TENANT_USER, availability.mode)

        // Wrong-tenant owner PIN must not unlock tenant-old
        assertTrue(verifier.verifyPin("tenant-old", "999999") is TenantRecoveryPinResult.InvalidPin)

        // Old-tenant cashier PIN succeeds because no OWNER verifier exists for tenant-old
        val res = verifier.verifyPin("tenant-old", "123456")
        assertTrue(res is TenantRecoveryPinResult.Verified)
        assertEquals("tenant-old:kasir-1", (res as TenantRecoveryPinResult.Verified).userId)
    }

    @Test
    fun enforcesOwnerThreshold3AndBackoffAndMaxAttemptsRevocation() = runBlocking {
        store.saveTenantRecoveryVerifier(deriveRecord("tenant-old", "owner-1", "OWNER", "Pak Toko", "222222"))
        val verifier = newVerifier()

        val r1 = verifier.verifyPin("tenant-old", "000001") as TenantRecoveryPinResult.InvalidPin
        assertEquals(2, r1.attemptsLeft)
        val r2 = verifier.verifyPin("tenant-old", "000002") as TenantRecoveryPinResult.InvalidPin
        assertEquals(1, r2.attemptsLeft)
        val r3 = verifier.verifyPin("tenant-old", "000003") as TenantRecoveryPinResult.Locked
        assertEquals(60_000L, r3.remainingLockMillis)

        // Reboot while locked re-arms lockout duration
        bootCount = 2L
        elapsedNow = 5_000L
        val afterReboot = verifier.verifyPin("tenant-old", "222222")
        assertTrue(afterReboot is TenantRecoveryPinResult.Locked)

        // Advance past lockouts up to 10th failure -> revokes recovery verifier
        for (attempt in 4..9) {
            elapsedNow += 2_000_000L
            wallNow += 2_000_000L
            assertTrue(verifier.verifyPin("tenant-old", "00000$attempt") is TenantRecoveryPinResult.Locked)
        }
        elapsedNow += 2_000_000L
        wallNow += 2_000_000L
        val revoked = verifier.verifyPin("tenant-old", "000010")
        assertTrue(revoked is TenantRecoveryPinResult.RevokedMaxAttempts)
        assertEquals(
            TenantRecoveryVerifierMode.NO_VERIFIER_AVAILABLE,
            verifier.inspectAvailability("tenant-old").mode,
        )
    }

    @Test
    fun recoveryVerifierRetainedOnLogoutOnlyWithPendingDataAndAutoClearedWhenSynced() = runBlocking {
        settings.setActiveTenant("tenant-old", "TOKO-A", "Toko A")
        val ownerRecord = deriveRecord("tenant-old", "owner-1", "OWNER", "Pak Toko", "222222")

        // 1. Clean logout (no pending sync / no open session) -> recovery verifier is cleared immediately
        store.saveTenantRecoveryVerifier(ownerRecord)
        isolationManager.reconcileRecoveryVerifiersOnSessionCleared(ownerRecord)
        assertTrue(store.readTenantRecoveryVerifiers("tenant-old").isEmpty())

        // 2. Logout WITH pending sync item -> recovery verifier is retained
        val queueId = db.syncQueueDao().enqueue(
            SyncQueueEntity(
                tenantId = "tenant-old",
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = 1L,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.PENDING,
            )
        )
        store.saveTenantRecoveryVerifier(ownerRecord)
        isolationManager.reconcileRecoveryVerifiersOnSessionCleared(ownerRecord)
        assertEquals(1, store.readTenantRecoveryVerifiers("tenant-old").size)
        assertTrue(isolationManager.hasBlockingLocalData())

        // 3. Logout WITH open cash session also preserves verifier, and once synced+closed it auto-clears
        val sessionId = db.cashSessionDao().upsert(
            LocalCashSessionEntity(
                tenantId = "tenant-old",
                clientGeneratedId = "cs-open",
                cashierUserId = "kasir-1",
                status = "OPEN",
                syncStatus = SyncStatus.SYNCED,
            )
        )
        db.syncQueueDao().updateStatus(queueId, SyncStatus.SYNCED, null, null, 0, wallNow)
        isolationManager.clearRecoveryVerifiersIfNoBlockingData()
        assertEquals(1, store.readTenantRecoveryVerifiers("tenant-old").size)

        db.cashSessionDao().closeSession(
            localId = sessionId,
            status = "CLOSED",
            closedAt = wallNow,
            expectedCash = null,
            actualCash = null,
            difference = null,
            closingNote = null,
            syncStatus = SyncStatus.SYNCED,
            updatedAt = wallNow,
        )
        isolationManager.clearRecoveryVerifiersIfNoBlockingData()
        assertFalse(isolationManager.hasBlockingLocalData())
        assertTrue(store.readTenantRecoveryVerifiers("tenant-old").isEmpty())
    }
}
