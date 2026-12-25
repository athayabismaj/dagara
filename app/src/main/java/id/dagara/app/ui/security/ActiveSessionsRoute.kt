package id.dagara.app.ui.security

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.ui.settings.pages.Frame
import id.dagara.app.ui.settings.pages.SettingsPageHost
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun ActiveSessionsRoute(host: SettingsPageHost) {
    val viewModel: ActiveSessionsViewModel = viewModel(
        factory = remember(host.container) { ActiveSessionsViewModel.factory(host.container.authRepository) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = rememberDagaraColors()
    host.Frame("Sesi login aktif", colors, state.actionMessage, viewModel::clearMessages) {
        ActiveSessionsContent(
            state = state,
            timezone = host.user.tenantTimezone,
            colors = colors,
            onRefresh = viewModel::loadSessions,
            onRevokeSession = viewModel::revokeSession,
        )
    }
}
