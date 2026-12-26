package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.remote.ApiErrorCodes

/**
 * Sejak kapan data di antrean mungkin sudah tersimpan di server. Ditulis sebelum kiriman berangkat, jadi jawaban yang hilang dan
 * aplikasi yang mati di tengah kiriman tetap meninggalkan jejak. Tanpa ini, angka shift dari server dan data HP bisa memuat uang yang sama.
 */
internal object SentWindow {
    private const val PREFIX = "SENT_SINCE:"
    private const val NEVER = "never"
    private const val HTTP_CONFLICT = 409
    private val REFUSED_BEFORE_LOOKUP = setOf(403, 429)
    private val UNANSWERED = setOf(408)

    /** `null`: pasti belum tersimpan. */
    fun since(item: SyncQueueEntity): Long? {
        val mark = SyncQueueMarks.value(item, PREFIX)
        if (mark != null) return mark.toLongOrNull()
        // Baris dari versi yang belum mencatat waktu kirim.
        val wasAnswered = item.status == SyncStatus.SYNCED || item.status == SyncStatus.IN_REVIEW
        val hasLostAnswer = item.status in WAITING && item.retryCount > 0 && item.httpStatus != HTTP_CONFLICT
        return item.createdAt.takeIf { wasAnswered || hasLostAnswer }
    }

    fun beforeSending(item: SyncQueueEntity, now: Long): SyncQueueEntity = mark(item, since(item) ?: now)

    /** [item] seperti sebelum dikirim. */
    fun afterAnswer(item: SyncQueueEntity, answer: SyncHttpResult, sentAt: Long): SyncQueueEntity = when (answer) {
        is SyncHttpResult.Ok -> if (isInReview(answer)) mark(item, sentAt) else beforeSending(item, sentAt)
        is SyncHttpResult.Unreadable -> beforeSending(item, sentAt)
        is SyncHttpResult.Network -> if (answer.neverLeftPhone) mark(item, since(item)) else beforeSending(item, sentAt)
        is SyncHttpResult.Error -> when {
            answer.httpStatus >= 500 || answer.httpStatus in UNANSWERED -> beforeSending(item, sentAt)
            answer.code.trim().equals(ApiErrorCodes.CONFLICT, ignoreCase = true) -> beforeSending(item, sentAt)
            SyncOutcomeClassifier.classify(answer).run { this is SyncItemOutcome.Paused || this is SyncItemOutcome.AuthRequired } -> item
            // Ditolak sebelum identitasnya dicari, jadi kiriman sebelumnya tetap belum diketahui.
            answer.httpStatus in REFUSED_BEFORE_LOOKUP -> mark(item, since(item))
            else -> mark(item, null)
        }
    }

    /** Pada [askedAt] pemilik belum memutuskan, jadi belum masuk angka server. */
    fun stillWaiting(item: SyncQueueEntity, askedAt: Long): SyncQueueEntity = mark(item, askedAt)

    private fun isInReview(answer: SyncHttpResult.Ok) = SyncOutcomeClassifier.classify(answer) is SyncItemOutcome.InReview

    private fun mark(item: SyncQueueEntity, since: Long?) = SyncQueueMarks.setValue(item, PREFIX, since?.toString() ?: NEVER)

    private val WAITING = setOf(SyncStatus.PENDING, SyncStatus.SYNCING)
}
