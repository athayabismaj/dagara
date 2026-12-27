package id.dagara.app.ui.kasir.riwayat

import android.app.Application
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalTransactionEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.transactions.PhoneSaleState
import id.dagara.app.data.transactions.PhoneSalesReader
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.transaksi.SalesHistoryFilterDraft
import id.dagara.app.ui.transaksi.SalesStatusFilter
import id.dagara.app.ui.transaksi.components.FilterPreviewState
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KasirRiwayatViewModelTest {
    /** Toko di Jayapura; HP-nya salah diatur ke New York. */
    private val zone = ZoneId.of("Asia/Jayapura")
    private val phoneZone = TimeZone.getDefault()

    /** Minggu 27 Desember 2026 pukul 07.00 di toko, masih Sabtu di HP. */
    private var now = Instant.parse("2026-12-26T22:00:00Z")
    private val server = SalesServer(zone)
    private lateinit var database: TbTerminalDatabase
    private var shift: CashierShift = CashierShift.Open("s-1", BigDecimal.ZERO, localId = 1)
    private var isOffline = false
    private lateinit var vm: KasirRiwayatViewModel
    private val state get() = vm.uiState.value
    private val ids get() = state.list.items.map { it.id }

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        Dispatchers.setMain(UnconfinedTestDispatcher())
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor(Runnable::run).setTransactionExecutor(Runnable::run).build()
    }

    @After fun tearDown() {
        if (::vm.isInitialized) vm.viewModelScope.cancel()
        database.close()
        Dispatchers.resetMain()
        TimeZone.setDefault(phoneZone)
    }

    private fun TestScope.open(startWithThisShift: Boolean = false) {
        val loader = OfflineTransactionHistoryLoader(database, { "kasir-1" }, { "Sari" }, { zone }, Dispatchers.Unconfined)
        vm = KasirRiwayatViewModel(
            KasirRiwayatSources(
                repository = server.repository,
                phone = PhoneSalesReader(database.transactionDao(), loader) { "kasir-1" },
                readShift = { shift },
                isOffline = { isOffline },
                uncertainReversals = { emptyList() },
                today = { now.atZone(zone).toLocalDate() },
                clockMillis = now::toEpochMilli,
            ),
            startWithThisShift,
        )
        advanceUntilIdle()
    }

    private suspend fun sellOnPhone(
        number: String, at: Instant = now, total: Long = 5_000, status: SyncStatus = SyncStatus.PENDING, shiftId: Long = 1, serverId: String? = null,
    ): Long = database.transactionDao().upsert(
        LocalTransactionEntity(
            clientGeneratedId = "c-$number", transactionCode = number, cashierUserId = "kasir-1", status = "PAID", cashSessionLocalId = shiftId,
            total = ScaledDecimal2(total * 100), paidAmount = ScaledDecimal2(total * 100), syncStatus = status, serverId = serverId, occurredAt = at.toEpochMilli(),
        ),
    )

    private suspend fun edit(localId: Long, change: LocalTransactionEntity.() -> LocalTransactionEntity) =
        database.transactionDao().run { upsertTransactions(listOf(checkNotNull(getByLocalId(localId)).change())) }

    @Test fun `mulai dari hari ini menurut zona waktu usaha`() = runTest {
        server.sell("subuh", Instant.parse("2026-12-26T15:30:00Z"))
        server.sell("kemarin", Instant.parse("2026-12-26T14:30:00Z"))
        open()
        assertEquals(KeuanganPeriodPreset.HARI_INI, state.list.period)
        assertEquals("2026-12-27" to "2026-12-27", server.calls.first().let { it.startDate to it.endDate })
        assertEquals(listOf("subuh"), ids)
        assertTrue("kasir tidak boleh meminta tanda tinjauan", server.calls.all { it.flags == null })
    }

    @Test fun `minggu ini sejak Senin dan bulan ini sejak tanggal 1`() = runTest {
        open()
        // Senin, Rabu, Minggu, dan tanggal 1 yang jatuh di tengah minggu.
        listOf("2026-12-21" to "2026-12-21", "2026-12-23" to "2026-12-21", "2026-12-27" to "2026-12-21", "2027-01-01" to "2026-12-28").forEach { (day, monday) ->
            now = LocalDate.parse(day).atTime(7, 0).atZone(zone).toInstant()
            val today = LocalDate.parse(day)
            vm.applyPeriod(KeuanganPeriodPreset.MINGGU_INI, today, today); advanceUntilIdle()
            assertEquals(day, monday to day, server.calls.last().let { it.startDate to it.endDate })
            vm.applyPeriod(KeuanganPeriodPreset.BULAN_INI, today, today); advanceUntilIdle()
            assertEquals(day, "${day.take(8)}01" to day, server.calls.last().let { it.startDate to it.endDate })
        }
    }

    @Test fun `lebih dari 200 nota dimuat lengkap walau ada nota baru dan nota offline terkirim di tengahnya`() = runTest {
        repeat(215) { server.sell("%03d".format(it), now.plusSeconds(it * 60L)) }
        val localId = sellOnPhone("TRX-HP", at = now.plusSeconds(90))
        open()
        assertTrue(state.list.hasMore)
        var page = 0
        while (state.list.hasMore) {
            page++
            if (page == 1) server.sell("baru", now.plusSeconds(20_000))
            if (page == 2) {
                server.sell("srv-hp", now.plusSeconds(90), number = "TRX-HP-S1").also { server.sales[server.sales.indexOf(it)] = it.copy(originalReceiptId = "TRX-HP") }
                edit(localId) { copy(syncStatus = SyncStatus.SYNCED, serverId = "srv-hp") }
            }
            vm.loadNextPage(); advanceUntilIdle()
            assertEquals("ganda", ids.size, ids.distinct().size)
        }
        assertEquals(217, ids.size)
        assertEquals(server.sales.sortedByDescending { it.createdAt }.map { it.id }, ids)
        assertTrue(state.phoneRows.isEmpty())
    }

    @Test fun `nota di HP diberi tanda dan tidak menambah total server`() = runTest {
        server.sell("a", now, total = 40_000)
        val waiting = sellOnPhone("TRX-1", at = now.plusSeconds(5), total = 7_000)
        val review = sellOnPhone("TRX-2", at = now.minusSeconds(5), total = 3_000, status = SyncStatus.IN_REVIEW)
        sellOnPhone("TRX-3", status = SyncStatus.DISMISSED)
        open()
        assertEquals(listOf("local:$waiting", "a", "local:$review"), ids)
        assertEquals(mapOf("local:$waiting" to PhoneSaleState.NOT_SENT, "local:$review" to PhoneSaleState.IN_REVIEW), state.phoneRows)
        assertEquals(40_000L, state.list.summary?.totalAmount)
        assertEquals(2, state.unsentCount)
        assertEquals(0, BigDecimal(10_000).compareTo(state.unsentTotal))
    }

    @Test fun `nota yang menunggu keputusan pemilik tidak hilang dari riwayat`() = runTest {
        val mine = sellOnPhone("TRX-1", total = 7_000)
        open(startWithThisShift = true)
        edit(mine) { copy(syncStatus = SyncStatus.IN_REVIEW) }; advanceUntilIdle()
        fun assertShown(where: String) {
            assertEquals(where, listOf("local:$mine"), ids)
            assertEquals(where, mapOf("local:$mine" to PhoneSaleState.IN_REVIEW), state.phoneRows)
            assertEquals(where, "1 transaksi menunggu keputusan pemilik", state.unsentNotice().first)
        }
        assertShown("shift ini")
        vm.resetFilters(); advanceUntilIdle()
        assertShown("semua")
        // Shiftnya sudah ditutup.
        shift = CashierShift.None
        vm.refresh(); advanceUntilIdle()
        assertShown("setelah shift ditutup")
        isOffline = true
        vm.refresh(); advanceUntilIdle()
        assertShown("offline")

        val waiting = sellOnPhone("TRX-2", total = 3_000); advanceUntilIdle()
        assertEquals("2 transaksi belum tercatat di server" to "1 di antaranya menunggu keputusan pemilik. Totalnya Rp 10.000.", state.unsentNotice())
        edit(mine) { copy(syncStatus = SyncStatus.DISMISSED) }; advanceUntilIdle()
        assertEquals("yang diputuskan tidak dicatat", listOf("local:$waiting"), ids)
        assertEquals("1 transaksi belum terkirim", state.unsentNotice().first)
    }

    @Test fun `nota yang baru terkirim tidak hilang dan tidak ganda sebelum server memuatnya`() = runTest {
        val localId = sellOnPhone("TRX-1")
        open()
        server.sell("srv-1", now, number = "TRX-1")
        val shownWhileLoading = mutableListOf<List<String>>()
        server.beforeAnswer = { shownWhileLoading += ids }
        edit(localId) { copy(syncStatus = SyncStatus.SYNCED, serverId = "srv-1") }
        advanceUntilIdle()
        assertEquals("tetap tampil selama dimuat ulang", listOf(listOf("srv-1")), shownWhileLoading)
        advanceUntilIdle()
        vm.refresh(); advanceUntilIdle()
        assertEquals(listOf("srv-1"), ids)
        assertEquals(0, state.unsentCount)
    }

    @Test fun `mencari mencakup semua tanggal lalu periodenya kembali`() = runTest {
        server.sell("lama", Instant.parse("2026-03-01T03:00:00Z"), number = "TRX-LAMA")
        sellOnPhone("TRX-LAMA-HP", at = Instant.parse("2026-12-10T03:00:00Z"))
        open()
        assertTrue(ids.isEmpty())
        vm.updateSearchQuery("lama"); advanceUntilIdle()
        assertTrue(state.isSearchingAllDates)
        assertNull(server.calls.last().startDate)
        assertEquals(2, ids.size)
        vm.updateSearchQuery(""); advanceUntilIdle()
        assertEquals("2026-12-27", server.calls.last().startDate)
        assertTrue(ids.isEmpty())
    }

    @Test fun `shift ini memakai shift yang terbuka, juga yang dibuka kemarin`() = runTest {
        server.sell("tadi-malam", now.minusSeconds(40_000), session = "s-1")
        server.sell("shift-lain", now, session = "s-0")
        val mine = sellOnPhone("TRX-1")
        sellOnPhone("TRX-2", shiftId = 9)
        open(startWithThisShift = true)
        assertEquals(listOf("local:$mine", "tadi-malam"), ids)
        assertEquals("s-1", server.calls.last().sessionId)
        vm.removeFilterChip("shift"); advanceUntilIdle()
        assertNull(server.calls.last().sessionId)
        assertEquals(4, ids.size)
    }

    @Test fun `shift yang belum terkirim tidak menampilkan nota shift lain`() = runTest {
        shift = CashierShift.Open(null, BigDecimal.ZERO, localId = 1)
        server.sell("shift-lain", now, session = "s-0")
        val mine = sellOnPhone("TRX-1")
        open(startWithThisShift = true)
        assertEquals(listOf("local:$mine"), ids)
        assertNotNull(state.shiftNote)
        assertTrue(server.calls.isEmpty())

        shift = CashierShift.None
        vm.refresh(); advanceUntilIdle()
        assertTrue(ids.isEmpty())
        assertEquals("Belum ada shift yang terbuka.", state.shiftNote)
    }

    @Test fun `halaman berikutnya yang gagal bisa dicoba lagi`() = runTest {
        repeat(70) { server.sell("%03d".format(it), now.plusSeconds(it * 60L)) }
        open()
        server.isDown = true
        vm.loadNextPage(); advanceUntilIdle()
        assertEquals(50, ids.size)
        assertNotNull(state.list.loadMoreError)
        server.isDown = false
        vm.loadNextPage(); advanceUntilIdle()
        assertEquals(70, ids.size)
        assertNull(state.list.loadMoreError)
    }

    @Test fun `tanpa internet nota di HP tampil sekali dan tanpa total`() = runTest {
        isOffline = true
        val waiting = sellOnPhone("TRX-1")
        sellOnPhone("TRX-2", at = now.minusSeconds(60), status = SyncStatus.SYNCED, serverId = "srv-2")
        open()
        assertEquals(listOf("local:$waiting", "srv-2"), ids)
        assertTrue(state.list.isOfflineData)
        assertNull(state.list.summary)
        assertEquals(setOf("local:$waiting"), state.phoneRows.keys)
        assertTrue(server.calls.isEmpty())
    }

    @Test fun `ganti saringan di tengah pemuatan tidak memakai jawaban lama`() = runTest {
        server.sell("lunas", now)
        server.sell("batal", now.plusSeconds(1), status = "VOIDED")
        open()
        server.beforeAnswer = { call -> if (call.status == null) kotlinx.coroutines.delay(1_000) }
        vm.refresh()
        vm.applyFilter(SalesHistoryFilterDraft(status = SalesStatusFilter.DIBATALKAN))
        vm.onResume()
        advanceUntilIdle()
        assertEquals(listOf("batal"), ids)
    }

    @Test fun `jumlah di tombol saringan menghitung nota di HP`() = runTest {
        server.sell("a", now)
        sellOnPhone("TRX-1")
        open()
        vm.previewFilterCount(SalesHistoryFilterDraft(isThisShiftOnly = true)); advanceUntilIdle()
        assertEquals(FilterPreviewState.Count(2), state.list.previewState)
    }

    @Test fun `nota yang dibatalkan di tempat lain ikut berubah di HP`() = runTest {
        val localId = sellOnPhone("TRX-1", status = SyncStatus.SYNCED, serverId = "srv-1")
        server.sell("srv-1", now, number = "TRX-1", status = "VOIDED")
        open()
        assertEquals("VOIDED", database.transactionDao().getByLocalId(localId)?.status)
    }

    @Test fun `gagal memuat tidak disebut kosong`() = runTest {
        server.sell("a", now)
        open()
        server.isDown = true
        vm.refresh(); advanceUntilIdle()
        // Server tidak terjangkau: yang tampil hanya simpanan di HP, dan itu dikatakan.
        assertTrue(state.list.isOfflineData)
        assertFalse(state.list.isLoading)
    }
}
