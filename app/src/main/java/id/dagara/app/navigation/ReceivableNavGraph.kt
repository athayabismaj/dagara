package id.dagara.app.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.businessToday
import id.dagara.app.data.di.cashierShiftReader
import id.dagara.app.data.di.onServerCashMoved
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.customers.AdminCustomerDetailScreen
import id.dagara.app.ui.customers.AdminCustomerFormScreen
import id.dagara.app.ui.customers.AdminCustomerListScreen
import id.dagara.app.ui.dashboard.isOwnerPersona
import id.dagara.app.ui.piutang.PiutangBayarRoute
import id.dagara.app.ui.piutang.PiutangDetailRoute
import id.dagara.app.ui.piutang.PiutangRoute
import id.dagara.app.ui.piutang.PiutangTab
import id.dagara.app.ui.receivables.AdminOpeningReceivableScreen
import id.dagara.app.ui.receivables.AdminAdjustmentReceivableScreen
import id.dagara.app.ui.receivables.ReceivableViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

private const val PIUTANG_PAYMENT_FEEDBACK_KEY = "piutang_payment_feedback"

internal fun NavGraphBuilder.receivableGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {
        composable(
            route = AppRoute.Receivables.routePattern,
            arguments = listOf(
                navArgument(AppRoute.Receivables.TAB_ARG) {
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
            } else {
                val tabArg = backStackEntry.arguments?.getString(AppRoute.Receivables.TAB_ARG)
                val pendingFeedback by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(PIUTANG_PAYMENT_FEEDBACK_KEY, null)
                    .collectAsState()
                PiutangRoute(
                    sessionUser = sessionUser,
                    receivableRepository = appContainer.receivableRepository,
                    reportsRepository = appContainer.reportsRepository,
                    userRepository = appContainer.userRepository,
                    initialTab = PiutangTab.fromKey(tabArg),
                    today = appContainer::businessToday,
                    proofPrinter = appContainer.paymentProofPrinter,
                    pendingSubmissionStore = appContainer.pendingSubmissionStore,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    pendingFeedback = pendingFeedback,
                    onConsumeFeedback = {
                        backStackEntry.savedStateHandle[PIUTANG_PAYMENT_FEEDBACK_KEY] = null
                    },
                    onOpenPayment = { partyId ->
                        navController.navigate(AppRoute.ReceivablePaymentForm.createRoute(partyId)) {
                            launchSingleTop = true
                        }
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onCustomerDetailClick = { customerId ->
                        navController.navigate(AppRoute.ReceivableCustomerDetail.createRoute(customerId)) {
                            launchSingleTop = true
                        }
                    },
                    onAddAdjustmentClick = {
                        navController.navigate(AppRoute.AdjustmentReceivableForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onAddOpeningBalanceClick = {
                        navController.navigate(AppRoute.OpeningReceivableForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            launchSingleTop = true
                        }
                    },
                    onCustomersClick = {
                        navController.navigate(AppRoute.Customers.route) {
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

        composable(
            route = AppRoute.ReceivableCustomerDetail.route,
            arguments = listOf(
                navArgument(AppRoute.ReceivableCustomerDetail.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.ReceivableCustomerDetail.CUSTOMER_ID_ARG)

            if (sessionUser == null || customerId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                val pendingFeedback by backStackEntry.savedStateHandle
                    .getStateFlow<String?>(PIUTANG_PAYMENT_FEEDBACK_KEY, null)
                    .collectAsState()
                PiutangDetailRoute(
                    sessionUser = sessionUser,
                    customerId = customerId,
                    receivableRepository = appContainer.receivableRepository,
                    customerRepository = appContainer.customerRepository,
                    offlineStatusRepository = appContainer.offlineStatusRepository,
                    today = appContainer::businessToday,
                    proofPrinter = appContainer.paymentProofPrinter,
                    pendingSubmissionStore = appContainer.pendingSubmissionStore,
                    cashReconciliationRepository = appContainer.cashReconciliationRepository,
                    pendingFeedback = pendingFeedback,
                    onConsumeFeedback = {
                        backStackEntry.savedStateHandle[PIUTANG_PAYMENT_FEEDBACK_KEY] = null
                    },
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Receivables.tagihanRoute) { launchSingleTop = true }
                        }
                    },
                    onPayAllClick = { cid ->
                        navController.navigate(AppRoute.ReceivablePaymentForm.createRoute(cid)) {
                            launchSingleTop = true
                        }
                    },
                    onPaySingleNoteClick = { cid, rid ->
                        navController.navigate(AppRoute.ReceivablePaymentForm.createRoute(cid, rid)) {
                            launchSingleTop = true
                        }
                    },
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.tagihanRoute) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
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
            route = AppRoute.ReceivablePaymentForm.route,
            arguments = listOf(
                navArgument(AppRoute.ReceivablePaymentForm.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                },
                navArgument(AppRoute.ReceivablePaymentForm.RECEIVABLE_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.ReceivablePaymentForm.CUSTOMER_ID_ARG)
            val receivableId = backStackEntry.arguments
                ?.getString(AppRoute.ReceivablePaymentForm.RECEIVABLE_ID_ARG)

            if (sessionUser == null || customerId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.ReceivablePaymentForm.route, sessionUser)) {
                LaunchedEffect(sessionUser.userId) {
                    navController.popBackStack()
                }
            } else {
                PiutangBayarRoute(
                    sessionUser = sessionUser,
                    customerId = customerId,
                    initialReceivableId = receivableId,
                    receivableRepository = appContainer.receivableRepository,
                    customerRepository = appContainer.customerRepository,
                    offlineStatusRepository = appContainer.offlineStatusRepository,
                    today = appContainer::businessToday,
                    proofPrinter = appContainer.paymentProofPrinter,
                    pendingSubmissionStore = appContainer.pendingSubmissionStore,
                    onBack = { navController.popBackStack() },
                    onPaymentSuccess = { feedback ->
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set(PIUTANG_PAYMENT_FEEDBACK_KEY, feedback)
                        navController.popBackStack()
                    },
                    onCashReceived = appContainer::onServerCashMoved,
                    readShift = { appContainer.cashierShiftReader(sessionUser).read() },
                    // Ditumpuk, supaya kembali dari Kas shift membuka isian yang sama.
                    onOpenShift = { navController.navigate(AppRoute.CashierCashSession.route) { launchSingleTop = true } },
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.tagihanRoute) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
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
            route = AppRoute.OpeningReceivableForm.route,
            arguments = listOf(
                navArgument(AppRoute.OpeningReceivableForm.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.OpeningReceivableForm.CUSTOMER_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.OpeningReceivableForm.route, sessionUser)) {
                LaunchedEffect(sessionUser.role) {
                    navController.navigate(AppRoute.Receivables.route) {
                        popUpTo(AppRoute.OpeningReceivableForm.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                val viewModel: ReceivableViewModel = viewModel(
                    factory = ReceivableViewModel.factory(
                        appContainer.receivableRepository,
                        appContainer.customerRepository,
                        sessionUser.role
                    )
                )

                AdminOpeningReceivableScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    viewModel = viewModel,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onAddCustomerClick = { navController.navigate(AppRoute.AddCustomer.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onProfileClick = { navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true } },
                    onSettingsClick = { navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true } },
                    onBackToReceivables = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true }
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
            route = AppRoute.AdjustmentReceivableForm.route,
            arguments = listOf(
                navArgument(AppRoute.AdjustmentReceivableForm.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.AdjustmentReceivableForm.CUSTOMER_ID_ARG)

            if (sessionUser == null) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!AppRouteAccessPolicy.isAllowed(AppRoute.AdjustmentReceivableForm.route, sessionUser)) {
                LaunchedEffect(sessionUser.role) {
                    navController.navigate(AppRoute.Receivables.route) {
                        popUpTo(AppRoute.AdjustmentReceivableForm.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                val viewModel: ReceivableViewModel = viewModel(
                    factory = ReceivableViewModel.factory(
                        appContainer.receivableRepository,
                        appContainer.customerRepository,
                        sessionUser.role
                    )
                )

                AdminAdjustmentReceivableScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    viewModel = viewModel,
                    customerRepository = appContainer.customerRepository,
                    onDashboardClick = { navController.navigate(AppRoute.Dashboard.route) { launchSingleTop = true } },
                    onProductsClick = { navController.navigate(AppRoute.Products.route) { launchSingleTop = true } },
                    onStockOpnameClick = { navController.navigate(AppRoute.StockOpname.route) { launchSingleTop = true } },
                    onIncomingGoodsClick = { navController.navigate(AppRoute.BackofficeTransactions.route) { launchSingleTop = true } },
                    onSupplierDebtsClick = { navController.navigate(AppRoute.SupplierDebts.route) { launchSingleTop = true } },
                    onReceivablesClick = { navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true } },
                    onCustomersClick = { navController.navigate(AppRoute.Customers.route) { launchSingleTop = true } },
                    onAddCustomerClick = { navController.navigate(AppRoute.AddCustomer.route) { launchSingleTop = true } },
                    onReportsClick = { navController.navigate(AppRoute.Reports.route) { launchSingleTop = true } },
                    onOperationalAuditClick = { navController.navigate(AppRoute.OperationalAudit.route) { launchSingleTop = true } },
                    onProfileClick = { navController.navigate(AppRoute.AdminProfile.route) { launchSingleTop = true } },
                    onSettingsClick = { navController.navigate(AppRoute.AdminSettings.route) { launchSingleTop = true } },
                    onBackToReceivables = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Receivables.route) { launchSingleTop = true }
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

        composable(AppRoute.Customers.route) {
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
                KasirPelangganPage(navController, sessionManager, appContainer, sessionUser)
            } else {
                AdminCustomerListScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerRepository = appContainer.customerRepository,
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
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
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
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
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
                    onCustomersClick = {},
                    onAddCustomerClick = {
                        navController.navigate(AppRoute.AddCustomer.route) {
                            launchSingleTop = true
                        }
                    },
                    onEditCustomerClick = { customerId ->
                        navController.navigate(AppRoute.EditCustomer.createRoute(customerId)) {
                            launchSingleTop = true
                        }
                    },
                    onCustomerDetailClick = { customerId ->
                        navController.navigate(AppRoute.CustomerDetail.createRoute(customerId)) {
                            launchSingleTop = true
                        }
                    },
                    onBackToPrevious = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.Dashboard.route) {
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

        composable(AppRoute.AddCustomer.route) {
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
                // Kasir menambah dan melihat rincian dari halaman Pelanggan.
                LaunchedEffect(Unit) {
                    navController.navigate(AppRoute.Customers.route) {
                        popUpTo(AppRoute.AddCustomer.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                AdminCustomerFormScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = null,
                    customerRepository = appContainer.customerRepository,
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
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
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
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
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
                    },                                    onBackToCustomers = {
                        navController.navigate(AppRoute.Customers.route) {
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

        composable(
            route = AppRoute.EditCustomer.route,
            arguments = listOf(
                navArgument(AppRoute.EditCustomer.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.EditCustomer.CUSTOMER_ID_ARG)

            if (sessionUser == null || customerId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                AdminCustomerFormScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    customerRepository = appContainer.customerRepository,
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
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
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
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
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
                    },                                    onBackToCustomers = {
                        navController.navigate(AppRoute.Customers.route) {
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

        composable(
            route = AppRoute.CustomerDetail.route,
            arguments = listOf(
                navArgument(AppRoute.CustomerDetail.CUSTOMER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val customerId = backStackEntry.arguments
                ?.getString(AppRoute.CustomerDetail.CUSTOMER_ID_ARG)

            if (sessionUser == null || customerId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else if (!isOwnerPersona(sessionUser.role)) {
                // Kasir menambah dan melihat rincian dari halaman Pelanggan.
                LaunchedEffect(Unit) {
                    navController.navigate(AppRoute.Customers.route) {
                        popUpTo(AppRoute.CustomerDetail.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            } else {
                AdminCustomerDetailScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    customerId = customerId,
                    customerRepository = appContainer.customerRepository,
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
                        val isCashier = sessionUser.role.trim().equals("kasir", ignoreCase = true)
                        val target = if (isCashier) AppRoute.CashierCashSession.route else AppRoute.CashReconciliation.route
                        navController.navigate(target) {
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
                        navController.navigate(AppRoute.BackofficeTransactions.route) {
                            launchSingleTop = true
                        }
                    },
                    onIncomingGoodsFormClick = {
                        navController.navigate(AppRoute.IncomingGoodsForm.createRoute()) {
                            launchSingleTop = true
                        }
                    },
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
                    },                                    onEditCustomerClick = { targetCustomerId ->
                        navController.navigate(AppRoute.EditCustomer.createRoute(targetCustomerId)) {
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

}
