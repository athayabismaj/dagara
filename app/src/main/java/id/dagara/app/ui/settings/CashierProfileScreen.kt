package id.dagara.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.AuthRepository

@Composable
fun CashierProfileScreen(
    userName: String,
    role: String,
    authRepository: AuthRepository,
    onDashboardClick: () -> Unit = {},
    onPosClick: () -> Unit = {},
    onCashSessionClick: () -> Unit = {},
    onTransactionHistoryClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onLogout: () -> Unit,
    profileViewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.factory(authRepository))
) {
    val uiState = profileViewModel.uiState.collectAsStateWithLifecycle().value
    val handleBack: () -> Unit = {
        if (onBack != null) {
            onBack()
        } else {
            onDashboardClick()
        }
    }

    SharedProfileScreen(
        uiState = uiState,
        onReload = profileViewModel::loadProfile,
        onChangePassword = profileViewModel::changePassword,
        onChangePin = profileViewModel::changePin,
        onClearMessage = profileViewModel::clearMessage,
        showHeader = true,
        pageTitle = "Profil Kasir",
        onBack = handleBack,
        onLogout = onLogout,
        onEditProfile = null,
        onVerifyCurrentPin = profileViewModel::verifyCurrentPin,
        onResetPinWithPassword = profileViewModel::resetPinWithPassword,
        onForceLogout = onLogout,
    )
}
