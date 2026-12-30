package id.dagara.app.navigation

import id.dagara.app.ui.kasir.berhasil.UnprintedReceiptsHandle
import id.dagara.app.ui.kasir.berhasil.LocalUnprintedReceipts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.work.WorkManager
import id.dagara.app.data.auth.resolvePinVerifierUserId
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.local.database.CachedTerminalConfig
import id.dagara.app.data.local.database.ReceiptIdentityExtras
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.session.LockReason
import id.dagara.app.data.session.SessionEvent
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.data.sync.catalog.CatalogSyncRepository
import id.dagara.app.data.sync.observeAnySyncRunning
import id.dagara.app.ui.auth.AuthViewModel
import id.dagara.app.ui.auth.ForgotPinViewModel
import id.dagara.app.ui.auth.LocalLogoutAllDevices
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.auth.LocalSignOut
import id.dagara.app.ui.auth.LocalTenantRecoveryDependencies
import id.dagara.app.ui.auth.SwitchTenantModalDialog
import id.dagara.app.ui.auth.TenantRecoveryDependencies
import id.dagara.app.ui.auth.logoutAllDevicesMessage
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.common.LocalDocumentProfile
import id.dagara.app.ui.common.LocalProductTaxSettings
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.LocalTerminalIdentity
import id.dagara.app.ui.common.ReceiptIdentityUi
import id.dagara.app.ui.common.toProductTaxSettings
import id.dagara.app.ui.components.notifications.AppNotifier
import id.dagara.app.ui.components.notifications.LocalAppNotifier
import id.dagara.app.ui.components.notifications.LocalNotifAnchor
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.components.notifications.LocalStatusDetailNavigator
import id.dagara.app.ui.components.notifications.NotifAnchor
import id.dagara.app.ui.components.notifications.NotifHost
import id.dagara.app.ui.components.notifications.ToastHost
import id.dagara.app.ui.dashboard.BackofficePageNavigation
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.LocalBackofficeSidebarState
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.dashboard.owner.LocalOwnerLockScreen
import id.dagara.app.ui.dashboard.rememberBackofficeSidebarState
import id.dagara.app.ui.kasir.kunci.KasirLockHost
import id.dagara.app.ui.kasir.kunci.LocalKasirLock
import id.dagara.app.ui.kasir.kunci.LocalKasirTerkunci
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.kasir.shell.LocalKasirSidebarSignals
import id.dagara.app.ui.managerapproval.LocalOwnerPinSetupBridge
import id.dagara.app.ui.managerapproval.OwnerPinSetupBridge
import id.dagara.app.ui.statussinkron.LocalSyncButtonController
import id.dagara.app.ui.statussinkron.OfflineStatusStripFrame
import id.dagara.app.ui.statussinkron.OfflineStripPhase
import id.dagara.app.ui.statussinkron.SharedPrefsSyncButtonPositionStore
import id.dagara.app.ui.statussinkron.SyncButtonController
import id.dagara.app.ui.statussinkron.SyncButtonLayer
import id.dagara.app.ui.statussinkron.isOfflineForStrip
import id.dagara.app.ui.statussinkron.offlineStripPhases
import id.dagara.app.ui.statussinkron.syncIndicatorStates
import id.dagara.app.ui.statussinkron.toSyncQueueSignal
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal val LocalCashierSyncNavigator = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun AppNavGraph(
    navController: NavHostController,
    startDestination: String,
    authViewModel: AuthViewModel,
    sessionManager: SessionManager,
    appContainer: AppContainer,
    forgotPinViewModel: ForgotPinViewModel? = null,
    accountSuspendedEvent: SessionEvent.AccountSuspended? = null,
    onClearAccountSuspended: () -> Unit = {},
    /** Aplikasi dibuka dari notifikasi restok; dijalankan setelah pengguna masuk dan PIN terbuka. */
    openRestock: Boolean = false,
    onRestockOpened: () -> Unit = {},
) {
    val resolvedForgotPinViewModel: ForgotPinViewModel = forgotPinViewModel
        ?: androidx.lifecycle.viewmodel.compose.viewModel(
            factory = ForgotPinViewModel.factory(
                authRepository = appContainer.authRepository,
                isOnlineProvider = { appContainer.networkMonitor.isOnline() },
            )
        )
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val observedSessionUser by sessionManager.activeSessionFlow.collectAsState()
    val sessionUser = observedSessionUser ?: sessionManager.readSessionUser()
    val sessionRole = sessionUser?.role
    val isOwnerSession = sessionRole?.trim().equals("OWNER", ignoreCase = true)
    val showSwitchTenantDialog = remember { mutableStateOf(false) }
    val showLogoutAllConfirmDialog = remember { mutableStateOf(false) }
    val logoutAllError = remember { mutableStateOf<String?>(null) }
    val offlineStatus by remember(appContainer) {
        appContainer.offlineStatusRepository.status
    }.collectAsState(initial = OfflineStatus())
    val offlineStripPhase by remember(appContainer) {
        offlineStripPhases(
            appContainer.offlineStatusRepository.status.map { it.isOfflineForStrip() },
        )
    }.collectAsState(initial = OfflineStripPhase.HIDDEN)
    val activeTenantId = sessionUser?.tenantId
    val storeIdentity by remember(appContainer, activeTenantId) {
        appContainer.localAppSettingsDataSource.observeCachedStoreConfig(activeTenantId)
    }.collectAsState(initial = CachedStoreConfig())
    val terminalIdentity by remember(appContainer) {
        appContainer.localAppSettingsDataSource.observeTerminalConfig()
    }.collectAsState(initial = CachedTerminalConfig())
    val receiptExtras by remember(appContainer, activeTenantId) {
        appContainer.localAppSettingsDataSource.observeReceiptIdentityExtras(activeTenantId)
    }.collectAsState(initial = ReceiptIdentityExtras())
    val documentSettings by remember(appContainer, activeTenantId) {
        appContainer.localAppSettingsDataSource.observeCachedDocumentSettings(activeTenantId)
    }.collectAsState(initial = null as DocumentSettings?)
    val mediaCacheRevision by appContainer.receiptMediaLocalCache.revisionFlow.collectAsState()
    val receiptIdentity = remember(receiptExtras, activeTenantId, mediaCacheRevision) {
        val tenantId = activeTenantId
        val outletId = receiptExtras.outletId
        val logoFile = if (!outletId.isNullOrBlank()) {
            appContainer.receiptMediaLocalCache.getFile(tenantId, outletId, ReceiptMediaKind.LOGO)
        } else null
        val qrisFile = if (!outletId.isNullOrBlank()) {
            appContainer.receiptMediaLocalCache.getFile(tenantId, outletId, ReceiptMediaKind.QRIS)
        } else null
        ReceiptIdentityUi(
            outletId = outletId,
            showLogoOnReceipt = receiptExtras.showLogoOnReceipt,
            logoFile = logoFile,
            receiptLogoUrl = receiptExtras.receiptLogoUrl,
            qrisFile = qrisFile,
            qrisUrl = receiptExtras.qrisUrl,
            bankAccounts = CatalogSyncRepository.decodeBankAccounts(receiptExtras.bankAccountsJson),
        )
    }
    val documentProfile = remember(storeIdentity, receiptIdentity.bankAccounts, documentSettings) {
        DocumentBusinessProfile(
            storeName = storeIdentity.storeName,
            branchLabel = storeIdentity.branchLabel,
            address = storeIdentity.address,
            phone = storeIdentity.phone,
            bankAccounts = receiptIdentity.bankAccounts,
            invoiceTerms = documentSettings?.invoiceTerms.orEmpty(),
            invoiceFooter = documentSettings?.invoiceFooter,
            fleetOptions = documentSettings?.fleetOptions.orEmpty(),
            driverInstructions = documentSettings?.driverInstructions.orEmpty(),
        )
    }
    val backofficeSidebarState = rememberBackofficeSidebarState()
    val productTaxSettings = remember(storeIdentity) { storeIdentity.toProductTaxSettings() }
    val appNotifier = remember { AppNotifier() }

    LaunchedEffect(activeTenantId, sessionRole, sessionUser?.mustChangePassword) {
        if (!sessionRole.isNullOrBlank() && sessionUser?.mustChangePassword != true) {
            runCatching { appContainer.storeSettingsRepository.getStoreSettings() }
            runCatching { appContainer.documentSettingsRepository.getDocumentSettings() }
        }
    }

    LaunchedEffect(currentRoute, sessionUser) {
        if (currentRoute != null && !AppRouteAccessPolicy.isAllowed(currentRoute, sessionUser)) {
            val canOpenDashboard = sessionManager.hasAccessToken() && AppAccessPolicy.isSupportedRole(sessionUser?.role)
            val fallback = if (canOpenDashboard) {
                resolveLandingRoute(sessionUser)
            } else {
                if (sessionManager.hasAccessToken() || sessionUser != null) {
                    sessionManager.clearSession()
                }
                AppRoute.Login.route
            }
            navController.navigate(fallback) {
                popUpTo(currentRoute) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    OpenPinScreenWhenLocked(sessionManager, navController, currentRoute)

    LaunchedEffect(openRestock, currentRoute, sessionUser) {
        if (openRestock && !sessionManager.requiresPinUnlock() && isReadyForNotificationTarget(currentRoute, sessionUser)) {
            onRestockOpened()
            val target = AppRoute.Products.createRoute(restockOnly = true)
            if (AppRouteAccessPolicy.isAllowed(target, sessionUser)) navController.navigate(target)
        }
    }

    val canOpenPersonalSyncPage = AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, sessionUser)
    val cashierSyncNavigator: (() -> Unit)? = if (canOpenPersonalSyncPage) {
        {
            if (navController.currentBackStackEntry?.destination?.route != AppRoute.CashierSync.route) {
                navController.navigate(AppRoute.CashierSync.route) {
                    launchSingleTop = true
                }
            }
        }
    } else {
        null
    }

    val isAuthRoute = currentRoute == AppRoute.Login.route ||
        currentRoute == AppRoute.Pin.route ||
        currentRoute == AppRoute.ResetPin.route ||
        currentRoute == AppRoute.TenantSelection.route ||
        currentRoute == AppRoute.ForceChangePassword.route ||
        currentRoute == AppRoute.ForgotPassword.route ||
        currentRoute == AppRoute.AccountSuspended.route
    val onStatusDetailClick: () -> Unit = {
        when {
            isAuthRoute -> {
                appContainer.offlineStatusRepository.refreshBackendHealthAsync(force = true)
            }
            AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, sessionUser) -> {
                if (navController.currentBackStackEntry?.destination?.route != AppRoute.CashierSync.route) {
                    navController.navigate(AppRoute.CashierSync.route) {
                        launchSingleTop = true
                    }
                }
            }
            AppRouteAccessPolicy.isAllowed(AppRoute.SyncCenter.route, sessionUser) -> {
                if (navController.currentBackStackEntry?.destination?.route != AppRoute.SyncCenter.route) {
                    navController.navigate(AppRoute.SyncCenter.route) {
                        launchSingleTop = true
                    }
                }
            }
            else -> {
                appContainer.offlineStatusRepository.refreshBackendHealthAsync(force = true)
            }
        }
    }

    val context = LocalContext.current
    val openSyncPage by rememberUpdatedState(onStatusDetailClick)
    val syncButtonScope = rememberCoroutineScope()
    val syncButtonController = remember(appContainer) {
        SyncButtonController(
            store = SharedPrefsSyncButtonPositionStore(context),
            onRetry = {
                syncButtonScope.launch {
                    appContainer.offlineSyncScheduler.scheduleSyncNowIfConnected(includeFailed = true)
                }
            },
            onOpenSyncPage = { openSyncPage() },
        )
    }
    LaunchedEffect(appContainer, syncButtonController) {
        syncIndicatorStates(
            combine(
                appContainer.offlineStatusRepository.status,
                appContainer.syncMonitoringRepository.observeSnapshot(),
                observeAnySyncRunning(WorkManager.getInstance(context)),
            ) { status, snapshot, running ->
                snapshot.toSyncQueueSignal(
                    isOffline = status.isOfflineForStrip() || status.appDataMode == AppDataMode.OFFLINE_ONLY,
                    isRunning = running,
                )
            },
        ).collect { syncButtonController.updateState(it) }
    }

    LaunchedEffect(offlineStatus) {
        // Status koneksi & sinkron tampil lewat strip Offline dan tombol bundar sinkron (tanpa toast).
        // Penanda ini tetap dipakai untuk meredam toast pasif "data lokal" selama offline.
        appNotifier.isServerUnavailable = false
        appNotifier.isConnectionOfflineOrUnreachable = !offlineStatus.isInternetOnline ||
            offlineStatus.backendStatus == BackendStatus.UNREACHABLE
    }

    val uncertainOrders = rememberUncertainOrders(appContainer, sessionUser?.userId) {
        appContainer.posReorderBridge.requestUncertainOrders()
        navController.navigateToCashierPosRoot()
    }

    val kasirSidebarSignals = rememberKasirSidebarSignals(
        appContainer = appContainer,
        user = sessionUser,
        currentRoute = currentRoute,
        offlineStatus = offlineStatus,
    )
    val openKasirPage = remember(navController) {
        { tujuan: KasirTujuan -> navController.openKasirPage(tujuan) }
    }

    val requiresPin by sessionManager.pinUnlockRequiredFlow.collectAsState()
    val isKasirLocked = requiresPin && isLockedOverPage(sessionRole)

    val notifCenter = appContainer.notifCenter
    val notifAnchor = remember { NotifAnchor() }
    SideEffect { notifCenter.setBlocked(isNotifBlocked(requiresPin, currentRoute)) }

    val unprintedReceipts = remember(appContainer) {
        UnprintedReceiptsHandle(appContainer.unprintedReceipts) { appContainer.salePrinter.printAgain(it.sale) }
    }
    CompositionLocalProvider(
        LocalAppNotifier provides appNotifier,
        LocalNotifCenter provides notifCenter,
        LocalNotifAnchor provides notifAnchor,
        LocalUnprintedReceipts provides unprintedReceipts,
        LocalKasirLock provides {
            sessionManager.lockForResume(LockReason.LOCK_BUTTON)
            if (!isLockedOverPage(sessionRole)) navController.openPinScreen()
        },
        LocalKasirTerkunci provides isKasirLocked,
        LocalBusinessZone provides remember(sessionUser?.tenantTimezone) { appContainer.businessZone() },
        LocalKasirNavigator provides openKasirPage,
        LocalKasirSidebarSignals provides kasirSidebarSignals,
        LocalUncertainOrders provides uncertainOrders,
        LocalOfflineStatus provides offlineStatus,
        LocalSyncButtonController provides syncButtonController,
        LocalStatusDetailNavigator provides onStatusDetailClick,
        LocalBackofficeSidebarState provides backofficeSidebarState,
        LocalProductTaxSettings provides productTaxSettings,
        LocalCashierSyncNavigator provides cashierSyncNavigator,
        LocalOwnerSwitchTenant provides (
            if (isOwnerSession && sessionUser?.mustChangePassword != true) {
                { showSwitchTenantDialog.value = true }
            } else null
        ),
        LocalOwnerLockScreen provides (
            if (isOwnerSession && sessionManager.hasAccessToken()) {
                {
                    sessionManager.lockForResume(LockReason.LOCK_BUTTON)
                    navController.openPinScreen()
                }
            } else null
        ),
        LocalSignOut provides { signOut(authViewModel, sessionManager, navController) },
        LocalLogoutAllDevices provides (
            if (sessionManager.hasAccessToken()) {
                { showLogoutAllConfirmDialog.value = true }
            } else null
        ),
        LocalTenantRecoveryDependencies provides TenantRecoveryDependencies(
            pinVerifier = appContainer.tenantRecoveryPinVerifier,
            exporter = appContainer.localTenantEmergencyExporter,
            isolationManager = appContainer.tenantLocalIsolationManager,
        ),
        LocalOwnerPinSetupBridge provides OwnerPinSetupBridge(
            isActiveSessionOwner = sessionRole?.trim().equals("OWNER", ignoreCase = true),
            isCurrentUserPinConfirmed = { appContainer.isCurrentUserPinConfirmed() },
            createOwnerPin = { currentPassword, newPin ->
                appContainer.authRepository.resetPinWithPassword(currentPassword, newPin)
            },
        ),
        LocalStoreIdentity provides storeIdentity,
        LocalEffectiveCapabilities provides sessionUser?.let(AppAccessPolicy::effectiveCapabilities),
        LocalTerminalIdentity provides terminalIdentity,
        LocalReceiptIdentity provides receiptIdentity,
        LocalDocumentProfile provides documentProfile,
        LocalBackofficePageNavigation provides BackofficePageNavigation(
            title = if (isOwnerPersona(sessionRole)) {
                backofficeRouteTitleRes(currentRoute, sessionRole)?.let { stringResource(it) }
                    ?: backofficeRouteTitle(currentRoute, sessionRole)
            } else null,
            onBack = if (AppAccessPolicy.can(sessionRole, AppCapability.BACKOFFICE) && currentRoute != null &&
                !isBackofficePrimaryRoute(currentRoute, sessionRole)) ({
                navController.popOrFallbackToDashboard(sessionRole)
            }) else null,
        ),
        LocalAdminDestinationNavigator provides { destination ->
            destination.adminRouteOrNull(sessionRole)?.let { route ->
                val destinationRoute = if (AppRouteAccessPolicy.isAllowed(route, sessionUser)) {
                    route
                } else {
                    AppRoute.Dashboard.route
                }
                if (AppAccessPolicy.can(sessionUser, AppCapability.BACKOFFICE)) {
                    navController.navigateBackofficePage(destinationRoute, sessionRole)
                } else if (destinationRoute == AppRoute.CashierPos.route) {
                    navController.navigateToCashierPosRoot()
                } else if (navController.currentBackStackEntry?.destination?.route != destinationRoute) {
                    navController.navigate(destinationRoute) {
                        launchSingleTop = true
                        // Bantuan dibuka dari halaman mana saja, jadi kembalinya ke halaman itu.
                        if (destination != AdminDestination.Help && destination != AdminDestination.About) {
                            popUpTo(AppRoute.CashierPos.route) { inclusive = false }
                        }
                    }
                }
            }
        }
    ) {
        PrinterNotices(appContainer)
        NotifHost(notifCenter, notifAnchor)
        val isTablet = LocalConfiguration.current.screenWidthDp >= 840
        OfflineStatusStripFrame(
            phase = offlineStripPhase,
            enabled = !isAuthRoute && currentRoute != null,
            overlay = { stripOffset ->
                if (syncButtonController.shellLayerCount == 0) {
                    SyncButtonLayer(controller = syncButtonController)
                }
                ToastHost(
                    notifier = appNotifier,
                    activeBannerCount = 0,
                    modifier = Modifier
                        .align(if (isTablet) Alignment.TopEnd else Alignment.TopCenter)
                        .padding(top = stripOffset)
                        .zIndex(1000f),
                )
            },
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination
            ) {
                authGraph(
                    navController = navController,
                    authViewModel = authViewModel,
                    sessionManager = sessionManager,
                    appContainer = appContainer,
                    forgotPinViewModel = resolvedForgotPinViewModel,
                    accountSuspendedEvent = accountSuspendedEvent,
                    onClearAccountSuspended = onClearAccountSuspended,
                )
                dashboardGraph(
                    navController = navController,
                    sessionManager = sessionManager,
                    appContainer = appContainer,
                    authViewModel = authViewModel,
                    forgotPinViewModel = resolvedForgotPinViewModel,
                )
                checkoutGraph(navController, sessionManager, appContainer)
                inventoryGraph(navController, sessionManager, appContainer)
                productGraph(navController, sessionManager, appContainer)
                stockGraph(navController, sessionManager, appContainer)
                salesGraph(navController, sessionManager, appContainer)
                purchasingGraph(navController, sessionManager, appContainer)
                receivableGraph(navController, sessionManager, appContainer)
                auditGraph(navController, sessionManager, appContainer)
                userGraph(navController, sessionManager, appContainer)
            }

            if (isKasirLocked && currentRoute != null && shouldCoverContent(requiresPin, isCheckingResume = false, currentRoute)) {
                KasirLock(
                    userName = sessionUser?.name.orEmpty(),
                    userKey = resolvePinVerifierUserId(sessionUser).orEmpty(),
                    appContainer = appContainer,
                    authViewModel = authViewModel,
                    forgotPinViewModel = resolvedForgotPinViewModel,
                    navController = navController,
                    onLogout = { signOut(authViewModel, sessionManager, navController) },
                )
            }

            if (showSwitchTenantDialog.value) {
                SwitchTenantModalDialog(
                    viewModel = authViewModel,
                    currentTenantCode = sessionUser?.tenantCode,
                    onSwitched = {
                        val refreshedUser = sessionManager.readSessionUser()
                        val target = resolveLandingRoute(refreshedUser)
                        navController.navigate(target) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                    onSyncFirstClick = {
                        val syncRoute = when {
                            AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, sessionUser) -> AppRoute.CashierSync.route
                            AppRouteAccessPolicy.isAllowed(AppRoute.SyncCenter.route, sessionUser) -> AppRoute.SyncCenter.route
                            else -> null
                        }
                        if (syncRoute != null) {
                            navController.navigate(syncRoute) { launchSingleTop = true }
                        }
                    },
                    onDismiss = { showSwitchTenantDialog.value = false },
                )
            }

            if (showLogoutAllConfirmDialog.value) {
                val logoutAllInFlight = remember { mutableStateOf(false) }
                id.dagara.app.ui.dashboard.owner.OwnerConfirmActionDialog(
                    title = "Keluar semua perangkat?",
                    message = logoutAllDevicesMessage(offlineStatus.totalSyncBadgeCount + offlineStatus.otherUsersPendingSyncCount),
                    confirmLabel = "Keluar semua",
                    isDanger = true,
                    isBusy = logoutAllInFlight.value,
                    errorMessage = logoutAllError.value,
                    colors = id.dagara.app.ui.theme.rememberDagaraColors(),
                    onDismiss = {
                        showLogoutAllConfirmDialog.value = false
                        logoutAllError.value = null
                    },
                    onConfirm = {
                        logoutAllInFlight.value = true
                        authViewModel.logoutAllDevices(
                            onDone = {
                                logoutAllInFlight.value = false
                                showLogoutAllConfirmDialog.value = false
                                logoutAllError.value = null
                                navController.navigate(AppRoute.Login.route) {
                                    popUpTo(0)
                                    launchSingleTop = true
                                }
                            },
                            onError = { msg ->
                                logoutAllInFlight.value = false
                                logoutAllError.value = msg
                            },
                        )
                    },
                )
            }
        }
    }
}

/** Layar kunci kasir beserta jalan keluarnya: kode ganti PIN atau keluar akun. */
@Composable
private fun KasirLock(
    userName: String,
    userKey: String,
    appContainer: AppContainer,
    authViewModel: AuthViewModel,
    forgotPinViewModel: ForgotPinViewModel,
    navController: NavHostController,
    onLogout: () -> Unit,
) {
    val forgotPin by forgotPinViewModel.entryState.collectAsState()
    val resetPin by forgotPinViewModel.uiState.collectAsState()
    val savedPinMessage by authViewModel.pinNotice.collectAsState()
    LaunchedEffect(resetPin.shouldNavigateToResetScreen) {
        if (resetPin.shouldNavigateToResetScreen) {
            forgotPinViewModel.consumeNavigationToResetScreen()
            navController.navigate(AppRoute.ResetPin.route) { launchSingleTop = true }
        }
    }
    KasirLockHost(
        userName = userName,
        userKey = userKey,
        pinUnlockService = appContainer.pinUnlockService,
        onForgotPin = { forgotPinViewModel.requestStartForgotPin(isOnline = appContainer.networkMonitor.isOnline()) },
        onLogout = onLogout,
        forgotPin = forgotPin,
        savedPinMessage = savedPinMessage,
        onSavedPinShown = authViewModel::clearPinNotice,
        onForgotPinNoticeRead = forgotPinViewModel::consumeEntryNotice,
    )
}

/** Tujuan notifikasi dibuka di atas halaman yang sedang dipakai, tetapi tidak di atas halaman masuk atau PIN. */
internal fun isReadyForNotificationTarget(currentRoute: String?, user: SessionUser?): Boolean =
    user != null && !user.mustChangePassword && currentRoute != null &&
        currentRoute !in PUBLIC_ROUTES && shouldNavigateToPin(requiresPinUnlock = true, currentRoute)

internal fun AdminDestination.adminRouteOrNull(role: String?): String? {
    if (!AppAccessPolicy.isSupportedRole(role)) return null
    val isCashier = role?.trim()?.equals("kasir", ignoreCase = true) == true
    return when (this) {
        AdminDestination.Dashboard -> if (isCashier) AppRoute.CashierPos.route else AppRoute.Dashboard.route
        AdminDestination.TransactionsHub -> AppRoute.BackofficeTransactions.route
        AdminDestination.FinanceHub -> AppRoute.BackofficeFinance.route
        AdminDestination.StockHub -> AppRoute.BackofficeStock.route
        AdminDestination.MoreHub -> if (isCashier) AppRoute.CashierMenu.route else null
        AdminDestination.NewTransaction -> AppRoute.CashierPos.route
        AdminDestination.CashierCashSession -> AppRoute.CashierCashSession.route
        AdminDestination.CashierTransactionHistory -> AppRoute.CashierTransactionHistory.route
        AdminDestination.Products -> if (isCashier) AppRoute.CashierPos.route else AppRoute.Products.route
        AdminDestination.ProductsRestock ->
            if (isCashier) AppRoute.CashierPos.route else AppRoute.Products.createRoute(restockOnly = true)
        AdminDestination.AddProduct -> AppRoute.AddProduct.route
        AdminDestination.ProductCategories -> AppRoute.KategoriSatuan.kategoriRoute
        AdminDestination.ProductUnits -> AppRoute.KategoriSatuan.satuanRoute
        AdminDestination.PriceManagement -> AppRoute.PriceManagement.route
        AdminDestination.StockOpname -> AppRoute.StockOpname.route
        AdminDestination.StockOpnameForm -> AppRoute.StockOpnameForm.createRoute()
        AdminDestination.IncomingGoodsForm -> AppRoute.IncomingGoodsForm.createRoute()
        AdminDestination.Suppliers -> AppRoute.Suppliers.route
        AdminDestination.SupplierForm -> AppRoute.SupplierForm.route
        AdminDestination.PurchaseHistory -> AppRoute.PurchaseHistory.route
        AdminDestination.StockReport -> AppRoute.StockReport.route
        AdminDestination.Customers -> AppRoute.Customers.route
        AdminDestination.CustomerForm -> AppRoute.AddCustomer.route
        AdminDestination.Receivables -> AppRoute.Receivables.route
        AdminDestination.CashReconciliation -> if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
        AdminDestination.SalesTransactions -> if (isCashier) AppRoute.CashierTransactionHistory.route else AppRoute.SalesTransactions.route
        AdminDestination.Quotations -> AppRoute.Quotations.route
        AdminDestination.SupplierDebts -> AppRoute.SupplierDebts.route
        AdminDestination.OpeningSupplierDebtForm -> AppRoute.OpeningSupplierDebtForm.createRoute()
        AdminDestination.AdjustmentSupplierDebtForm -> AppRoute.AdjustmentSupplierDebtForm.createRoute()
        AdminDestination.CashSessionHistory -> if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashSessionHistory.route
        AdminDestination.CashExpenses -> if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashExpenses.route
        AdminDestination.ReceivablePayments -> AppRoute.ReceivablePayments.route
        AdminDestination.OpeningReceivableForm -> AppRoute.OpeningReceivableForm.createRoute()
        AdminDestination.AdjustmentReceivableForm -> AppRoute.AdjustmentReceivableForm.createRoute()
        AdminDestination.Reports -> AppRoute.Reports.route
        AdminDestination.ExportData -> AppRoute.DataExport.route
        AdminDestination.ImportData -> AppRoute.DataImport.route
        AdminDestination.OperationalAudit -> AppRoute.OperationalAudit.route
        AdminDestination.ActiveSessions -> AppRoute.ActiveSessions.route
        AdminDestination.SyncCenter -> AppRoute.SyncCenter.route
        AdminDestination.SyncReviews -> AppRoute.OwnerSyncReviews.route
        AdminDestination.UserManagement -> AppRoute.UserManagement.route
        AdminDestination.Profile -> if (isCashier) AppRoute.CashierProfile.route else AppRoute.AdminProfile.route
        AdminDestination.Settings -> if (isCashier) AppRoute.CashierSettings.route else AppRoute.AdminSettings.route
        AdminDestination.StoreSettings -> AppRoute.AdminStoreSettings.route
        AdminDestination.DeviceSettings -> if (isCashier) AppRoute.CashierSettings.route else AppRoute.AdminDeviceSettings.route
        AdminDestination.ReceiptSettings -> AppRoute.AdminReceiptSettings.route
        AdminDestination.TaxSettings -> AppRoute.AdminTaxSettings.route
        AdminDestination.PaymentSettings -> AppRoute.AdminPaymentSettings.route
        AdminDestination.DocumentSettings -> AppRoute.AdminDocumentSettings.route
        AdminDestination.CashierRules -> AppRoute.AdminCashierRules.route
        AdminDestination.CashierDevices -> AppRoute.AdminCashierDevices.route
        AdminDestination.SetupGuide -> AppRoute.OwnerOnboarding.route
        AdminDestination.Help -> AppRoute.Help.route
        AdminDestination.About -> AppRoute.About.route
    }
}
