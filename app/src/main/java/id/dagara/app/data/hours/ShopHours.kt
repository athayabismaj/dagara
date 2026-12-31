package id.dagara.app.data.hours

import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Jam buka toko kasir yang sedang masuk. Hitungannya memakai jam yang sudah dicocokkan dengan server. */
class ShopHours(
    private val outletId: suspend () -> String?,
    private val repository: BusinessHoursRepository,
    private val store: BusinessHoursStore,
    private val clockMillis: suspend () -> Long,
    private val timeout: Duration = 5.seconds,
) {
    /** [isServerReachable] `false`: [hours] adalah yang terakhir tersimpan karena server tidak terjangkau. */
    data class Latest(val hours: BusinessHours, val isServerReachable: Boolean)

    /** `null` bila jam buka belum pernah diketahui atau dimatikan: buka shift berjalan seperti tanpa fitur ini. */
    suspend fun latestIfEnabled(): Latest? {
        val outlet = outletId() ?: return null
        val loaded = withTimeoutOrNull(timeout) { repository.load(outlet) }
        val isReachable = loaded != null && !ServerUnavailabilityClassifier.isServerUnavailable(loaded)
        val hours = (loaded as? RepositoryResult.Success)?.data ?: store.read(outlet)
        return hours?.takeIf(BusinessHours::isEnabled)?.let { Latest(it, isReachable) }
    }

    /** Jawaban "toko sedang tutup" yang masih berlaku untuk toko ini. */
    suspend fun standingRefusal(): ShopClosedRefusal? = outletId()?.let { store.refusalAt(it, now()) }

    suspend fun rememberRefusal(refusal: ShopClosedRefusal) {
        outletId()?.let { store.rememberRefusal(it, refusal) }
    }

    suspend fun forgetRefusal() {
        outletId()?.let { store.forgetRefusal(it) }
    }

    suspend fun outlet(): String? = outletId()

    /** Di luar jam buka menurut data terakhir di HP, tanpa izin pemilik yang masih berlaku. */
    suspend fun isOutsideHours(): Boolean {
        val hours = saved() ?: return false
        val now = now()
        return !hours.allowsShiftOpenAt(now) && hours.activePermit?.isActiveAt(now) != true
    }

    /** Shift yang dibuka pada [openedAt] masih berjalan setelah jam tutup. */
    suspend fun isPastClosing(openedAt: Instant): Boolean = saved()?.isPastClosingFor(openedAt, now()) == true

    private suspend fun saved(): BusinessHours? = outletId()?.let { store.read(it) }

    suspend fun now(): Instant = Instant.ofEpochMilli(clockMillis())
}

/** Isi `details` dari 422 `OUTSIDE_BUSINESS_HOURS`. */
internal fun RepositoryResult.Error.toShopClosedRefusal(): ShopClosedRefusal {
    val fields = details ?: parsedError?.details
    return ShopClosedRefusal(nextOpenAt = fields.instant("nextOpenAt"), shiftOpenFrom = fields.instant("shiftOpenFrom"))
}

private fun JsonObject?.instant(name: String): Instant? = (this?.get(name) as? JsonPrimitive)?.contentOrNull
    ?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }
