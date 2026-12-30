package id.dagara.app.data.session

import android.content.Context
import id.dagara.app.data.sync.readDeviceBootCount
import id.dagara.app.data.sync.runSuspendCatching

/** Berganti setiap kali HP menyala ulang atau aplikasi diperbarui. */
internal fun readOpenedMarker(context: Context): String {
    val updatedAt = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrNull()
    return "${readDeviceBootCount(context)}:$updatedAt"
}

/**
 * Aplikasi yang dibuka dari awal selalu meminta PIN, apa pun setelan kunci otomatisnya. Yang dipulihkan Android setelah dimatikan di
 * tengah WhatsApp, kamera, atau cetak ([isRestored]) mengikuti [applyStartupLock]. [wasLocked] dititipkan ke Android, jadi layar yang
 * terkunci tetap terkunci walau tandanya gagal disimpan; di aplikasi yang masih hidup, status di memori yang berlaku.
 */
internal fun SessionManager.lockWhenOpened(isRestored: Boolean, wasLocked: Boolean = false) {
    when {
        !isRestored -> lockForResume(LockReason.APP_OPENED)
        wasLocked && beginLockCheck() == 0L -> lockForResume(LockReason.STILL_LOCKED)
    }
}

/**
 * Menentukan apakah aplikasi harus dibuka dengan PIN, dan menerapkannya ke sesi. Yang dibuka dari awal sudah dikunci lebih dulu di
 * [lockWhenOpened], jadi di sini tinggal aplikasi yang dipulihkan Android: tetap terkunci bila sebelumnya terkunci, setelah HP
 * menyala ulang atau aplikasi diperbarui, dan bila batas waktunya lewat. Pemeriksaan yang gagal berarti terkunci.
 */
internal suspend fun SessionManager.applyStartupLock(idleLockTracker: IdleLockTracker): Boolean {
    val startedAt = beginLockCheck()
    val reason = when {
        !hasAccessToken() -> null
        isScreenLockRemembered() || isLockedInThisProcess() -> LockReason.STILL_LOCKED
        !isOpenedSinceRestartOrUpdate() -> LockReason.RESTARTED_OR_UPDATED
        else -> findIdleLockReason(idleLockTracker)
    }
    return finishLockCheck(startedAt, reason)
}

/**
 * Memeriksa batas waktu saat aplikasi kembali ke depan. Yang sudah terkunci tidak diperiksa lagi: PIN atau sidik jari bisa
 * diterima selagi pemeriksaan berjalan, dan jawaban lama tidak boleh menguncinya kembali.
 */
internal suspend fun SessionManager.applyResumeLock(idleLockTracker: IdleLockTracker) {
    val startedAt = beginLockCheck()
    if (!hasAccessToken() || requiresPinUnlock()) return
    val reason = findIdleLockReason(idleLockTracker) ?: return
    finishLockCheck(startedAt, reason)
}

private suspend fun SessionManager.findIdleLockReason(idleLockTracker: IdleLockTracker): LockReason? =
    runSuspendCatching { idleLockTracker.findLockReason(readSessionUser()?.role) }.getOrElse {
        LockLog.failure("Pemeriksaan batas diam", it)
        LockReason.CHECK_FAILED
    }
