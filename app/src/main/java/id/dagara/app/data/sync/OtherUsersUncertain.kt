package id.dagara.app.data.sync

import id.dagara.app.data.local.entity.PendingSubmissionEntity

private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

/** Umur penuh dalam hari; 0 selama belum lewat sehari atau bila jam HP dimundurkan. */
internal fun ageInDays(sinceMillis: Long, nowMillis: Long): Int =
    if (sinceMillis <= 0L) 0 else ((nowMillis - sinceMillis) / DAY_MILLIS).coerceAtLeast(0L).toInt()

/**
 * Catatan belum pasti milik akun lain di HP ini yang sudah lewat sehari. Hanya siapa, berapa, dan berapa lama: isinya tetap milik
 * pengirimnya, dan hanya akun itu yang bisa menekan "Periksa lagi".
 */
data class OtherUserUncertain(val userName: String?, val count: Int, val oldestAgeDays: Int)

internal fun otherUsersUncertain(
    all: List<PendingSubmissionEntity>,
    ownerUserId: String?,
    tenantId: String?,
    names: Map<String, String>,
    nowMillis: Long,
    isActive: (PendingSubmissionEntity) -> Boolean,
): List<OtherUserUncertain> {
    val owner = ownerUserId?.trim()?.takeIf(String::isNotEmpty) ?: return emptyList()
    return all
        .filter { it.ownerUserId.trim() != owner && isUserPendingSubmissionScope(it.scope, tenantId) && isActive(it) }
        .groupBy { it.ownerUserId.trim() }
        .map { (userId, records) ->
            val ages = records.map { ageInDays(it.createdAt, nowMillis) }.filter { it > 0 }
            OtherUserUncertain(names[userId], ages.size, ages.maxOrNull() ?: 0)
        }
        .filter { it.count > 0 }
        .sortedByDescending { it.oldestAgeDays }
}
