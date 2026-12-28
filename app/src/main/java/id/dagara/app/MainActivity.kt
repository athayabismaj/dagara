package id.dagara.app

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import id.dagara.app.data.session.canSeeStockValue
import id.dagara.app.data.session.lockWhenOpened
import id.dagara.app.data.worker.StockAlertWorker
import id.dagara.app.data.remote.AppConfigCheckOutcome
import id.dagara.app.navigation.shouldOpenPinPage
import id.dagara.app.ui.auth.AppUpdateRequiredDialog
import id.dagara.app.ui.auth.ForgotPinViewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.dagara.app.data.local.database.DatabaseState
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.session.SessionEvent
import id.dagara.app.data.session.applyResumeLock
import id.dagara.app.data.session.applyStartupLock
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.observeAutoSyncTriggers
import id.dagara.app.data.sync.observeBackendRecoveryPolling
import id.dagara.app.data.sync.observeConnectedClockRecalibration
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.navigation.AppNavGraph
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.LockCover
import id.dagara.app.navigation.ResumeLockCheck
import id.dagara.app.navigation.openPinScreen
import id.dagara.app.navigation.shouldCoverContent
import id.dagara.app.navigation.resolveStartDestination
import id.dagara.app.ui.auth.AuthViewModel
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.datastop.DataStopRoute
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LocalDagaraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class SplashHoldController(
    private val maxHoldMillis: Long = SPLASH_MAX_HOLD_MILLIS,
    private val nowMillis: () -> Long = SystemClock::elapsedRealtime,
) {
    private val startedAtMillis: Long = nowMillis()

    @Volatile
    private var initializationCompleted: Boolean = false

    fun markInitializationCompleted() {
        initializationCompleted = true
    }

    fun shouldKeepOnScreen(): Boolean {
        if (initializationCompleted) return false
        return (nowMillis() - startedAtMillis) < maxHoldMillis
    }

    companion object {
        const val SPLASH_MAX_HOLD_MILLIS = 3_000L
    }
}

@Composable
internal fun StartupLoadingFallback(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("startup-loading-fallback"),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

class MainActivity : FragmentActivity() {
    @Volatile
    private var isAuthRouteActive: Boolean = false

    /** Notifikasi restok yang belum sempat dibuka, misalnya karena PIN belum dimasukkan. */
    private val openRestock = mutableStateOf(false)

    private companion object {
        const val STATE_OPEN_RESTOCK = "open_restock"
        const val CONNECTED_RECALIBRATION_INTERVAL_MILLIS = 5L * 60_000L
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        recordUserActivityIfUnlocked()
        return super.dispatchTouchEvent(ev)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        recordUserActivityIfUnlocked()
        return super.dispatchKeyEvent(event)
    }

    private fun recordUserActivityIfUnlocked() {
        if (isAuthRouteActive) return
        val container = (application as? DagaraApplication)?.appContainer ?: return
        if (container.sessionManager.hasAccessToken() && !container.sessionManager.requiresPinUnlock()) {
            container.idleLockTracker.recordActivity(lifecycleScope)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.consumeOpenRestock()) openRestock.value = true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_OPEN_RESTOCK, openRestock.value)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashHoldController = SplashHoldController()
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { splashHoldController.shouldKeepOnScreen() }
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && isSecondLauncherWindow()) {
            finish()
            return
        }
        enableEdgeToEdge()
        val appContainer = (application as DagaraApplication).appContainer
        appContainer.sessionManager.lockWhenOpened(isRestored = savedInstanceState != null)
        openRestock.value = savedInstanceState?.getBoolean(STATE_OPEN_RESTOCK) ?: intent.consumeOpenRestock()
        setContent {
            DagaraTheme {
                val isDarkCapableRoute = remember { mutableStateOf(false) }
                val dagaraColors = LocalDagaraColors.current
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = if (isDarkCapableRoute.value) {
                        dagaraColors.latar
                    } else {
                        MaterialTheme.colorScheme.background
                    },
                ) {
                    val navigationReady = remember { mutableStateOf(false) }
                    val resumeLockCheck = remember { ResumeLockCheck() }
                    val appUpdateRequiredState = remember { mutableStateOf<SessionEvent.AppUpdateRequired?>(null) }
                    val accountSuspendedState = remember { mutableStateOf<SessionEvent.AccountSuspended?>(null) }
                    val activityScope = rememberCoroutineScope()
                    val databaseState by appContainer.databaseGate.state.collectAsState()
                    LaunchedEffect(databaseState is DatabaseState.Stopped) {
                        if (navigationReady.value) return@LaunchedEffect
                        if (!appContainer.databaseGate.open()) {
                            splashHoldController.markInitializationCompleted()
                            return@LaunchedEffect
                        }
                        withContext(Dispatchers.IO) {
                            appContainer.appConfigChecker.checkOnStart()
                            appContainer.sessionManager.applyStartupLock(appContainer.idleLockTracker)
                        }
                        navigationReady.value = true
                        splashHoldController.markInitializationCompleted()
                    }

                    (databaseState as? DatabaseState.Stopped)?.let {
                        DataStopRoute(it.reason, appContainer)
                        return@Surface
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        if (navigationReady.value) {
                    val navController = rememberNavController()
                    val currentBackStackEntry = navController.currentBackStackEntryAsState().value
                    val activeRoute = currentBackStackEntry?.destination?.route
                    LaunchedEffect(activeRoute) {
                        val activeRole = appContainer.sessionManager.readSessionUser()?.role
                        val isOwner = isOwnerPersona(activeRole)
                        isDarkCapableRoute.value =
                            activeRoute == AppRoute.Login.route ||
                                activeRoute == AppRoute.ForgotPassword.route ||
                                activeRoute == AppRoute.Pin.route ||
                                activeRoute == AppRoute.ResetPin.route ||
                                (isOwner && (
                                    activeRoute == AppRoute.Dashboard.route ||
                                        activeRoute == AppRoute.AdminSettings.route
                                    ))
                        isAuthRouteActive = activeRoute == AppRoute.Login.route ||
                            activeRoute == AppRoute.Pin.route ||
                            activeRoute == AppRoute.ResetPin.route ||
                            activeRoute == AppRoute.TenantSelection.route ||
                            activeRoute == AppRoute.ForceChangePassword.route ||
                            activeRoute == AppRoute.ForgotPassword.route ||
                            activeRoute == AppRoute.AccountSuspended.route
                    }
                    val authViewModel: AuthViewModel = viewModel(
                        factory = AuthViewModel.factory(appContainer.authRepository)
                    )
                    val forgotPinViewModel: ForgotPinViewModel = viewModel(
                        factory = ForgotPinViewModel.factory(
                            authRepository = appContainer.authRepository,
                            isOnlineProvider = { appContainer.networkMonitor.isOnline() },
                        )
                    )
                    val sessionManager = appContainer.sessionManager
                    val startDestination = remember {
                        sessionManager.resolveStartDestination()
                    }

                    LaunchedEffect(navController) {
                        // Tetap didengar selagi aplikasi di belakang: sesi yang berakhir saat itu harus sampai ke halaman Masuk beserta sebabnya.
                        sessionManager.events.collect { event ->
                            when (event) {
                                SessionEvent.PasswordChanged -> {
                                    forgotPinViewModel.resetState()
                                    authViewModel.notifyPasswordChanged()
                                    navController.navigate(AppRoute.Login.route) {
                                        popUpTo(0)
                                        launchSingleTop = true
                                    }
                                }
                                is SessionEvent.Unauthorized -> {
                                    forgotPinViewModel.resetState()
                                    authViewModel.notifySessionExpired(event.reason)
                                    navController.navigate(AppRoute.Login.route) {
                                        popUpTo(0)
                                        launchSingleTop = true
                                    }
                                }
                                is SessionEvent.AppUpdateRequired -> {
                                    appUpdateRequiredState.value = event
                                }
                                is SessionEvent.AccountSuspended -> {
                                    accountSuspendedState.value = event
                                    navController.navigate(AppRoute.AccountSuspended.route) {
                                        popUpTo(0)
                                        launchSingleTop = true
                                    }
                                }
                                SessionEvent.PasswordChangeRequired -> {
                                    navController.navigate(AppRoute.ForceChangePassword.route) {
                                        popUpTo(0)
                                        launchSingleTop = true
                                    }
                                }
                            }
                        }
                    }

                    LaunchedEffect(appContainer, sessionManager) {
                        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                            withContext(Dispatchers.IO) {
                                val onlineState = appContainer.networkMonitor
                                    .observeOnline()
                                    .stateIn(this)
                                appContainer.trustedOfflineClock.refreshAndNotifyClockCheck()
                                appContainer.backendHealthMonitor.refreshAsync(force = true)
                                launch {
                                    sessionManager.pinUnlockRequiredFlow
                                        .collect { requiresPin ->
                                            if (!requiresPin) {
                                                appContainer.trustedOfflineClock.refreshAndNotifyClockCheck()
                                                appContainer.backendHealthMonitor.refreshAsync(force = true)
                                            }
                                        }
                                }
                                launch {
                                    observeAutoSyncTriggers(
                                        onlineFlow = onlineState,
                                        backendStatusFlow = appContainer.backendHealthMonitor.status,
                                        pinUnlockRequiredFlow = sessionManager.pinUnlockRequiredFlow,
                                        activeUserIdFlow = sessionManager.activeUserIdFlow,
                                        onTriggerSyncNow = {
                                            appContainer.offlineSyncScheduler.scheduleSyncNowIfConnected(includeFailed = false)
                                        },
                                    )
                                }
                                launch {
                                    combine(
                                        onlineState,
                                        sessionManager.pinUnlockRequiredFlow,
                                        appContainer.backendHealthMonitor.status,
                                    ) { isOnline, requiresPin, backendStatus ->
                                        isOnline && !requiresPin && backendStatus != BackendStatus.CONNECTED
                                    }
                                        .distinctUntilChanged()
                                        .collect { shouldScheduleFallback ->
                                            if (shouldScheduleFallback) {
                                                appContainer.offlineSyncScheduler.scheduleIfEnabled()
                                            }
                                        }
                                }
                                launch {
                                    observeBackendRecoveryPolling(
                                        onlineFlow = onlineState,
                                        backendStatusFlow = appContainer.backendHealthMonitor.status,
                                        onRefreshHealth = {
                                            appContainer.backendHealthMonitor.refresh(force = true)
                                        },
                                    )
                                }
                                launch {
                                    observeConnectedClockRecalibration(
                                        onlineFlow = onlineState,
                                        backendStatusFlow = appContainer.backendHealthMonitor.status,
                                        onRefreshHealth = {
                                            appContainer.backendHealthMonitor.refresh(force = true)
                                        },
                                    )
                                }
                                launch {
                                    // Berlaku juga saat offline: kasir tidak boleh menyisakan harga beli pemilik di HP.
                                    sessionManager.activeSessionFlow
                                        .filterNotNull()
                                        .map { it.canSeeStockValue() }
                                        .distinctUntilChanged()
                                        .collect { canSeeCost ->
                                            runSuspendCatching { appContainer.purchasePriceGuard.onSignedIn(canSeeCost) }
                                        }
                                }
                                launch {
                                    // Fase 11b-1: delta sync katalog saat app dibuka / setelah login / setelah unlock.
                                    combine(
                                        onlineState,
                                        sessionManager.pinUnlockRequiredFlow,
                                        sessionManager.activeSessionFlow,
                                    ) { isOnline, requiresPin, session ->
                                        session?.userId?.takeIf { isOnline && !requiresPin }
                                    }
                                        .distinctUntilChanged()
                                        .collect { activeUserId ->
                                            if (activeUserId != null) {
                                                runSuspendCatching {
                                                    appContainer.purchasePriceGuard.onSignedIn(
                                                        sessionManager.readSessionUser()?.canSeeStockValue() == true,
                                                    )
                                                }
                                                appContainer.catalogSyncScheduler.schedulePeriodic()
                                                appContainer.catalogSyncScheduler.syncNow()
                                            }
                                        }
                                }
                                launch {
                                    appContainer.transactionHistoryCacheStore.runThrottledRetentionIfDue()
                                }
                                launch {
                                    runSuspendCatching {
                                        appContainer.localDataRetentionManager.runThrottledRetentionIfDue()
                                    }
                                }
                                launch {
                                    combine(
                                        onlineState,
                                        appContainer.backendHealthMonitor.status,
                                        sessionManager.pinUnlockRequiredFlow,
                                        sessionManager.activeUserIdFlow,
                                        appContainer.localAppSettingsDataSource.observeDataMode(),
                                    ) { isOnline, backendStatus, requiresPin, activeUserId, dataMode ->
                                        isOnline &&
                                            backendStatus == BackendStatus.CONNECTED &&
                                            !requiresPin &&
                                            !activeUserId.isNullOrBlank() &&
                                            dataMode != AppDataMode.OFFLINE_ONLY
                                    }
                                        .distinctUntilChanged()
                                        .collectLatest { shouldPrefetch ->
                                            if (shouldPrefetch) {
                                                appContainer.transactionHistoryDetailPrefetcher.prefetchRecentMissingDetails()
                                            }
                                        }
                                }
                                launch {
                                    combine(
                                        sessionManager.activeUserIdFlow,
                                        sessionManager.pinUnlockRequiredFlow,
                                        appContainer.localAppSettingsDataSource.observeEffectiveAutoLockMinutes {
                                            sessionManager.readSessionUser()?.role
                                        },
                                        appContainer.idleLockTracker.activityVersionFlow,
                                    ) { activeUserId, requiresPin, timeoutMinutes, _ ->
                                        Triple(
                                            !activeUserId.isNullOrBlank() && sessionManager.hasAccessToken(),
                                            requiresPin,
                                            timeoutMinutes,
                                        )
                                    }
                                        .collectLatest { (hasSession, requiresPin, timeoutMinutes) ->
                                            appContainer.idleLockTracker.onTimeoutChanged(timeoutMinutes)
                                            if (!hasSession || requiresPin || timeoutMinutes <= 0) {
                                                return@collectLatest
                                            }
                                            while (true) {
                                                val remainingMillis = appContainer.idleLockTracker
                                                    .remainingMillisBeforeLock(timeoutMinutes)
                                                    ?: return@collectLatest
                                                if (remainingMillis <= 0L) {
                                                    if (BuildConfig.DEBUG) {
                                                        runCatching {
                                                            android.util.Log.i(
                                                                "AutoSyncDiag",
                                                                "Locking session from foreground idle timer timeoutMin=$timeoutMinutes"
                                                            )
                                                        }
                                                    }
                                                    sessionManager.lockForResume()
                                                    withContext(Dispatchers.Main.immediate) {
                                                        val currentRoute = navController.currentDestination?.route
                                                        if (sessionManager.shouldOpenPinPage(currentRoute)) {
                                                            navController.openPinScreen()
                                                        }
                                                        if (sessionManager.requiresPinUnlock() ||
                                                            currentRoute == AppRoute.Pin.route
                                                        ) {
                                                            authViewModel.refreshPersistedLockout()
                                                        }
                                                    }
                                                    break
                                                }
                                                delay(remainingMillis.coerceAtLeast(50L))
                                            }
                                        }
                                }
                            }
                        }
                    }

                    DisposableEffect(appContainer) {
                        val timeChangeReceiver = object : BroadcastReceiver() {
                            override fun onReceive(context: Context?, intent: Intent?) {
                                val action = intent?.action ?: return
                                if (action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED) {
                                    appContainer.trustedOfflineClock.notifySystemTimeChanged()
                                    appContainer.backendHealthMonitor.refreshAsync(force = true)
                                }
                            }
                        }
                        val timeFilter = IntentFilter().apply {
                            addAction(Intent.ACTION_TIME_CHANGED)
                            addAction(Intent.ACTION_TIMEZONE_CHANGED)
                        }
                        var receiverRegistered = false
                        val lifecycleObserver = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_START -> {
                                    if (!receiverRegistered) {
                                        ContextCompat.registerReceiver(
                                            this@MainActivity,
                                            timeChangeReceiver,
                                            timeFilter,
                                            ContextCompat.RECEIVER_NOT_EXPORTED,
                                        )
                                        receiverRegistered = true
                                    }
                                }
                                Lifecycle.Event.ON_STOP -> {
                                    if (receiverRegistered) {
                                        runCatching { unregisterReceiver(timeChangeReceiver) }
                                        receiverRegistered = false
                                    }
                                }
                                else -> Unit
                            }
                        }
                        lifecycle.addObserver(lifecycleObserver)
                        onDispose {
                            lifecycle.removeObserver(lifecycleObserver)
                            if (receiverRegistered) {
                                runCatching { unregisterReceiver(timeChangeReceiver) }
                                receiverRegistered = false
                            }
                        }
                    }

                    DisposableEffect(navController, sessionManager) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_STOP -> {
                                    if (sessionManager.hasAccessToken()) resumeLockCheck.begin()
                                    lifecycleScope.launch(Dispatchers.IO) {
                                        appContainer.idleLockTracker.flushActivitySnapshot()
                                    }
                                }
                                Lifecycle.Event.ON_START -> {
                                    // Kunci langsung bila sudah pasti lewat waktu, sebelum isi halaman sempat digambar.
                                    if (appContainer.idleLockTracker.hasExpiredInMemory()) sessionManager.lockForResume()
                                    lifecycleScope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                sessionManager.applyResumeLock(appContainer.idleLockTracker)
                                            }
                                        } finally {
                                            resumeLockCheck.finish()
                                        }
                                        val currentRoute = navController.currentDestination?.route
                                        if (sessionManager.shouldOpenPinPage(currentRoute)) {
                                            navController.openPinScreen()
                                        }
                                        if (sessionManager.requiresPinUnlock() || currentRoute == AppRoute.Pin.route) {
                                            authViewModel.refreshPersistedLockout()
                                        }
                                    }
                                }

                                else -> Unit
                            }
                        }

                        lifecycle.addObserver(observer)

                        onDispose {
                            lifecycle.removeObserver(observer)
                        }
                    }

                    AppNavGraph(
                        navController = navController,
                        startDestination = startDestination,
                        authViewModel = authViewModel,
                        sessionManager = sessionManager,
                        appContainer = appContainer,
                        forgotPinViewModel = forgotPinViewModel,
                        accountSuspendedEvent = accountSuspendedState.value,
                        onClearAccountSuspended = { accountSuspendedState.value = null },
                        openRestock = openRestock.value,
                        onRestockOpened = { openRestock.value = false },
                    )
                    val requiresPin by sessionManager.pinUnlockRequiredFlow.collectAsState()
                    LockCover(visible = shouldCoverContent(requiresPin, resumeLockCheck.isPending, activeRoute))
                        } else {
                            StartupLoadingFallback()
                        }

                        val updateRequired = appUpdateRequiredState.value
                        if (updateRequired != null) {
                            AppUpdateRequiredDialog(
                                message = updateRequired.message,
                                minVersion = updateRequired.minVersion,
                                latestVersion = updateRequired.latestVersion,
                                onRetryCheck = {
                                    activityScope.launch {
                                        val outcome = withContext(Dispatchers.IO) {
                                            appContainer.appConfigChecker.checkOnStart()
                                        }
                                        if (outcome is AppConfigCheckOutcome.Ok) {
                                            appUpdateRequiredState.value = null
                                        }
                                    }
                                },
                                onCloseApp = { finishAffinity() },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Ikon aplikasi diketuk padahal aplikasi sudah terbuka di tugas yang sama. Sebagian HP membuat jendela baru di atasnya, dan jendela
 * lama yang tertinggal di halaman PIN meminta PIN lagi saat tombol Kembali ditekan.
 */
private fun MainActivity.isSecondLauncherWindow(): Boolean {
    if (isTaskRoot || intent.action != Intent.ACTION_MAIN || !intent.hasCategory(Intent.CATEGORY_LAUNCHER)) return false
    val tasks = (getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.appTasks.orEmpty()
    return tasks.any { task ->
        val info = runCatching { task.taskInfo }.getOrNull()
        @Suppress("DEPRECATION")
        info != null && info.id == taskId && info.baseActivity?.packageName == packageName
    }
}

/** Hanya berlaku sekali; dibuka lagi dari daftar aplikasi terakhir tidak mengulang tujuan notifikasi. */
private fun Intent.consumeOpenRestock(): Boolean {
    val requested = getBooleanExtra(StockAlertWorker.EXTRA_OPEN_RESTOCK, false) &&
        flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
    removeExtra(StockAlertWorker.EXTRA_OPEN_RESTOCK)
    return requested
}
