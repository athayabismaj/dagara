package id.dagara.app.data.session

/**
 * Menentukan apakah aplikasi harus dibuka dengan PIN saat baru mulai, dan menerapkannya ke sesi.
 * Layar yang sudah dikunci tetap terkunci walaupun kunci otomatis dimatikan atau batas waktunya belum lewat.
 */
internal suspend fun SessionManager.applyStartupLock(idleLockTracker: IdleLockTracker): Boolean {
    val shouldLock = idleLockTracker.evaluateStartupOrResumeLock(
        hasActiveSession = hasAccessToken(),
        role = readSessionUser()?.role,
        isCurrentlyLocked = isScreenLockRemembered(),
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
