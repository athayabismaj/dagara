package id.dagara.app.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.session.SessionManager
import id.dagara.app.ui.kategorisatuan.KategoriSatuanRoute

internal fun NavGraphBuilder.inventoryGraph(navController: NavHostController, sessionManager: SessionManager, appContainer: AppContainer) {
        composable(
            route = AppRoute.KategoriSatuan.routePattern,
            arguments = listOf(
                navArgument(AppRoute.KategoriSatuan.TAB_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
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
                KategoriSatuanRoute(
                    inventoryRepository = appContainer.inventoryRepository,
                    name = sessionUser.name,
                    role = sessionUser.role,
                    tabArg = backStackEntry.arguments?.getString(AppRoute.KategoriSatuan.TAB_ARG),
                    onBack = {
                        if (!navController.popBackStack()) {
                            navController.navigateBackofficePage(AppRoute.BackofficeStock.route, sessionUser.role)
                        }
                    },
                    onProfileClick = {
                        navController.navigate(AppRoute.AdminProfile.route) {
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
}
