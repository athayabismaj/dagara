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
