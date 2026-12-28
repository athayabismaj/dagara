package id.dagara.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavHostController
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.theme.LocalDagaraColors

/** Menandai bahwa aplikasi baru kembali ke depan dan batas waktu kuncinya belum selesai diperiksa. */
@Stable
internal class ResumeLockCheck {
    var isPending by mutableStateOf(false)
        private set

    /** Dipanggil saat aplikasi ditinggalkan, jadi gambar pertama sepulangnya sudah tertutup. */
    fun begin() {
        isPending = true
    }

    fun finish() {
        isPending = false
    }
}

/** Isi halaman ditutup sampai layar kunci tampil, atau sampai dipastikan tidak perlu dikunci. */
internal fun shouldCoverContent(requiresPinUnlock: Boolean, isCheckingResume: Boolean, currentRoute: String?): Boolean =
    shouldNavigateToPin(requiresPinUnlock || isCheckingResume, currentRoute) && currentRoute !in PUBLIC_ROUTES

/** Halaman yang boleh terbuka walau PIN belum dimasukkan. */
internal fun shouldNavigateToPin(requiresPinUnlock: Boolean, currentRoute: String?): Boolean =
    requiresPinUnlock &&
        currentRoute != AppRoute.Pin.route &&
        currentRoute != AppRoute.ResetPin.route &&
        currentRoute != AppRoute.ForceChangePassword.route &&
        currentRoute != AppRoute.AccountSuspended.route

/** Kasir dikunci di atas halamannya, jadi halaman PIN hanya untuk pemilik. */
internal fun isLockedOverPage(role: String?): Boolean = role?.trim().equals("KASIR", ignoreCase = true)

internal fun SessionManager.shouldOpenPinPage(currentRoute: String?): Boolean =
    !isLockedOverPage(readSessionUser()?.role) && shouldNavigateToPin(requiresPinUnlock(), currentRoute)

/** Menutup halaman ganti PIN dari layar kunci: kasir kembali ke halaman semula yang masih terkunci. */
internal fun NavHostController.returnToLock(role: String?) {
    val isOverPage = isLockedOverPage(role)
    val isBack = if (isOverPage) popBackStack() else popBackStack(AppRoute.Pin.route, inclusive = false)
    if (isBack) return
    navigate(if (isOverPage) AppRoute.CashierPos.route else AppRoute.Pin.route) {
        popUpTo(AppRoute.ResetPin.route) { inclusive = true }
        launchSingleTop = true
    }
}

/** Membuka layar PIN dan membuang halaman di belakangnya. */
internal fun NavHostController.openPinScreen() {
    val graphId = runCatching { graph.id }.getOrNull()
    navigate(AppRoute.Pin.route) {
        if (graphId != null) popUpTo(graphId) { inclusive = true } else popUpTo(0)
        launchSingleTop = true
    }
}

/** Pemilik yang terkunci selalu dibawa ke layar PIN, dari halaman mana pun dan apa pun sebabnya. */
@Composable
internal fun OpenPinScreenWhenLocked(sessionManager: SessionManager, navController: NavHostController, currentRoute: String?) {
    val requiresPin by sessionManager.pinUnlockRequiredFlow.collectAsState()
    LaunchedEffect(requiresPin, currentRoute) {
        val route = navController.currentDestination?.route ?: return@LaunchedEffect
        if (route !in PUBLIC_ROUTES && sessionManager.shouldOpenPinPage(route)) navController.openPinScreen()
    }
}

/** Meninggalkan layar PIN setelah terbuka. Aman dipanggil dua kali: yang kedua tidak melakukan apa-apa. */
internal fun NavHostController.leavePinPage(user: SessionUser?) {
    if (currentDestination?.route != AppRoute.Pin.route) return
    navigate(resolveLandingRoute(user)) {
        popUpTo(AppRoute.Pin.route) { inclusive = true }
        launchSingleTop = true
    }
}

internal val PUBLIC_ROUTES = setOf(AppRoute.Login.route, AppRoute.ForgotPassword.route, AppRoute.TenantSelection.route)

@Composable
internal fun LockCover(visible: Boolean) {
    if (!visible) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalDagaraColors.current.latar)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .testTag("lock-cover"),
    )
}
