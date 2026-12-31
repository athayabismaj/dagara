package id.dagara.app.data.hours

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.local.model.AppSettingKeys
import id.dagara.app.data.remote.v1.BusinessHoursDto
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Jam buka terakhir dari server dan jawaban "toko sedang tutup", per toko di HP ini.
 *
 * Jawaban itu berlaku untuk toko, bukan untuk kasir, jadi tetap ada setelah ganti akun atau aplikasi ditutup. Ia hanya
 * hilang bila server menerima pembukaan shift, pemilik mematikan jam buka, atau waktu buka berikutnya tiba.
 */
class BusinessHoursStore(
    private val dao: AppSettingDao,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    suspend fun read(outletId: String): BusinessHours? = decodeHours(dao.getValue(hoursKey(outletId)))

    fun observe(outletId: String): Flow<BusinessHours?> = dao.observeSettings()
        .map { settings -> settings.firstOrNull { it.key == hoursKey(outletId) }?.value }
        .distinctUntilChanged()
        .map(::decodeHours)

    suspend fun save(dto: BusinessHoursDto) {
        write(hoursKey(dto.outletId), JSON.encodeToString(BusinessHoursDto.serializer(), dto))
        if (!dto.enabled) forgetRefusal(dto.outletId)
    }

    suspend fun rememberRefusal(outletId: String, refusal: ShopClosedRefusal) {
        val stored = StoredRefusal(refusal.nextOpenAt?.toEpochMilli(), refusal.shiftOpenFrom?.toEpochMilli())
        write(refusalKey(outletId), JSON.encodeToString(StoredRefusal.serializer(), stored))
    }

    /** Penolakan yang masih berlaku pada [at]; yang sudah lewat langsung dibuang. */
    suspend fun refusalAt(outletId: String, at: Instant): ShopClosedRefusal? {
        val raw = dao.getValue(refusalKey(outletId)) ?: return null
        val refusal = runCatching { JSON.decodeFromString(StoredRefusal.serializer(), raw) }.getOrNull()?.toRefusal()
        if (refusal == null || refusal.isOverAt(at)) {
            forgetRefusal(outletId)
            return null
        }
        return refusal
    }

    suspend fun forgetRefusal(outletId: String) {
        dao.deleteByKeys(listOf(refusalKey(outletId)))
    }

    private suspend fun write(key: String, value: String) =
        dao.upsert(AppSettingEntity(key = key, value = value, updatedAt = clockMillis()))

    private fun decodeHours(raw: String?): BusinessHours? = raw?.let {
        runCatching { JSON.decodeFromString(BusinessHoursDto.serializer(), it).toBusinessHours() }.getOrNull()
    }

    @Serializable
    private data class StoredRefusal(val nextOpenAt: Long? = null, val shiftOpenFrom: Long? = null) {
        fun toRefusal() = ShopClosedRefusal(
            nextOpenAt = nextOpenAt?.let(Instant::ofEpochMilli),
            shiftOpenFrom = shiftOpenFrom?.let(Instant::ofEpochMilli),
        )
    }

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }
        fun hoursKey(outletId: String) = AppSettingKeys.BUSINESS_HOURS_PREFIX + outletId
        fun refusalKey(outletId: String) = AppSettingKeys.SHOP_CLOSED_REFUSAL_PREFIX + outletId
    }
}
