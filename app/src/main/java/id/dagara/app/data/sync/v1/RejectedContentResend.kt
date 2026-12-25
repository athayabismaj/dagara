package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncStatus

/**
 * Server lama menolak isi yang tidak lolos validasi dan aplikasi menandainya gagal selamanya. Server sekarang
 * memasukkannya ke "Perlu ditinjau", jadi kegagalan lama dikirim ulang otomatis satu kali dengan isi dan identitas
 * yang sama.
 *
 * Kesempatan itu baru habis setelah server benar-benar menolak lagi. Koneksi putus atau gangguan server membuat
 * item kembali menunggu, bukan gagal, sehingga tidak menghabiskannya.
 */
internal object RejectedContentResend {
    private const val REFUSED_AGAIN = "REFUSED_BY_REVIEW_SERVER"
    private val CONTENT_REFUSAL_STATUSES = setOf(400, 404, 409, 422)

    fun isDue(item: SyncQueueEntity): Boolean =
        item.status == SyncStatus.FAILED &&
            item.httpStatus in CONTENT_REFUSAL_STATUSES &&
            !SyncQueueMarks.has(item, REFUSED_AGAIN)

    /** Server sudah menjawab dengan penolakan; tidak dikirim ulang otomatis lagi. */
    fun markRefused(item: SyncQueueEntity): SyncQueueEntity = SyncQueueMarks.set(item, REFUSED_AGAIN, present = true)

    fun clear(item: SyncQueueEntity): SyncQueueEntity = SyncQueueMarks.set(item, REFUSED_AGAIN, present = false)
}
