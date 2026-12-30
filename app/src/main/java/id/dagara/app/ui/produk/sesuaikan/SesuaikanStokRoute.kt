package id.dagara.app.ui.produk.sesuaikan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.canSeeStockValue
import id.dagara.app.ui.common.resolveBusinessZoneId
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.statussinkron.OnSyncSucceeded
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.flow.Flow

internal class SesuaikanStokDependencies(
    val sources: SesuaikanStokSources,
    val online: Flow<Boolean>,
    val now: suspend () -> Long,
    val onStockChanged: () -> Unit,
)

internal class SesuaikanStokNavigation(
    val onBack: () -> Unit,
    /** Kembali ke layar asal dengan pesan tersimpan. */
    val onSaved: () -> Unit,
    val onProfile: () -> Unit,
    val onLogout: () -> Unit,
)

/** [productId] kosong = produknya dipilih atau dipindai di layar ini. */
@Composable
internal fun SesuaikanStokRoute(
    productId: String?,
    outletId: String?,
    user: SessionUser,
    dependencies: SesuaikanStokDependencies,
    navigation: SesuaikanStokNavigation,
) {
    val viewModel: SesuaikanStokViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SesuaikanStokViewModel(
                    entry = productId?.takeIf(String::isNotBlank)?.let { AdjustTarget(it, outletId?.takeIf(String::isNotBlank)) },
                    entryOutletId = outletId?.takeIf(String::isNotBlank),
                    sources = dependencies.sources,
                    savedState = createSavedStateHandle(),
                    online = dependencies.online,
                    zone = resolveBusinessZoneId(user.tenantTimezone),
                    userId = user.userId,
                    canSeeCost = user.canSeeStockValue(),
                    now = dependencies.now,
                    onStockChanged = dependencies.onStockChanged,
                )
            }
        },
    )
    val pickerViewModel: StockPickerViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                StockPickerViewModel(dependencies.sources.stock) { viewModel.requestOpen(AdjustTarget(it.productId, it.outletId)) }
            }
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker by pickerViewModel.state.collectAsStateWithLifecycle()
    val colors = rememberDagaraColors()

    val notifCenter = LocalNotifCenter.current
    LaunchedEffect(state.saved) {
        state.saved?.let {
            notifCenter?.show(it)
            navigation.onSaved()
        }
    }
    OnScreenResumed(viewModel::refresh)
    OnSyncSucceeded(viewModel::refresh)

    ProdukSidebarHost(user.name, user.role, navigation.onBack, navigation.onProfile, navigation.onLogout, colors) { sidebar ->
        SesuaikanStokScreen(
            state = state,
            picker = picker,
            actions = SesuaikanStokActions(
                onBack = navigation.onBack,
                onRetryLoad = viewModel::retryLoad,
                onSelectOutlet = viewModel::selectOutlet,
                onEdit = viewModel::edit,
                onScan = viewModel::scan,
                onAnswerSwitch = viewModel::answerSwitch,
                onAnswerChange = viewModel::answerChange,
                onSyncFirst = viewModel::syncFirst,
                onSave = viewModel::save,
                onAnswerUnsent = viewModel::answerUnsent,
                onCheckAgain = viewModel::checkAgain,
                onResend = viewModel::resend,
                onEditAgain = viewModel::editAgain,
                onCountAnother = viewModel::countAnother,
                onCheckOther = viewModel::checkOther,
                onOpenOther = viewModel::openOther,
                onDismissOther = viewModel::dismissOther,
                onPopupShown = viewModel::popupShown,
                picker = StockPickerActions(
                    onOpen = { pickerViewModel.open(state.outletId) },
                    onClose = pickerViewModel::close,
                    onQuery = pickerViewModel::editQuery,
                    onSubmit = pickerViewModel::submit,
                    onRetry = pickerViewModel::retry,
                    onLoadMore = pickerViewModel::loadMore,
                    onPick = pickerViewModel::pick,
                ),
            ),
            sidebar = sidebar,
            colors = colors,
        )
    }
}
