package id.dagara.app.ui.produk.label

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun LabelMassalRoute(
    name: String,
    role: String,
    dependencies: LabelDependencies,
    onBack: () -> Unit,
    onOpenPrinterSettings: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val viewModel: LabelMassalViewModel = viewModel(
        factory = LabelMassalViewModel.factory(dependencies.source, dependencies.createFlow),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val printing by viewModel.printing.state.collectAsStateWithLifecycle()
    val askBluetooth = rememberBluetoothRequest(onGranted = { viewModel.printing.resume() })
    val colors = rememberDagaraColors()

    OnScreenResumed(viewModel.printing::refreshPrinter)
    LabelPrintEffects(printing, viewModel.printing)

    ProdukSidebarHost(name, role, onBack, onProfileClick, onLogout, colors) { sidebar ->
        LabelMassalScreen(
            state = state,
            printing = printing,
            actions = LabelMassalActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onSearch = viewModel::search,
                onToggle = viewModel::toggle,
                onSelectAllFound = viewModel::selectAllFound,
                onClearFound = viewModel::clearFound,
                onArrange = viewModel::arrange,
                onBackToChoose = viewModel::backToChoose,
                onWithPrice = viewModel::setWithPrice,
                onCopies = viewModel::setCopies,
                onPreview = viewModel::preview,
                onSpecialCopies = viewModel::setSpecialCopies,
                onClearSpecialCopies = viewModel::clearSpecialCopies,
                printing = viewModel.printing.actions(viewModel::print, onOpenPrinterSettings, askBluetooth),
            ),
            sidebar = sidebar,
            colors = colors,
        )
    }
}
