package id.dagara.app.ui.piutang

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.components.offline.CachedCreditLimitInfoRow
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
import id.dagara.app.ui.keuangan.shared.TagihanDetailNotaSheet
import id.dagara.app.ui.keuangan.shared.TagihanDetailSegmentBar
import id.dagara.app.ui.keuangan.shared.TagihanInvoiceRow
import id.dagara.app.ui.keuangan.shared.TagihanPartyHeader
import id.dagara.app.ui.piutang.batal.CashSource
import id.dagara.app.ui.piutang.components.PiutangCancelPaymentDialog
import id.dagara.app.ui.piutang.components.PiutangPaymentDetailSheet
import id.dagara.app.ui.piutang.components.PiutangPaymentRow
import id.dagara.app.ui.piutang.components.PiutangStaleNotice
import id.dagara.app.ui.piutang.components.PiutangWhatsAppSheet
import id.dagara.app.ui.piutang.components.PiutangWhatsAppTarget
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
internal fun PiutangDetailScreen(
    state: PiutangDetailUiState,
    onBack: () -> Unit,
    onSelectSegment: (PiutangDetailSegment) -> Unit,
    onPayAllClick: () -> Unit,
    onPaySingleNoteClick: (Receivable) -> Unit,
    onOpenWhatsApp: () -> Unit,
    onCloseWhatsApp: () -> Unit,
    onNoteClick: (Receivable) -> Unit,
    onCloseNoteDetail: () -> Unit,
    onPaymentClick: (ReceivablePaymentHistory) -> Unit,
    onClosePaymentDetail: () -> Unit,
    onRequestCancelPayment: (ReceivablePaymentHistory) -> Unit,
    onDismissCancelDialog: () -> Unit,
    onConfirmCancelPayment: (String) -> Unit,
    onChooseCashSource: (CashSource) -> Unit = {},
    onReloadCashSources: () -> Unit = {},
    onCheckCancelAgain: () -> Unit = {},
    onPrintPaymentReceipt: (ReceivablePaymentHistory) -> Unit,
    onShowFeedback: (String) -> Unit,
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
            .testTag("piutang-detail-screen"),
    ) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint

        Row(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxSize()) {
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
                                    testTag = "piutang-detail-back",
                                )
                                Text(
                                    text = "Detail piutang",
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
                        isRefreshing = state.loading && state.receivables.isNotEmpty(),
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
                            if (state.loading && state.receivables.isEmpty()) {
                                item(key = "detail-skeleton") {
                                    SkeletonCard(count = 3, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                                }
                            } else if (!state.error.isNullOrBlank() && state.receivables.isEmpty()) {
                                item(key = "detail-error") {
                                    EmptyStateBlock(
                                        icon = KeuanganIcons.Alert,
                                        title = "Detail piutang belum bisa dimuat",
                                        message = state.error,
                                        actionLabel = "Coba lagi",
                                        onAction = onRetry,
                                        colors = colors,
                                        actionTestTag = "piutang-detail-retry",
                                    )
                                }
                            } else {
                                item(key = "detail-head") {
                                    TagihanPartyHeader(
                                        name = state.customerName.ifBlank { "Pelanggan" },
                                        subtitle = state.customerPhone.ifBlank { "Nomor belum diisi" },
                                        colors = colors,
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    )
                                }

                                if (state.capabilities.isCashier && state.isStale) {
                                    item(key = "detail-stale") {
                                        PiutangStaleNotice(state.cachedAtMillis, colors, Modifier.padding(bottom = 12.dp))
                                    }
                                }

                                if (!state.isOnline && state.creditLimit > BigDecimal.ZERO) {
                                    item(key = "detail-offline-limit") {
                                        val remainingLimit = (state.creditLimit - BigDecimal.valueOf(state.totalRemaining))
                                            .coerceAtLeast(BigDecimal.ZERO)
                                        CachedCreditLimitInfoRow(
                                            remainingLimit = remainingLimit,
                                            cachedAtMillis = state.cachedAtMillis,
                                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                        )
                                    }
                                }

                                item(key = "detail-hero") {
                                    TagihanBalanceHeroCard(
                                        debtLabel = "piutang",
                                        unpaidCount = state.activeInvoices.size,
                                        totalRemaining = state.totalRemaining,
                                        totalPaid = state.totalPaid,
                                        overdueCount = state.overdueInvoices.size,
                                        overdueAmount = state.overdueAmount,
                                        colors = colors,
                                        testTag = "piutang-detail-hero",
                                    )
                                }

                                item(key = "detail-actions") {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    val hasDebt = state.totalRemaining > 0L
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (state.capabilities.canPayReceivables) {
                                            PrimarySheetButton(
                                                label = "Bayar piutang",
                                                enabled = hasDebt,
                                                colors = colors,
                                                icon = KeuanganIcons.Wallet,
                                                height = 44.dp,
                                                onClick = onPayAllClick,
                                                testTag = "piutang-detail-pay-btn",
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        val waInteraction = remember { MutableInteractionSource() }
                                        val waPressed by waInteraction.collectIsPressedAsState()
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .alpha(if (hasDebt) 1f else 0.5f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (waPressed && hasDebt) colors.disentuh else colors.permukaan)
                                                .border(1.dp, colors.garisHeader, RoundedCornerShape(10.dp))
                                                .clickable(
                                                    enabled = hasDebt,
                                                    interactionSource = waInteraction,
                                                    indication = null,
                                                    role = Role.Button,
                                                    onClick = onOpenWhatsApp,
                                                )
                                                .testTag("piutang-detail-wa-btn"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = KeuanganIcons.Chat,
                                                contentDescription = null,
                                                tint = colors.tautan,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Tagih WhatsApp",
                                                style = keuanganTextStyle(
                                                    15.sp,
                                                    22.sp,
                                                    FontWeight.SemiBold,
                                                    colors.tautan,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(20.dp))
                                }

                                item(key = "detail-segment") {
                                    val segments = buildList {
                                        add(PiutangDetailSegment.NOTA to "Nota (${state.activeInvoices.size})")
                                        if (state.capabilities.canViewPaymentsTab) {
                                            add(PiutangDetailSegment.PEMBAYARAN to "Pembayaran (${state.visiblePayments.size})")
                                        }
                                    }
                                    TagihanDetailSegmentBar(
                                        segments = segments,
                                        activeSegment = state.activeSegment,
                                        colors = colors,
                                        testTagPrefix = "piutang-detail-seg",
                                        onSelect = onSelectSegment,
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                }

                                if (state.activeSegment == PiutangDetailSegment.NOTA) {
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
                                                        testTag = "piutang-note-row-${invoice.id}",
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
                                                    PiutangPaymentRow(
                                                        payment = payment,
                                                        isReturnedOutsideDrawer = payment.id in state.outsideDrawerIds,
                                                        today = state.today,
                                                        isTablet = isTablet,
                                                        showCustomerName = false,
                                                        colors = colors,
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
                        testTag = "piutang-detail-toast",
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }

                LocalSyncButtonController.current?.let { syncController ->
                    RegisterShellSyncLayer(syncController)
                    SyncButtonLayer(controller = syncController, colors = colors, reduceMotion = reduceMotion)
                }
            }
        }

        state.selectedNote?.let { note ->
            TagihanDetailNotaSheet(
                model = note.toNoteDetailModel(state.customerName, state.today),
                isTablet = isTablet,
                canPay = state.capabilities.canPayReceivables && note.remainingAmount > BigDecimal.ZERO,
                colors = colors,
                testTagPrefix = "piutang",
                onDismiss = onCloseNoteDetail,
                onPayNote = {
                    onCloseNoteDetail()
                    onPaySingleNoteClick(note)
                },
            )
        }

        val cancel = state.cancel
        val selectedPayment = state.selectedPayment
        if (cancel != null) {
            PiutangCancelPaymentDialog(
                state = cancel,
                colors = colors,
                onDismiss = onDismissCancelDialog,
                onConfirm = onConfirmCancelPayment,
                onChooseSource = onChooseCashSource,
                onReloadSources = onReloadCashSources,
                onCheckAgain = onCheckCancelAgain,
            )
        } else if (selectedPayment != null) {
            PiutangPaymentDetailSheet(
                payment = selectedPayment,
                today = state.today,
                isTablet = isTablet,
                canCancel = state.capabilities.canManageReceivables,
                isReturnedOutsideDrawer = selectedPayment.id in state.outsideDrawerIds,
                cancelNote = "Hanya pemilik yang bisa membatalkan pembayaran.".takeIf { state.capabilities.isCashier },
                colors = colors,
                onDismiss = onClosePaymentDetail,
                onRequestCancel = onRequestCancelPayment,
                onPrintReceipt = onPrintPaymentReceipt,
            )
        }

        if (state.whatsAppOpen) {
            PiutangWhatsAppSheet(
                targets = listOf(
                    PiutangWhatsAppTarget(
                        customerId = state.customerId,
                        customerName = state.customerName,
                        customerPhone = state.customerPhone,
                        totalRemaining = state.totalRemaining,
                        unpaidCount = state.activeInvoices.size.toLong(),
                        nearestDueDate = state.nearestDueDate,
                        unpaidInvoices = state.activeInvoices,
                    )
                ),
                initialCustomerId = state.customerId,
                today = state.today,
                phoneHint = MISSING_PHONE_HINT.takeIf { state.capabilities.isCashier },
                isTablet = isTablet,
                colors = colors,
                onCopied = { onShowFeedback("Pesan disalin.") },
                onSent = { phone ->
                    onShowFeedback(
                        if (phone.isNotBlank()) "Membuka WhatsApp ke $phone." else "Membuka WhatsApp."
                    )
                },
                onDismiss = onCloseWhatsApp,
            )
        }
    }
}

@Preview(name = "Detail piutang - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun PiutangDetailPhoneLightPreview() {
    PiutangDetailScreen(
        state = samplePiutangDetailUiState(),
        onBack = {}, onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
        onOpenWhatsApp = {}, onCloseWhatsApp = {}, onNoteClick = {}, onCloseNoteDetail = {},
        onPaymentClick = {}, onClosePaymentDetail = {}, onRequestCancelPayment = {},
        onDismissCancelDialog = {}, onConfirmCancelPayment = {}, onPrintPaymentReceipt = {},
        onShowFeedback = {}, onDismissFeedback = {}, onRetry = {}, colors = LightDagaraColors,
    )
}

@Preview(name = "Detail piutang - HP gelap", widthDp = 390, heightDp = 844)
@Composable
internal fun PiutangDetailPhoneDarkPreview() {
    PiutangDetailScreen(
        state = samplePiutangDetailUiState(),
        onBack = {}, onSelectSegment = {}, onPayAllClick = {}, onPaySingleNoteClick = {},
        onOpenWhatsApp = {}, onCloseWhatsApp = {}, onNoteClick = {}, onCloseNoteDetail = {},
        onPaymentClick = {}, onClosePaymentDetail = {}, onRequestCancelPayment = {},
        onDismissCancelDialog = {}, onConfirmCancelPayment = {}, onPrintPaymentReceipt = {},
        onShowFeedback = {}, onDismissFeedback = {}, onRetry = {}, colors = DarkDagaraColors,
    )
}
