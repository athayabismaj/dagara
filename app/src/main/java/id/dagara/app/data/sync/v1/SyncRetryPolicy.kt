package id.dagara.app.data.sync.v1

import id.dagara.app.data.local.entity.SyncQueueEntity

/**
 * Jeda coba ulang dan pembeda gangguan server vs gangguan satu item. Diputuskan dari status HTTP
 * dan kode, tidak pernah dari teks pesan.
 */
object SyncRetryPolicy {
    const val INVALID_RESPONSE = "INVALID_RESPONSE"

    /** Putaran dihentikan setelah sekian item yang sebelumnya sehat ikut gagal: kemungkinan servernya. */
    const val MAX_NEW_ITEM_ERRORS_PER_RUN = 3

    /** Mulai percobaan ini, kegagalan item dianggap sudah dikenal dan tidak dihitung ke batas di atas. */
    private const val KNOWN_BAD_ATTEMPTS = 3

    /** Penutupan shift menunggu penjualannya paling lama sampai penjualan itu gagal sebanyak ini (±15 menit). */
    private const val STUCK_ATTEMPTS = 5

    private const val WAIT_REQUESTED = "RATE_LIMITED"
    private const val HTTP_CONFLICT = 409
    private const val HTTP_INTERNAL_ERROR = 500
    private const val HTTP_TOO_MANY_REQUESTS = 429
    private const val HTTP_UNAVAILABLE = 503
    private val SERVER_WIDE_STATUSES = setOf(408, HTTP_TOO_MANY_REQUESTS, 502, HTTP_UNAVAILABLE, 504)

    private const val MINUTE = 60_000L
    private val ITEM_ERROR_DELAYS = longArrayOf(
        MINUTE / 2, MINUTE, 2 * MINUTE, 4 * MINUTE, 8 * MINUTE, 15 * MINUTE,
        30 * MINUTE, 60 * MINUTE, 120 * MINUTE, 240 * MINUTE, 360 * MINUTE,
    )
    private const val DEPENDENCY_MAX_DELAY = 60 * MINUTE

    /** 500/501/… berasal dari pengolahan satu kiriman; 502/503/504/429/408 dan jaringan mengenai semua kiriman. */
    fun isItemLevelStatus(httpStatus: Int): Boolean = httpStatus >= 500 && httpStatus !in SERVER_WIDE_STATUSES

    /** Jumlah kegagalan beruntun item ini karena isinya sendiri (bukan karena jaringan). */
    fun itemErrorStreak(item: SyncQueueEntity): Int = if (isItemLevelFailure(item)) item.retryCount else 0

    /** Jumlah penolakan beruntun karena data yang ditunggu belum ada di server. */
    fun dependencyStreak(item: SyncQueueEntity): Int = if (item.httpStatus == HTTP_CONFLICT) item.retryCount else 0

    fun itemErrorDelayMillis(streak: Int): Long = ITEM_ERROR_DELAYS[streak.coerceIn(0, ITEM_ERROR_DELAYS.lastIndex)]

    fun dependencyDelayMillis(streak: Int): Long = itemErrorDelayMillis(streak).coerceAtMost(DEPENDENCY_MAX_DELAY)

    fun isKnownBad(item: SyncQueueEntity): Boolean = itemErrorStreak(item) >= KNOWN_BAD_ATTEMPTS

    fun isStuck(item: SyncQueueEntity): Boolean =
        maxOf(itemErrorStreak(item), dependencyStreak(item)) >= STUCK_ATTEMPTS

    /** "Sinkronkan sekarang" melewati jeda, kecuali server yang meminta menunggu. */
    fun mayBypassDelay(item: SyncQueueEntity): Boolean =
        !isWaitRequest(item.httpStatus) && item.lastErrorCode != WAIT_REQUESTED

    fun isWaitRequest(httpStatus: Int?): Boolean = httpStatus == HTTP_TOO_MANY_REQUESTS || httpStatus == HTTP_UNAVAILABLE

    /** Item yang sudah punya riwayat gagal sendiri: catat permintaan menunggu tanpa menghapus riwayat itu. */
    fun markWaitRequested(item: SyncQueueEntity): SyncQueueEntity = item.copy(
        lastErrorCode = WAIT_REQUESTED,
        httpStatus = item.httpStatus?.takeIf(::isItemLevelStatus) ?: HTTP_INTERNAL_ERROR,
    )

    private fun isItemLevelFailure(item: SyncQueueEntity): Boolean =
        item.lastErrorCode == INVALID_RESPONSE || item.httpStatus?.let(::isItemLevelStatus) == true
}
