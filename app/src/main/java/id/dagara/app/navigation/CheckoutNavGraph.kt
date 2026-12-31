package id.dagara.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.local.database.RoomAtomicLocalWrite
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.checkout.CheckoutViewModel
import id.dagara.app.ui.checkout.TransferAccount
import id.dagara.app.ui.checkout.storeQrisStatus
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.kasir.bayar.BayarRoute
import id.dagara.app.ui.kasir.berhasil.PembayaranBerhasilRoute
import id.dagara.app.ui.kasir.jual.KasirJualRoute
import id.dagara.app.ui.kasir.keranjang.KeranjangRoute
import id.dagara.app.ui.kasir.shell.KasirTujuan
import id.dagara.app.ui.kasir.shell.LocalKasirNavigator
import id.dagara.app.ui.terminal.TerminalGate
import kotlinx.coroutines.flow.filterNotNull

internal fun NavGraphBuilder.checkoutGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {
        composable(AppRoute.CashierPos.route) { backStackEntry ->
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
                val logout: () -> Unit = {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
                val navigator = LocalKasirNavigator.current
                TerminalGate(terminalManager = appContainer.terminalReceiptSequenceManager, onLogout = logout) {
                    val checkoutViewModel = cashierCheckoutViewModel(
                        navController = navController,
                        backStackEntry = backStackEntry,
                        appContainer = appContainer
                    )
                    ConsumePosReorderEffects(
                        appContainer = appContainer,
                        checkoutViewModel = checkoutViewModel
                    )

                    val requestedSearch by appContainer.posReorderBridge.requestedSearch.collectAsState()
                    KasirJualRoute(
                        userName = sessionUser.name,
                        role = sessionUser.role,
                        viewModel = checkoutViewModel,
                        managerApprovalRepository = appContainer.managerApprovalRepository,
                        shopHours = appContainer.shopHours,
                        onCartClick = {
                            navController.navigate(AppRoute.CashierCart.route) {
                                launchSingleTop = true
                            }
                        },
                        onPayClick = {
                            navController.navigate(AppRoute.CashierPayment.route) {
                                launchSingleTop = true
                            }
                        },
                        onLogout = logout,
                        requestedSearch = requestedSearch,
                        onSearchOpened = appContainer.posReorderBridge::consumeSearch,
                        completedSale = { sale ->
                            PembayaranBerhasilRoute(
                                sale = sale,
                                container = appContainer,
                                onNewSale = {
                                    appContainer.salePrinter.onLeft(sale.orderId)
                                    checkoutViewModel.startNewSale()
                                },
                                onOpenReceipt = { receiptId ->
                                    navController.navigate(AppRoute.CashierReceiptDetail.createRoute(receiptId)) { launchSingleTop = true }
                                },
                                onSetUpPrinter = { navigator?.invoke(KasirTujuan.PRINTER) },
                            )
                        },
                    )
                }
            }
        }

        composable(AppRoute.CashierCart.route) { backStackEntry ->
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
                val logout: () -> Unit = {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }

                val checkoutViewModel = cashierCheckoutViewModel(
                    navController = navController,
                    backStackEntry = backStackEntry,
                    appContainer = appContainer
                )
                ConsumePosReorderEffects(
                    appContainer = appContainer,
                    checkoutViewModel = checkoutViewModel
                )

                KeranjangRoute(
                    userName = sessionUser.name,
                    role = sessionUser.role,
                    viewModel = checkoutViewModel,
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    onBack = {
                        navController.popBackStack(AppRoute.CashierPos.route, inclusive = false)
                    },
                    onNavigateToPayment = {
                        navController.navigate(AppRoute.CashierPayment.route) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = logout,
                )
            }
        }

        composable(AppRoute.CashierPayment.route) { backStackEntry ->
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
                val logout: () -> Unit = {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }

                BayarRoute(
                    userName = sessionUser.name,
                    role = sessionUser.role,
                    viewModel = cashierCheckoutViewModel(
                        navController = navController,
                        backStackEntry = backStackEntry,
                        appContainer = appContainer
                    ),
                    managerApprovalRepository = appContainer.managerApprovalRepository,
                    onBack = { navController.popBackStack(AppRoute.CashierPayment.route, inclusive = true) },
                    onToKasir = { navController.popBackStack(AppRoute.CashierPos.route, inclusive = false) },
                    onLogout = logout,
                )
            }
        }

}

@Composable
private fun ConsumePosReorderEffects(
    appContainer: AppContainer,
    checkoutViewModel: CheckoutViewModel
) {
    LaunchedEffect(Unit) {
        appContainer.posReorderBridge.pendingReorder.collect { tx ->
            if (tx != null) {
                appContainer.posReorderBridge.consume()?.let { consumed ->
                    checkoutViewModel.reorderFromTransaction(consumed)
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        appContainer.posReorderBridge.pendingQuotation.collect { quote ->
            if (quote != null) {
                appContainer.posReorderBridge.consumeQuotation()?.let { consumed ->
                    checkoutViewModel.reorderFromQuotation(consumed)
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        appContainer.posReorderBridge.pendingCustomer.filterNotNull().collect { customer ->
            appContainer.posReorderBridge.consumeCustomer()
            checkoutViewModel.useCustomer(customer)
        }
    }
    LaunchedEffect(Unit) {
        appContainer.posReorderBridge.uncertainOrdersRequested.collect { requested ->
            if (requested && appContainer.posReorderBridge.consumeUncertainOrdersRequest()) {
                checkoutViewModel.openUncertainOrders()
            }
        }
    }
}

@Composable
private fun cashierCheckoutViewModel(
    navController: NavHostController,
    backStackEntry: NavBackStackEntry,
    appContainer: AppContainer
): CheckoutViewModel {
    val cashierOwner = remember(backStackEntry) {
        if (backStackEntry.destination.route == AppRoute.CashierPos.route) {
            backStackEntry
        } else {
            runCatching { navController.getBackStackEntry(AppRoute.CashierPos.route) }
                .getOrElse { backStackEntry }
        }
    }

    val checkoutViewModel: CheckoutViewModel = viewModel(
        viewModelStoreOwner = cashierOwner,
        factory = CheckoutViewModel.factory(
            checkoutRepository = appContainer.checkoutRepository,
            inventoryRepository = appContainer.inventoryRepository,
            customerRepository = appContainer.customerRepository,
            cashReconciliationRepository = appContainer.cashReconciliationRepository,
            cashSessionLocalDataSource = appContainer.cashSessionLocalDataSource,
            localCheckoutLookupService = appContainer.localCheckoutLookupService,
            localCheckoutService = appContainer.localCheckoutService,
            offlineStatusRepository = appContainer.offlineStatusRepository,
            offlineSyncScheduler = appContainer.offlineSyncScheduler,
            localAppSettingsDataSource = appContainer.localAppSettingsDataSource,
            storeSettingsRepository = appContainer.storeSettingsRepository,
            quotationRepository = appContainer.quotationRepository,
            actorRole = appContainer.sessionManager.readSessionUser()?.role.orEmpty(),
            pendingSubmissionStore = appContainer.pendingSubmissionStore,
            checkoutDraftStore = appContainer.checkoutDraftStore,
            productLocalDataSource = appContainer.productLocalDataSource,
            customerLocalDataSource = appContainer.customerLocalDataSource,
            localCashSessionService = appContainer.localCashSessionService,
            cashierUserId = appContainer.sessionManager.readSessionUser()?.userId
                ?: appContainer.sessionManager.readSessionUser()?.name,
            cashierNameFallback = appContainer.sessionManager.readSessionUser()?.name,
            sessionManager = appContainer.sessionManager,
            terminalReceiptSequenceManager = appContainer.terminalReceiptSequenceManager,
            posCatalog = appContainer.posCatalogRepository,
            customerCreditReader = appContainer.customerCreditReader,
            atomicLocalWrite = remember(appContainer) { RoomAtomicLocalWrite(appContainer.localDatabase) },
            businessZone = appContainer::businessZone,
            onSaleCompleted = { sale, isActive ->
                appContainer.salePrinter.onSold(sale, isActive)
                if (!sale.isOffline) appContainer.shiftCopyRefresher.refresh()
            },
            sendNewCustomer = appContainer.newCustomerSender::send,
            sendShiftOpening = appContainer.shiftSender::sendOpening,
        )
    )
    val receiptIdentity = LocalReceiptIdentity.current
    val storeQris = receiptIdentity.storeQrisStatus()
    val accounts = remember(receiptIdentity.bankAccounts) {
        receiptIdentity.bankAccounts.map { TransferAccount(it.id, it.bankName, it.accountNumber, it.accountHolder) }
    }
    LaunchedEffect(checkoutViewModel, storeQris) { checkoutViewModel.onStoreQrisChanged(storeQris) }
    LaunchedEffect(checkoutViewModel, accounts) { checkoutViewModel.onTransferAccountsChanged(accounts) }
    return checkoutViewModel
}
