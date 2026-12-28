package id.dagara.app.data.session

import android.content.Context
import id.dagara.app.data.sync.readDeviceBootCount

/** Berganti setiap kali HP menyala ulang atau aplikasi diperbarui. */
internal fun readOpenedMarker(context: Context): String {
    val updatedAt = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrNull()
    return "${readDeviceBootCount(context)}:$updatedAt"
}

/**
 * Aplikasi yang dibuka dari awal selalu meminta PIN, apa pun setelan kunci otomatisnya. Yang dipulihkan Android setelah dimatikan di
 * tengah WhatsApp, kamera, atau cetak ([isRestored]) mengikuti [applyStartupLock].
 */
internal fun SessionManager.lockWhenOpened(isRestored: Boolean) {
    if (!isRestored) lockForResume()
}

/**
 * Menentukan apakah aplikasi harus dibuka dengan PIN, dan menerapkannya ke sesi. Yang dibuka dari awal sudah dikunci lebih dulu di
 * [lockWhenOpened], jadi di sini tinggal aplikasi yang dipulihkan Android: tetap terkunci bila sebelumnya terkunci, setelah HP
 * menyala ulang atau aplikasi diperbarui, dan bila batas waktunya lewat.
 */
internal suspend fun SessionManager.applyStartupLock(idleLockTracker: IdleLockTracker): Boolean {
    val shouldLock = idleLockTracker.evaluateStartupOrResumeLock(
        hasActiveSession = hasAccessToken(),
        role = readSessionUser()?.role,
        isCurrentlyLocked = isScreenLockRemembered() || !isOpenedSinceRestartOrUpdate(),
    )
    setPinUnlockRequired(shouldLock)
    return shouldLock
}

/**
 * Memeriksa batas waktu saat aplikasi kembali ke depan. Yang sudah terkunci tidak diperiksa lagi: PIN atau sidik jari bisa
 * diterima selagi pemeriksaan berjalan, dan jawaban lama tidak boleh menguncinya kembali.
 */
internal suspend fun SessionManager.applyResumeLock(idleLockTracker: IdleLockTracker) {
    if (!hasAccessToken() || requiresPinUnlock()) return
    val hasExpired = idleLockTracker.evaluateStartupOrResumeLock(
        hasActiveSession = true,
        role = readSessionUser()?.role,
        isCurrentlyLocked = false,
    )
    if (hasExpired) lockForResume()
}
