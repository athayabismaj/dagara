package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.di.currentOutletId
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import id.dagara.app.ui.auth.BiometricPromptMode
import id.dagara.app.ui.auth.resolveOwnerBiometricMode
import id.dagara.app.ui.kasir.pengaturan.KasirSettingsUser
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.settings.BankAccountsViewModel
import id.dagara.app.ui.settings.BusinessHoursViewModel
import id.dagara.app.ui.settings.CashierDeviceViewModel
import id.dagara.app.ui.settings.DeviceSettingsViewModel
import id.dagara.app.ui.settings.DocumentSettingsCard
import id.dagara.app.ui.settings.DocumentSettingsViewModel
import id.dagara.app.ui.settings.ReceiptMediaViewModel
import id.dagara.app.ui.settings.ScreenLockViewModel
import id.dagara.app.ui.settings.StoreIdentityViewModel
import id.dagara.app.ui.settings.readReceiptMediaUploadBytes
import id.dagara.app.ui.settings.SettingsPinLockDeps
import id.dagara.app.ui.settings.StoreSettingsPage
import id.dagara.app.ui.settings.StoreSettingsViewModel
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Yang dibutuhkan setiap halaman pengaturan dari navigasi. */
internal class SettingsPageHost(
    val container: AppContainer,
    val user: SessionUser,
    val onBack: () -> Unit,
    val onProfileClick: () -> Unit,
    val onLogout: () -> Unit,
    /** `null` = akun ini tidak boleh membuka Identitas toko. */
    val onOpenStoreIdentity: (() -> Unit)? = null,
) {
    val hasOwnerSidebar: Boolean get() = AppAccessPolicy.can(user, AppCapability.BACKOFFICE)
}

@Composable
internal fun SettingsPageHost.Frame(
    title: String,
    colors: DagaraColorTokens,
    isSaved: Boolean = false,
    onSavedShown: () -> Unit = {},
    hasUnsavedChanges: Boolean = false,
    content: @Composable ColumnScope.(isTablet: Boolean) -> Unit,
) {
    if (!hasOwnerSidebar) {
        SettingsPageFrame(
            title = title,
            sidebar = null,
            colors = colors,
            onBack = onBack,
            kasir = KasirSettingsUser(user.name, user.role, onLogout),
            isSaved = isSaved,
            onSavedShown = onSavedShown,
            hasUnsavedChanges = hasUnsavedChanges,
            content = content,
        )
        return
    }
    ProdukSidebarHost(
        name = user.name,
        role = user.role,
        onBack = onBack,
        onProfileClick = onProfileClick,
        onLogout = onLogout,
        colors = colors,
    ) { sidebar ->
        SettingsPageFrame(
            title = title,
            sidebar = sidebar,
            colors = colors,
            onBack = onBack,
            isSaved = isSaved,
            onSavedShown = onSavedShown,
            hasUnsavedChanges = hasUnsavedChanges,
            content = content,
        )
    }
}

@Composable
private fun SettingsPageHost.storeSettingsViewModel(page: StoreSettingsPage): StoreSettingsViewModel = viewModel(
    factory = remember(container, page) {
        StoreSettingsViewModel.factory(page, container.storeSettingsRepository, container.localAppSettingsDataSource)
    },
)

@Composable
private fun SettingsPageHost.receiptMediaViewModel(): ReceiptMediaViewModel = viewModel(
    factory = remember(container) {
        ReceiptMediaViewModel.factory(
            repository = container.storeSettingsRepository,
            localSettings = container.localAppSettingsDataSource,
            mediaCache = container.receiptMediaLocalCache,
            tenantIdProvider = { container.sessionManager.readSessionUser()?.tenantId },
        )
    },
)

@Composable
internal fun StoreIdentityRoute(host: SettingsPageHost) {
    val context = LocalContext.current.applicationContext
    val container = host.container
    val viewModel: StoreIdentityViewModel = viewModel(
        factory = remember(container) {
            StoreIdentityViewModel.factory(
                repository = container.storeSettingsRepository,
                localSettings = container.localAppSettingsDataSource,
                mediaCache = container.receiptMediaLocalCache,
                sessionProvider = container.sessionManager::readSessionUser,
            )
        },
    )
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    val actions = remember(viewModel, context) {
        StoreIdentityActions(
            onOpen = viewModel::open,
            onType = viewModel::type,
            onSave = viewModel::save,
            onClose = viewModel::close,
            onUploadLogo = { uri ->
                viewModel.uploadLogo { withContext(Dispatchers.IO) { readReceiptMediaUploadBytes(context, uri, ReceiptMediaKind.LOGO) } }
            },
            onDeleteLogo = viewModel::deleteLogo,
        )
    }
    host.Frame("Identitas toko", colors) { isTablet ->
        when {
            state.isLoaded -> StoreIdentityContent(state, isTablet, colors, actions)
            state.isLoading -> SettingsLoading(colors)
            else -> SettingsLoadFailed(state.loadError.orEmpty(), viewModel::load, colors)
        }
    }
}

@Composable
internal fun TaxSettingsRoute(host: SettingsPageHost) {
    val viewModel = host.storeSettingsViewModel(StoreSettingsPage.TAX)
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame("Pajak", colors, state.isSaved, viewModel::consumeSaved, state.hasChanges) {
        StoreSettingsBody(state, colors, viewModel::load) {
            TaxSettingsContent(state, colors, viewModel::edit, viewModel::save)
        }
    }
}

@Composable
internal fun CashierDiscountRoute(host: SettingsPageHost) {
    val viewModel = host.storeSettingsViewModel(StoreSettingsPage.DISCOUNT)
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame("Diskon kasir", colors, state.isSaved, viewModel::consumeSaved, state.hasChanges) {
        StoreSettingsBody(state, colors, viewModel::load) {
            CashierDiscountContent(state, colors, viewModel::edit, viewModel::save)
        }
    }
}

@Composable
internal fun CashRoundingRoute(host: SettingsPageHost) {
    val viewModel = host.storeSettingsViewModel(StoreSettingsPage.ROUNDING)
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame("Pembulatan tunai", colors, state.isSaved, viewModel::consumeSaved, state.hasChanges) {
        StoreSettingsBody(state, colors, viewModel::load) {
            CashRoundingContent(state, colors, viewModel::edit, viewModel::save)
        }
    }
}

@Composable
internal fun BusinessHoursRoute(host: SettingsPageHost) {
    val container = host.container
    val viewModel: BusinessHoursViewModel = viewModel(
        factory = remember(container) {
            BusinessHoursViewModel.factory(
                outletId = container::ownerOutletId,
                repository = container.businessHoursRepository,
                clockMillis = container.trustedOfflineClock::nowMillis,
            )
        },
    )
    LaunchedEffect(viewModel) {
        while (true) {
            viewModel.refreshClock()
            delay(PERMIT_CLOCK_REFRESH_MILLIS)
        }
    }
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame("Jam buka toko", colors, state.isSaved, viewModel::consumeSaved, state.hasChanges) { isTablet ->
        when {
            state.isLoaded -> {
                BusinessHoursContent(state, isTablet, colors, viewModel::edit, viewModel::save)
                SettingsError(state.error, colors)
                if (state.permit.isAvailable) {
                    ShiftPermitCard(state.permit, colors, viewModel::choosePermit, viewModel::grantPermit, viewModel::revokePermit)
                }
            }
            state.isLoading -> SettingsLoading(colors)
            else -> SettingsLoadFailed(state.loadError.orEmpty(), viewModel::load, colors)
        }
    }
}

private const val PERMIT_CLOCK_REFRESH_MILLIS = 15_000L

/** Akun pemilik bisa tidak terikat ke satu toko; tokonya lalu dibaca dari pengaturan di server. */
internal suspend fun AppContainer.ownerOutletId(): String? {
    currentOutletId()?.let { return it }
    storeSettingsRepository.getStoreSettings()
    return currentOutletId()
}

@Composable
internal fun ReceiptSettingsRoute(host: SettingsPageHost) {
    val context = LocalContext.current
    val viewModel = host.storeSettingsViewModel(StoreSettingsPage.RECEIPT)
    val mediaViewModel = host.receiptMediaViewModel()
    val state by viewModel.uiState.collectAsState()
    val media by mediaViewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame(
        title = "Tampilan struk",
        colors = colors,
        isSaved = state.isSaved,
        onSavedShown = viewModel::consumeSaved,
        hasUnsavedChanges = state.hasChanges,
    ) {
        StoreSettingsBody(state, colors, viewModel::load) {
            ReceiptTextContent(
                state = state,
                media = media,
                onShowLogoChanged = mediaViewModel::setShowLogo,
                onEditLogo = host.onOpenStoreIdentity,
                colors = colors,
                onEdit = viewModel::edit,
                onSave = viewModel::save,
            )
        }
    }
}

@Composable
internal fun PaymentSettingsRoute(host: SettingsPageHost) {
    val context = LocalContext.current
    val mediaViewModel = host.receiptMediaViewModel()
    val bankViewModel: BankAccountsViewModel = viewModel(
        factory = remember(host.container) { BankAccountsViewModel.factory(host.container.bankAccountRepository) },
    )
    val media by mediaViewModel.uiState.collectAsState()
    val banks by bankViewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame(
        title = "Cara bayar",
        colors = colors,
    ) { isTablet ->
        QrisContent(
            media = media,
            actions = ImageActions(
                onUpload = { mediaViewModel.uploadQris(context.applicationContext, it) },
                onDelete = mediaViewModel::deleteQris,
            ),
            onDismissUnreadable = mediaViewModel::dismissQrWarning,
            colors = colors,
        )
        BankAccountsContent(
            state = banks,
            actions = BankAccountActions(
                onRetry = bankViewModel::load,
                onCreate = bankViewModel::create,
                onUpdate = bankViewModel::update,
                onDelete = bankViewModel::delete,
                onShownOnReceiptChanged = bankViewModel::setShownOnReceipt,
                onMove = bankViewModel::move,
            ),
            isTablet = isTablet,
            colors = colors,
        )
    }
}

@Composable
internal fun DocumentSettingsRoute(host: SettingsPageHost) {
    val viewModel: DocumentSettingsViewModel = viewModel(
        factory = remember(host.container) { DocumentSettingsViewModel.factory(host.container.documentSettingsRepository) },
    )
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame("Faktur & surat jalan", colors, state.isSaved, viewModel::consumeSaved, state.hasUnsavedChanges) {
        DocumentSettingsCard(
            uiState = state,
            onRetry = viewModel::load,
            onInvoiceFooterChanged = viewModel::onInvoiceFooterChanged,
            onAddTerm = viewModel::addInvoiceTerm,
            onUpdateTerm = viewModel::updateInvoiceTerm,
            onRemoveTerm = viewModel::removeInvoiceTerm,
            onAddFleet = viewModel::addFleetOption,
            onUpdateFleet = viewModel::updateFleetOption,
            onRemoveFleet = viewModel::removeFleetOption,
            onAddInstruction = viewModel::addDriverInstruction,
            onUpdateInstruction = viewModel::updateDriverInstruction,
            onRemoveInstruction = viewModel::removeDriverInstruction,
            onSave = viewModel::save,
            colors = colors,
        )
    }
}

@Composable
internal fun CashierDevicesRoute(host: SettingsPageHost) {
    val container = host.container
    val viewModel: CashierDeviceViewModel = viewModel(
        factory = remember(container) {
            CashierDeviceViewModel.factory(container.terminalReceiptSequenceManager, container.terminalRepository)
        },
    )
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame("HP kasir", colors) { isTablet ->
        CashierDevicesContent(
            state = state,
            actions = CashierDeviceActions(
                onRefresh = viewModel::refresh,
                onRegister = viewModel::register,
                onMoveHere = viewModel::moveToThisDevice,
                onRename = viewModel::rename,
                onSetActive = viewModel::setActive,
                onOpenHistory = viewModel::openHistory,
                onLoadMoreHistory = viewModel::loadMoreHistory,
                onCloseHistory = viewModel::closeHistory,
                onDismissMoveWarning = viewModel::dismissMoveWarning,
                onRefreshedShown = viewModel::consumeRefreshed,
            ),
            isTablet = isTablet,
            timezone = host.user.tenantTimezone,
            colors = colors,
        )
    }
}

/** Printer dan pemindai yang tersambung ke HP ini. */
@Composable
internal fun DeviceSettingsRoute(host: SettingsPageHost) {
    val context = LocalContext.current
    val container = host.container
    val viewModel: DeviceSettingsViewModel = viewModel(
        factory = remember(container) {
            DeviceSettingsViewModel.factory(container.localAppSettingsDataSource, container.thermalPrinterManager)
        },
    )
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    host.Frame(
        title = "Printer & pemindai",
        colors = colors,
        isSaved = state.isSaved,
        onSavedShown = viewModel::consumeSaved,
        hasUnsavedChanges = state.hasChanges,
    ) {
        DeviceSettingsContent(
            state = state,
            actions = DeviceSettingsActions(
                onRetry = viewModel::load,
                onEdit = viewModel::edit,
                onSelectConnection = viewModel::selectConnection,
                onSelectPrinter = viewModel::selectPrinter,
                onScan = { viewModel.scanPrinters(context) },
                onTestPrint = { viewModel.testPrint(context) },
                onTestDrawer = { viewModel.testCashDrawer(context) },
                onSave = viewModel::save,
            ),
            isOwner = host.hasOwnerSidebar,
            colors = colors,
        )
    }
}

@Composable
internal fun ScreenLockRoute(host: SettingsPageHost) {
    val context = LocalContext.current
    val container = host.container
    val viewModel: ScreenLockViewModel = viewModel(
        factory = remember(container) {
            ScreenLockViewModel.factory(
                localSettings = container.localAppSettingsDataSource,
                userRole = host.user.role,
                pinLock = SettingsPinLockDeps(
                    pinUnlockService = container.pinUnlockService,
                    authRepository = container.authRepository,
                    idleLockTracker = container.idleLockTracker,
                    isPinConfirmedProvider = { container.isCurrentUserPinConfirmed() },
                    markPinConfirmedAction = { container.markCurrentUserPinConfirmed() },
                ),
            )
        },
    )
    val state by viewModel.uiState.collectAsState()
    val colors = rememberDagaraColors()
    val canUseBiometric = remember(context) { resolveOwnerBiometricMode(context) != BiometricPromptMode.UNAVAILABLE }
    host.Frame(
        title = "Kunci aplikasi",
        colors = colors,
        isSaved = state.isSaved,
        onSavedShown = viewModel::consumeSaved,
        hasUnsavedChanges = state.hasChanges,
    ) { isTablet ->
        ScreenLockContent(
            state = state,
            actions = ScreenLockActions(
                onRetry = viewModel::load,
                onEdit = viewModel::edit,
                onSave = viewModel::save,
                onCancelPin = viewModel::cancelPinSetup,
                onCreatePin = viewModel::createPin,
                onVerifyPin = viewModel::verifyExistingPin,
            ),
            isOwner = host.hasOwnerSidebar,
            canUseBiometric = canUseBiometric,
            isTablet = isTablet,
            colors = colors,
        )
    }
}
