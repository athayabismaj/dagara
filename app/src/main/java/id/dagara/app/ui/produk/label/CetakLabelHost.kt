package id.dagara.app.ui.produk.label

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.printer.label.labelOwner
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlinx.coroutines.CoroutineScope

/** Yang dibutuhkan layar label; [createFlow] membuat alur cetak yang hidup selama layarnya. */
internal class LabelDependencies(
    val source: LabelProductSource,
    val createFlow: (CoroutineScope) -> LabelPrintFlow,
)

internal fun AppContainer.labelDependencies(user: SessionUser): LabelDependencies {
    val source = LabelProductSource(
        repository = productCatalogRepository,
        storeSettings = storeSettingsRepository::getStoreSettings,
        savedStore = { localAppSettingsDataSource.getCachedStoreConfig(user.tenantId) },
    )
    return LabelDependencies(source) { scope ->
        LabelPrintFlow(scope, source, labelPrintJob, labelPrinter, labelQueueStore, user.labelOwner())
    }
}

/** Lembar Cetak label beserta printer dan izinnya; dipasang hanya selama terbuka. */
@Composable
internal fun CetakLabelHost(
    productId: String,
    dependencies: LabelDependencies,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onOpenPrinterSettings: () -> Unit,
    onClosed: () -> Unit,
) {
    val viewModel: CetakLabelViewModel = viewModel(
        key = "cetak-label-$productId",
        factory = CetakLabelViewModel.factory(productId, dependencies.source, dependencies.createFlow),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val printing by viewModel.printing.state.collectAsStateWithLifecycle()
    val askBluetooth = rememberBluetoothRequest(onGranted = { viewModel.printing.resume() })

    LaunchedEffect(viewModel) { viewModel.open() }
    OnScreenResumed(viewModel.printing::refreshPrinter)
    LabelPrintEffects(printing, viewModel.printing)

    CetakLabelSheet(
        state = state,
        printing = printing,
        actions = CetakLabelActions(
            onClose = {
                viewModel.close()
                onClosed()
            },
            onRetry = viewModel::load,
            onWithPrice = viewModel::setWithPrice,
            onCopies = viewModel::setCopies,
            printing = viewModel.printing.actions(viewModel::print, onOpenPrinterSettings, askBluetooth),
        ),
        isTablet = isTablet,
        colors = colors,
    )
    printing.question?.let { LabelQuestionSheet(it, isTablet, colors, viewModel.printing::answer) }
}
