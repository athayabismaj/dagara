package id.dagara.app.ui.piutang

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.components.offline.CachedCreditLimitInfoRow
import id.dagara.app.ui.dashboard.cashier.LocalCashierScreenChrome
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.DetailKeyValueList
import id.dagara.app.ui.keuangan.shared.DetailSectionBlock
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.KeuanganDateTile
import id.dagara.app.ui.keuangan.shared.KeuanganToast
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.formatDateShort
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.nameInitials
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.piutang.components.PiutangCancelPaymentDialog
import id.dagara.app.ui.piutang.components.PiutangPaymentDetailSheet
import id.dagara.app.ui.piutang.components.PiutangPaymentRow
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
import java.time.LocalDate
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
    onPrintPaymentReceipt: (ReceivablePaymentHistory) -> Unit,
    onShowFeedback: (String) -> Unit,
    onDismissFeedback: () -> Unit,
    onRetry: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val cashierChrome = LocalCashierScreenChrome.current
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
        val showCashierRail = isTablet && cashierChrome != null

        Row(modifier = Modifier.fillMaxSize()) {
            if (showCashierRail) {
                cashierChrome?.tabletSidebar?.invoke()
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxSize()) {
                val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    // Header putih tanpa tab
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
                                // Kepala pelanggan
                                item(key = "detail-head") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(bottom = 12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(colors.disentuh),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = nameInitials(state.customerName),
                                                style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.teks),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = state.customerName.ifBlank { "Pelanggan" },
                                                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = state.customerPhone.ifBlank { "Nomor belum diisi" },
                                                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }

                                // E7-e: tampilkan info batas kredit cache saat offline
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

                                // Kotak sisa piutang
                                item(key = "detail-hero") {
                                    Surface(
                                        color = colors.permukaan,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, colors.garis),
                                        modifier = Modifier.fillMaxWidth().testTag("piutang-detail-hero"),
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "Sisa piutang",
                                                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                                )
                                                Text(
                                                    text = "${state.activeInvoices.size} nota belum lunas",
                                                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = formatRupiahFull(state.totalRemaining),
                                                style = keuanganTextStyle(
                                                    28.sp,
                                                    36.sp,
                                                    FontWeight.Bold,
                                                    colors.teks,
                                                    letterSpacing = (-0.01).em,
                                                    tabularNumbers = true,
                                                ),
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            when {
                                                state.totalRemaining <= 0L -> Text(
                                                    text = "Semua nota sudah lunas",
                                                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                                )
                                                state.overdueInvoices.isNotEmpty() -> Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(colors.merah))
                                                    Text(
                                                        text = "${formatRupiahFull(state.overdueAmount)} lewat tempo · ${state.overdueInvoices.size} nota",
                                                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.merah),
                                                    )
                                                }
                                                else -> Text(
                                                    text = "Belum ada yang lewat tempo",
                                                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                                )
                                            }
                                            if (state.totalPaid > 0L) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = "Sudah dicicil ${formatRupiahFull(state.totalPaid)}",
                                                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Tombol Bayar piutang & Tagih WhatsApp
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
                                                tint = if (hasDebt) colors.tautan else colors.teksKedua.copy(alpha = 0.5f),
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Tagih WhatsApp",
                                                style = keuanganTextStyle(
                                                    15.sp,
                                                    22.sp,
                                                    FontWeight.SemiBold,
                                                    if (hasDebt) colors.tautan else colors.teksKedua.copy(alpha = 0.5f),
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(20.dp))
                                }

                                // Segmen Nota | Pembayaran
                                item(key = "detail-segment") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.disentuh)
                                            .padding(3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        val segments = buildList {
                                            add(PiutangDetailSegment.NOTA to "Nota (${state.activeInvoices.size})")
                                            if (state.capabilities.canViewPaymentsTab) {
                                                add(PiutangDetailSegment.PEMBAYARAN to "Pembayaran (${state.visiblePayments.size})")
                                            }
                                        }
                                        segments.forEach { (seg, label) ->
                                            val active = state.activeSegment == seg
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(if (active) colors.permukaan else Color.Transparent)
                                                    .clickable(role = Role.Tab) { onSelectSegment(seg) }
                                                    .semantics {
                                                        role = Role.Tab
                                                        this.selected = active
                                                    }
                                                    .testTag("piutang-detail-seg-${seg.name}"),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = keuanganTextStyle(
                                                        14.sp,
                                                        20.sp,
                                                        FontWeight.SemiBold,
                                                        if (active) colors.teks else colors.teksKedua,
                                                    ),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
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
                                                    DetailInvoiceRow(
                                                        invoice = invoice,
                                                        today = state.today,
                                                        isTablet = isTablet,
                                                        colors = colors,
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
            DetailNotaSheet(
                note = note,
                customerName = state.customerName,
                today = state.today,
                isTablet = isTablet,
                canPay = state.capabilities.canPayReceivables && note.remainingAmount > BigDecimal.ZERO,
                colors = colors,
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
            PiutangCancelPaymentDialog(
                payment = cancelTarget,
                isSubmitting = state.isCancelling,
                errorMessage = state.cancelError,
                blockingItems = state.cancelBlockers,
                colors = colors,
                onDismiss = onDismissCancelDialog,
                onConfirm = onConfirmCancelPayment,
            )
        } else if (selectedPayment != null) {
            PiutangPaymentDetailSheet(
                payment = selectedPayment,
                today = state.today,
                isTablet = isTablet,
                canCancel = state.capabilities.canManageReceivables,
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

@Composable
private fun DetailInvoiceRow(
    invoice: Receivable,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val debtDate = parseLocalDate(invoice.debtDate) ?: parseLocalDate(invoice.createdAt)
    val dueDate = parseLocalDate(invoice.dueDate)
    val title = dueDate?.let { "Tempo ${formatDateShort(it)}" } ?: "Tanpa jatuh tempo"
    val subtitle = if (invoice.paidAmount > BigDecimal.ZERO) {
        "Sudah dicicil sebagian"
    } else {
        receivableDisplayNumber(invoice)
    }
    val badge = invoiceDueBadge(invoice, today, showDot = true)
    val badgeColor = when (badge.tone) {
        PiutangDueTone.RED -> colors.merah
        PiutangDueTone.AMBER -> colors.kuning
        PiutangDueTone.OK -> colors.hijau
        PiutangDueTone.MUTED -> colors.teksKedua
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 12.dp)
            .testTag("piutang-note-row-${invoice.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KeuanganDateTile(date = debtDate, today = today, colors = colors)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = formatRupiahFull(invoice.remainingAmount.toLong().coerceAtLeast(0L)),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (badge.showDot) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(badgeColor))
                }
                Text(
                    text = badge.text,
                    style = keuanganTextStyle(
                        13.sp,
                        18.sp,
                        if (badge.showDot) FontWeight.SemiBold else FontWeight.Medium,
                        badgeColor,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DetailNotaSheet(
    note: Receivable,
    customerName: String,
    today: LocalDate,
    isTablet: Boolean,
    canPay: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onPayNote: () -> Unit,
) {
    val debtDate = parseLocalDate(note.debtDate) ?: parseLocalDate(note.createdAt)
    val dueDate = parseLocalDate(note.dueDate)
    val badge = invoiceDueBadge(note, today, showDot = true)
    val badgeColor = when (badge.tone) {
        PiutangDueTone.RED -> colors.merah
        PiutangDueTone.AMBER -> colors.kuning
        PiutangDueTone.OK -> colors.hijau
        PiutangDueTone.MUTED -> colors.teksKedua
    }

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "piutang-note-detail-sheet",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Detail nota",
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SheetIconButton(
                icon = KeuanganIcons.Close,
                description = "Tutup",
                tint = colors.teks,
                colors = colors,
                onClick = onDismiss,
                testTag = "piutang-note-detail-close",
            )
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.disentuh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = KeuanganIcons.Receipt,
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nota ${debtDate?.let(::formatDateWithYear) ?: note.debtDate.take(10)}",
                        style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                    )
                    Text(
                        text = customerName,
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (colors.isDark) colors.disentuh else colors.latar)
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Sisa piutang", style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (badge.showDot) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(badgeColor))
                        }
                        Text(
                            text = badge.text,
                            style = keuanganTextStyle(
                                13.sp,
                                18.sp,
                                if (badge.showDot) FontWeight.SemiBold else FontWeight.Medium,
                                badgeColor,
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatRupiahFull(note.remainingAmount.toLong().coerceAtLeast(0L)),
                    style = keuanganTextStyle(28.sp, 36.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (note.paidAmount > BigDecimal.ZERO) {
                        "Sudah dibayar ${formatRupiahFull(note.paidAmount.toLong())}"
                    } else {
                        "Belum ada pembayaran"
                    },
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }

            DetailSectionBlock(title = "Rincian", isTablet = isTablet, colors = colors) {
                DetailKeyValueList(
                    rows = listOf(
                        "Jatuh tempo" to (dueDate?.let(::formatDateWithYear) ?: note.dueDate.take(10)),
                        "Total nota" to formatRupiahFull(note.amount.toLong().coerceAtLeast(0L)),
                        "No. nota" to receivableDisplayNumber(note),
                    ),
                    isTablet = isTablet,
                    colors = colors,
                )
            }
        }

        if (canPay) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
            ) {
                PrimarySheetButton(
                    label = "Bayar nota ini",
                    enabled = true,
                    colors = colors,
                    icon = KeuanganIcons.Wallet,
                    onClick = onPayNote,
                    testTag = "piutang-note-pay-btn",
                )
            }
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
