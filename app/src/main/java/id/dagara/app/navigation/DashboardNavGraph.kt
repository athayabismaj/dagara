package id.dagara.app.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.ui.auth.AuthViewModel
import id.dagara.app.ui.auth.ForgotPinViewModel
import id.dagara.app.ui.settings.EditProfileRoute
import id.dagara.app.ui.settings.ProfileRoute
import id.dagara.app.ui.settings.ProfileViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.cashdetail.AdminCashReconciliationDetailScreen
import id.dagara.app.ui.cashexpenses.AdminCashExpenseHistoryScreen
import id.dagara.app.ui.cashhistory.AdminCashSessionHistoryScreen
import id.dagara.app.ui.cashier.sync.CashierSyncRoute
import id.dagara.app.ui.dashboard.BackofficeSection
import id.dagara.app.ui.dashboard.cashier.CashierMenuScreen
import id.dagara.app.ui.dashboard.owner.OwnerDashboardScreen
import id.dagara.app.ui.dashboard.owner.OwnerDetailNotaPembelianRoute
import id.dagara.app.ui.dashboard.owner.OwnerKeuanganRoute
import id.dagara.app.ui.dashboard.owner.OwnerSettingsRoute
import id.dagara.app.ui.dashboard.owner.OwnerTransaksiRoute
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.onboarding.OwnerOnboardingRoute
import id.dagara.app.ui.produk.ProdukRoute
import id.dagara.app.ui.purchasehistory.AdminPurchaseHistoryScreen
import id.dagara.app.ui.receivablepayments.AdminReceivablePaymentHistoryScreen
import id.dagara.app.ui.settings.CashierSettingsScreen
import id.dagara.app.ui.settings.AdminSettingsScreen
import id.dagara.app.ui.settings.SettingsPage
import id.dagara.app.ui.settings.SettingsPinLockDeps
import id.dagara.app.ui.stockreport.AdminStockReportScreen
import id.dagara.app.ui.suppliers.AdminSupplierDetailScreen
import id.dagara.app.ui.suppliers.AdminSupplierFormScreen
import id.dagara.app.ui.suppliers.AdminSupplierScreen
import id.dagara.app.ui.suppliers.SupplierViewModel
import id.dagara.app.ui.terminal.TerminalGateRoute
internal fun NavGraphBuilder.dashboardGraph(
    navController: NavHostController,
    sessionManager: SessionManager,
    appContainer: AppContainer,
    authViewModel: AuthViewModel? = null,
    forgotPinViewModel: ForgotPinViewModel? = null,
) {
        composable(AppRoute.Dashboard.route) {
            val observedSessionUser by sessionManager.activeSessionFlow.collectAsState()
            val sessionUser = observedSessionUser ?: sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                val logout: () -> Unit = {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }

                when (sessionUser.role.normalizedRole()) {
                    "owner" -> {
                        OwnerDashboardScreen(
                            name = sessionUser.name,
                            role = sessionUser.role,
                            reportsRepository = appContainer.reportsRepository,
                            cashReconciliationRepository = appContainer.cashReconciliationRepository,
                            offlineDashboardRepository = appContainer.offlineDashboardRepository,
                            ownerSyncReviewRepository = appContainer.ownerSyncReviewRepository,
                            onSalesTransactionsClick = {
                                navController.navigate(AppRoute.SalesTransactions.route) { launchSingleTop = true }
                            },
                            onNewTransactionClick = {
                                navController.navigate(AppRoute.CashierPos.route) { launchSingleTop = true }
                            },
                            onProductsClick = {
                                navController.navigate(AppRoute.Products.route) { launchSingleTop = true }
                            },
                            onReportsClick = {
                                navController.navigate(AppRoute.Reports.route) {
                                    launchSingleTop = true
                                }
                            },
                            onSyncCenterClick = {
                                navController.navigate(AppRoute.SyncCenter.route) {
                                    launchSingleTop = true
                                }
                            },
                            onSyncReviewsClick = {
                                navController.navigate(AppRoute.OwnerSyncReviews.route) {
                                    launchSingleTop = true
                                }
                            },
                            onOnboardingClick = {
                                navController.navigate(AppRoute.OwnerOnboarding.route) {
                                    launchSingleTop = true
                                }
                            },
                            onStockReportClick = {
                                navController.navigate(AppRoute.StockReport.route) {
                                    launchSingleTop = true
                                }
                            },
                            onReceivablesClick = {
                                navController.navigate(AppRoute.Receivables.route) {
                                    launchSingleTop = true
                                }
                            },
                            onSupplierDebtsClick = {
                                navController.navigate(AppRoute.SupplierDebts.route) {
                                    launchSingleTop = true
                                }
                            },
                            onCashReconciliationClick = {
                                navController.navigate(AppRoute.CashReconciliation.route) {
                                    launchSingleTop = true
                                }
                            },
                            onOperationalAuditClick = {
                                navController.navigate(AppRoute.OperationalAudit.route) {
                                    launchSingleTop = true
                                }
                            },
                            onUserManagementClick = {
                                navController.navigate(AppRoute.UserManagement.route) {
                                    launchSingleTop = true
                                }
                            },
                            onSettingsClick = {
                                navController.navigate(AppRoute.AdminSettings.route) {
                                    launchSingleTop = true
                                }
                            },
                            onProfileClick = {
                                navController.navigate(AppRoute.AdminProfile.route) {
                                    launchSingleTop = true
                                }
                            },
                            onDeviceSettingsClick = {
                                navController.navigate(AppRoute.AdminDeviceSettings.route) {
                                    launchSingleTop = true
                                }
                            },
                            onLogout = logout
                        )
                    }

                    "kasir" -> {
                        // Fase 11b-1: POS hanya untuk perangkat yang terdaftar sebagai terminal.
                        TerminalGateRoute(
                            terminalManager = appContainer.terminalReceiptSequenceManager,
                            onRegistered = { navController.navigateToCashierPosRoot() },
                            onLogout = logout,
                        )
                    }

                    else -> {
                        LaunchedEffect(sessionUser.role) {
                            sessionManager.logout()
                            navController.navigate(AppRoute.Login.route) {
                                popUpTo(0)
                                launchSingleTop = true
                            }
                        }
                    }
                }
            }
        }

        listOf(
            AppRoute.BackofficeTransactions.route to BackofficeSection.TRANSACTIONS,
            AppRoute.BackofficeFinance.route to BackofficeSection.FINANCE,
            AppRoute.BackofficeStock.route to BackofficeSection.STOCK,
            AppRoute.BackofficeMore.route to BackofficeSection.MENU
        ).forEach { (route, section) ->
            composable(
                route = route,
                enterTransition = { fadeIn(animationSpec = tween(durationMillis = 150)) },
                exitTransition = { fadeOut(animationSpec = tween(durationMillis = 120)) },
                popEnterTransition = { fadeIn(animationSpec = tween(durationMillis = 150)) },
            ) {
                val sessionUser = sessionManager.readSessionUser()
                if (sessionUser == null) {
                    LaunchedEffect(Unit) {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                } else if (!isOwnerPersona(sessionUser.role)) {
                    LaunchedEffect(sessionUser.role) {
                        if (AppAccessPolicy.isSupportedRole(sessionUser.role)) {
                            navController.navigate(AppRoute.Dashboard.route) {
                                popUpTo(route) { inclusive = true }
                                launchSingleTop = true
                            }
                        } else {
                            sessionManager.logout()
                            navController.navigate(AppRoute.Login.route) {
                                popUpTo(0)
                                launchSingleTop = true
                            }
                        }
                    }
                } else {
                    val logout: () -> Unit = {
                            sessionManager.logout()
                            navController.navigate(AppRoute.Login.route) {
                                popUpTo(0)
                                launchSingleTop = true
                            }
                        }
                    when (section) {
                        BackofficeSection.MENU -> {
                            LaunchedEffect(Unit) {
                                navController.navigate(AppRoute.Dashboard.route) {
                                    popUpTo(AppRoute.BackofficeMore.route) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        }
                        BackofficeSection.TRANSACTIONS -> {
                        OwnerTransaksiRoute(
                            reportsRepository = appContainer.reportsRepository,
                            cashReconciliationRepository = appContainer.cashReconciliationRepository,
                            purchasingRepository = appContainer.purchasingRepository,
                            name = sessionUser.name,
                            role = sessionUser.role,
                            onLogout = logout,
                            onNewSaleClick = {
                                navController.navigate(AppRoute.CashierPos.route) { launchSingleTop = true }
                            },
                            onNewPurchaseClick = {
                                navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) { launchSingleTop = true }
                            },
                            onSalesHistoryClick = {
                                navController.navigate(AppRoute.SalesTransactions.route) { launchSingleTop = true }
                            },
                            onPurchasesHistoryClick = {
                                navController.navigate(AppRoute.PurchaseHistory.route) { launchSingleTop = true }
                            },
                            onSaleItemClick = { txId ->
                                navController.navigate(AppRoute.AdminReceiptDetail.createRoute(txId)) { launchSingleTop = true }
                            },
                            onPurchaseItemClick = { purchaseId ->
                                navController.navigate(AppRoute.PurchaseDetail.createRoute(purchaseId)) { launchSingleTop = true }
                            },
                            onFallbackDashboard = {
                                navController.navigateBackofficePage(AppRoute.Dashboard.route, sessionUser.role)
                            },
                            onFallbackFinance = {
                                navController.navigateBackofficePage(AppRoute.BackofficeFinance.route, sessionUser.role)
                            },
                            onFallbackStock = {
                                navController.navigateBackofficePage(AppRoute.BackofficeStock.route, sessionUser.role)
                            },
                            onFallbackMenu = {
                                navController.navigateBackofficePage(AppRoute.AdminSettings.route, sessionUser.role)
                            }
                        )
                        }
                        BackofficeSection.FINANCE -> {
                        OwnerKeuanganRoute(
                            reportsRepository = appContainer.reportsRepository,
                            cashReconciliationRepository = appContainer.cashReconciliationRepository,
                            receivableRepository = appContainer.receivableRepository,
                            purchasingRepository = appContainer.purchasingRepository,
                            name = sessionUser.name,
                            role = sessionUser.role,
                            onLogout = logout,
                            onDailyCashClick = {
                                navController.navigate(AppRoute.CashReconciliation.route) { launchSingleTop = true }
                            },
                            onCashExpensesClick = {
                                navController.navigate(AppRoute.CashExpenses.route) { launchSingleTop = true }
                            },
                            onReceivablesClick = {
                                navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true }
                            },
                            onReceivablePaymentsClick = {
                                navController.navigate(AppRoute.ReceivablePayments.route) { launchSingleTop = true }
                            },
                            onSupplierDebtsClick = {
                                navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true }
                            },
                            onReportsClick = {
                                navController.navigate(AppRoute.Reports.route) { launchSingleTop = true }
                            },
                            onFallbackDashboard = {
                                navController.navigateBackofficePage(AppRoute.Dashboard.route, sessionUser.role)
                            },
                            onFallbackTransactions = {
                                navController.navigateBackofficePage(AppRoute.BackofficeTransactions.route, sessionUser.role)
                            },
                            onFallbackStock = {
                                navController.navigateBackofficePage(AppRoute.BackofficeStock.route, sessionUser.role)
                            },
                            onFallbackMenu = {
                                navController.navigateBackofficePage(AppRoute.AdminSettings.route, sessionUser.role)
                            }
                        )
                        }
                        BackofficeSection.STOCK -> {
                        ProdukRoute(
                            inventoryRepository = appContainer.inventoryRepository,
                            name = sessionUser.name,
                            role = sessionUser.role,
                            onAddProductClick = {
                                navController.navigate(AppRoute.AddProduct.route) { launchSingleTop = true }
                            },
                            onProductsClick = {
                                navController.navigate(AppRoute.Products.route) { launchSingleTop = true }
                            },
                            onPriceManagementClick = {
                                navController.navigate(AppRoute.PriceManagement.route) { launchSingleTop = true }
                            },
                            onStockReportClick = {
                                navController.navigate(AppRoute.StockReport.route) { launchSingleTop = true }
                            },
                            onStockReportBelowMinimumClick = {
                                navController.navigate(AppRoute.StockReport.createRoute(lowStockOnly = true)) {
                                    launchSingleTop = true
                                }
                            },
                            onStockOpnameClick = {
                                navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true }
                            },
                            onCategoriesClick = {
                                navController.navigate(AppRoute.ProductCategories.route) { launchSingleTop = true }
                            },
                            onUnitsClick = {
                                navController.navigate(AppRoute.ProductUnits.route) { launchSingleTop = true }
                            },
                            onDashboardClick = {
                                navController.navigateBackofficePage(AppRoute.Dashboard.route, sessionUser.role)
                            },
                            onTransactionsClick = {
                                navController.navigateBackofficePage(AppRoute.BackofficeTransactions.route, sessionUser.role)
                            },
                            onFinanceClick = {
                                navController.navigateBackofficePage(AppRoute.BackofficeFinance.route, sessionUser.role)
                            },
                            onSettingsClick = {
                                navController.navigateBackofficePage(AppRoute.AdminSettings.route, sessionUser.role)
                            },
                            onProfileClick = {
                                navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true }
                            },
                            onLogout = logout,
                        )
                        }
                        BackofficeSection.HOME -> Unit
                    }
                }
            }
        }

        composable(AppRoute.CashierProfile.route) { backStackEntry ->
            val observedSessionUser by sessionManager.activeSessionFlow.collectAsState()
            val sessionUser = observedSessionUser ?: sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    logout(sessionManager, navController)
                }
            } else {
                val profileViewModel: ProfileViewModel = viewModel(
                    factory = ProfileViewModel.factory(appContainer.authRepository),
                )
                val pinResetSuccess by backStackEntry.savedStateHandle
                    .getStateFlow("profile_pin_reset_success", false)
                    .collectAsState()
                val externalToast = if (pinResetSuccess) "PIN baru tersimpan." else null

                ProfileRoute(
                    fallbackName = sessionUser.name,
                    fallbackRole = sessionUser.role,
                    profileViewModel = profileViewModel,
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigateToCashierPosRoot()
                        }
                    },
                    onEditProfileClick = null,
                    onLogout = {
                        if (authViewModel != null) {
                            authViewModel.logoutCurrentDevice {
                                navController.navigate(AppRoute.Login.route) {
                                    popUpTo(0)
                                    launchSingleTop = true
                                }
                            }
                        } else {
                            logout(sessionManager, navController)
                        }
                    },
                    onPinLocked = {
                        sessionManager.lockForResume()
                        navController.navigate(AppRoute.Pin.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                    onNavigateToResetPin = {
                        navController.navigate(AppRoute.ResetPin.route) {
                            launchSingleTop = true
                        }
                    },
                    forgotPinViewModel = forgotPinViewModel,
                    externalToastMessage = externalToast,
                    onConsumeExternalToast = {
                        backStackEntry.savedStateHandle["profile_pin_reset_success"] = false
                    },
                )
            }
        }

        composable(AppRoute.CashierSync.route) {
            val sessionUser = sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.CashierSync.route, sessionUser.role)) {
                LaunchedEffect(sessionUser.role) {
                    navController.navigate(AppRoute.Dashboard.route) {
                        popUpTo(AppRoute.CashierSync.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                CashierSyncRoute(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    cashierSyncRepository = appContainer.cashierSyncRepository,
                    offlineSyncScheduler = appContainer.offlineSyncScheduler,
                    syncManager = appContainer.syncManager,
                    backendHealthMonitor = appContainer.backendHealthMonitor,
                    syncEngine = appContainer.v1SyncEngine,
                    ownerUserIdProvider = { sessionManager.resolveOwnerUserId() },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) {
                                popUpTo(AppRoute.Dashboard.route) { inclusive = true }
                            }
                        }
                    },
                    onDashboardClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onPosClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onCashSessionClick = {
                        navController.navigate(AppRoute.CashierCashSession.route) {
                            popUpTo(AppRoute.Dashboard.route)
                            launchSingleTop = true
                        }
                    },
                    onTransactionHistoryClick = {
                        navController.navigate(AppRoute.CashierTransactionHistory.route) {
                            popUpTo(AppRoute.Dashboard.route)
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.CashierProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.CashierSettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                )
            }
        }

        composable(
            route = AppRoute.CashierMenu.route,
            enterTransition = { fadeIn(animationSpec = tween(durationMillis = 150)) },
            exitTransition = { fadeOut(animationSpec = tween(durationMillis = 120)) },
            popEnterTransition = { fadeIn(animationSpec = tween(durationMillis = 150)) },
        ) {
            val sessionUser = sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.CashierMenu.route, sessionUser.role)) {
                LaunchedEffect(sessionUser.role) {
                    navController.navigate(AppRoute.Dashboard.route) {
                        popUpTo(AppRoute.CashierMenu.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                fun navigateRootTab(route: String) {
                    navController.navigate(route) {
                        popUpTo(AppRoute.CashierPos.route) { inclusive = false }
                        launchSingleTop = true
                    }
                }
                CashierMenuScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    authRepository = appContainer.authRepository,
                    onPosClick = { navController.navigateToCashierPosRoot() },
                    onTransactionHistoryClick = { navigateRootTab(AppRoute.CashierTransactionHistory.route) },
                    onReceivablesClick = { navigateRootTab(AppRoute.Receivables.route) },
                    onCashSessionClick = { navigateRootTab(AppRoute.CashierCashSession.route) },
                    onCustomersClick = {
                        navController.navigate(AppRoute.Customers.route) { launchSingleTop = true }
                    },
                    onSyncDataClick = {
                        navController.navigate(AppRoute.CashierSync.route) { launchSingleTop = true }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.CashierProfile.route) { launchSingleTop = true }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.CashierSettings.route) { launchSingleTop = true }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                )
            }
        }

        composable(AppRoute.CashierSettings.route) {
            val sessionUser = sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                CashierSettingsScreen(
                    userName = sessionUser.name,
                    role = sessionUser.role,
                    storeSettingsRepository = appContainer.storeSettingsRepository,
                    localAppSettingsDataSource = appContainer.localAppSettingsDataSource,
                    terminalReceiptSequenceManager = appContainer.terminalReceiptSequenceManager,
                    pinLockDeps = SettingsPinLockDeps(
                        pinUnlockService = appContainer.pinUnlockService,
                        authRepository = appContainer.authRepository,
                        idleLockTracker = appContainer.idleLockTracker,
                        isPinConfirmedProvider = { appContainer.isCurrentUserPinConfirmed() },
                        markPinConfirmedAction = { appContainer.markCurrentUserPinConfirmed() },
                    ),
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) {
                                popUpTo(AppRoute.Dashboard.route) { inclusive = true }
                            }
                        }
                    },
                    onDashboardClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onPosClick = {
                        navController.navigateToCashierPosRoot()
                    },
                    onCashSessionClick = {
                        navController.navigate(AppRoute.CashierCashSession.route) {
                            popUpTo(AppRoute.Dashboard.route)
                        }
                    },
                    onTransactionHistoryClick = {
                        navController.navigate(AppRoute.CashierTransactionHistory.route) {
                            popUpTo(AppRoute.Dashboard.route)
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.CashierProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.CashierSettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(AppRoute.AdminProfile.route) { backStackEntry ->
            val observedSessionUser by sessionManager.activeSessionFlow.collectAsState()
            val sessionUser = observedSessionUser ?: sessionManager.readSessionUser()
            if (sessionUser == null) {
                LaunchedEffect(Unit) { logout(sessionManager, navController) }
            } else {
                val profileViewModel: ProfileViewModel = viewModel(
                    factory = ProfileViewModel.factory(appContainer.authRepository),
                )
                val editSaved by backStackEntry.savedStateHandle
                    .getStateFlow("profile_edit_saved", false)
                    .collectAsState()
                val pinResetSuccess by backStackEntry.savedStateHandle
                    .getStateFlow("profile_pin_reset_success", false)
                    .collectAsState()
                val externalToast = when {
                    editSaved -> "Profil tersimpan."
                    pinResetSuccess -> "PIN baru tersimpan."
                    else -> null
                }
                LaunchedEffect(editSaved) {
                    if (editSaved) {
                        profileViewModel.loadProfile()
                    }
                }

                ProfileRoute(
                    fallbackName = sessionUser.name,
                    fallbackRole = sessionUser.role,
                    profileViewModel = profileViewModel,
                    onBack = {
                        navController.popOrFallbackToDashboard(sessionUser.role)
                    },
                    onEditProfileClick = {
                        navController.navigate(AppRoute.AdminEditProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = {
                        if (authViewModel != null) {
                            authViewModel.logoutCurrentDevice {
                                navController.navigate(AppRoute.Login.route) {
                                    popUpTo(0)
                                    launchSingleTop = true
                                }
                            }
                        } else {
                            logout(sessionManager, navController)
                        }
                    },
                    onPinLocked = {
                        sessionManager.lockForResume()
                        navController.navigate(AppRoute.Pin.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                    onNavigateToForgotPassword = { email ->
                        authViewModel?.startForgotPasswordFlow(
                            initialEmail = email,
                            fromProfile = true,
                        )
                        navController.navigate(AppRoute.ForgotPassword.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToResetPin = {
                        navController.navigate(AppRoute.ResetPin.route) {
                            launchSingleTop = true
                        }
                    },
                    forgotPinViewModel = forgotPinViewModel,
                    externalToastMessage = externalToast,
                    onConsumeExternalToast = {
                        backStackEntry.savedStateHandle["profile_edit_saved"] = false
                        backStackEntry.savedStateHandle["profile_pin_reset_success"] = false
                    },
                )
            }
        }

        composable(AppRoute.AdminEditProfile.route) {
            val observedSessionUser by sessionManager.activeSessionFlow.collectAsState()
            val sessionUser = observedSessionUser ?: sessionManager.readSessionUser()
            if (sessionUser == null) {
                LaunchedEffect(Unit) { logout(sessionManager, navController) }
            } else {
                val profileViewModel: ProfileViewModel = viewModel(
                    factory = ProfileViewModel.factory(appContainer.authRepository),
                )
                EditProfileRoute(
                    fallbackName = sessionUser.name,
                    fallbackRole = sessionUser.role,
                    fallbackEmail = sessionUser.email,
                    profileViewModel = profileViewModel,
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "profile_edit_saved",
                            true,
                        )
                        navController.popBackStack()
                    },
                    onLogout = {
                        if (authViewModel != null) {
                            authViewModel.logoutCurrentDevice {
                                navController.navigate(AppRoute.Login.route) {
                                    popUpTo(0)
                                    launchSingleTop = true
                                }
                            }
                        } else {
                            logout(sessionManager, navController)
                        }
                    },
                )
            }
        }

        val renderAdminSettings: @Composable (SettingsPage?) -> Unit = { initialPage ->
            val observedSessionUser by sessionManager.activeSessionFlow.collectAsState()
            val sessionUser = observedSessionUser ?: sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                fun navigate(route: String) {
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                }

                AdminSettingsScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    storeSettingsRepository = appContainer.storeSettingsRepository,
                    localAppSettingsDataSource = appContainer.localAppSettingsDataSource,
                    terminalReceiptSequenceManager = appContainer.terminalReceiptSequenceManager,
                    terminalRepository = appContainer.terminalRepository,
                    receiptMediaLocalCache = appContainer.receiptMediaLocalCache,
                    tenantIdProvider = { sessionManager.readSessionUser()?.tenantId },
                    bankAccountRepository = appContainer.bankAccountRepository,
                    pinLockDeps = SettingsPinLockDeps(
                        pinUnlockService = appContainer.pinUnlockService,
                        authRepository = appContainer.authRepository,
                        idleLockTracker = appContainer.idleLockTracker,
                        isPinConfirmedProvider = { appContainer.isCurrentUserPinConfirmed() },
                        markPinConfirmedAction = { appContainer.markCurrentUserPinConfirmed() },
                    ),
                    initialPage = initialPage,
                    onBackToPrevious = { navController.popBackStack() },
                    onDashboardClick = { navigate(AppRoute.Dashboard.route) },
                    onProductsClick = { navigate(AppRoute.Products.route) },
                    onAddProductClick = { navigate(AppRoute.AddProduct.route) },
                    onProductCategoriesClick = { navigate(AppRoute.ProductCategories.route) },
                    onProductUnitsClick = { navigate(AppRoute.ProductUnits.route) },
                    onCashReconciliationClick = { navigate(AppRoute.CashReconciliation.route) },
                    onSalesTransactionsClick = { navigate(AppRoute.SalesTransactions.route) },
                    onReportsClick = { navigate(AppRoute.Reports.route) },
                    onPriceManagementClick = { navigate(AppRoute.PriceManagement.route) },
                    onStockOpnameClick = { navigate(AppRoute.StockOpname.route) },
                    onStockOpnameFormClick = { navigate(AppRoute.StockOpnameForm.createRoute()) },
                    onIncomingGoodsClick = { navigate(AppRoute.BackofficeTransactions.route) },
                    onIncomingGoodsFormClick = { navigate(AppRoute.IncomingGoodsForm.createRoute()) },
                    onSuppliersClick = { navigate(AppRoute.Suppliers.route) },
                    onPurchaseHistoryClick = { navigate(AppRoute.PurchaseHistory.route) },
                    onStockReportClick = { navigate(AppRoute.StockReport.route) },
                    onSupplierDebtsClick = { navigate(AppRoute.SupplierDebts.route) },
                    onCashSessionHistoryClick = { navigate(AppRoute.CashSessionHistory.route) },
                    onCashReconciliationDetailClick = { navigate(AppRoute.CashReconciliationDetail.createRoute()) },
                    onCashExpensesClick = { navigate(AppRoute.CashExpenses.route) },
                    onReceivablesClick = { navigate(AppRoute.Receivables.route) },
                    onReceivablePaymentsClick = { navigate(AppRoute.ReceivablePayments.route) },
                    onCustomersClick = { navigate(AppRoute.Customers.route) },
                    onOperationalAuditClick = {
                        navigate(AppRoute.OperationalAudit.createRoute("TERMINAL"))
                    },
                    onUserManagementClick = { navigate(AppRoute.UserManagement.route) },
                    onSecurityLogClick = {},
                    onProfileClick = { navigate(AppRoute.AdminProfile.route) },
                    onSettingsClick = { navigate(AppRoute.AdminSettings.route) },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(AppRoute.AdminSettings.route) {
            val sessionUser = sessionManager.readSessionUser()
            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (isOwnerPersona(sessionUser.role)) {
                OwnerSettingsRoute(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    onDashboardClick = {
                        navController.navigateBackofficePage(AppRoute.Dashboard.route, sessionUser.role)
                    },
                    onTransactionsClick = {
                        navController.navigateBackofficePage(AppRoute.BackofficeTransactions.route, sessionUser.role)
                    },
                    onFinanceClick = {
                        navController.navigateBackofficePage(AppRoute.BackofficeFinance.route, sessionUser.role)
                    },
                    onStockClick = {
                        navController.navigateBackofficePage(AppRoute.BackofficeStock.route, sessionUser.role)
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true }
                    },
                    onLogout = {
                        sessionManager.logout()
                        navController.navigate(AppRoute.Login.route) {
                            popUpTo(0)
                            launchSingleTop = true
                        }
                    },
                )
            } else {
                renderAdminSettings(null)
            }
        }

        composable(AppRoute.AdminStoreSettings.route) {
            renderAdminSettings(SettingsPage.STORE)
        }

        composable(AppRoute.AdminDeviceSettings.route) {
            renderAdminSettings(SettingsPage.DEVICE)
        }

        composable(AppRoute.AdminReceiptSettings.route) {
            renderAdminSettings(SettingsPage.RECEIPT)
        }

        composable(AppRoute.OwnerOnboarding.route) {
            OwnerOnboardingRoute(
                appContainer = appContainer,
                onClose = { navController.popBackStack() },
                onOpenReceiptSettings = {
                    navController.navigate(AppRoute.AdminReceiptSettings.route) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(AppRoute.Suppliers.route) {
            AdminSupplierRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer
            )
        }

        composable(
            route = AppRoute.SupplierDetail.route,
            arguments = listOf(
                navArgument(AppRoute.SupplierDetail.SUPPLIER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val supplierId = backStackEntry.arguments
                ?.getString(AppRoute.SupplierDetail.SUPPLIER_ID_ARG)
                .orEmpty()
            AdminSupplierDetailRoute(
                sessionManager = sessionManager,
                navController = navController,
                backStackEntry = backStackEntry,
                appContainer = appContainer,
                supplierId = supplierId
            )
        }

        composable(AppRoute.SupplierForm.route) { backStackEntry ->
            AdminSupplierFormRoute(
                sessionManager = sessionManager,
                navController = navController,
                backStackEntry = backStackEntry,
                appContainer = appContainer,
            )
        }

        composable(AppRoute.PurchaseHistory.route) {
            AdminPurchaseHistoryRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer
            )
        }

        composable(
            route = AppRoute.PurchaseDetail.route,
            arguments = listOf(
                navArgument(AppRoute.PurchaseDetail.PURCHASE_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            if (sessionUser == null) {
                RedirectToLogin(sessionManager, navController)
            } else {
                val purchaseId = backStackEntry.arguments
                    ?.getString(AppRoute.PurchaseDetail.PURCHASE_ID_ARG)
                    .orEmpty()
                OwnerDetailNotaPembelianRoute(
                    purchaseId = purchaseId,
                    purchasingRepository = appContainer.purchasingRepository,
                    onBack = { navController.popBackStack() },
                    onSupplierClick = { supplierId ->
                        navController.navigate(AppRoute.SupplierDetail.createRoute(supplierId)) { launchSingleTop = true }
                    },
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true }
                    },
                    onProductsClick = {
                        navController.navigate(AppRoute.Products.route) { launchSingleTop = true }
                    },
                    onReceivablesClick = {
                        navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true }
                    }
                )
            }
        }

        composable(
            route = AppRoute.StockReport.routePattern,
            arguments = listOf(
                navArgument(AppRoute.StockReport.LOW_STOCK_ARG) {
                    type = NavType.BoolType
                    defaultValue = false
                }
            ),
        ) { backStackEntry ->
            AdminStockReportRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer,
                initialLowStockOnly = backStackEntry.arguments
                    ?.getBoolean(AppRoute.StockReport.LOW_STOCK_ARG, false) == true,
            )
        }

        composable(AppRoute.CashSessionHistory.route) {
            AdminCashSessionHistoryRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer
            )
        }

        composable(
            route = AppRoute.CashReconciliationDetail.route,
            arguments = listOf(
                navArgument(AppRoute.CashReconciliationDetail.SESSION_ID_ARG) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { backStackEntry ->
            AdminCashReconciliationDetailRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer,
                sessionId = backStackEntry.arguments
                    ?.getString(AppRoute.CashReconciliationDetail.SESSION_ID_ARG)
                    .orEmpty()
            )
        }

        composable(AppRoute.CashExpenses.route) {
            AdminCashExpenseHistoryRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer
            )
        }

        composable(AppRoute.ReceivablePayments.route) {
            AdminReceivablePaymentHistoryRoute(
                sessionManager = sessionManager,
                navController = navController,
                appContainer = appContainer
            )
        }

}

@Composable
private fun AdminSupplierRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    val supplierViewModel: SupplierViewModel = viewModel(
        factory = SupplierViewModel.factory(appContainer.purchasingRepository),
    )
    AdminSupplierScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        purchasingRepository = appContainer.purchasingRepository,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onAddProductClick = { navigate(AppRoute.AddProduct.route) },
        onProductCategoriesClick = { navigate(AppRoute.ProductCategories.route) },
        onProductUnitsClick = { navigate(AppRoute.ProductUnits.route) },
        onStockOpnameClick = { navigate(AppRoute.StockOpname.route) },
        onStockOpnameFormClick = { navigate(AppRoute.StockOpnameForm.createRoute()) },
        onIncomingGoodsClick = { navigate(AppRoute.BackofficeTransactions.route) },
        onIncomingGoodsFormClick = { navigate(AppRoute.IncomingGoodsForm.createRoute()) },
        onSuppliersClick = {},
        onPurchaseHistoryClick = { navigate(AppRoute.PurchaseHistory.route) },
        onStockReportClick = { navigate(AppRoute.StockReport.route) },
        onSupplierDebtsClick = { navigate(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navigate(AppRoute.Receivables.route) },
        onCustomersClick = { navigate(AppRoute.Customers.route) },
        onReportsClick = { navigate(AppRoute.Reports.route) },
        onOperationalAuditClick = { navigate(AppRoute.OperationalAudit.route) },
        onAddSupplierClick = { navigate(AppRoute.SupplierForm.route) },
        onEditSupplierClick = { navigate(AppRoute.SupplierForm.route) },
        onSupplierDetailClick = { supplierId -> navigate(AppRoute.SupplierDetail.createRoute(supplierId)) },
        onBackToPrevious = {
            navController.popOrFallbackToDashboard(sessionUser.role)
        },
        onLogout = { logout(sessionManager, navController) },
        viewModel = supplierViewModel,
    )
}

@Composable
private fun AdminSupplierFormRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    backStackEntry: NavBackStackEntry,
    appContainer: AppContainer,
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    val supplierListEntry = remember(backStackEntry) {
        runCatching { navController.getBackStackEntry(AppRoute.Suppliers.route) }
            .getOrElse { backStackEntry }
    }
    val supplierViewModel: SupplierViewModel = viewModel(
        viewModelStoreOwner = supplierListEntry,
        factory = SupplierViewModel.factory(appContainer.purchasingRepository),
    )
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    fun returnFromSupplierForm() {
        if (!navController.popBackStack()) {
            navController.navigateBackofficePage(AppRoute.Suppliers.route, sessionUser.role)
        }
    }

    AdminSupplierFormScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        viewModel = supplierViewModel,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onSuppliersClick = ::returnFromSupplierForm,
        onBackToSuppliers = ::returnFromSupplierForm,
        onLogout = { logout(sessionManager, navController) },
    )
}

@Composable
private fun AdminSupplierDetailRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    backStackEntry: NavBackStackEntry,
    appContainer: AppContainer,
    supplierId: String,
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null || supplierId.isBlank()) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    val supplierListEntry = remember(backStackEntry) {
        runCatching { navController.getBackStackEntry(AppRoute.Suppliers.route) }
            .getOrElse { backStackEntry }
    }
    val supplierViewModel: SupplierViewModel = viewModel(
        viewModelStoreOwner = supplierListEntry,
        factory = SupplierViewModel.factory(appContainer.purchasingRepository),
    )
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    fun returnToSuppliers() {
        if (!navController.popBackStack(AppRoute.Suppliers.route, false)) {
            navController.navigateBackofficePage(AppRoute.Suppliers.route, sessionUser.role)
        }
    }

    AdminSupplierDetailScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        purchasingRepository = appContainer.purchasingRepository,
        supplierId = supplierId,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onSuppliersClick = ::returnToSuppliers,
        onEditSupplierClick = { supplier ->
            supplierViewModel.edit(supplier)
            navigate(AppRoute.SupplierForm.route)
        },
        onLogout = { logout(sessionManager, navController) },
    )
}

@Composable
private fun AdminStockReportRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer,
    initialLowStockOnly: Boolean = false,
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    AdminStockReportScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        inventoryRepository = appContainer.inventoryRepository,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onAddProductClick = { navigate(AppRoute.AddProduct.route) },
        onProductCategoriesClick = { navigate(AppRoute.ProductCategories.route) },
        onProductUnitsClick = { navigate(AppRoute.ProductUnits.route) },
        onStockOpnameClick = { navigate(AppRoute.StockOpname.route) },
        onStockOpnameFormClick = { navigate(AppRoute.StockOpnameForm.createRoute()) },
        onIncomingGoodsClick = { navigate(AppRoute.BackofficeTransactions.route) },
        onIncomingGoodsFormClick = { navigate(AppRoute.IncomingGoodsForm.createRoute()) },
        onSuppliersClick = { navigate(AppRoute.Suppliers.route) },
        onPurchaseHistoryClick = { navigate(AppRoute.PurchaseHistory.route) },
        onStockReportClick = {},
        onSupplierDebtsClick = { navigate(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navigate(AppRoute.Receivables.route) },
        onCustomersClick = { navigate(AppRoute.Customers.route) },
        onReportsClick = { navigate(AppRoute.Reports.route) },
        onOperationalAuditClick = { navigate(AppRoute.OperationalAudit.route) },
        onLogout = { logout(sessionManager, navController) },
        initialLowStockOnly = initialLowStockOnly,
    )
}

@Composable
private fun AdminPurchaseHistoryRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    AdminPurchaseHistoryScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        purchasingRepository = appContainer.purchasingRepository,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onTransactionsClick = { navigate(AppRoute.BackofficeTransactions.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onAddProductClick = { navigate(AppRoute.AddProduct.route) },
        onProductCategoriesClick = { navigate(AppRoute.ProductCategories.route) },
        onProductUnitsClick = { navigate(AppRoute.ProductUnits.route) },
        onStockOpnameClick = { navigate(AppRoute.StockOpname.route) },
        onStockOpnameFormClick = { navigate(AppRoute.StockOpnameForm.createRoute()) },
        onIncomingGoodsClick = { navigate(AppRoute.BackofficeTransactions.route) },
        onIncomingGoodsFormClick = { navigate(AppRoute.IncomingGoodsForm.createRoute()) },
        onSuppliersClick = { navigate(AppRoute.Suppliers.route) },
        onPurchaseHistoryClick = {},
        onStockReportClick = { navigate(AppRoute.StockReport.route) },
        onSupplierDebtsClick = { navigate(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navigate(AppRoute.Receivables.route) },
        onCustomersClick = { navigate(AppRoute.Customers.route) },
        onReportsClick = { navigate(AppRoute.Reports.route) },
        onOperationalAuditClick = { navigate(AppRoute.OperationalAudit.route) },
        onLogout = { logout(sessionManager, navController) },
        onPurchaseDetailClick = { purchaseId ->
            navigate(AppRoute.PurchaseDetail.createRoute(purchaseId))
        },
        onSupplierDetailClick = { supplierId ->
            navigate(AppRoute.SupplierDetail.createRoute(supplierId))
        }
    )
}

@Composable
private fun AdminReceivablePaymentHistoryRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    AdminReceivablePaymentHistoryScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        receivableRepository = appContainer.receivableRepository,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onStockOpnameClick = { navigate(AppRoute.StockOpname.route) },
        onIncomingGoodsClick = { navigate(AppRoute.BackofficeTransactions.route) },
        onSupplierDebtsClick = { navigate(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navigate(AppRoute.Receivables.route) },
        onCustomersClick = { navigate(AppRoute.Customers.route) },
        onReportsClick = { navigate(AppRoute.Reports.route) },
        onOperationalAuditClick = { navigate(AppRoute.OperationalAudit.route) },
        onBack = {
            if (!navController.popBackStack()) {
                navigate(AppRoute.Dashboard.route)
            }
        },
        onLogout = { logout(sessionManager, navController) }
    )
}

@Composable
private fun AdminCashSessionHistoryRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    AdminCashSessionHistoryScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        cashRepository = appContainer.cashReconciliationRepository,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onStockOpnameClick = { navigate(AppRoute.StockOpname.route) },
        onIncomingGoodsClick = { navigate(AppRoute.BackofficeTransactions.route) },
        onSupplierDebtsClick = { navigate(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navigate(AppRoute.Receivables.route) },
        onCustomersClick = { navigate(AppRoute.Customers.route) },
        onReportsClick = { navigate(AppRoute.Reports.route) },
        onOperationalAuditClick = { navigate(AppRoute.OperationalAudit.route) },
        onShowDetail = { navigate(AppRoute.CashReconciliationDetail.createRoute(it)) },
        onLogout = { logout(sessionManager, navController) }
    )
}

@Composable
private fun AdminCashReconciliationDetailRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer,
    sessionId: String
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    AdminCashReconciliationDetailScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        sessionId = sessionId,
        cashRepository = appContainer.cashReconciliationRepository,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onStockOpnameClick = { navigate(AppRoute.StockOpname.route) },
        onIncomingGoodsClick = { navigate(AppRoute.BackofficeTransactions.route) },
        onSupplierDebtsClick = { navigate(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navigate(AppRoute.Receivables.route) },
        onCustomersClick = { navigate(AppRoute.Customers.route) },
        onReportsClick = { navigate(AppRoute.Reports.route) },
        onOperationalAuditClick = { navigate(AppRoute.OperationalAudit.route) },
        onOpenHistory = { navigate(AppRoute.CashSessionHistory.route) },
        onLogout = { logout(sessionManager, navController) }
    )
}

@Composable
private fun AdminCashExpenseHistoryRoute(
    sessionManager: SessionManager,
    navController: NavHostController,
    appContainer: AppContainer
) {
    val sessionUser = sessionManager.readSessionUser()
    if (sessionUser == null) {
        RedirectToLogin(sessionManager, navController)
        return
    }
    fun navigate(route: String) = navController.navigate(route) { launchSingleTop = true }
    AdminCashExpenseHistoryScreen(
        name = sessionUser.name,
        role = sessionUser.role,
        cashRepository = appContainer.cashReconciliationRepository,
        onDashboardClick = { navigate(AppRoute.Dashboard.route) },
        onProductsClick = { navigate(AppRoute.Products.route) },
        onStockOpnameClick = { navigate(AppRoute.StockOpname.route) },
        onIncomingGoodsClick = { navigate(AppRoute.BackofficeTransactions.route) },
        onSupplierDebtsClick = { navigate(AppRoute.SupplierDebts.route) },
        onReceivablesClick = { navigate(AppRoute.Receivables.route) },
        onCustomersClick = { navigate(AppRoute.Customers.route) },
        onReportsClick = { navigate(AppRoute.Reports.route) },
        onOperationalAuditClick = { navigate(AppRoute.OperationalAudit.route) },
        onShowSessionDetail = { navigate(AppRoute.CashReconciliationDetail.createRoute(it)) },
        onLogout = { logout(sessionManager, navController) }
    )
}

@Composable
private fun RedirectToLogin(sessionManager: SessionManager, navController: NavHostController) {
    LaunchedEffect(Unit) {
        logout(sessionManager, navController)
    }
}

private fun logout(sessionManager: SessionManager, navController: NavHostController) {
    sessionManager.logout()
    navController.navigate(AppRoute.Login.route) {
        popUpTo(0)
        launchSingleTop = true
    }
}

private fun String.normalizedRole(): String {
    return trim().lowercase()
}
