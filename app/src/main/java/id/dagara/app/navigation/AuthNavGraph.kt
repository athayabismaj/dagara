package id.dagara.app.navigation

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import id.dagara.app.BuildConfig
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionEvent
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.auth.AccountSuspendedScreen
import id.dagara.app.ui.auth.AuthState
import id.dagara.app.ui.auth.AuthViewModel
import id.dagara.app.ui.auth.BiometricPromptMode
import id.dagara.app.ui.auth.ForceChangePasswordScreen
import id.dagara.app.ui.auth.ForgotPasswordScreen
import id.dagara.app.ui.auth.LoginScreen
import id.dagara.app.ui.auth.PinScreen
import id.dagara.app.ui.auth.ResetPinScreen
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.ui.auth.TenantIsolationBlockedDialog
import id.dagara.app.ui.auth.TenantRecoveryEscapeHatchDialog
import id.dagara.app.ui.auth.TenantSelectionScreen
import id.dagara.app.ui.auth.rememberOwnerBiometricPromptLauncher
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.SurfaceWhite
import kotlinx.coroutines.flow.flowOf

internal fun NavGraphBuilder.authGraph(
    navController: NavHostController,
    authViewModel: AuthViewModel,
    sessionManager: SessionManager,
    appContainer: AppContainer? = null,
    accountSuspendedEvent: SessionEvent.AccountSuspended? = null,
    onClearAccountSuspended: () -> Unit = {},
) {
    composable(AppRoute.Login.route) {
        val pendingForgotPinReset by authViewModel.pendingForgotPinReset.collectAsState()
        LoginScreen(
            viewModel = authViewModel,
            onLoginSuccess = { _, _ ->
                val user = sessionManager.readSessionUser()
                val nextRoute = when {
                    user?.mustChangePassword == true -> AppRoute.ForceChangePassword.route
                    pendingForgotPinReset -> AppRoute.ResetPin.route
                    else -> resolveLandingRoute(user)
                }
                navController.navigate(nextRoute) {
                    popUpTo(AppRoute.Login.route) { inclusive = true }
                }
            },
            onNavigateToTenantSelection = {
                navController.navigate(AppRoute.TenantSelection.route) {
                    launchSingleTop = true
                }
            },
            onNavigateToForgotPassword = { initialEmail ->
                authViewModel.startForgotPasswordFlow(initialEmail)
                navController.navigate(AppRoute.ForgotPassword.route) {
                    launchSingleTop = true
                }
            },
            devServerConfigStore = if (BuildConfig.DEBUG) appContainer?.devServerConfigStore else null,
        )
    }

    composable(AppRoute.TenantSelection.route) {
        val selection by authViewModel.pendingTenantSelection.collectAsState()
        val authState by authViewModel.authState.collectAsState()
        var blockedForRecovery by remember { mutableStateOf<TenantIsolationResult.Blocked?>(null) }

        LaunchedEffect(authState) {
            if (authState is AuthState.Success) {
                val user = sessionManager.readSessionUser()
                val nextRoute = if (user?.mustChangePassword == true) {
                    AppRoute.ForceChangePassword.route
                } else {
                    resolveLandingRoute(user)
                }
                navController.navigate(nextRoute) {
                    popUpTo(AppRoute.Login.route) { inclusive = true }
                }
                authViewModel.resetState()
            }
        }

        val currentSelection = selection
        if (currentSelection == null) {
            LaunchedEffect(Unit) {
                navController.popBackStack()
            }
        } else {
            val errorMsg = (authState as? AuthState.Error)?.message
            TenantSelectionScreen(
                email = currentSelection.email,
                tenants = currentSelection.tenants,
                isLoading = authState is AuthState.Loading,
                errorMessage = errorMsg,
                onSelectTenant = { tenant ->
                    authViewModel.selectTenantAndLogin(tenant.code)
                },
                onCancel = {
                    authViewModel.cancelTenantSelection()
                    navController.popBackStack()
                },
            )
        }

        val blockedState = (authState as? AuthState.IsolationBlocked)?.blocked
        if (blockedState != null && blockedForRecovery == null) {
            TenantIsolationBlockedDialog(
                blocked = blockedState,
                onExportAndClearClick = { blockedForRecovery = blockedState },
                onDismiss = { authViewModel.resetState() },
            )
        }

        blockedForRecovery?.let { targetBlocked ->
            TenantRecoveryEscapeHatchDialog(
                blocked = targetBlocked,
                onCompleted = {
                    blockedForRecovery = null
                    authViewModel.resetState()
                },
                onDismiss = {
                    blockedForRecovery = null
                },
            )
        }
    }

    composable(AppRoute.ForceChangePassword.route) {
        ForceChangePasswordScreen(
            viewModel = authViewModel,
            onPasswordUpdated = {
                if (sessionManager.hasAccessToken()) {
                    val user = sessionManager.readSessionUser()
                    navController.navigate(resolveLandingRoute(user)) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            },
            onLogoutClick = {
                sessionManager.logout()
                navController.navigate(AppRoute.Login.route) {
                    popUpTo(0)
                    launchSingleTop = true
                }
            },
        )
    }

    composable(AppRoute.ForgotPassword.route) {
        ForgotPasswordScreen(
            viewModel = authViewModel,
            onBackToLogin = {
                authViewModel.resetForgotPasswordState()
                navController.popBackStack()
            },
        )
    }

    composable(AppRoute.AccountSuspended.route) {
        AccountSuspendedScreen(
            code = accountSuspendedEvent?.code.orEmpty(),
            message = accountSuspendedEvent?.message
                ?: "Akses usaha atau keanggotaan Anda dinonaktifkan. Hubungi pemilik atau administrator.",
            onBackToLogin = {
                onClearAccountSuspended()
                sessionManager.clearSession()
                navController.navigate(AppRoute.Login.route) {
                    popUpTo(0)
                    launchSingleTop = true
                }
            },
        )
    }

    composable(AppRoute.Pin.route) {
        val sessionUser = sessionManager.readSessionUser()
        var showCashierForgotPinDialog by remember { mutableStateOf(false) }

        if (sessionUser == null) {
            LaunchedEffect(Unit) {
                sessionManager.logout()
                navController.navigate(AppRoute.Login.route) {
                    popUpTo(0)
                    launchSingleTop = true
                }
            }
        } else {
            val isOwner = sessionUser.role.trim().equals("OWNER", ignoreCase = true)
            val ownerBiometricEnabled by remember(appContainer) {
                appContainer?.localAppSettingsDataSource?.observeOwnerBiometricUnlock() ?: flowOf(false)
            }.collectAsState(initial = false)
            val (biometricMode, launchBiometric) = rememberOwnerBiometricPromptLauncher(
                onSuccess = {
                    authViewModel.unlockWithOwnerBiometric(
                        isOwnerRole = isOwner,
                        isBiometricEnabled = ownerBiometricEnabled,
                    )
                },
                onError = { message ->
                    authViewModel.reportBiometricError(message)
                },
            )
            val canShowBiometric = isOwner &&
                ownerBiometricEnabled &&
                biometricMode != BiometricPromptMode.UNAVAILABLE

            PinScreen(
                viewModel = authViewModel,
                userName = sessionUser.name,
                onUnlockSuccess = {
                    navController.navigate(resolveLandingRoute(sessionUser)) {
                        popUpTo(AppRoute.Pin.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onBackToLogin = {
                    authViewModel.cancelForgotPinFlow()
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                },
                onForgotPin = {
                    if (isOwner) {
                        authViewModel.resetResetPinState()
                        navController.navigate(AppRoute.ResetPin.route) {
                            launchSingleTop = true
                        }
                    } else {
                        showCashierForgotPinDialog = true
                    }
                },
                onBiometricClick = if (canShowBiometric) launchBiometric else null,
            )

            if (showCashierForgotPinDialog) {
                AlertDialog(
                    onDismissRequest = { showCashierForgotPinDialog = false },
                    containerColor = SurfaceWhite,
                    title = {
                        Text(
                            text = "Lupa PIN Kasir",
                            fontFamily = KawanSans,
                            color = Ink,
                        )
                    },
                    text = {
                        Text(
                            text = "Minta pemilik toko untuk mereset PIN akun Anda.",
                            fontFamily = KawanSans,
                            color = Ink,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { showCashierForgotPinDialog = false }) {
                            Text("Mengerti", fontFamily = KawanSans, color = Brand)
                        }
                    },
                )
            }
        }
    }

    composable(AppRoute.ResetPin.route) {
        val sessionUser = sessionManager.readSessionUser()
        if (sessionUser == null) {
            LaunchedEffect(Unit) {
                authViewModel.cancelForgotPinFlow()
                sessionManager.logout()
                navController.navigate(AppRoute.Login.route) {
                    popUpTo(0)
                    launchSingleTop = true
                }
            }
        } else {
            ResetPinScreen(
                viewModel = authViewModel,
                onResetSuccess = {
                    navController.navigate(resolveLandingRoute(sessionUser)) {
                        popUpTo(AppRoute.ResetPin.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onCancelToLogin = {
                    if (sessionManager.hasAccessToken()) {
                        navController.popBackStack()
                    } else {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                },
                cancelLabel = "Kembali",
            )
        }
    }
}
