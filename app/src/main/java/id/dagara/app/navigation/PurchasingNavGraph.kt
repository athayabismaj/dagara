package id.dagara.app.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.hutang.HutangBayarRoute
import id.dagara.app.ui.hutang.HutangDetailRoute
import id.dagara.app.ui.hutang.HutangRoute
import id.dagara.app.ui.hutang.HutangTab
import id.dagara.app.ui.incominggoods.AdminIncomingGoodsFormScreen
import id.dagara.app.ui.incominggoods.IncomingGoodsViewModel
import id.dagara.app.ui.payables.AdminOpeningSupplierDebtScreen
import id.dagara.app.ui.payables.AdminAdjustmentSupplierDebtScreen
import id.dagara.app.ui.payables.SupplierDebtViewModel

private const val HUTANG_PAYMENT_FEEDBACK_KEY = "hutang_payment_feedback"
internal fun NavGraphBuilder.purchasingGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {

        composable(
            route = AppRoute.IncomingGoodsForm.route,
            arguments = listOf(
                navArgument(AppRoute.IncomingGoodsForm.PRODUCT_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val productId = backStackEntry.arguments
                ?.getString(AppRoute.IncomingGoodsForm.PRODUCT_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                val incomingFormViewModel: IncomingGoodsViewModel = viewModel(
                    factory = IncomingGoodsViewModel.factory(
                        inventoryRepository = appContainer.inventoryRepository,
                        purchasingRepository = appContainer.purchasingRepository,
                        documentNumberGenerator = appContainer.documentNumberGenerator,
                        initialProductId = productId,
                        autoSelectFirst = true,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )
                AdminIncomingGoodsFormScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    inventoryRepository = appContainer.inventoryRepository,
                    purchasingRepository = appContainer.purchasingRepository,
                    documentNumberGenerator = appContainer.documentNumberGenerator,
                    productId = productId,
                    viewModel = incomingFormViewModel,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductsClick = {
                        navController.navigate(AppRoute.Products.route) {
                            launchSingleTop = true
                        }
                    },
                    onAddProductClick = {
                        navController.navigate(AppRoute.AddProduct.route) {
                            launchSingleTop = true
                        }
                    },
                    onProductCategoriesClick = {
                        navController.navigate(AppRoute.KategoriSatuan.kategoriRoute) {
                            launchSingleTop = true
                        }
                    },
                    onProductUnitsClick = {
                        navController.navigate(AppRoute.KategoriSatuan.satuanRoute) {
                            launchSingleTop = true
                        }
                    },
                    onCashReconciliationClick = {
                        navController.navigate(AppRoute.CashReconciliation.route) {
                            launchSingleTop = true
                        }
                    },
                    onSalesTransactionsClick = {
                        navController.navigate(AppRoute.SalesTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onReportsClick = {
                        navController.navigate(AppRoute.Reports.route) {
                            launchSingleTop = true
                        }
                    },
                    onPriceManagementClick = {
                        navController.navigate(AppRoute.PriceManagement.route) {
                            launchSingleTop = true
                        }
                    },                                    onStockOpnameClick = {
                        navController.navigate(AppRoute.StockOpname.route) {
                            launchSingleTop = true
                        }
                    },
                    onStockOpnameFormClick = {
                        navController.navigate(AppRoute.StockOpnameForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsClick = {
                        if (!navController.popBackStack(AppRoute.BackofficeTransactions.route, false)) {
                            navController.navigate(AppRoute.BackofficeTransactions.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onIncomingGoodsFormClick = {},
                    onSupplierDebtsClick = {
                        navController.navigate(AppRoute.SupplierDebts.route) {
                            launchSingleTop = true
                        }
                    },
                    onReceivablesClick = {
                        navController.navigate(AppRoute.Receivables.route) {
                            launchSingleTop = true
                        }
                    },
                    onCustomersClick = {
                        navController.navigate(AppRoute.Customers.route) {
                            launchSingleTop = true
                        }
                    },
                    onOperationalAuditClick = {
                        navController.navigate(AppRoute.OperationalAudit.route) {
                            launchSingleTop = true
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.AdminProfile.route) {
                            launchSingleTop = true
                        }
                    },
                    onSettingsClick = {
                        navController.navigate(AppRoute.AdminSettings.route) {
                            launchSingleTop = true
                        }
                    },
                    onAddSupplierClick = {
                        navController.navigate(AppRoute.SupplierForm.route) {
                            launchSingleTop = true
                        }
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.BackofficeTransactions.route) {
                                launchSingleTop = true
                            }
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

        composable(
            route = AppRoute.SupplierDebts.routePattern,
            arguments = listOf(
                navArgument(AppRoute.SupplierDebts.TAB_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.SupplierDebts.route, sessionUser)) {
                LaunchedEffect(sessionUser.userId) {
                    navController.navigate(resolveLandingRoute(sessionUser)) {
                        popUpTo(AppRoute.SupplierDebts.routePattern) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                val tabArg = backStackEntry.arguments?.getString(AppRoute.SupplierDebts.TAB_ARG)
                HutangRoute(
                    sessionUser = sessionUser,
                    purchasingRepository = appContainer.purchasingRepository,
                    reportsRepository = appContainer.reportsRepository,
                    userRepository = appContainer.userRepository,
                    initialTab = HutangTab.fromKey(tabArg),
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onSupplierDetailClick = { supplierId ->
                        navController.navigate(AppRoute.SupplierDebtDetail.createRoute(supplierId)) {
                            launchSingleTop = true
                        }
                    },
                    onRecordBillClick = {
                        navController.navigate(AppRoute.OpeningSupplierDebtForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onAdjustmentClick = {
                        navController.navigate(AppRoute.AdjustmentSupplierDebtForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        }

        composable(
            route = AppRoute.SupplierDebtDetail.route,
            arguments = listOf(
                navArgument(AppRoute.SupplierDebtDetail.SUPPLIER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val supplierId = backStackEntry.arguments
                ?.getString(AppRoute.SupplierDebtDetail.SUPPLIER_ID_ARG)

            if (sessionUser == null || supplierId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.SupplierDebtDetail.route, sessionUser)) {
                LaunchedEffect(sessionUser.userId) {
                    navController.navigate(resolveLandingRoute(sessionUser)) {
                        popUpTo(AppRoute.SupplierDebtDetail.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                val pendingFeedback by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(HUTANG_PAYMENT_FEEDBACK_KEY, null)
                    .collectAsState()
                HutangDetailRoute(
                    sessionUser = sessionUser,
                    supplierId = supplierId,
                    purchasingRepository = appContainer.purchasingRepository,
                    pendingFeedback = pendingFeedback,
                    onConsumeFeedback = {
                        backStackEntry.savedStateHandle[HUTANG_PAYMENT_FEEDBACK_KEY] = null
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.SupplierDebts.tagihanRoute) { launchSingleTop = true }
                        }
                    },
                    onPayAllClick = { sid ->
                        navController.navigate(AppRoute.SupplierDebtPaymentForm.createRoute(sid)) {
                            launchSingleTop = true
                        }
                    },
                    onPaySingleNoteClick = { sid, pid ->
                        navController.navigate(AppRoute.SupplierDebtPaymentForm.createRoute(sid, pid)) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        }

        composable(
            route = AppRoute.SupplierDebtPaymentForm.route,
            arguments = listOf(
                navArgument(AppRoute.SupplierDebtPaymentForm.SUPPLIER_ID_ARG) {
                    type = NavType.StringType
                },
                navArgument(AppRoute.SupplierDebtPaymentForm.PAYABLE_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val supplierId = backStackEntry.arguments
                ?.getString(AppRoute.SupplierDebtPaymentForm.SUPPLIER_ID_ARG)
            val payableId = backStackEntry.arguments
                ?.getString(AppRoute.SupplierDebtPaymentForm.PAYABLE_ID_ARG)

            if (sessionUser == null || supplierId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.SupplierDebtPaymentForm.route, sessionUser)) {
                LaunchedEffect(sessionUser.userId) {
                    navController.navigate(resolveLandingRoute(sessionUser)) {
                        popUpTo(AppRoute.SupplierDebtPaymentForm.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                HutangBayarRoute(
                    supplierId = supplierId,
                    initialPayableId = payableId,
                    purchasingRepository = appContainer.purchasingRepository,
                    offlineStatusRepository = appContainer.offlineStatusRepository,
                    pendingSubmissionStore = appContainer.pendingSubmissionStore,
                    onBack = { navController.popBackStack() },
                    onPaymentSuccess = { feedback ->
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set(HUTANG_PAYMENT_FEEDBACK_KEY, feedback)
                        navController.popBackStack()
                    },
                )
            }
        }

        composable(
            route = AppRoute.OpeningSupplierDebtForm.route,
            arguments = listOf(
                navArgument(AppRoute.OpeningSupplierDebtForm.SUPPLIER_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val supplierId = backStackEntry.arguments
                ?.getString(AppRoute.OpeningSupplierDebtForm.SUPPLIER_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.OpeningSupplierDebtForm.route, sessionUser)) {
                LaunchedEffect(sessionUser.userId) {
                    navController.navigate(resolveLandingRoute(sessionUser)) {
                        popUpTo(AppRoute.OpeningSupplierDebtForm.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                val viewModel: SupplierDebtViewModel = viewModel(
                    factory = SupplierDebtViewModel.factory(
                        purchasingRepository = appContainer.purchasingRepository,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )

                AdminOpeningSupplierDebtScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    supplierId = supplierId,
                    viewModel = viewModel,
                    purchasingRepository = appContainer.purchasingRepository,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onAddSupplierClick = { navController.navigate(AppRoute.SupplierForm.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onProfileClick = { navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true } },
                    onSettingsClick = { navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true } },
                    onBackToSupplierDebts = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true }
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

        composable(
            route = AppRoute.AdjustmentSupplierDebtForm.route,
            arguments = listOf(
                navArgument(AppRoute.AdjustmentSupplierDebtForm.SUPPLIER_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val supplierId = backStackEntry.arguments
                ?.getString(AppRoute.AdjustmentSupplierDebtForm.SUPPLIER_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.AdjustmentSupplierDebtForm.route, sessionUser)) {
                LaunchedEffect(sessionUser.userId) {
                    navController.navigate(resolveLandingRoute(sessionUser)) {
                        popUpTo(AppRoute.AdjustmentSupplierDebtForm.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                val viewModel: SupplierDebtViewModel = viewModel(
                    factory = SupplierDebtViewModel.factory(
                        purchasingRepository = appContainer.purchasingRepository,
                        pendingSubmissionStore = appContainer.pendingSubmissionStore
                    )
                )

                AdminAdjustmentSupplierDebtScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    supplierId = supplierId,
                    viewModel = viewModel,
                    purchasingRepository = appContainer.purchasingRepository,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onAddSupplierClick = { navController.navigate(AppRoute.SupplierForm.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onProfileClick = { navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true } },
                    onSettingsClick = { navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true } },
                    onBackToSupplierDebts = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true }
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
    }
