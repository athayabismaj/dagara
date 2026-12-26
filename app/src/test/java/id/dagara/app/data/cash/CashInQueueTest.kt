package id.dagara.app.data.cash

import android.app.Application
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.cashexpense.LocalCashExpenseResult
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.isolation.LocalTenantEmergencyExporter
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.SyncResponseDataDto
import id.dagara.app.data.sync.partitionSyncQueueByUser
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.ui.kasir.shift.ShiftPhone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/** Kas masuk lewat antrean, satu test untuk setiap bagian yang membaca jenis antrean. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CashInQueueTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun ShiftPhone.shiftId() = database.cashSessionDao().getLatestByStatus("OPEN")!!.localId

    private suspend fun ShiftPhone.cashIn(amount: String, category: String = CashEntryCategories.CASH_IN.first(), shiftId: Long? = null) {
        val result = LocalCashExpenseService(database, "device-test", { kasir.now })
            .addLocalCashMovement(shiftId ?: shiftId(), CashMovementType.CASH_IN, amount.toBigDecimal(), "Uang receh", category)
        assertTrue(result.toString(), result is LocalCashExpenseResult.Success)
    }

    /** Shift dibuka tanpa internet, jadi seluruh isinya menunggu di antrean. */
    private suspend fun ShiftPhone.startOffline() {
        open()
        loseConnection()
        openShift("300000")
    }

    @Test fun `buka, kas masuk, penjualan, lalu tutup terkirim berurutan ke alamatnya masing-masing`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.startOffline() }
        phone.pass(minutes = 1)
        phone.cashIn("150000", "Setoran brankas")
        phone.pass(minutes = 1)
        phone.cashOut("400000")
        phone.pass(minutes = 1)
        phone.openShiftPage()
        phone.closeShift("50000")
        val entry = SyncPayloads.json.parseToJsonElement(phone.unsent(SyncEntityType.CASH_IN).single().payloadJson).toString()
        phone.server.calls.clear()
        phone.reconnect()
        phone.syncAll()
        assertEquals(listOf("sync-open", "sync-cash-in", "sync-expense", "sync-close"), phone.server.calls.filter { it.startsWith("sync-") })
        val shift = phone.server.shifts.single()
        assertEquals("Setoran brankas" to 150_000L, shift.cashIns.single().let { it.category to it.amount })
        assertTrue("awalan penanda HP tidak ikut terkirim: $entry", "CASH_IN" !in entry)
        assertEquals("tutup shift menghitung kas masuk", 50_000L to 50_000L, shift.expectedAtClose to shift.closingCash)
        assertTrue(phone.unsent().isEmpty())
        phone.close()
    }

    @Test fun `tutup shift menunggu kas masuk yang belum terkirim`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.startOffline() }
        phone.cashIn("150000")
        phone.openShiftPage()
        phone.closeShift("450000")
        phone.server.answers["sync-cash-in"] = FakeShiftServer.refusal(409, "OFFLINE_DEPENDENCY_MISSING", """{"retryable":true}""")
        phone.server.isDown = false
        phone.kasir.engine!!.runOnce("kasir-1")
        assertEquals(listOf("sync-open", "sync-cash-in"), phone.server.calls.filter { it.startsWith("sync-") }.takeLast(2))
        phone.pass(minutes = 61)
        phone.syncAll()
        assertEquals(450_000L, phone.server.shifts.single().expectedAtClose)
        phone.close()
    }

    @Test fun `jawaban hilang lalu dikirim ulang tetap satu kas masuk, dan nomornya tersimpan`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.startOffline() }
        phone.cashIn("150000")
        phone.server.losesAnswerOf += "sync-cash-in"
        phone.server.isDown = false
        phone.kasir.engine!!.runOnce("kasir-1")
        phone.reconnect()
        phone.syncAll()
        assertEquals(listOf(150_000L), phone.server.shifts.single().cashIns.map { it.amount })
        val saved = phone.database.cashExpenseDao().getByCashSession(phone.shiftId()).single()
        assertEquals(SyncStatus.SYNCED to "cash-in-1", saved.syncStatus to saved.serverId)
        phone.close()
    }

    @Test fun `ditahan server untuk ditinjau pemilik tetap terhitung di laci HP`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.startOffline() }
        phone.cashIn("150000")
        phone.server.answers["sync-cash-in"] =
            Response.success(202, ApiEnvelope(data = SyncResponseDataDto("IN_REVIEW", reviewId = "r-1", reasonCode = "OFFLINE_TIME_IN_FUTURE")))
        phone.reconnect()
        phone.syncAll()
        assertEquals(SyncStatus.IN_REVIEW, phone.unsent(SyncEntityType.CASH_IN).single().status)
        val shift = ShiftCashReader(phone.database).read(phone.shiftId())!!
        assertEquals(450_000L to 150_000L, shift.session.systemCash!!.toLong() to shift.session.totalManualCashIn.toLong())
        assertTrue(shift.hasPendingReviews)
        phone.close()
    }

    @Test fun `antreannya milik kasir pembuka shift, termasuk baris tanpa pemilik dari pemulihan data`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.startOffline() }
        phone.cashIn("150000")
        val db = phone.database
        val row = phone.unsent(SyncEntityType.CASH_IN).single()
        assertEquals("kasir-1", row.ownerUserId)
        val other = partitionSyncQueueByUser(
            listOf(row.copy(ownerUserId = null)), "kasir-2", emptyList(), db.cashSessionDao(), db.transactionDao(), db.cashExpenseDao(), true,
        )
        assertEquals(0 to 1, other.ownItems.size to other.otherUsersPendingSyncCount)
        phone.close()
    }

    @Test fun `penjaga data lama tidak menghapus kas masuk yang antreannya belum selesai`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.startOffline() }
        phone.cashIn("150000")
        val db = phone.database
        val shiftId = phone.shiftId()
        val row = db.cashExpenseDao().getByCashSession(shiftId).single()
        // Barisnya sudah tertulis terkirim, tetapi antreannya masih menunggu.
        db.cashExpenseDao().upsert(row.copy(syncStatus = SyncStatus.SYNCED, syncedAt = row.occurredAt))
        assertTrue(db.cashExpenseDao().getSyncedRetentionCandidatesOlderThan(Long.MAX_VALUE).isEmpty())
        db.syncQueueDao().deleteByIds(phone.unsent(SyncEntityType.CASH_SESSION).map { it.id })
        db.cashSessionDao().upsert(db.cashSessionDao().getByLocalId(shiftId)!!.copy(status = "CLOSED", syncStatus = SyncStatus.SYNCED))
        assertEquals(listOf(shiftId), db.cashSessionDao().getProtectedSessionIds())
        phone.close()
    }

    @Test fun `ekspor darurat memuat kas masuk, tanpa salinan angka server`() = runTest(dispatcher) {
        val phone = ShiftPhone(this)
        phone.server.addShift(300_000)
        phone.open()
        phone.loseConnection()
        phone.cashIn("150000")
        val export = LocalTenantEmergencyExporter(phone.database, { "test" }, dispatcher).buildExportJson("t", "t", "Toko")
        assertTrue(export, "\"CASH_IN\"" in export && "CASH_IN: Tambah uang kembalian" in export)
        assertNotNull(phone.database.pendingSubmissionDao().getAll().firstOrNull { it.scope.startsWith("shift-copy") })
        assertTrue("shift-copy" !in export)
        phone.close()
    }

    @Test fun `laporan offline pemilik tidak menghitung kas masuk sebagai pengeluaran`() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.startOffline() }
        phone.cashIn("150000")
        phone.cashOut("20000")
        val db = phone.database
        val shift = db.offlineCashReportDao().observeCashSessions(0, Long.MAX_VALUE, 5).first().single()
        assertEquals(20_000L to 430_000L, shift.totalExpense.toBigDecimal().toLong() to shift.endingCash.toBigDecimal().toLong())
        assertEquals(20_000L, db.offlineDashboardDao().observeDashboardSnapshot(0, Long.MAX_VALUE).first().localExpenseToday.toBigDecimal().toLong())
        assertEquals(1, db.offlineExpenseReportDao().observeExpenses(0, Long.MAX_VALUE, 5).first().size)
        phone.close()
    }

    @Test fun `kategori yang terkirim sama persis dengan daftar`() {
        val sent = CashEntryCategories.CASH_IN.map { SyncPayloads.entryCategory("CASH_IN: $it") } + CashEntryCategories.CASH_OUT.map { SyncPayloads.entryCategory("CASH_OUT: $it") }
        assertEquals(
            listOf(
                "Tambah uang kembalian", "Setoran brankas", "Titipan kasir", "Ongkos kirim", "Lainnya",
                "Bensin armada", "Air / galon", "Konsumsi toko", "ATK & lakban", "Lainnya",
            ),
            sent,
        )
        assertEquals("kategori lama tetap apa adanya", "Bensin Armada", SyncPayloads.entryCategory("CASH_OUT: Bensin Armada"))
        assertEquals("Lainnya", SyncPayloads.entryCategory("CASH_IN"))
    }
}
