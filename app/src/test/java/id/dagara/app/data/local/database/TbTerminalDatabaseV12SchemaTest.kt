package id.dagara.app.data.local.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TbTerminalDatabaseV12SchemaTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var settings: LocalAppSettingsDataSource

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings = LocalAppSettingsDataSource(database.appSettingDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun syncQueueSupportsTenantIdAndInReviewFields() = runBlocking {
        val id = database.syncQueueDao().enqueue(
            SyncQueueEntity(
                tenantId = "tenant-001",
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = 42L,
                operation = SyncOperation.CREATE,
                payloadJson = "{}",
                status = SyncStatus.IN_REVIEW,
                reviewId = "rev-123",
                reviewReasonCode = "OFFLINE_PRICE_CONFLICT",
            )
        )
        val saved = database.syncQueueDao().getById(id)!!
        assertEquals("tenant-001", saved.tenantId)
        assertEquals(SyncStatus.IN_REVIEW, saved.status)
        assertEquals("rev-123", saved.reviewId)
        assertEquals("OFFLINE_PRICE_CONFLICT", saved.reviewReasonCode)
    }

    @Test
    fun cashSessionSupportsTenantId() = runBlocking {
        val localId = database.cashSessionDao().upsert(
            LocalCashSessionEntity(
                tenantId = "tenant-001",
                clientGeneratedId = "SHF-1",
                cashierUserId = "user-1",
                status = "OPEN",
            )
        )
        val saved = database.cashSessionDao().getByLocalId(localId)!!
        assertEquals("tenant-001", saved.tenantId)
    }

    @Test
    fun activeTenantAndOfflinePinValidDaysPersistAndClearCleanly() = runBlocking {
        assertEquals(7, settings.getOfflinePinValidDays())
        settings.setOfflinePinValidDays(14)
        assertEquals(14, settings.getOfflinePinValidDays())
        settings.setOfflinePinValidDays(99)
        assertEquals(30, settings.getOfflinePinValidDays())

        settings.setActiveTenant("t-1", "demo", "Toko Demo")
        settings.setLastCashierTenantCode("demo")
        assertEquals("t-1", settings.getActiveTenantId())
        assertEquals("demo", settings.getActiveTenantCode())

        settings.clearTenantScopedSettings()
        assertNull(settings.getActiveTenantId())
        assertEquals(7, settings.getOfflinePinValidDays())
        assertEquals("demo", settings.getLastCashierTenantCode())
    }
}
