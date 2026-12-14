package id.dagara.app.data.local.retention

import id.dagara.app.data.local.database.RoomPendingSubmissionStore

object LocalRetentionPolicy {
    const val THROTTLE_MILLIS: Long = 24L * 60L * 60L * 1000L
    const val TRANSACTION_RETENTION_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L
    const val CASH_SESSION_RETENTION_MILLIS: Long = 30L * 24L * 60L * 60L * 1000L
    const val SYNC_QUEUE_RETENTION_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L
    const val AUDIT_LOG_RETENTION_MILLIS: Long = 90L * 24L * 60L * 60L * 1000L
    const val TEMP_FILE_RETENTION_MILLIS: Long = 3L * 24L * 60L * 60L * 1000L
    const val STALE_DRAFT_REPORT_AGE_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L
    const val OFFLINE_REPORT_MAX_LOOKBACK_DAYS: Long = 30L
    const val PENDING_SUBMISSION_TTL_MILLIS: Long = RoomPendingSubmissionStore.DEFAULT_TTL_MILLIS
    const val SQLITE_BIND_CHUNK_SIZE: Int = 500
}
