package id.dagara.app.data.local.isolation

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalPaymentEntity
import id.dagara.app.data.local.entity.LocalReceivableEntity
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.entity.LocalTransactionItemEntity
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.model.SyncStatus
import java.io.ByteArrayOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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
class LocalTenantEmergencyExporterTest {
    private lateinit var db: TbTerminalDatabase
    private lateinit var exporter: LocalTenantEmergencyExporter

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        exporter = LocalTenantEmergencyExporter(
            database = db,
            appVersionProvider = { "1.0.0" },
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun buildExportFileNameIncludesSanitizedTenantCodeAndTimestamp() {
        val timestamp = ZonedDateTime.of(2026, 12, 14, 18, 30, 45, 0, ZoneId.of("Asia/Jakarta"))
        val fileName = LocalTenantEmergencyExporter.buildExportFileName(
            tenantCode = "TB JAYA/01",
            tenantName = "Toko Jaya",
            now = timestamp,
        )
        assertEquals("dagara-backup-lokal-tb-jaya-01-20261214-183045.json", fileName)
    }

    @Test
    fun exportsAllUnsyncedLocalDataAsReadableJsonWithoutAnyTokensPinsOrPasswords() = runBlocking {
        val sessionId = db.cashSessionDao().upsert(
            LocalCashSessionEntity(
                tenantId = "tenant-a",
                clientGeneratedId = "cs-open-1",
                cashierUserId = "kasir-1",
                status = "OPEN",
                startingCash = ScaledDecimal2(200_000_00L),
                syncStatus = SyncStatus.PENDING,
            )
        )
        // Already synced & closed session should NOT be in unsynced export
        db.cashSessionDao().upsert(
            LocalCashSessionEntity(
                tenantId = "tenant-a",
                serverId = "srv-cs-closed",
                clientGeneratedId = "cs-closed-1",
                cashierUserId = "kasir-1",
                status = "CLOSED",
                syncStatus = SyncStatus.SYNCED,
            )
        )

        val txId = db.transactionDao().upsert(
            LocalTransactionEntity(
                clientGeneratedId = "tx-pending-1",
                transactionCode = "TRX-14122026-01-001",
                cashSessionLocalId = sessionId,
                status = "COMPLETED",
                total = ScaledDecimal2(150_000_00L),
                paidAmount = ScaledDecimal2(100_000_00L),
                remainingAmount = ScaledDecimal2(50_000_00L),
                syncStatus = SyncStatus.FAILED,
            )
        )
        db.transactionItemDao().upsert(
            LocalTransactionItemEntity(
                transactionLocalId = txId,
                productNameSnapshot = "Semen Gresik 40kg",
                quantity = ScaledDecimal2(2_00L),
                priceAtTransaction = ScaledDecimal2(75_000_00L),
                subtotal = ScaledDecimal2(150_000_00L),
                syncStatus = SyncStatus.FAILED,
            )
        )
        db.paymentDao().upsert(
            LocalPaymentEntity(
                clientGeneratedId = "pay-1",
                transactionLocalId = txId,
                method = "TUNAI",
                amount = ScaledDecimal2(100_000_00L),
                syncStatus = SyncStatus.FAILED,
            )
        )
        db.receivableDao().upsert(
            LocalReceivableEntity(
                clientGeneratedId = "rec-1",
                transactionLocalId = txId,
                totalAmount = ScaledDecimal2(150_000_00L),
                paidAmount = ScaledDecimal2(100_000_00L),
                remainingAmount = ScaledDecimal2(50_000_00L),
                status = "OPEN",
                syncStatus = SyncStatus.FAILED,
            )
        )
        db.cashExpenseDao().upsert(
            LocalCashExpenseEntity(
                clientGeneratedId = "exp-1",
                cashSessionLocalId = sessionId,
                category = "OPERASIONAL",
                description = "Beli lakban",
                amount = ScaledDecimal2(15_000_00L),
                syncStatus = SyncStatus.PENDING,
            )
        )
        db.customerDao().upsert(
            LocalCustomerEntity(
                clientGeneratedId = "cust-1",
                name = "Mandor Joko",
                phone = "08123456789",
                syncStatus = SyncStatus.PENDING,
            )
        )
        db.syncQueueDao().enqueue(
            SyncQueueEntity(
                tenantId = "tenant-a",
                entityType = SyncEntityType.TRANSACTION,
                entityLocalId = txId,
                operation = SyncOperation.CREATE,
                payloadJson = """{"transactionCode":"TRX-14122026-01-001","accessToken":"secret-jwt-value","pin":"654987","password":"secret-password"}""",
                status = SyncStatus.IN_REVIEW,
                reviewId = "rev-1",
            )
        )
        db.pendingSubmissionDao().upsert(
            PendingSubmissionEntity(
                ownerUserId = "kasir-1",
                scope = "CHECKOUT",
                idempotencyKey = "idem-1",
                intentJson = """{"total":150000,"refreshToken":"secret-refresh-token"}""",
                status = "PENDING",
                createdAt = 1000L,
                updatedAt = 1000L,
            )
        )
        db.checkoutDraftDao().upsert(
            CheckoutDraftEntity(
                ownerUserId = "kasir-1",
                activeCartJson = """{"items":["Besi 10mm"]}""",
                updatedAt = 2000L,
            )
        )

        val now = ZonedDateTime.of(2026, 12, 14, 18, 30, 45, 0, ZoneId.of("Asia/Jakarta"))
        val jsonText = exporter.buildExportJson("tenant-a", "TOKO-A", "Toko Bangunan A", now)

        val stream = ByteArrayOutputStream()
        exporter.writeToOutputStream(jsonText, stream)
        val written = stream.toString(Charsets.UTF_8.name())

        // Readable pretty-printed JSON that parses back cleanly
        assertTrue(written.contains("\n"))
        val decoded = Json.decodeFromString<LocalTenantEmergencyExportPayload>(written)
        assertEquals("TOKO-A", decoded.tenantCode)
        assertEquals(1, decoded.summary.cashSessionsCount)
        assertEquals(1, decoded.summary.transactionsCount)
        assertEquals(1, decoded.summary.cashExpensesCount)
        assertEquals(1, decoded.summary.customersCount)
        assertEquals(1, decoded.summary.syncQueueCount)
        assertEquals(1, decoded.summary.pendingSubmissionsCount)
        assertEquals(1, decoded.summary.checkoutDraftsCount)

        assertEquals("Semen Gresik 40kg", decoded.unsyncedTransactions.first().items.first().productNameSnapshot)
        assertEquals("TUNAI", decoded.unsyncedTransactions.first().payments.first().method)
        assertEquals("OPEN", decoded.unsyncedTransactions.first().receivables.first().status)
        assertEquals("Mandor Joko", decoded.unsyncedCustomers.first().name)

        // Secrets must never appear anywhere in the exported JSON
        assertFalse(written.contains("secret-jwt-value"))
        assertFalse(written.contains("secret-refresh-token"))
        assertFalse(written.contains("secret-password"))
        assertFalse(written.contains("654987"))
    }
}
