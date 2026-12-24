package id.dagara.app.ui.produk.label

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukBackHeader
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.produk.shared.formatProdukCount
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors

internal data class LabelMassalActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onToggle: (String) -> Unit = {},
    val onSelectAllFound: () -> Unit = {},
    val onClearFound: () -> Unit = {},
    val onArrange: () -> Unit = {},
    val onBackToChoose: () -> Unit = {},
    val onWithPrice: (Boolean) -> Unit = {},
    val onCopies: (Int) -> Unit = {},
    val onPreview: (String) -> Unit = {},
    val onSpecialCopies: (String, Int) -> Unit = { _, _ -> },
    val onClearSpecialCopies: (String) -> Unit = {},
    val printing: LabelPrintActions = LabelPrintActions(),
)

/** Label massal: langkah 1 memilih produk, langkah 2 mengatur dan mencetak labelnya. */
@Composable
internal fun LabelMassalScreen(
    state: LabelMassalState,
    printing: LabelPrintState,
    actions: LabelMassalActions,
    modifier: Modifier = Modifier,
    sidebar: ProdukSidebarModel? = null,
    chooseList: LazyListState = rememberLazyListState(),
    arrangeList: LazyListState = rememberLazyListState(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val isArranging = state.step == LabelStep.ARRANGE
    val listState = if (isArranging) arrangeList else chooseList
    val isScrolled by remember(listState) { derivedStateOf { listState.canScrollBackward } }
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    BackHandler(enabled = isArranging, onBack = actions.onBackToChoose)

    ProdukPageShell(sidebar = sidebar, colors = colors, modifier = modifier.testTag("label-massal-screen")) { isTablet ->
        val gutter = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            ProdukBackHeader(
                title = if (isArranging) "Atur label" else "Label massal",
                isTablet = isTablet,
                isScrolled = isScrolled,
                colors = colors,
                onBack = if (isArranging) actions.onBackToChoose else actions.onBack,
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = gutter,
                        end = gutter,
                        top = if (isTablet) 24.dp else 16.dp,
                        bottom = if (isTablet) 48.dp else 32.dp,
                    ),
                    modifier = Modifier
                        .widthIn(max = ProdukDimens.lebarIsiMaks + ProdukDimens.tepiTablet * 2)
                        .fillMaxSize()
                        .testTag("label-massal-daftar"),
                ) {
                    if (isArranging) arrangeItems(state, printing, actions, colors) else chooseItems(state, actions, reduceMotion, colors)
                }
            }
            BottomBar(state, printing, isTablet, colors, actions)
        }
        printing.question?.let { LabelQuestionSheet(it, isTablet, colors, actions.printing.onAnswer) }
    }
}

@Composable
private fun BottomBar(
    state: LabelMassalState,
    printing: LabelPrintState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: LabelMassalActions,
) {
    if (printing.job == null && state.products.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.permukaan)
            .syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Column(
            modifier = Modifier
                // Panel lanjutkan bisa tinggi di huruf besar; daftar tetap terlihat di atasnya.
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = if (isTablet) 32.dp else 16.dp, vertical = if (isTablet) 16.dp else 12.dp)
                .widthIn(max = ProdukDimens.lebarIsiMaks),
        ) {
            printing.message?.let { PrintMessage(it, colors) }
            when {
                printing.job != null -> LabelPrintPanel(printing.job, printing, colors, actions.printing)
                state.step == LabelStep.CHOOSE -> PrimarySheetButton(
                    label = if (state.selected.isEmpty()) "Pilih produk dulu" else "Lanjut dengan ${formatProdukCount(state.selected.size.toLong())}",
                    enabled = state.selected.isNotEmpty() && !state.isLoading,
                    colors = colors,
                    onClick = actions.onArrange,
                    testTag = "label-massal-lanjut",
                    height = 52.dp,
                    cornerRadius = 12.dp,
                    isPageAction = true,
                )
                else -> {
                    TotalRow(state, colors)
                    PrintButtons(
                        thermalLabel = if (printing.isPreparing) "Menyiapkan…" else "Cetak thermal",
                        enabled = state.canPrint && !printing.isPreparing,
                        colors = colors,
                        onPrint = actions.printing.onPrint,
                    )
                }
            }
        }
    }
}

@Composable
private fun TotalRow(state: LabelMassalState, colors: DagaraColorTokens) = Row(
    modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val products = formatProdukCount(state.selected.size.toLong())
    val isMixed = state.selected.any { it.id in state.specialCopies }
    Text(
        text = if (isMixed) "$products, jumlah berbeda" else "$products × ${formatLabelCount(state.copies)}",
        style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
        modifier = Modifier.weight(1f),
    )
    Text(
        text = formatLabelCount(state.totalLabels),
        style = produkTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
        modifier = Modifier.testTag("label-massal-total"),
    )
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun LabelMassalPreview() =
    LabelMassalScreen(sampleLabelMassal(), LabelPrintState(), LabelMassalActions(), colors = LightDagaraColors)

@Preview(widthDp = 800, heightDp = 1200)
@Composable
private fun AturLabelPreview() =
    LabelMassalScreen(sampleLabelMassal(LabelStep.ARRANGE), LabelPrintState(), LabelMassalActions(), colors = DarkDagaraColors)
