package id.dagara.app.data.cash

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.AppSettingKeys
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CashSessionDto
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.OpenCashSessionRequestDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.v1.SyncHttpResult
import id.dagara.app.data.sync.v1.SyncOutcomeClassifier
import id.dagara.app.data.sync.v1.SyncPayloads
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** Jawaban server atas satu kiriman Buka shift lewat jalur online. */
sealed interface OnlineOpenResult {
    data class Opened(val session: CashSessionDto) : OnlineOpenResult

    /** Server menjawab dan tidak membuat shift. */
    data class Refused(val error: RepositoryResult.Error) : OnlineOpenResult

    /** Kiriman pasti tidak meninggalkan HP. */
    data object NotSent : OnlineOpenResult

    /** Kiriman mungkin sudah tersimpan, tetapi jawabannya tidak sampai. */
    data object Unknown : OnlineOpenResult
}

/** Isi kiriman Buka shift online, dicatat sebelum dikirim supaya bisa diulang persis sama. */
@Serializable
data class OnlineOpening(
    val key: String,
    val openingCash: Long,
    val managerApprovalId: String? = null,
    /** Terisi setelah shift ini dipastikan ada di server lewat jalur online. */
    val serverId: String? = null,
)

/**
 * Penangkal shift ganda. Server tidak menyimpan identitas dari HP untuk shift yang dibuka online, jadi jalur sinkron tidak
 * mengenalinya. Kunci kiriman online karena itu dipakai juga sebagai identitas shift di HP: bila jawabannya hilang dan shift
 * terlanjur dibuka di HP, kiriman online diulang dengan kunci yang sama dan server mengembalikan shift yang sama.
 */
class OnlineShiftOpenings(
    private val dao: AppSettingDao,
    private val apiProvider: () -> CashSessionV1Api,
    private val deviceId: String,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    /** Pendek: kasir yang menekan Buka shift harus segera bisa berjualan, juga bila internet putus. */
    private val timeout: Duration = 10.seconds,
) {
    suspend fun begin(openingCash: Long, managerApprovalId: String?): OnlineOpening =
        OnlineOpening(SyncPayloads.newClientGeneratedId(), openingCash, managerApprovalId).also { save(it) }

    suspend fun send(opening: OnlineOpening): OnlineOpenResult {
        val request = OpenCashSessionRequestDto(opening.key, opening.openingCash, managerApprovalId = opening.managerApprovalId)
        val result = withTimeoutOrNull(timeout) {
            safeApiCall { apiProvider().open(request, deviceId) }.toRepositoryResult { envelope ->
                envelope.data?.let { RepositoryResult.Success(it) }
                    ?: RepositoryResult.Error(ApiErrorCodes.INVALID_RESPONSE, "")
            }
        }
        return when {
            result == null -> OnlineOpenResult.Unknown
            result is RepositoryResult.Success -> OnlineOpenResult.Opened(result.data)
            ServerUnavailabilityClassifier.neverLeftPhone(result) -> OnlineOpenResult.NotSent
            result is RepositoryResult.Error && result.isAnsweredByServer() -> OnlineOpenResult.Refused(result)
            else -> OnlineOpenResult.Unknown
        }
    }

    /** Galat 5xx dan jawaban yang tidak terbaca bisa datang setelah shiftnya tersimpan. */
    private fun RepositoryResult.Error.isAnsweredByServer(): Boolean = httpStatus in HTTP_CLIENT_ERRORS && httpStatus != HTTP_TIMEOUT

    suspend fun forget(opening: OnlineOpening) = remove(opening.key)

    /**
     * Hasil akhir mengirim pembukaan shift dari antrean. Bila server menjawab masih ada shift terbuka dan shift ini pernah
     * dikirim online, kiriman online diulang; jawabannya menjadi hasil kiriman antrean.
     */
    suspend fun settle(item: SyncQueueEntity, result: SyncHttpResult): SyncHttpResult {
        val opening = item.clientGeneratedId?.let { read(it) } ?: return result
        if (result is SyncHttpResult.Ok) {
            if (result.serverId != null && opening.serverId == null) forget(opening)
            return result
        }
        val isOtherShiftOpen = (result as? SyncHttpResult.Error)?.code.equals(ApiErrorCodes.ACTIVE_CASH_SESSION_EXISTS, ignoreCase = true)
        if (!isOtherShiftOpen) return result
        return when (val sent = send(opening)) {
            is OnlineOpenResult.Opened -> {
                save(opening.copy(serverId = sent.session.id))
                SyncHttpResult.Ok(
                    httpStatus = HTTP_OK,
                    syncStatus = SyncOutcomeClassifier.DUPLICATE,
                    serverId = sent.session.id,
                    documentNumber = sent.session.sessionNumber.takeIf(String::isNotBlank),
                )
            }
            OnlineOpenResult.NotSent, OnlineOpenResult.Unknown -> SyncHttpResult.Network("Internet bermasalah. Akan dicoba lagi otomatis.")
            is OnlineOpenResult.Refused -> result
        }
    }

    /**
     * Penjualan, catatan kas, dan penutupan dibekukan dengan identitas shift dari HP. Bila shift itu ternyata dibuka online,
     * server hanya mengenal id-nya, jadi rujukannya diganti pada kiriman; isi di antrean tidak berubah.
     */
    suspend fun withKnownShift(payloadJson: String): String {
        val payload = runCatching { JSON.parseToJsonElement(payloadJson).jsonObject }.getOrNull() ?: return payloadJson
        val ref = payload[SESSION_REF] as? JsonObject ?: return payloadJson
        val key = (ref[CLIENT_GENERATED_ID] as? JsonPrimitive)?.contentOrNull ?: return payloadJson
        val serverId = read(key)?.serverId ?: return payloadJson
        return JsonObject(payload + (SESSION_REF to JsonObject(mapOf(SERVER_ID to JsonPrimitive(serverId))))).toString()
    }

    private suspend fun save(opening: OnlineOpening) = dao.upsert(
        AppSettingEntity(settingKey(opening.key), JSON.encodeToString(OnlineOpening.serializer(), opening), clockMillis()),
    )

    private suspend fun read(key: String): OnlineOpening? =
        dao.getValue(settingKey(key))?.let { runCatching { JSON.decodeFromString(OnlineOpening.serializer(), it) }.getOrNull() }

    private suspend fun remove(key: String) {
        dao.deleteByKeys(listOf(settingKey(key)))
    }

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }
        val HTTP_CLIENT_ERRORS = 400..499
        const val HTTP_OK = 200
        const val HTTP_TIMEOUT = 408
        const val SESSION_REF = "sessionRef"
        const val CLIENT_GENERATED_ID = "clientGeneratedId"
        const val SERVER_ID = "serverId"
        fun settingKey(key: String) = AppSettingKeys.ONLINE_SHIFT_OPENING_PREFIX + key
    }
}
