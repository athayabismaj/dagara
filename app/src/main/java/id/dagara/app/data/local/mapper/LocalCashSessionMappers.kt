package id.dagara.app.data.local.mapper

import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.id.LocalIdGenerator
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.isCashUncounted
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * Returns true when this local cash session row still holds unsynced offline mutations
 * (for example an offline close, failed sync, or offline open without a serverId yet).
 */
fun LocalCashSessionEntity.hasUnsyncedLocalChanges(): Boolean {
    return syncStatus.isUnsent || serverId.isNullOrBlank()
}

/** Label sementara sesi yang dibuka offline: nomor SHF- baru terbit dari server saat sync. */
const val OFFLINE_SESSION_PENDING_LABEL = "Sesi offline – belum tersinkron"

/** Nomor sesi untuk ditampilkan: SHF-… dari server, atau label sementara sesi offline. */
fun LocalCashSessionEntity.displaySessionNumber(): String? =
    sessionNumber?.takeIf(String::isNotBlank)
        ?: OFFLINE_SESSION_PENDING_LABEL.takeIf { serverId.isNullOrBlank() }

fun CashSession.toLocalCashSessionEntity(
    existing: LocalCashSessionEntity? = null,
    now: Long = System.currentTimeMillis()
): LocalCashSessionEntity {
    if (existing?.hasUnsyncedLocalChanges() == true) {
        return existing
    }
    return LocalCashSessionEntity(
        localId = existing?.localId ?: 0L,
        serverId = id,
        clientGeneratedId = existing?.clientGeneratedId ?: LocalIdGenerator.clientGeneratedId("SESSION"),
        sessionNumber = sessionNumber ?: existing?.sessionNumber,
        deviceId = existing?.deviceId,
        cashierUserId = userId,
        status = status,
        openedAt = openedAt.toEpochMillisOrDefault(existing?.openedAt ?: now),
        closedAt = closedAt?.toEpochMillisOrNull(),
        startingCash = ScaledDecimal2.ofExact(openingCash),
        expectedCash = systemCash?.let(ScaledDecimal2::ofExact),
        // Yang belum dihitung dibiarkan kosong, supaya tidak terbaca sebagai kas cocok.
        actualCash = closingCash?.takeUnless { isCashUncounted }?.let(ScaledDecimal2::ofExact),
        difference = difference?.takeUnless { isCashUncounted }?.let(ScaledDecimal2::ofExact),
        openingNote = existing?.openingNote ?: notes,
        closingNote = if (closedAt != null) notes else existing?.closingNote,
        syncStatus = SyncStatus.SYNCED,
        createdAt = existing?.createdAt ?: now,
        updatedAt = now,
        syncedAt = now,
        deletedAt = null
    )
}

private fun String.toEpochMillisOrDefault(defaultValue: Long): Long {
    return toEpochMillisOrNull() ?: defaultValue
}

private fun String.toEpochMillisOrNull(): Long? {
    return runCatching { OffsetDateTime.parse(this).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(this).toEpochMilli() }.getOrNull()
        ?: runCatching {
            LocalDateTime.parse(this)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
}
