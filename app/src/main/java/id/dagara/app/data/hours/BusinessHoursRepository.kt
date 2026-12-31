package id.dagara.app.data.hours

import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.BusinessDayDto
import id.dagara.app.data.remote.v1.BusinessHoursDto
import id.dagara.app.data.remote.v1.BusinessHoursV1Api
import id.dagara.app.data.remote.v1.GrantShiftPermitRequestDto
import id.dagara.app.data.remote.v1.ShiftPermitDto
import id.dagara.app.data.remote.v1.UpdateBusinessHoursRequestDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Response

interface BusinessHoursRepository {
    suspend fun load(outletId: String): RepositoryResult<BusinessHours>
    suspend fun save(outletId: String, isEnabled: Boolean, days: List<BusinessDay>): RepositoryResult<BusinessHours>
    suspend fun grantPermit(outletId: String, duration: ShiftPermitDuration): RepositoryResult<BusinessHours>
    suspend fun revokePermit(outletId: String): RepositoryResult<BusinessHours>
}

/** Setiap jawaban server langsung disimpan sebagai jam buka terakhir di HP. */
class V1BusinessHoursRepository(
    private val apiProvider: () -> BusinessHoursV1Api,
    private val store: BusinessHoursStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BusinessHoursRepository {

    override suspend fun load(outletId: String) = request { it.getBusinessHours(outletId) }

    override suspend fun save(outletId: String, isEnabled: Boolean, days: List<BusinessDay>) =
        request { it.updateBusinessHours(outletId, UpdateBusinessHoursRequestDto(isEnabled, days.map(BusinessDay::toDto))) }

    override suspend fun grantPermit(outletId: String, duration: ShiftPermitDuration) =
        request { it.grantShiftPermit(outletId, GrantShiftPermitRequestDto(duration.name)) }

    override suspend fun revokePermit(outletId: String) = request { it.revokeShiftPermit(outletId) }

    private suspend fun request(
        call: suspend (BusinessHoursV1Api) -> Response<ApiEnvelope<BusinessHoursDto>>,
    ): RepositoryResult<BusinessHours> = withContext(ioDispatcher) {
        safeApiCall { call(apiProvider()) }.toRepositoryResult { envelope ->
            val dto = envelope.data
            val hours = dto?.let { runCatching { it.toBusinessHours() }.getOrNull() }
            if (dto == null || hours == null) {
                return@toRepositoryResult RepositoryResult.Error(
                    code = ApiErrorCodes.INVALID_RESPONSE,
                    message = "Jam buka toko belum bisa dibaca. Coba lagi.",
                )
            }
            store.save(dto)
            RepositoryResult.Success(hours)
        }
    }
}

private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

internal fun BusinessHoursDto.toBusinessHours() = BusinessHours(
    outletId = outletId,
    isEnabled = enabled,
    zone = ZoneId.of(timezone),
    days = days.map(BusinessDayDto::toBusinessDay).sortedBy(BusinessDay::day),
    activePermit = activePermit?.toShiftPermit(),
)

private fun BusinessDayDto.toBusinessDay() = BusinessDay(
    day = DayOfWeek.valueOf(day),
    isClosed = closed,
    open = openTime?.takeUnless { closed }?.let(LocalTime::parse),
    close = closeTime?.takeUnless { closed }?.let(LocalTime::parse),
)

private fun BusinessDay.toDto() = BusinessDayDto(
    day = day.name,
    closed = isClosed,
    openTime = open?.takeUnless { isClosed }?.format(CLOCK_FORMAT),
    closeTime = close?.takeUnless { isClosed }?.format(CLOCK_FORMAT),
)

private fun ShiftPermitDto.toShiftPermit() = ShiftPermit(
    id = id,
    duration = ShiftPermitDuration.valueOf(duration),
    expiresAt = OffsetDateTime.parse(expiresAt).toInstant(),
    grantedByName = grantedByName,
)
