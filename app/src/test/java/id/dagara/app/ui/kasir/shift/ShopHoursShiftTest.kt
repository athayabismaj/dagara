package id.dagara.app.ui.kasir.shift

import android.app.Application
import id.dagara.app.data.cash.FakeShiftServer
import id.dagara.app.data.cash.OpenShiftResult
import id.dagara.app.data.hours.hoursDto
import id.dagara.app.data.remote.v1.BusinessHoursDto
import id.dagara.app.data.remote.v1.ShiftPermitDto
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

/** Buka shift di toko yang memakai jam buka. HP mulai Jumat 15.00 WIB. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ShopHoursShiftTest {
    private val dispatcher = StandardTestDispatcher()
    private val openNow = hoursDto()

    /** Shift baru boleh dibuka mulai 15.30. */
    private val opensAtFour = hoursDto(open = "16:00")
    private val closedText = "Toko sedang tutup. Buka lagi Jumat, 16.00."

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun phoneTest(body: suspend (ShiftPhone) -> Unit) = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        body(phone)
        phone.close()
    }

    /** Isi kartu "Toko sedang tutup." di halaman. */
    private val ShiftPhone.closedCard get() = state.shopClosed?.let { "$SHOP_CLOSED_TITLE ${nextOpenText(it.nextOpenAt, state.zone)}" }

    private suspend fun ShiftPhone.assertNothingOpened() {
        assertFalse(isShiftOpen)
        assertTrue("tidak ada shift di server", server.shifts.isEmpty())
        assertTrue("tidak ada shift di HP", openLocalShifts().isEmpty())
        assertTrue("tidak ada yang mengantre", unsent().isEmpty())
    }

    private suspend fun ShiftPhone.assertOneShift(sales: Int) {
        val shift = server.shifts.single()
        assertEquals("tepat satu shift di HP", listOf(shift.id), openLocalShifts().map { it.serverId })
        assertEquals(sales - onlineSales, shift.saleIds.size)
        assertTrue("tidak ada yang tertinggal: ${unsent()}", unsent().isEmpty())
        assertTrue("tidak ada yang perlu ditinjau", server.reviews.isEmpty())
    }

    // region Fitur mati

    @Test fun `jam buka mati, panggilannya sama persis seperti sebelum ada fitur ini`() = phoneTest { phone ->
        phone.server.calls.clear()
        phone.openShift("300000")
        val opening = phone.server.calls.takeWhile { it != "summary" }
        assertEquals(listOf("active", "sync-open", "active"), opening.take(3))
        assertFalse("open" in phone.server.calls)
        phone.assertOneShift(sales = 0)
    }

    @Test fun `jam buka belum pernah diketahui dan server lama tidak mengenalnya, buka shift seperti biasa`() = phoneTest { phone ->
        phone.loseConnection()
        phone.openShift("300000")
        assertTrue(phone.isShiftOpen)
        phone.reconnect()
        phone.syncAll()
        assertFalse("open" in phone.server.calls)
        phone.assertOneShift(sales = 0)
    }

    // endregion
    // region Toko buka atau diizinkan

    @Test fun `toko buka, shift dibuka lewat server dan langsung bisa berjualan`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.openShift("300000")
        assertNull(phone.problem)
        assertEquals(1, phone.server.calls.count { it == "open" })
        assertFalse("sync-open" in phone.server.calls)
        assertEquals(300_000L, phone.server.shifts.single().openingCash)
        phone.sellCash()
        phone.assertOneShift(sales = 1)
    }

    @Test fun `shift yang dibuka lewat server tetap dikenal setelah internet putus`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.openShift("300000")
        phone.loseConnection()
        phone.restart()
        assertTrue(phone.isShiftOpen)
        phone.sellCash()
        phone.reconnect()
        phone.syncAll()
        phone.assertOneShift(sales = 1)
    }

    @Test fun `toko tutup tetapi ada izin pemilik`() = phoneTest { phone ->
        phone.server.hours = opensAtFour.copy(
            activePermit = ShiftPermitDto("izin-1", "ONE_HOUR", "2027-01-15T07:30:00Z", "2027-01-15T08:30:00Z", "Budi"),
        )
        phone.openShift("300000")
        assertTrue(phone.isShiftOpen)
    }

    // endregion
    // region Ditolak

    @Test fun `ditolak karena toko tutup, tidak ada shift di mana pun`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.openShift("300000")
        assertEquals(closedText, phone.closedCard)
        phone.assertNothingOpened()
    }

    @Test fun `setelah ditolak, internet putus tidak membuka jalan`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.openShift("300000")
        phone.loseConnection()
        phone.openShift("300000")
        assertEquals(closedText, phone.closedCard)
        phone.restart()
        phone.openShift("300000")
        assertEquals("aplikasi ditutup lalu dibuka lagi", closedText, phone.closedCard)
        phone.openShiftPage(cashierId = "kasir-2")
        phone.openShift("300000")
        assertEquals("ganti akun", closedText, phone.closedCard)
        phone.assertNothingOpened()
    }

    @Test fun `setelah ditolak, kiriman yang tidak berangkat atau tanpa jawaban juga tidak membuka shift di HP`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.openShift("300000")
        phone.server.refusesConnection = true
        phone.openShift("300000")
        phone.server.refusesConnection = false
        phone.assertNothingOpened()
        phone.server.losesRequestOf += "open"
        phone.openShift("300000")
        assertNotNull(phone.problem)
        phone.assertNothingOpened()
    }

    @Test fun `penolakan selesai begitu shift boleh dibuka lagi`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.openShift("300000")
        phone.loseConnection()
        phone.pass(minutes = 29)
        phone.openShift("300000")
        assertFalse(phone.isShiftOpen)
        phone.pass(minutes = 1)
        phone.openShift("300000")
        assertTrue("30 menit sebelum buka", phone.isShiftOpen)
    }

    @Test fun `pemilik mematikan jam buka, penolakan tidak berlaku lagi`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.openShift("300000")
        phone.server.hours = opensAtFour.copy(enabled = false)
        phone.openShift("300000")
        assertTrue(phone.isShiftOpen)
        assertEquals("lewat jalur biasa", 1, phone.server.calls.count { it == "sync-open" })
    }

    @Test fun `server menerima pembukaan, penolakan dilupakan`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.openShift("300000")
        assertNotNull(phone.shopHours.standingRefusal())
        phone.server.approvals += "setuju-1"
        val result = phone.opener.open("kasir-1", BigDecimal("300000"), isOffline = false, managerApprovalId = "setuju-1")
        assertTrue(result.toString(), result is OpenShiftResult.OnServer)
        assertNull(phone.shopHours.standingRefusal())
        assertEquals(setOf("setuju-1"), phone.server.usedApprovals)
    }

    @Test fun `kartu toko tutup tetap ada setelah kembali ke halaman ini, dan hilang bila sudah boleh buka`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.openShift("300000")
        phone.restart()
        assertEquals(closedText, phone.closedCard)
        phone.pass(minutes = 30)
        phone.shift.onResume()
        phone.settle()
        assertNull(phone.closedCard)
    }

    @Test fun `semua hari libur, tidak ada jadwal buka`() = phoneTest { phone ->
        phone.server.hours = opensAtFour.copy(days = opensAtFour.days.map { it.copy(closed = true, openTime = null, closeTime = null) })
        phone.openShift("300000")
        assertEquals("Toko sedang tutup. Belum ada jadwal buka.", phone.closedCard)
        phone.loseConnection()
        phone.pass(minutes = 60 * 24 * 7)
        phone.openShift("300000")
        assertFalse(phone.isShiftOpen)
    }

    // endregion
    // region PIN pemilik

    private fun ShiftPhone.refusedThenApproved(approval: String = "setuju-1") {
        openShift("300000")
        act(KasShiftAction.AskOwnerPin)
        assertEquals(KasShiftSheet.OwnerApproval("outlet-1"), state.sheet)
        act(KasShiftAction.OwnerApproved(approval))
    }

    @Test fun `PIN pemilik benar, shift langsung dibuka tanpa menekan tombol lagi`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.server.approvals += "setuju-1"
        phone.refusedThenApproved()
        assertTrue(phone.isShiftOpen)
        assertNull(phone.closedCard)
        assertEquals(setOf("setuju-1"), phone.server.usedApprovals)
        assertEquals(300_000L, phone.server.shifts.single().openingCash)
        phone.sellCash()
        phone.assertOneShift(sales = 1)
    }

    @Test fun `persetujuan kedaluwarsa, shift tidak dibuka dan persetujuannya tidak dipakai lagi`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.server.answers["open"] = FakeShiftServer.refusal(422, "OUTSIDE_BUSINESS_HOURS", """{"nextOpenAt":"2027-01-15T09:00:00Z","shiftOpenFrom":"2027-01-15T08:30:00Z"}""")
        phone.openShift("300000")
        phone.server.answers["open"] = FakeShiftServer.refusal(409, "MANAGER_APPROVAL_EXPIRED")
        phone.act(KasShiftAction.OwnerApproved("setuju-1"))
        assertEquals("Persetujuan pemilik sudah kedaluwarsa. Silakan minta persetujuan baru.", phone.problem)
        phone.assertNothingOpened()
        phone.openShift("300000")
        assertEquals("dicoba lagi tanpa persetujuan lama", closedText, phone.closedCard)
        assertNull(phone.problem)
    }

    @Test fun `internet putus setelah PIN benar, Coba lagi memakai persetujuan yang sama`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.server.approvals += "setuju-1"
        phone.openShift("300000")
        phone.server.losesRequestOf += "open"
        phone.act(KasShiftAction.OwnerApproved("setuju-1"))
        phone.assertNothingOpened()
        phone.reconnect()
        phone.act(KasShiftAction.OpenShift)
        assertTrue(phone.isShiftOpen)
        assertEquals(setOf("setuju-1"), phone.server.usedApprovals)
        phone.assertOneShift(sales = 0)
    }

    @Test fun `PIN benar tetapi jawaban Buka shift hilang, Coba lagi menemukan shift itu`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.server.approvals += "setuju-1"
        phone.openShift("300000")
        phone.server.losesAnswerOf += "open"
        phone.act(KasShiftAction.OwnerApproved("setuju-1"))
        assertFalse(phone.isShiftOpen)
        phone.reconnect()
        phone.act(KasShiftAction.OpenShift)
        assertTrue(phone.isShiftOpen)
        phone.assertOneShift(sales = 0)
        assertNull("server sudah menerima", phone.shopHours.standingRefusal())
    }

    @Test fun `uang awal belum diisi, kasir diberi tahu`() = phoneTest { phone ->
        phone.server.hours = opensAtFour
        phone.openShift("300000")
        phone.act(KasShiftAction.OpeningCash(""), KasShiftAction.AskOwnerPin)
        assertEquals("Isi dulu uang awal di laci.", phone.problem)
        assertNull(phone.state.sheet)
    }

    // endregion
    // region Jawaban hilang

    @Test fun `kiriman sampai tetapi jawabannya hilang, penjualan dan kas masuk ke shift yang sama`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.server.losesAnswerOf += "open"
        phone.openShift("300000")
        assertEquals("shift sudah ada di server", 1, phone.server.shifts.size)
        assertTrue("kasir tidak menunggu", phone.isShiftOpen)
        phone.sellCash()
        phone.cashOut("20000", "Beli air")
        phone.pass(minutes = 5)

        phone.reconnect()
        phone.syncAll()
        phone.assertOneShift(sales = 1)
        val shift = phone.server.shifts.single()
        assertEquals(listOf(70_000L, 20_000L), listOf(shift.cashSales, shift.cashOut))

        phone.restart()
        phone.closeShift("350000")
        assertEquals(350_000L, phone.server.shifts.single().closingCash)
        assertTrue(phone.unsent().isEmpty())
    }

    @Test fun `jawaban hilang dan shift ditutup tanpa internet, penutupannya juga masuk`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.server.losesAnswerOf += "open"
        phone.openShift("300000")
        phone.sellCash()
        phone.closeShift("370000")
        assertFalse(phone.isShiftOpen)
        phone.reconnect()
        phone.syncAll()
        val shift = phone.server.shifts.single()
        assertEquals(listOf(1, 1), listOf(shift.saleIds.size, shift.closeCount))
        assertEquals(370_000L, shift.closingCash)
        assertTrue(phone.unsent().isEmpty())
        assertTrue(phone.server.reviews.isEmpty())
    }

    @Test fun `aplikasi ditutup sebelum antrean jalan, shiftnya tetap satu`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.server.losesAnswerOf += "open"
        phone.openShift("300000")
        phone.sellCash()
        phone.restart()
        phone.sellCash()
        phone.reconnect()
        phone.restart()
        assertTrue(phone.isShiftOpen)
        phone.syncAll()
        phone.assertOneShift(sales = 2)
    }

    @Test fun `ulangan kiriman online juga hilang, putaran berikutnya yang menyambungkan`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.server.losesAnswerOf += "open"
        phone.openShift("300000")
        phone.sellCash()
        phone.reconnect()
        phone.server.losesAnswerOf += "open"
        phone.kasir.engine!!.runOnce("kasir-1")
        assertEquals("belum tersambung, tidak ada yang dibuang", 2, phone.unsent().size)
        phone.reconnect()
        phone.pass(minutes = 61)
        phone.syncAll()
        phone.assertOneShift(sales = 1)
    }

    @Test fun `kiriman tidak pernah sampai, shift dari HP yang dipakai`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.server.losesRequestOf += "open"
        phone.openShift("300000")
        assertTrue(phone.isShiftOpen)
        assertTrue(phone.server.shifts.isEmpty())
        phone.sellCash()
        phone.reconnect()
        phone.syncAll()
        phone.assertOneShift(sales = 1)
        assertNotNull("dibuat lewat jalur sinkron", phone.server.shifts.single().clientId)
    }

    @Test fun `jawaban hilang tetapi internet segera kembali, shift yang ada langsung dipakai`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.server.answers["open"] = FakeShiftServer.refusal(502, "BAD_GATEWAY")
        phone.openShift("300000")
        assertTrue(phone.isShiftOpen)
        assertEquals("diulang dengan kunci yang sama", 2, phone.server.calls.count { it == "open" })
        phone.assertOneShift(sales = 0)
    }

    // endregion
    // region Tanpa internet di luar jam

    /** Jam buka terakhir sudah tersimpan di HP, seperti setelah sinkron harian. */
    private suspend fun ShiftPhone.knowsHours(hours: BusinessHoursDto) {
        server.hours = hours
        hoursStore.save(hours)
    }

    @Test fun `tanpa internet di luar jam, shift tetap bisa dibuka dan kasir diberi tahu`() = phoneTest { phone ->
        phone.knowsHours(opensAtFour)
        phone.loseConnection()
        phone.restart()
        assertTrue(phone.state.isOutsideHours && phone.state.isOffline)
        assertNull(phone.closedCard)
        phone.openShift("300000")
        assertTrue(phone.isShiftOpen)
        assertEquals("Di luar jam buka, dicatat untuk pemilik. Akan dikirim saat ada internet", phone.state.notice?.detail)
        phone.sellCash()
        phone.reconnect()
        phone.syncAll()
        phone.assertOneShift(sales = 1)
    }

    @Test fun `tanpa internet pada jam buka, tidak ada pemberitahuan`() = phoneTest { phone ->
        phone.knowsHours(openNow)
        phone.loseConnection()
        phone.restart()
        assertFalse(phone.state.isOutsideHours)
        phone.openShift("300000")
        assertEquals("Akan dikirim saat ada internet", phone.state.notice?.detail)
    }

    @Test fun `jam buka belum pernah diketahui atau dimatikan, tidak ada pemberitahuan`() = phoneTest { phone ->
        phone.loseConnection()
        phone.restart()
        assertFalse(phone.state.isOutsideHours)
        phone.knowsHours(opensAtFour.copy(enabled = false))
        phone.restart()
        assertFalse(phone.state.isOutsideHours)
    }

    @Test fun `izin pemilik yang masih berlaku berarti tidak di luar jam`() = phoneTest { phone ->
        phone.knowsHours(opensAtFour.copy(activePermit = ShiftPermitDto("izin-1", "ONE_HOUR", "2027-01-15T07:30:00Z", "2027-01-15T08:20:00Z", "Budi")))
        assertFalse(phone.shopHours.isOutsideHours())
        phone.pass(minutes = 20)
        assertTrue("izinnya habis", phone.shopHours.isOutsideHours())
    }

    // endregion
    // region Lewat jam tutup

    @Test fun `shift lewat jam tutup tetap bisa berjualan, dan pengingatnya hilang saat toko buka lagi`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.openShift("300000")
        val opened = phone.running!!.openedAt.toInstantOrNull()!!
        phone.pass(minutes = 6 * 60 - 1)
        assertFalse("20.59", phone.shopHours.isPastClosing(opened))
        phone.pass(minutes = 1)
        assertTrue("21.00", phone.shopHours.isPastClosing(opened))
        phone.sellCash()
        phone.syncAll()
        assertEquals(1, phone.kasir.localSales() + phone.onlineSales)
        assertTrue(phone.isShiftOpen)
    }

    @Test fun `jam buka mati, tidak pernah lewat jam tutup`() = phoneTest { phone ->
        phone.openShift("300000")
        val opened = phone.running!!.openedAt.toInstantOrNull()!!
        phone.pass(minutes = 12 * 60)
        assertFalse(phone.shopHours.isPastClosing(opened))
    }

    // endregion
    // region Keadaan lain

    @Test fun `shift dari versi lama yang masih terbuka tetap jalan, menjual, dan bisa ditutup`() = phoneTest { phone ->
        phone.loseConnection()
        phone.kasir.shiftService.openLocalSession("kasir-1", BigDecimal("300000"))
        phone.reconnect()
        phone.server.hours = opensAtFour
        phone.restart()
        assertTrue(phone.isShiftOpen)
        phone.sellCash()
        phone.syncAll()
        phone.assertOneShift(sales = 1)
        phone.closeShift("370000")
        assertFalse(phone.isShiftOpen)
        assertEquals(370_000L, phone.server.shifts.single().closingCash)
    }

    @Test fun `penutupan shift sebelumnya dikirim dulu, baru shift berikutnya dibuka`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.openShift("300000")
        phone.loseConnection()
        phone.closeShift("300000")
        phone.reconnect()
        phone.pass(minutes = 61)
        phone.openShift("200000")
        assertTrue(phone.isShiftOpen)
        phone.syncAll()
        assertEquals(listOf(300_000L, 200_000L), phone.server.shifts.map { it.openingCash })
        assertEquals(200_000L, phone.server.active?.openingCash)
        assertTrue(phone.unsent().isEmpty())
    }

    @Test fun `penutupan sebelumnya belum bisa terkirim dan toko tutup, shift baru tidak dibuka di HP`() = phoneTest { phone ->
        phone.server.hours = openNow
        phone.openShift("300000")
        phone.loseConnection()
        phone.closeShift("300000")
        phone.reconnect()
        phone.server.hours = opensAtFour
        phone.server.repeatsAnswers = true
        phone.server.answers["active"] = retrofit2.Response.success(id.dagara.app.data.remote.ApiEnvelope(data = null))
        phone.server.answers["sync-close"] = FakeShiftServer.refusal(500, "INTERNAL_ERROR")
        phone.openShift("200000")
        assertEquals(closedText, phone.closedCard)
        assertEquals(1, phone.server.shifts.size)
        assertNull(phone.kasir.shiftService.openShiftOf("kasir-1"))
    }

    // endregion
}
