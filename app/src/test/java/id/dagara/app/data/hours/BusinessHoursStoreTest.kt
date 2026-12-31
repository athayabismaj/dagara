package id.dagara.app.data.hours

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.BusinessHoursDto
import id.dagara.app.data.remote.v1.BusinessHoursV1Api
import id.dagara.app.data.remote.v1.GrantShiftPermitRequestDto
import id.dagara.app.data.remote.v1.ShiftPermitDto
import id.dagara.app.data.remote.v1.UpdateBusinessHoursRequestDto
import id.dagara.app.data.repository.RepositoryResult
import java.io.IOException
import java.time.DayOfWeek
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BusinessHoursStoreTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        TbTerminalDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val store = BusinessHoursStore(database.appSettingDao())
    private val api = FakeBusinessHoursApi()
    private val repository = V1BusinessHoursRepository({ api }, store)
    private val refusal = ShopClosedRefusal(
        nextOpenAt = jakarta("2027-01-02 08:00:00"),
        shiftOpenFrom = jakarta("2027-01-02 07:30:00"),
    )

    @After
    fun tearDown() = database.close()

    @Test
    fun `jawaban server disimpan dan dibaca lagi saat internet putus`() = runTest {
        api.answer = hoursDto(
            permit = ShiftPermitDto("p1", "TWO_HOURS", "2027-01-01T15:00:00Z", "2027-01-01T17:00:00Z", "Budi"),
        )
        assertTrue(repository.load("outlet-1") is RepositoryResult.Success)
        api.answer = null

        assertFalse(repository.load("outlet-1") is RepositoryResult.Success)
        val kept = store.read("outlet-1")!!
        assertTrue(kept.isEnabled)
        assertEquals(DayOfWeek.entries, kept.days.map(BusinessDay::day))
        assertEquals("Budi", kept.activePermit?.grantedByName)
        assertEquals(Instant.parse("2027-01-01T17:00:00Z"), kept.activePermit?.expiresAt)
        assertEquals(kept, store.observe("outlet-1").first())
        assertNull(store.read("outlet-2"))
    }

    @Test
    fun `menyimpan mengirim tujuh hari dan hari libur tanpa jam`() = runTest {
        repository.save("outlet-1", isEnabled = true, days = weekHours("08:00", "21:00", DayOfWeek.SUNDAY).days)

        val sent = api.saved!!
        assertEquals(7, sent.days.size)
        assertEquals("08:00", sent.days.first().openTime)
        assertTrue(sent.days.last().closed)
        assertNull(sent.days.last().openTime)
    }

    @Test
    fun `penolakan bertahan setelah ganti usaha sampai waktu buka berikutnya`() = runTest {
        store.rememberRefusal("outlet-1", refusal)

        LocalAppSettingsDataSource(database.appSettingDao()).clearTenantScopedSettings()

        assertEquals(refusal, store.refusalAt("outlet-1", jakarta("2027-01-02 07:29:59")))
        assertNull("toko lain tidak ikut", store.refusalAt("outlet-2", jakarta("2027-01-01 22:00:00")))
        assertNull(store.refusalAt("outlet-1", jakarta("2027-01-02 07:30:00")))
        assertNull("sudah dibuang", store.refusalAt("outlet-1", jakarta("2027-01-01 22:00:00")))
    }

    @Test
    fun `penolakan hilang hanya bila pemilik mematikan jam buka`() = runTest {
        val at = jakarta("2027-01-01 22:00:00")
        store.rememberRefusal("outlet-1", refusal)

        store.save(hoursDto(enabled = true))
        assertNotNull(store.refusalAt("outlet-1", at))
        store.save(hoursDto(enabled = false))
        assertNull(store.refusalAt("outlet-1", at))
    }

    @Test
    fun `penolakan tanpa jadwal buka tidak kedaluwarsa sendiri`() = runTest {
        store.rememberRefusal("outlet-1", ShopClosedRefusal(null, null))

        assertNotNull(store.refusalAt("outlet-1", jakarta("2027-06-01 12:00:00")))
        store.forgetRefusal("outlet-1")
        assertNull(store.refusalAt("outlet-1", jakarta("2027-06-01 12:00:00")))
    }
}

/** `null` berarti tidak ada internet. */
class FakeBusinessHoursApi(var answer: BusinessHoursDto? = hoursDto()) : BusinessHoursV1Api {
    var saved: UpdateBusinessHoursRequestDto? = null

    override suspend fun getBusinessHours(outletId: String) = reply()

    override suspend fun updateBusinessHours(
        outletId: String,
        request: UpdateBusinessHoursRequestDto,
    ): Response<ApiEnvelope<BusinessHoursDto>> {
        saved = request
        return reply()
    }

    override suspend fun grantShiftPermit(outletId: String, request: GrantShiftPermitRequestDto) = reply()

    override suspend fun revokeShiftPermit(outletId: String) = reply()

    private fun reply(): Response<ApiEnvelope<BusinessHoursDto>> =
        Response.success(ApiEnvelope(data = answer ?: throw IOException("putus")))
}
