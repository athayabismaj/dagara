package id.dagara.app.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.users.OwnerAddUserScreen
import id.dagara.app.ui.users.OwnerEditUserScreen
import id.dagara.app.ui.users.OwnerUserDetailRouteScreen
import id.dagara.app.ui.users.OwnerUserManagementScreen
internal fun NavGraphBuilder.userGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {
        composable(AppRoute.UserManagement.route) {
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
                OwnerUserManagementScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    userRepository = appContainer.userRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            popUpTo(AppRoute.Dashboard.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onBackClick = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.BackofficeMore.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onAddUserClick = {
                        navController.navigate(AppRoute.AddUser.route) {
                            launchSingleTop = true
                        }
                    },
                    onUserDetailClick = { userId ->
                        navController.navigate(AppRoute.UserDetail.createRoute(userId)) {
                            launchSingleTop = true
                        }
                    },
                    onEditUserClick = { userId ->
                        navController.navigate(AppRoute.EditUser.createRoute(userId)) {
                            launchSingleTop = true
                        }
                    },
                    onReportsClick = { navController.navigateOwnerModule(AppRoute.Reports.route) },
                    onSyncCenterClick = { navController.navigateOwnerModule(AppRoute.SyncCenter.route) },
                    onStockReportClick = { navController.navigateOwnerModule(AppRoute.StockReport.route) },
                    onReceivablesClick = { navController.navigateOwnerModule(AppRoute.Receivables.route) },
                    onSupplierDebtsClick = { navController.navigateOwnerModule(AppRoute.SupplierDebts.route) },
                    onCashReconciliationClick = { navController.navigateOwnerModule(AppRoute.CashReconciliation.route) },
                    onOperationalAuditClick = { navController.navigateOwnerModule(AppRoute.OperationalAudit.route) },
                    onSettingsClick = { navController.navigateOwnerModule(AppRoute.AdminSettings.route) },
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
            route = AppRoute.UserDetail.route,
            arguments = listOf(
                navArgument(AppRoute.UserDetail.USER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val userId = backStackEntry.arguments?.getString(AppRoute.UserDetail.USER_ID_ARG)

            if (sessionUser == null || userId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                OwnerUserDetailRouteScreen(
                    userId = userId,
                    userRepository = appContainer.userRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            popUpTo(AppRoute.Dashboard.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onBackToUsers = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.UserManagement.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onEditUserClick = { targetUserId ->
                        navController.navigate(AppRoute.EditUser.createRoute(targetUserId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable(
            route = AppRoute.EditUser.route,
            arguments = listOf(
                navArgument(AppRoute.EditUser.USER_ID_ARG) {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val sessionUser = sessionManager.readSessionUser()
            val userId = backStackEntry.arguments?.getString(AppRoute.EditUser.USER_ID_ARG)

            if (sessionUser == null || userId.isNullOrBlank()) {
                LaunchedEffect(Unit) {
                    sessionManager.logout()
                    navController.navigate(AppRoute.Login.route) {
                        popUpTo(0)
                        launchSingleTop = true
                    }
                }
            } else {
                OwnerEditUserScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    userId = userId,
                    userRepository = appContainer.userRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            popUpTo(AppRoute.Dashboard.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onUserManagementClick = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.UserManagement.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onSecurityLogClick = {},
                    onReportsClick = { navController.navigateOwnerModule(AppRoute.Reports.route) },
                    onSyncCenterClick = { navController.navigateOwnerModule(AppRoute.SyncCenter.route) },
                    onStockReportClick = { navController.navigateOwnerModule(AppRoute.StockReport.route) },
                    onReceivablesClick = { navController.navigateOwnerModule(AppRoute.Receivables.route) },
                    onSupplierDebtsClick = { navController.navigateOwnerModule(AppRoute.SupplierDebts.route) },
                    onCashReconciliationClick = { navController.navigateOwnerModule(AppRoute.CashReconciliation.route) },
                    onOperationalAuditClick = { navController.navigateOwnerModule(AppRoute.OperationalAudit.route) },
                    onSettingsClick = { navController.navigateOwnerModule(AppRoute.AdminSettings.route) },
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


        composable(AppRoute.AddUser.route) {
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
                OwnerAddUserScreen(
                    name = sessionUser.name,
                    role = sessionUser.role,
                    userRepository = appContainer.userRepository,
                    onDashboardClick = {
                        navController.navigate(AppRoute.Dashboard.route) {
                            popUpTo(AppRoute.Dashboard.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onUserManagementClick = {
                        if (!navController.popBackStack()) {
                            navController.navigate(AppRoute.UserManagement.route) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onSecurityLogClick = {},
                    onReportsClick = { navController.navigateOwnerModule(AppRoute.Reports.route) },
                    onSyncCenterClick = { navController.navigateOwnerModule(AppRoute.SyncCenter.route) },
                    onStockReportClick = { navController.navigateOwnerModule(AppRoute.StockReport.route) },
                    onReceivablesClick = { navController.navigateOwnerModule(AppRoute.Receivables.route) },
                    onSupplierDebtsClick = { navController.navigateOwnerModule(AppRoute.SupplierDebts.route) },
                    onCashReconciliationClick = { navController.navigateOwnerModule(AppRoute.CashReconciliation.route) },
                    onOperationalAuditClick = { navController.navigateOwnerModule(AppRoute.OperationalAudit.route) },
                    onSettingsClick = { navController.navigateOwnerModule(AppRoute.AdminSettings.route) },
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

private fun NavHostController.navigateOwnerModule(route: String) {
    navigate(route) {
        launchSingleTop = true
    }
}
