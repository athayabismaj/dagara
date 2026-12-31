package id.dagara.app.ui.kasir.shift

import id.dagara.app.ui.components.notifications.FailureBox
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerConfirmActionDialog
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.kasir.jual.KasirEmptyState
import id.dagara.app.ui.kasir.jual.KasirPrimaryButton
import id.dagara.app.ui.kasir.shell.KasirPageHeader
import id.dagara.app.ui.kasir.shift.components.BatalkanCatatanSheet
import id.dagara.app.ui.kasir.shift.components.BelumBeresSheet
import id.dagara.app.ui.kasir.shift.components.CatatanKasSheet
import id.dagara.app.ui.kasir.shift.components.DitutupOrangLainSheet
import id.dagara.app.ui.kasir.shift.components.KasMasukKeluarSheet
import id.dagara.app.ui.kasir.shift.components.RincianKasSheet
import id.dagara.app.ui.kasir.shift.components.ShiftActivities
import id.dagara.app.ui.kasir.shift.components.ShiftDitutupSheet
import id.dagara.app.ui.kasir.shift.components.ShiftHistoryLink
import id.dagara.app.ui.kasir.shift.components.ShiftLoading
import id.dagara.app.ui.kasir.shift.components.ShiftOpening
import id.dagara.app.ui.kasir.shift.components.ShiftSummary
import id.dagara.app.ui.kasir.shift.components.ShiftWarnings
import id.dagara.app.ui.kasir.shift.components.TutupShiftSheet
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun KasShiftScreen(state: KasShiftUiState, onAction: (KasShiftAction) -> Unit, modifier: Modifier = Modifier, colors: DagaraColorTokens = rememberDagaraColors()) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) 32.dp else 16.dp
        Column(modifier = Modifier.fillMaxSize()) {
            KasirPageHeader(title = "Kas shift", isTablet = isTablet, onBack = { onAction(KasShiftAction.Back) }, colors = colors)
            Box(modifier = Modifier.weight(1f).imePadding()) {
                when (val page = state.page) {
                    is KasShiftPage.Failed -> KasirEmptyState(
                        title = "Kas shift belum bisa dimuat",
                        message = page.message,
                        colors = colors,
                        testTag = "kas-shift-gagal",
                        actionLabel = "Coba lagi",
                        onAction = { onAction(KasShiftAction.Reload) },
                        notices = { ShiftWarnings(state, colors, onAction) },
                    )
                    is KasShiftPage.Running -> RunningPage(state, page.shift, isTablet, gutter, colors, onAction)
                    else -> ScrollingPage(gutter, isTablet) {
                        Box(modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp)) {
                            if (page is KasShiftPage.Closed) ShiftOpening(state, page.last, colors, onAction) else ShiftLoading(colors)
                        }
                    }
                }
            }
            state.failure?.let { failure ->
                FailureBox(
                    failure,
                    colors,
                    Modifier.padding(horizontal = gutter, vertical = 8.dp),
                    testTag = "kas-shift-failure",
                    onClose = { onAction(KasShiftAction.DismissFailure) },
                )
            }
            BottomBar(state, gutter, colors, onAction)
        }
        Sheets(state, isTablet, colors, onAction)
        Question(state.question, colors, onAction)
    }
}

@Composable
private fun ScrollingPage(gutter: Dp, isTablet: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = gutter, vertical = if (isTablet) 24.dp else 16.dp),
        content = content,
    )
}

@Composable
private fun RunningPage(
    state: KasShiftUiState, shift: RunningShift, isTablet: Boolean, gutter: Dp, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit,
) {
    val history = @Composable { ShiftHistoryLink(colors) { onAction(KasShiftAction.ShowHistory) } }
    ScrollingPage(gutter, isTablet) {
        if (isTablet) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShiftSummary(state, shift, isTablet, colors, onAction)
                    history()
                }
                Box(modifier = Modifier.weight(1f)) { ShiftActivities(state, shift, colors, onAction) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                ShiftSummary(state, shift, isTablet, colors, onAction)
                ShiftActivities(state, shift, colors, onAction)
                history()
            }
        }
    }
}

@Composable
private fun BottomBar(state: KasShiftUiState, gutter: Dp, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    val isClosed = state.page is KasShiftPage.Closed
    if (!isClosed && state.running == null || isClosed && !state.canOpenShift) return
    Column(modifier = Modifier.background(colors.headerSidebarBilahBawah).syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR)) {
        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
        val button = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = gutter, vertical = 12.dp)
        if (isClosed) {
            KasirPrimaryButton(
                "Buka shift", { onAction(KasShiftAction.OpenShift) }, colors, button.testTag("kas-shift-buka"),
                enabled = state.openingCash.isNotEmpty() && !state.isBusy, isBusy = state.isBusy && state.sheet == null, busyLabel = "Membuka shift…",
            )
        } else {
            KasirPrimaryButton(
                "Tutup shift", { onAction(KasShiftAction.CloseShift) }, colors, button.testTag("kas-shift-tutup"), enabled = !state.isBusy, icon = OwnerIcons.LockClosed,
            )
        }
    }
}

@Composable
private fun Sheets(state: KasShiftUiState, isTablet: Boolean, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    val shift = state.running
    when (val sheet = state.sheet) {
        null -> Unit
        KasShiftSheet.Details -> shift?.let { RincianKasSheet(state, it, isTablet, onAction, colors) }
        is KasShiftSheet.Entry -> shift?.let { KasMasukKeluarSheet(sheet.form, state, it, onAction, colors) }
        is KasShiftSheet.Activity -> state.activity(sheet.key)?.let { CatatanKasSheet(it, state, onAction, colors) }
        is KasShiftSheet.CancelActivity -> state.activity(sheet.key)?.let { BatalkanCatatanSheet(sheet, it, state, onAction, colors) }
        is KasShiftSheet.Unfinished -> BelumBeresSheet(sheet.items, onAction, colors)
        is KasShiftSheet.Close -> shift?.let { TutupShiftSheet(sheet.form, state, it, onAction, colors) }
        is KasShiftSheet.Result -> ShiftDitutupSheet(sheet.session, state, onAction, colors)
        is KasShiftSheet.ClosedByOther -> DitutupOrangLainSheet(sheet.notice, state, onAction, colors)
        // Punya ViewModel sendiri untuk PIN; dipasang halamannya.
        is KasShiftSheet.OwnerApproval -> Unit
    }
}

@Composable
private fun Question(question: KasShiftQuestion?, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    val (title, message, confirm, dismiss) = when (question) {
        null -> return
        KasShiftQuestion.OPEN_WITHOUT_CASH -> listOf("Mulai tanpa uang di laci?", "Uang awal shift ini dicatat Rp 0.", "Buka shift", "Isi dulu")
        KasShiftQuestion.COUNTED_ZERO -> listOf("Kas dihitung Rp 0?", "Pastikan laci memang kosong sebelum shift ditutup.", "Ya, laci kosong", "Hitung lagi")
        KasShiftQuestion.PRINTER_NOT_SET -> listOf("Printer belum diatur", "Pilih printer dulu di Pengaturan untuk mencetak slip.", "Atur printer", "Nanti")
    }
    OwnerConfirmActionDialog(
        title = title,
        message = message,
        confirmLabel = confirm,
        isDanger = false,
        colors = colors,
        onDismiss = { onAction(KasShiftAction.DismissQuestion) },
        onConfirm = { onAction(if (question == KasShiftQuestion.PRINTER_NOT_SET) KasShiftAction.SetUpPrinter else KasShiftAction.Answer) },
        dismissLabel = dismiss,
    )
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun KasShiftOpeningPreview() {
    DagaraTheme { KasShiftScreen(KasShiftUiState(page = KasShiftPage.Closed(last = null)), onAction = {}) }
}
