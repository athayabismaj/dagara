package com.tbterminal.app.ui.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.di.AppContainer

@Composable
internal fun OwnerOnboardingRoute(
    appContainer: AppContainer,
    onClose: () -> Unit,
    onOpenReceiptSettings: () -> Unit,
) {
    val viewModel: OwnerOnboardingViewModel = viewModel(
        factory = OwnerOnboardingViewModel.factory(
            onboardingRepository = appContainer.onboardingRepository,
            storeSettingsRepository = appContainer.storeSettingsRepository,
            userRepository = appContainer.userRepository,
            terminalRepository = appContainer.terminalRepository,
            localAppSettingsDataSource = appContainer.localAppSettingsDataSource,
            terminalReceiptSequenceManager = appContainer.terminalReceiptSequenceManager,
            tenantIdProvider = { appContainer.sessionManager.readSessionUser()?.tenantId },
            deviceIdProvider = { appContainer.terminalReceiptSequenceManager.getDeviceId() },
        )
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    var resumedOnce by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (resumedOnce) {
                    viewModel.refreshStatus()
                } else {
                    resumedOnce = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OwnerOnboardingScreen(
        uiState = uiState,
        onClose = onClose,
        onSelectStep = viewModel::selectStep,
        onSkipStep = { viewModel.skipCurrentStep(onFinished = onClose) },
        onOpenReceiptSettings = onOpenReceiptSettings,
        onTenantNameChanged = viewModel::onTenantNameChanged,
        onSaveTenantName = viewModel::saveTenantName,
        onTaxEnabledChanged = viewModel::onTaxEnabledChanged,
        onTaxRateChanged = viewModel::onTaxRateChanged,
        onTaxModeChanged = viewModel::onTaxModeChanged,
        onTaxLabelChanged = viewModel::onTaxLabelChanged,
        onStoreNpwpChanged = viewModel::onStoreNpwpChanged,
        onCashRoundingUnitChanged = viewModel::onCashRoundingUnitChanged,
        onCashRoundingRuleChanged = viewModel::onCashRoundingRuleChanged,
        onSaveTaxAndAdvance = viewModel::saveTaxAndAdvance,
        onStoreNameChanged = viewModel::onStoreNameChanged,
        onAddressChanged = viewModel::onAddressChanged,
        onPhoneChanged = viewModel::onPhoneChanged,
        onReceiptHeaderChanged = viewModel::onReceiptHeaderChanged,
        onReceiptFooterChanged = viewModel::onReceiptFooterChanged,
        onSaveOutletAndAdvance = viewModel::saveOutletAndAdvance,
        onCashierNameChanged = viewModel::onCashierNameChanged,
        onCashierUsernameChanged = viewModel::onCashierUsernameChanged,
        onCashierPasswordChanged = viewModel::onCashierPasswordChanged,
        onCashierPinChanged = viewModel::onCashierPinChanged,
        onCashierEmailChanged = viewModel::onCashierEmailChanged,
        onOutletSelected = viewModel::onOutletSelected,
        onCreateCashierAndAdvance = viewModel::createFirstCashierAndAdvance,
        onSelectTerminalChoice = viewModel::selectTerminalSetupChoice,
        onTerminalCodeChanged = viewModel::onTerminalCodeInputChanged,
        onTerminalLabelChanged = viewModel::onTerminalLabelInputChanged,
        onRegisterThisDeviceAsTerminal = { viewModel.registerThisDeviceAsTerminal(onFinished = onClose) },
    )
}
