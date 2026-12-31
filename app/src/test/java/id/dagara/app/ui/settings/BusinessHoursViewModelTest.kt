package id.dagara.app.ui.settings

import id.dagara.app.data.hours.BusinessDay
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.hours.BusinessHoursRepository
import id.dagara.app.data.hours.JAKARTA
import id.dagara.app.data.hours.ShiftPermit
import id.dagara.app.data.hours.ShiftPermitDuration
import id.dagara.app.data.hours.jakarta
import id.dagara.app.data.hours.weekHours
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.settings.pages.remainingLabel
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BusinessHoursViewModelTest {
    private val server = FakeHoursRepository()
    private var now = jakarta("2027-01-01 21:15:00")
    private val permit = ShiftPermit("p1", ShiftPermitDuration.TWO_HOURS, jakarta("2027-01-01 23:15:00"), "Budi")

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun open(outletId: String? = "outlet-1") = BusinessHoursViewModel({ outletId }, server) { now.toEpochMilli() }

    @Test
    fun `belum pernah diatur berarti mati dan isian awalnya 08_00 sampai 21_00`() {
        server.hours = weekHours("08:00", "21:00", isEnabled = false).copy(days = emptyList())

        val state = open().uiState.value

        assertFalse(state.form.isEnabled)
        assertFalse(state.hasChanges)
        assertEquals(List(7) { "08.00–21.00" }, state.form.days.map { it.hoursLabel() })
    }

    @Test
    fun `gagal memuat tidak menampilkan isian dan tidak bisa menyimpan`() {
        server.isOffline = true
        val viewModel = open()

        assertFalse(viewModel.uiState.value.isLoaded)
        assertNotNull(viewModel.uiState.value.loadError)
        viewModel.save()
        assertNull(server.sent)

        server.isOffline = false
        viewModel.load()
        assertTrue(viewModel.uiState.value.isLoaded)
        assertFalse(open(outletId = null).uiState.value.isLoaded)
    }

    @Test
    fun `gagal menyimpan tanpa internet mempertahankan isian`() {
        val viewModel = open()
        viewModel.edit { copy(isEnabled = false) }
        server.isOffline = true

        viewModel.save()

        val state = viewModel.uiState.value
        assertEquals("Jam buka belum tersimpan. Periksa internet, lalu coba lagi.", state.error)
        assertFalse(state.form.isEnabled)
        assertTrue(state.hasChanges)

        server.isOffline = false
        viewModel.save()
        assertTrue(viewModel.uiState.value.isSaved)
        assertFalse(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun `memberi izin tidak menghapus isian jam yang belum disimpan`() {
        val viewModel = open()
        viewModel.edit { withDay(BusinessDay(DayOfWeek.SUNDAY, isClosed = true)) }
        viewModel.choosePermit(ShiftPermitDuration.TWO_HOURS)
        server.hours = server.hours.copy(activePermit = permit)

        viewModel.grantPermit()

        val state = viewModel.uiState.value
        assertEquals(ShiftPermitDuration.TWO_HOURS, server.granted)
        assertEquals(permit, state.permit.activePermit)
        assertTrue(state.hasChanges)
        assertTrue(state.form.days.last().isClosed)
    }

    @Test
    fun `sisa waktu berjalan lalu izin habis`() {
        server.hours = server.hours.copy(activePermit = permit)
        val viewModel = open()
        assertEquals("Sisa 2 jam, sampai 23.15", permit.remainingLabel(now, JAKARTA))

        now = jakarta("2027-01-01 22:30:20")
        viewModel.refreshClock()
        assertEquals("Sisa 45 menit, sampai 23.15", permit.remainingLabel(viewModel.uiState.value.permit.now, JAKARTA))

        now = permit.expiresAt
        viewModel.refreshClock()
        assertNull(viewModel.uiState.value.permit.activePermit)
        assertEquals(
            "Sisa 1 jam 20 menit, sampai besok 00.15",
            permit.copy(expiresAt = jakarta("2027-01-02 00:15:00")).remainingLabel(jakarta("2027-01-01 22:55:00"), JAKARTA),
        )
    }

    @Test
    fun `gagal mencabut izin tetap menampilkan izinnya`() {
        server.hours = server.hours.copy(activePermit = permit)
        val viewModel = open()
        server.isOffline = true

        viewModel.revokePermit()
        assertEquals("Izin belum dicabut. Periksa internet, lalu coba lagi.", viewModel.uiState.value.permit.error)
        assertEquals(permit, viewModel.uiState.value.permit.activePermit)

        server.isOffline = false
        viewModel.revokePermit()
        assertNull(viewModel.uiState.value.permit.activePermit)
    }

    @Test
    fun `kartu izin hanya ada bila jam buka yang tersimpan nyala`() {
        server.hours = server.hours.copy(isEnabled = false)
        val viewModel = open()
        viewModel.edit { copy(isEnabled = true) }
        assertFalse("belum disimpan", viewModel.uiState.value.permit.isAvailable)

        viewModel.save()
        assertTrue(viewModel.uiState.value.permit.isAvailable)
    }

    @Test
    fun `samakan tidak mengubah hari libur`() {
        val form = weekHours("08:00", "21:00", DayOfWeek.SUNDAY).toForm()
        val monday = BusinessDay(DayOfWeek.MONDAY, isClosed = false, LocalTime.of(18, 0), LocalTime.of(2, 0))

        val labels = form.withSameHoursOnOpenDays(monday).days.map { it.hoursLabel() }

        assertEquals(List(6) { "18.00–02.00 sampai besok" } + "Libur", labels)
    }

    @Test
    fun `jam yang salah ditolak sebelum dipakai`() {
        val input = BusinessDayInput(DayOfWeek.MONDAY, isClosed = false, open = "0800", close = "2100")

        assertNotNull(input.toDayOrNull())
        assertEquals("Jam tutup tidak boleh sama dengan jam buka.", input.copy(close = "0800").closeError)
        assertEquals("Isi empat angka, misalnya 0800.", input.copy(open = "800").openError)
        assertEquals("Jam harus antara 00.00 dan 23.59.", input.copy(close = "2400").closeError)
        assertNull(input.copy(close = "0800").toDayOrNull())
        assertTrue(input.copy(close = "0800", isClosed = true).toDayOrNull()!!.isClosed)
        assertEquals("0800", BusinessDayInput.digitsOf("08.00"))
    }
}

internal class FakeHoursRepository(
    var hours: BusinessHours = weekHours("08:00", "21:00"),
) : BusinessHoursRepository {
    var isOffline = false
    var sent: BusinessHours? = null
    var granted: ShiftPermitDuration? = null

    override suspend fun load(outletId: String) = answer()

    override suspend fun save(outletId: String, isEnabled: Boolean, days: List<BusinessDay>): RepositoryResult<BusinessHours> {
        if (!isOffline) {
            hours = hours.copy(isEnabled = isEnabled, days = days)
            sent = hours
        }
        return answer()
    }

    override suspend fun grantPermit(outletId: String, duration: ShiftPermitDuration): RepositoryResult<BusinessHours> {
        granted = duration
        return answer()
    }

    override suspend fun revokePermit(outletId: String): RepositoryResult<BusinessHours> {
        if (!isOffline) hours = hours.copy(activePermit = null)
        return answer()
    }

    private fun answer(): RepositoryResult<BusinessHours> =
        if (isOffline) RepositoryResult.Exception(IOException("putus")) else RepositoryResult.Success(hours)
}
