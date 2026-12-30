package id.dagara.app.ui.piutang

import id.dagara.app.ui.keuangan.shared.PIUTANG_NEEDS_INTERNET
import id.dagara.app.ui.keuangan.shared.NEEDS_INTERNET_TITLE
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.TagihanCheckHistoryNotice
import id.dagara.app.ui.keuangan.shared.TagihanFifoNotesCard
import id.dagara.app.ui.keuangan.shared.TagihanFifoNotesHeader
import id.dagara.app.ui.keuangan.shared.TagihanPartyHeader
import id.dagara.app.ui.keuangan.shared.TagihanPayBottomBar
import id.dagara.app.ui.keuangan.shared.TagihanPayFormCard
import id.dagara.app.ui.keuangan.shared.TagihanPayOfflineBanner
import id.dagara.app.ui.keuangan.shared.TagihanUncertainPaymentNotice
import id.dagara.app.ui.piutang.components.BayarPiutangNotices
import id.dagara.app.ui.piutang.components.BayarPiutangOutcome
import id.dagara.app.ui.piutang.components.JanganCatatSheet
import id.dagara.app.ui.piutang.components.ShiftChoiceActions
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun PiutangBayarScreen(
    state: PiutangBayarUiState,
    onBack: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onSelectPresetOverdue: () -> Unit,
    onSelectPresetFull: () -> Unit,
    onMethodChanged: (PiutangPaymentMethod) -> Unit,
    onReferenceChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onToggleInvoice: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onSubmit: () -> Unit,
    onRetryLoad: () -> Unit,
    onOpenShift: () -> Unit = {},
    onCheckShift: () -> Unit = {},
    shiftChoice: ShiftChoiceActions = ShiftChoiceActions(),
    onOpenHistory: () -> Unit = {},
    colors: DagaraColorTokens = rememberDagaraColors(),
    modifier: Modifier = Modifier,
) {
    val preview = state.preview
    val listState = rememberLazyListState()
    // Kabarnya berada di atas isian, sedangkan tombol yang baru ditekan ada di bawah.
    LaunchedEffect(state.needsShiftChoice, state.historyNotice) {
        if (state.needsShiftChoice || state.historyNotice != null) listState.animateScrollToItem(0)
    }
    val noteInputs = remember(state.invoices) { state.invoices.map { it.toFifoNoteInput() } }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("piutang-bayar-screen"),
    ) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint

        Row(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxSize()) {
                val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        color = colors.headerSidebarBilahBawah,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.statusBarsPadding()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                                    .padding(
                                        start = if (isTablet) gutter - 10.dp else 6.dp,
                                        end = if (isTablet) gutter else 8.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                HeaderIconButton(
                                    icon = KeuanganIcons.ChevronLeft,
                                    description = "Kembali",
                                    tint = colors.teks,
                                    colors = colors,
                                    onClick = onBack,
                                    testTag = "piutang-bayar-back",
                                )
                                Text(
                                    text = "Bayar piutang",
                                    style = keuanganTextStyle(
                                        if (isTablet) 20.sp else 17.sp,
                                        if (isTablet) 28.sp else 24.sp,
                                        FontWeight.Bold,
                                        colors.teks,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = if (isTablet) 4.dp else 0.dp)
                                        .semantics { heading() },
                                )
                            }
                            HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                        }
                    }

                    if (!state.loadError.isNullOrBlank() && state.invoices.isEmpty() && !state.isUncertain) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            EmptyStateBlock(
                                icon = KeuanganIcons.Alert,
                                title = if (state.isOnline) "Nota belum bisa dimuat" else NEEDS_INTERNET_TITLE,
                                message = if (state.isOnline) state.loadError else PIUTANG_NEEDS_INTERNET,
                                actionLabel = "Coba lagi",
                                onAction = onRetryLoad,
                                colors = colors,
                                actionTestTag = "piutang-bayar-retry",
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(
                                start = gutter,
                                end = gutter,
                                top = if (isTablet) 24.dp else 16.dp,
                                bottom = 24.dp,
                            ),
                        ) {
                            item(key = "pay-head") {
                                TagihanPartyHeader(
                                    name = state.customerName.ifBlank { "Pelanggan" },
                                    subtitle = state.loadError?.takeIf { state.invoices.isEmpty() }?.let { if (state.isOnline) it else "Nota belum bisa dimuat" }
                                        ?: "Sisa piutang ${formatRupiahFull(state.totalCustomerRemaining)}",
                                    colors = colors,
                                    modifier = Modifier.padding(bottom = 16.dp),
                                )
                            }

                            state.historyNotice?.let { message ->
                                item(key = "pay-check-history") { TagihanCheckHistoryNotice(message, onOpenHistory, colors, "piutang-bayar-periksa-riwayat") }
                            }

                            if (state.isUncertain && !state.needsShiftChoice) {
                                item(key = "pay-uncertain") {
                                    TagihanUncertainPaymentNotice(
                                        amount = state.enteredAmount,
                                        method = state.method,
                                        isOnline = state.isOnline,
                                        colors = colors,
                                        testTag = "piutang-bayar-belum-pasti",
                                    )
                                }
                            } else if (!state.isOnline) {
                                item(key = "pay-offline") {
                                    TagihanPayOfflineBanner(
                                        message = PIUTANG_NEEDS_INTERNET,
                                        colors = colors,
                                        testTag = "piutang-bayar-offline-banner",
                                    )
                                }
                            }

                            if (state.isForCashier) {
                                item(key = "pay-cashier-notices") {
                                    BayarPiutangNotices(state, onOpenShift, onCheckShift, colors, shiftChoice)
                                }
                            }

                            item(key = "pay-form-label") {
                                Text(
                                    text = "Pembayaran",
                                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                                )
                            }
                            item(key = "pay-form-card") {
                                TagihanPayFormCard(
                                    amountDigits = state.amountDigits,
                                    enteredAmount = state.enteredAmount,
                                    preview = preview,
                                    method = state.method,
                                    reference = state.reference,
                                    notes = state.notes,
                                    validationError = state.validationError,
                                    submitError = state.submitError,
                                    isTablet = isTablet,
                                    colors = colors,
                                    testTagPrefix = "piutang-bayar",
                                    isLocked = state.isUncertain,
                                    onAmountChanged = onAmountChanged,
                                    onSelectPresetOverdue = onSelectPresetOverdue,
                                    onSelectPresetFull = onSelectPresetFull,
                                    onMethodChanged = onMethodChanged,
                                    onReferenceChanged = onReferenceChanged,
                                    onNotesChanged = onNotesChanged,
                                )
                            }
                            if (state.isForCashier) {
                                item(key = "pay-outcome") { BayarPiutangOutcome(state, colors) }
                            }

                            // Nota yang dibayar bisa sudah lunas atau belum termuat.
                            if (state.invoices.isNotEmpty() || !state.isUncertain) {
                                item(key = "pay-notes-header") {
                                    Spacer(modifier = Modifier.height(20.dp))
                                    TagihanFifoNotesHeader(
                                        allSelected = state.selectedIds.size == state.invoices.size && state.invoices.isNotEmpty(),
                                        colors = colors,
                                        testTagPrefix = "piutang-bayar",
                                        isLocked = state.isUncertain,
                                        onToggleSelectAll = onToggleSelectAll,
                                    )
                                }

                                item(key = "pay-notes-card") {
                                    TagihanFifoNotesCard(
                                        notes = noteInputs,
                                        selectedIds = state.selectedIds,
                                        preview = preview,
                                        today = state.today,
                                        colors = colors,
                                        testTagPrefix = "piutang-bayar",
                                        isLocked = state.isUncertain,
                                        showsNumbers = state.isForCashier,
                                        onToggleNote = onToggleInvoice,
                                    )
                                }
                            }
                        }
                    }

                    TagihanPayBottomBar(
                        isOnline = state.isOnline,
                        hasNotes = state.invoices.isNotEmpty(),
                        isSubmitting = state.isSubmitting,
                        canSubmit = state.canSubmit,
                        enteredAmount = state.enteredAmount,
                        selectedEmpty = state.selectedIds.isEmpty(),
                        validationError = state.validationError,
                        remainingAfterPayment = preview.remainingAfterPayment,
                        isTablet = isTablet,
                        gutter = gutter,
                        colors = colors,
                        testTagPrefix = "piutang-bayar",
                        isUncertain = state.isUncertain && !state.needsShiftChoice,
                        waitingText = when {
                            state.needsShiftChoice -> "Belum tersimpan. Pilih dulu di atas."
                            !state.isWaitingForShift -> null
                            state.shift == ReceivingShift.CLOSED -> "Buka shift dulu untuk tunai"
                            state.shift == ReceivingShift.UNKNOWN -> "Tunai ditahan, shift belum bisa diperiksa"
                            else -> "Kirim shift dulu untuk tunai"
                        },
                        onSubmit = onSubmit,
                    )
                }
            }
        }
        if (state.isConfirmingNotToRecord) JanganCatatSheet(state, shiftChoice, colors)
    }
}

@Preview(name = "Bayar piutang - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun PiutangBayarPhoneLightPreview() {
    PiutangBayarScreen(
        state = samplePiutangBayarUiState(isOnline = true),
        onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
        onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
        onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = {}, onRetryLoad = {},
        colors = LightDagaraColors,
    )
}

@Preview(name = "Bayar piutang offline - HP gelap", widthDp = 390, heightDp = 844)
@Composable
internal fun PiutangBayarPhoneDarkOfflinePreview() {
    PiutangBayarScreen(
        state = samplePiutangBayarUiState(isOnline = false),
        onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
        onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
        onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = {}, onRetryLoad = {},
        colors = DarkDagaraColors,
    )
}
