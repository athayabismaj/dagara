package id.dagara.app.ui.hutang

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.SupplierPayable
import id.dagara.app.data.model.SupplierPaymentEntry
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.KeuanganToast
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.TagihanBalanceHeroCard
import id.dagara.app.ui.keuangan.shared.TagihanCancelPaymentDialog
import id.dagara.app.ui.keuangan.shared.TagihanDetailNotaSheet
import id.dagara.app.ui.keuangan.shared.TagihanDetailSegmentBar
import id.dagara.app.ui.keuangan.shared.TagihanInvoiceRow
import id.dagara.app.ui.keuangan.shared.TagihanPartyHeader
import id.dagara.app.ui.keuangan.shared.TagihanPaymentDetailSheet
import id.dagara.app.ui.keuangan.shared.TagihanPaymentRow
import id.dagara.app.ui.statussinkron.LocalSyncButtonController
import id.dagara.app.ui.statussinkron.RegisterShellSyncLayer
import id.dagara.app.ui.statussinkron.SyncButtonLayer
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal
import kotlinx.coroutines.delay

@Composable
internal fun HutangDetailScreen(
    state: HutangDetailUiState,
    onBack: () -> Unit,
    onSelectSegment: (HutangDetailSegment) -> Unit,
    onPayAllClick: () -> Unit,
    onPaySingleNoteClick: (SupplierPayable) -> Unit,
    onNoteClick: (SupplierPayable) -> Unit,
    onCloseNoteDetail: () -> Unit,
    onPaymentClick: (SupplierPaymentEntry) -> Unit,
    onClosePaymentDetail: () -> Unit,
    onRequestCancelPayment: (SupplierPaymentEntry) -> Unit,
    onDismissCancelDialog: () -> Unit,
    onConfirmCancelPayment: (String) -> Unit,
    onPrintPaymentReceipt: (SupplierPaymentEntry) -> Unit,
    onDismissFeedback: () -> Unit,
    onRetry: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 4 }
    }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    LaunchedEffect(state.feedbackMessage) {
        if (!state.feedbackMessage.isNullOrBlank()) {
            delay(2600L)
            onDismissFeedback()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("hutang-detail-screen"),
    ) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp

        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = colors.headerSidebarBilahBawah,
                shadowElevation = if (isScrolled) 4.dp else 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .syncButtonObstacle(SyncObstacleKind.HEADER),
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
                            testTag = "hutang-detail-back",
                        )
                        Text(
                            text = "Detail hutang",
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

            RefreshableContent(
                isRefreshing = state.loading && state.payables.isNotEmpty(),
                onRefresh = onRetry,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(
                        start = gutter,
                        end = gutter,
                        top = if (isTablet) 24.dp else 16.dp,
                        bottom = if (isTablet) 48.dp else 32.dp,
                    ),
                ) {
                    if (state.loading && state.payables.isEmpty()) {
                        item(key = "detail-skeleton") {
                            SkeletonCard(count = 3, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                        }
                    } else if (!state.error.isNullOrBlank() && state.payables.isEmpty()) {
                        item(key = "detail-error") {
                            EmptyStateBlock(
                                icon = KeuanganIcons.Alert,
                                title = "Detail hutang belum bisa dimuat",
                                message = state.error,
                                actionLabel = "Coba lagi",
                                onAction = onRetry,
                                colors = colors,
                                actionTestTag = "hutang-detail-retry",
                            )
                        }
                    } else {
                        item(key = "detail-head") {
                            TagihanPartyHeader(
                                name = state.supplierName.ifBlank { "Supplier" },
                                subtitle = "Supplier",
                                colors = colors,
                                modifier = Modifier.padding(bottom = 12.dp),
                            )
                        }

                        item(key = "detail-hero") {
                            TagihanBalanceHeroCard(
                                debtLabel = "hutang",
                                unpaidCount = state.activeInvoices.size,
                                totalRemaining = state.totalRemaining,
                                totalPaid = state.totalPaid,
                                overdueCount = state.overdueInvoices.size,
                                overdueAmount = state.overdueAmount,
                                colors = colors,
                                testTag = "hutang-detail-hero",
                            )
                        }

                        // Satu tombol penuh Bayar hutang (sesuai SPESIFIKASI)
                        item(key = "detail-actions") {
                            Spacer(modifier = Modifier.height(12.dp))
                            val hasDebt = state.totalRemaining > 0L
                            PrimarySheetButton(
                                label = "Bayar hutang",
                                enabled = hasDebt && state.capabilities.canManagePayables,
                                colors = colors,
                                icon = KeuanganIcons.Wallet,
                                height = 44.dp,
                                onClick = onPayAllClick,
                                testTag = "hutang-detail-pay-btn",
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }

                        item(key = "detail-segment") {
                            TagihanDetailSegmentBar(
                                segments = listOf(
                                    HutangDetailSegment.NOTA to "Nota (${state.activeInvoices.size})",
                                    HutangDetailSegment.PEMBAYARAN to "Pembayaran (${state.visiblePayments.size})",
                                ),
                                activeSegment = state.activeSegment,
                                colors = colors,
                                testTagPrefix = "hutang-detail-seg",
                                onSelect = onSelectSegment,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        if (state.activeSegment == HutangDetailSegment.NOTA) {
                            if (state.activeInvoices.isEmpty()) {
                                item(key = "detail-no-notes") {
                                    Text(
                                        text = "Semua nota sudah lunas.",
                                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                    )
                                }
                            } else {
                                item(key = "detail-notes-list") {
                                    ListCard(colors = colors) {
                                        state.activeInvoices.forEachIndexed { idx, invoice ->
                                            if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                            TagihanInvoiceRow(
                                                model = invoice.toInvoiceRowModel(state.today),
                                                today = state.today,
                                                isTablet = isTablet,
                                                colors = colors,
                                                testTag = "hutang-note-row-${invoice.id}",
                                                onClick = { onNoteClick(invoice) },
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            if (state.visiblePayments.isEmpty()) {
                                item(key = "detail-no-payments") {
                                    Text(
                                        text = "Belum ada pembayaran.",
                                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                    )
                                }
                            } else {
                                item(key = "detail-payments-list") {
                                    ListCard(colors = colors) {
                                        state.visiblePayments.forEachIndexed { idx, payment ->
                                            if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                            TagihanPaymentRow(
                                                model = payment.toPaymentRowModel(),
                                                today = state.today,
                                                isTablet = isTablet,
                                                showPartyName = false,
                                                colors = colors,
                                                testTag = "hutang-payment-row-${payment.id}",
                                                onClick = { onPaymentClick(payment) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!state.feedbackMessage.isNullOrBlank()) {
            KeuanganToast(
                message = state.feedbackMessage,
                isTablet = isTablet,
                colors = colors,
                testTag = "hutang-detail-toast",
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        LocalSyncButtonController.current?.let { syncController ->
            RegisterShellSyncLayer(syncController)
            SyncButtonLayer(controller = syncController, colors = colors, reduceMotion = reduceMotion)
        }

        state.selectedNote?.let { note ->
            TagihanDetailNotaSheet(
                model = note.toNoteDetailModel(state.supplierName, state.today),
                isTablet = isTablet,
                canPay = state.capabilities.canManagePayables && note.remainingAmount > BigDecimal.ZERO,
                colors = colors,
                testTagPrefix = "hutang",
                onDismiss = onCloseNoteDetail,
                onPayNote = {
                    onCloseNoteDetail()
                    onPaySingleNoteClick(note)
                },
            )
        }

        val cancelTarget = state.cancelTarget
        val selectedPayment = state.selectedPayment
        if (cancelTarget != null) {
            TagihanCancelPaymentDialog(
                paymentKey = cancelTarget.id,
                amount = cancelTarget.amount.toLong(),
                partyName = cancelTarget.supplierName,
                preposition = "ke",
                debtLabel = "hutang",
                restoredBalance = cancelTarget.balanceBefore.toLong().coerceAtLeast(0L),
                isSubmitting = state.isCancelling,
                errorMessage = state.cancelError,
                blockingItems = state.cancelBlockers,
                colors = colors,
                testTagPrefix = "hutang",
                onDismiss = onDismissCancelDialog,
                onConfirm = onConfirmCancelPayment,
            )
        } else if (selectedPayment != null) {
            TagihanPaymentDetailSheet(
                model = selectedPayment.toPaymentDetailModel(),
                isPaidFull = supplierPaymentIsPaidFull(selectedPayment),
                today = state.today,
                isTablet = isTablet,
                canCancel = state.capabilities.canManagePayables,
                colors = colors,
                testTagPrefix = "hutang",
                onDismiss = onClosePaymentDetail,
                onRequestCancel = { onRequestCancelPayment(selectedPayment) },
                onPrintReceipt = { onPrintPaymentReceipt(selectedPayment) },
            )
        }
    }
}

@Preview(name = "Detail hutang - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun HutangDetailPhoneLightPreview() {
    HutangDetailScreen(
        state = sampleHutangDetailUiState(),
        onBack = {}, onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
        onNoteClick = {}, onCloseNoteDetail = {}, onPaymentClick = {}, onClosePaymentDetail = {},
        onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
        onPrintPaymentReceipt = {}, onDismissFeedback = {}, onRetry = {}, colors = LightDagaraColors,
    )
}

@Preview(name = "Detail hutang - HP gelap", widthDp = 390, heightDp = 844)
@Composable
internal fun HutangDetailPhoneDarkPreview() {
    HutangDetailScreen(
        state = sampleHutangDetailUiState(),
        onBack = {}, onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
        onNoteClick = {}, onCloseNoteDetail = {}, onPaymentClick = {}, onClosePaymentDetail = {},
        onRequestCancelPayment = {}, onDismissCancelDialog = {}, onConfirmCancelPayment = {},
        onPrintPaymentReceipt = {}, onDismissFeedback = {}, onRetry = {}, colors = DarkDagaraColors,
    )
}
