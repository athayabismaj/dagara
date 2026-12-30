package id.dagara.app.navigation

/**
 * Pop up notif tidak pernah tampil di halaman PIN atau layar terkunci, karena isinya bisa memuat nama pelanggan dan jumlah uang.
 * "PIN baru tersimpan" digambar halaman PIN sendiri, tidak lewat antrean.
 */
internal fun isNotifBlocked(requiresPinUnlock: Boolean, currentRoute: String?): Boolean =
    currentRoute == AppRoute.Pin.route ||
        currentRoute == AppRoute.ResetPin.route ||
        currentRoute == AppRoute.ForceChangePassword.route ||
        currentRoute == AppRoute.AccountSuspended.route ||
        (requiresPinUnlock && (currentRoute == null || shouldCoverContent(requiresPinUnlock = true, isCheckingResume = false, currentRoute)))
