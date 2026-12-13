package com.tbterminal.app.ui.security

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.repository.AuthRepository

@Composable
fun ActiveSessionsRoute(
    authRepository: AuthRepository,
    onBack: () -> Unit,
    onLoggedOutAll: () -> Unit,
    viewModel: ActiveSessionsViewModel = viewModel(
        factory = ActiveSessionsViewModel.factory(authRepository),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel.events, onLoggedOutAll) {
        viewModel.events.collect { event ->
            when (event) {
                ActiveSessionsEvent.LoggedOutAll -> onLoggedOutAll()
            }
        }
    }

    ActiveSessionsScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::loadSessions,
        onRevokeSession = viewModel::revokeSession,
        onLogoutAll = viewModel::logoutAllDevices,
    )
}
