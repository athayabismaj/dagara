package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.Receivable
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.cashier.LocalCashierScreenChrome
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.receivables.ReceivableCustomerDetailUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val DetailPiutangWibZone = ZoneId.of("Asia/Jakarta")
private val DetailPiutangOverdueDotColor = Color(0xFFE11D48)

internal fun resolveReceivableInvoiceDisplayTitle(receivable: Receivable): String {
    val legacy = receivable.legacyInvoiceNumber?.trim().orEmpty()
    if (legacy.isNotEmpty()) return legacy
    val trx = receivable.transactionId?.trim().orEmpty()
    if (trx.isNotEmpty()) return trx
    val suffix = receivable.id.trim().takeLast(6).uppercase(Locale.ROOT)
    return when (receivable.source.trim().uppercase(Locale.ROOT)) {
        "OPENING_BALANCE" -> "Saldo awal ($suffix)"
        "ADJUSTMENT" -> "Penyesuaian ($suffix)"
        else -> "Nota $suffix"
    }
}

internal fun resolveReceivableRowStatusSpec(
    receivable: Receivable,
    today: LocalDate
): Triple<String, Color, Color> {
    if (receivable.remainingAmount <= BigDecimal.ZERO || receivable.status.equals("PAID", ignoreCase = true)) {
        return Triple("Sudah lunas", Brand, OwnerHistoryLunasDotColor)
    }
    val dueDate = runCatching { LocalDate.parse(receivable.dueDate.take(10)) }.getOrNull()
    return when {
        dueDate != null && dueDate.isBefore(today) ->
            Triple("Lewat tempo", FieldErrorColor, DetailPiutangOverdueDotColor)
        dueDate != null && dueDate.isEqual(today) ->
            Triple("Tempo hari ini", OwnerAmberInk, OwnerHistoryAmberDotColor)
        else ->
            Triple("Belum lunas", OwnerAmberInk, OwnerHistoryAmberDotColor)
    }
}

/**
 * Route Owner untuk halaman Detail Piutang Pelanggan:
 * hero hijau sisa piutang + 3 metrik, ringkasan piutang, daftar nota dengan aksi Bayar,
 * dan riwayat pembayaran dalam satu aliran bersih tanpa kartu bertumpuk.
 */
@Composable
internal fun OwnerDetailPiutangRoute(
    uiState: ReceivableCustomerDetailUiState,
    onRetry: () -> Unit,
    onPayAllClick: () -> Unit,
    onPayReceivable: (Receivable) -> Unit,
    onQuickBillClick: () -> Unit,
    onDismissMessage: () -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onReceivablesClick: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(DetailPiutangWibZone),
    listState: LazyListState = rememberLazyListState()
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val cashierChrome = LocalCashierScreenChrome.current
    val navigateBack: () -> Unit = pageBack ?: cashierChrome?.onBack ?: onBack ?: onReceivablesClick
    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                onReceivablesClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }

    BackHandler { navigateBack() }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerDetailPiutangScreen(
            uiState = uiState,
            today = today,
            listState = listState,
            onBack = navigateBack,
            onRetry = onRetry,
            onPayAllClick = onPayAllClick,
            onPayReceivable = onPayReceivable,
            onQuickBillClick = onQuickBillClick,
            onNavSelect = handleNavSelect
        )

        if (uiState.message != null) {
            TopFloatingCapsule(
                message = uiState.message,
                error = null,
                onDismiss = onDismissMessage,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .zIndex(99f)
                    .testTag("receivable-detail-toast")
            )
        }
    }
}

@Composable
internal fun OwnerDetailPiutangScreen(
    uiState: ReceivableCustomerDetailUiState,
    today: LocalDate,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPayAllClick: () -> Unit,
    onPayReceivable: (Receivable) -> Unit,
    onQuickBillClick: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val showContent = !uiState.isLoading && uiState.errorMessage == null

    OwnerSecondaryLazyDetailScaffold(
        title = "Detail piutang",
        listTestTag = "receivable-detail-lazy-list",
        topBar = {
            OwnerSecondaryBackTopBar(
                title = "Detail piutang",
                onBack = onBack,
                backTestTag = "receivable-detail-back-btn"
            )
        },
        summaryContent = { isTablet ->
            DetailPiutangHeroSummary(
                uiState = uiState,
                today = today,
                isTablet = isTablet
            )
        },
        onNavSelect = onNavSelect,
        listState = listState,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        modifier = modifier.testTag("owner-detail-piutang-screen")
    ) { isTablet ->
        val horizontalPadding = if (isTablet) 0.dp else 21.dp
        if (!showContent) {
            item(key = "receivable-detail-unavailable") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                ) {
                    DetailPiutangUnavailableState(
                        uiState = uiState,
                        onRetry = onRetry
                    )
                }
            }
        } else {
            item(key = "receivable-detail-summary") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                ) {
                    DetailPiutangSummarySection(
                        uiState = uiState,
                        today = today,
                        onPayAllClick = onPayAllClick,
                        onQuickBillClick = onQuickBillClick
                    )
                }
            }

            detailPiutangRecordItems(
                uiState = uiState,
                today = today,
                horizontalPadding = horizontalPadding,
                onPayReceivable = onPayReceivable
            )
        }
    }
}

@Composable
private fun DetailPiutangHeroSummary(
    uiState: ReceivableCustomerDetailUiState,
    today: LocalDate,
    isTablet: Boolean
) {
    if (uiState.isLoading && uiState.receivables.isEmpty()) {
        OwnerHistoryHeroSummary(
            totalLabel = "Memuat piutang...",
            totalAmount = BigDecimal.ZERO,
            totalTestTag = "receivable-detail-hero-amount",
            metrics = listOf(
                OwnerHistoryHeroMetric("Total tagihan", "Rp 0", "receivable-detail-hero-total"),
                OwnerHistoryHeroMetric("Sudah dibayar", "Rp 0", "receivable-detail-hero-paid"),
                OwnerHistoryHeroMetric("Nota aktif", "0 nota", "receivable-detail-hero-active")
            ),
            isTablet = isTablet
        )
        return
    }

    val activeReceivables = uiState.receivables.filter { it.remainingAmount > BigDecimal.ZERO }
    val hasOverdue = activeReceivables.any { item ->
        val due = runCatching { LocalDate.parse(item.dueDate.take(10)) }.getOrNull()
        due != null && due.isBefore(today)
    }
    val allPaid = uiState.totalRemaining <= BigDecimal.ZERO
    val statusText = when {
        allPaid -> "Semua lunas"
        hasOverdue -> "Ada lewat tempo"
        else -> "Belum lunas"
    }
    val dotColor = when {
        allPaid -> OwnerHistoryLunasDotColor
        hasOverdue -> DetailPiutangOverdueDotColor
        else -> OwnerHistoryAmberDotColor
    }

    val phoneOrLabel = uiState.customerPhone.trim().ifEmpty { "Pelanggan toko" }
    val totalCompact = remember(uiState.totalAmount) { formatSalesColumnCompactRupiah(uiState.totalAmount) }
    val paidCompact = remember(uiState.totalPaid) { formatSalesColumnCompactRupiah(uiState.totalPaid) }
    val activeText = formatHistoryCountLabel(activeReceivables.size.toLong(), "nota")

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = uiState.customerName,
                style = ownerTextStyle(
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .cssLineBoxHeight(22.dp)
                    .testTag("receivable-detail-hero-customer")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = statusText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(16.dp)
                        .testTag("receivable-detail-hero-status")
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = phoneOrLabel,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerOnGreenMuted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .cssLineBoxHeight(18.dp)
                    .testTag("receivable-detail-hero-phone")
            )

            Text(
                text = "${uiState.receivables.size} nota tercatat",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerOnGreenMuted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        OwnerHistoryHeroSummary(
            totalLabel = if (allPaid) "Sisa tagihan" else "Sisa piutang",
            totalAmount = uiState.totalRemaining.coerceAtLeast(BigDecimal.ZERO),
            totalTestTag = "receivable-detail-hero-amount",
            metrics = listOf(
                OwnerHistoryHeroMetric("Total tagihan", totalCompact, "receivable-detail-hero-total"),
                OwnerHistoryHeroMetric("Sudah dibayar", paidCompact, "receivable-detail-hero-paid"),
                OwnerHistoryHeroMetric("Nota aktif", activeText, "receivable-detail-hero-active")
            ),
            isTablet = isTablet
        )
    }
}

@Composable
private fun DetailPiutangUnavailableState(
    uiState: ReceivableCustomerDetailUiState,
    onRetry: () -> Unit
) {
    when {
        uiState.isLoading -> DetailStrukSkeleton()
        uiState.errorMessage != null -> CatalogErrorPanel(
            message = uiState.errorMessage,
            retryTestTag = "receivable-detail-retry",
            onRetry = onRetry
        )
    }
}

@Composable
private fun DetailPiutangSummarySection(
    uiState: ReceivableCustomerDetailUiState,
    today: LocalDate,
    onPayAllClick: () -> Unit,
    onQuickBillClick: () -> Unit
) {
    val allPaid = uiState.totalRemaining <= BigDecimal.ZERO
    val hasOverdue = uiState.receivables.any { item ->
        item.remainingAmount > BigDecimal.ZERO &&
            runCatching { LocalDate.parse(item.dueDate.take(10)) }.getOrNull()?.isBefore(today) == true
    }
    val remainingColor = when {
        allPaid -> Brand
        hasOverdue -> FieldErrorColor
        else -> OwnerAmberInk
    }
    val summaryStatusLabel = when {
        allPaid -> "Semua lunas"
        hasOverdue -> "Ada lewat tempo"
        else -> "Belum lunas"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DetailLedgerActionChip(
                label = "Bayar semua",
                icon = OwnerIcons.Wallet,
                enabled = !allPaid,
                isPrimary = !allPaid,
                onClick = onPayAllClick,
                testTag = "receivable-detail-pay-all-btn",
                modifier = Modifier.weight(1f)
            )
            DetailLedgerActionChip(
                label = "Tagih cepat",
                icon = OwnerIcons.Receipt,
                enabled = true,
                isPrimary = false,
                onClick = onQuickBillClick,
                testTag = "receivable-detail-quick-bill-btn",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ringkasan piutang",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                modifier = Modifier
                    .cssLineBoxHeight(20.dp)
                    .semantics { heading() }
            )
            Text(
                text = summaryStatusLabel,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = remainingColor
                ),
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        DetailLedgerSummaryRow(
            label = "Pelanggan",
            value = uiState.customerName,
            valueWeight = FontWeight.Medium,
            valueTestTag = "receivable-detail-summary-name"
        )
        DetailLedgerDivider()
        DetailLedgerSummaryRow(
            label = "Telepon",
            value = uiState.customerPhone.ifBlank { "-" },
            valueColor = if (uiState.customerPhone.isBlank()) Muted else Ink,
            valueWeight = FontWeight.Normal,
            valueTestTag = "receivable-detail-summary-phone"
        )
        DetailLedgerDivider()
        DetailLedgerSummaryRow(
            label = "Total tagihan",
            value = formatRupiahWhole(uiState.totalAmount),
            valueTestTag = "receivable-detail-summary-total"
        )
        DetailLedgerDivider()
        DetailLedgerSummaryRow(
            label = "Sudah dibayar",
            value = formatRupiahWhole(uiState.totalPaid),
            valueColor = Brand,
            valueTestTag = "receivable-detail-summary-paid"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerBorder)
        )

        DetailLedgerSummaryRow(
            label = "Sisa piutang",
            value = formatRupiahWhole(uiState.totalRemaining.coerceAtLeast(BigDecimal.ZERO)),
            labelWeight = FontWeight.SemiBold,
            labelColor = Ink,
            valueColor = remainingColor,
            valueWeight = FontWeight.Bold,
            valueSize = 16.sp,
            valueTestTag = "receivable-detail-summary-remaining"
        )
    }
}

private fun LazyListScope.detailPiutangRecordItems(
    uiState: ReceivableCustomerDetailUiState,
    today: LocalDate,
    horizontalPadding: Dp,
    onPayReceivable: (Receivable) -> Unit
) {
    item(key = "receivable-detail-invoices-header") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceWhite)
                .padding(horizontal = horizontalPadding)
        ) {
            Spacer(modifier = Modifier.height(28.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Daftar nota piutang",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(20.dp)
                        .semantics { heading() }
                )
                Text(
                    text = "${uiState.receivables.size} nota",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("receivable-detail-invoice-count")
                )
            }
            if (uiState.receivables.isEmpty()) {
                Text(
                    text = "Belum ada nota piutang untuk pelanggan ini.",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    ),
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
    }

    if (uiState.receivables.isNotEmpty()) {
        itemsIndexed(
            items = uiState.receivables,
            key = { _, r -> "receivable-invoice-${r.id}" }
        ) { index, receivable ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding)
            ) {
                DetailPiutangInvoiceRow(
                    receivable = receivable,
                    today = today,
                    onPayClick = { onPayReceivable(receivable) }
                )
                if (index < uiState.receivables.lastIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 60.dp)
                            .height(1.dp)
                            .background(OwnerDivider)
                    )
                }
            }
        }
    }

    item(key = "receivable-detail-payments-header") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceWhite)
                .padding(horizontal = horizontalPadding)
        ) {
            Spacer(modifier = Modifier.height(32.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Riwayat pembayaran",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(20.dp)
                        .semantics { heading() }
                )
                Text(
                    text = "${uiState.payments.size} transaksi",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("receivable-detail-payment-count")
                )
            }
            if (uiState.payments.isEmpty()) {
                Text(
                    text = "Belum ada pembayaran tercatat untuk pelanggan ini.",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    ),
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
    }

    if (uiState.payments.isNotEmpty()) {
        itemsIndexed(
            items = uiState.payments,
            key = { _, p -> "receivable-payment-${p.id}" }
        ) { index, payment ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding)
            ) {
                DetailPiutangPaymentRow(
                    payment = payment,
                    today = today
                )
                if (index < uiState.payments.lastIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 60.dp)
                            .height(1.dp)
                            .background(OwnerDivider)
                    )
                }
            }
        }
    }

    if (uiState.receivables.isNotEmpty() || uiState.payments.isNotEmpty()) {
        item(key = "receivable-detail-footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding)
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                ListFooterState(
                    status = PelangganFooterStatus.END_OF_LIST,
                    onRetry = {},
                    loadingText = "Memuat rincian...",
                    endText = "Semua nota dan pembayaran sudah ditampilkan",
                    footerTestTag = "receivable-detail-footer",
                    retryTestTag = "receivable-detail-footer-retry"
                )
            }
        }
    }
}

@Composable
private fun DetailPiutangInvoiceRow(
    receivable: Receivable,
    today: LocalDate,
    onPayClick: () -> Unit
) {
    val isPaid = receivable.remainingAmount <= BigDecimal.ZERO || receivable.status.equals("PAID", ignoreCase = true)
    val title = remember(receivable) { resolveReceivableInvoiceDisplayTitle(receivable) }
    val amountText = remember(receivable.remainingAmount, isPaid) {
        if (isPaid) "Rp 0" else formatRupiahWhole(receivable.remainingAmount)
    }
    val subtitleText = remember(receivable.amount, receivable.dueDate, today, isPaid) {
        if (isPaid) {
            "Tagihan ${formatRupiahWhole(receivable.amount)}"
        } else {
            "${formatSalesColumnCompactRupiah(receivable.amount)} \u00B7 Tempo ${formatReceivableShortDate(receivable.dueDate, today)}"
        }
    }
    val (statusText, statusColor, dotColor) = remember(receivable.remainingAmount, receivable.dueDate, receivable.status, today) {
        resolveReceivableRowStatusSpec(receivable, today)
    }
    val iconTint = when (statusColor) {
        FieldErrorColor -> FieldErrorColor
        OwnerAmberInk -> OwnerAmberInk
        else -> Brand
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .let { mod ->
                if (!isPaid) {
                    mod.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Bayar nota",
                        onClick = onPayClick
                    )
                } else {
                    mod
                }
            }
            .padding(vertical = 16.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$title, $subtitleText, Sisa $amountText, $statusText"
            }
            .testTag("receivable-detail-invoice-${receivable.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(48.dp)) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Receipt,
                    tint = iconTint,
                    size = 22.dp
                )
            }

            OwnerHistoryStatusDot(
                color = dotColor,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = title,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = amountText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = subtitleText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .cssLineBoxHeight(18.dp)
                )

                Text(
                    text = statusText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )
            }
        }

        if (!isPaid) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.ChevronRight,
                    tint = Muted,
                    size = 20.dp
                )
            }
        }
    }
}

@Composable
private fun DetailPiutangPaymentRow(
    payment: ReceivablePaymentHistory,
    today: LocalDate
) {
    val dateText = remember(payment.paymentDate, payment.paidAt, today) {
        val raw = payment.paymentDate.ifBlank { payment.paidAt }
        formatReceivableShortDate(raw, today)
    }
    val statusText = if (payment.isReversed) "Dibatalkan" else "Berhasil"
    val statusColor = if (payment.isReversed) FieldErrorColor else Brand
    val amountText = remember(payment.amount) { formatRupiahWhole(payment.amount) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(vertical = 16.dp)
            .testTag("receivable-detail-payment-${payment.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceWhite)
                .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Banknote,
                tint = Brand,
                size = 22.dp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = payment.paymentNumber,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = amountText,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$dateText \u00B7 ${payment.method.uppercase(Locale.ROOT)}",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .cssLineBoxHeight(18.dp)
                )

                Text(
                    text = statusText,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun DetailLedgerActionChip(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    isPrimary: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val containerColor = SurfaceWhite
    val borderColor = when {
        !enabled -> OwnerBorder
        isPrimary -> Brand
        else -> OwnerBorder
    }
    val contentColor = when {
        !enabled -> Muted
        isPrimary -> Brand
        else -> Ink
    }

    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = contentColor,
            size = 18.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(18.dp)
        )
    }
}

@Composable
internal fun DetailLedgerDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
internal fun DetailLedgerSummaryRow(
    label: String,
    value: String,
    labelWeight: FontWeight = FontWeight.Normal,
    labelColor: Color = Muted,
    valueColor: Color = Ink,
    valueWeight: FontWeight = FontWeight.Medium,
    valueSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    valueTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = labelWeight,
                color = labelColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(min = 110.dp)
                .cssLineBoxHeight(20.dp)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = valueSize,
                lineHeight = 20.sp,
                fontWeight = valueWeight,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .let { if (valueTestTag != null) it.testTag(valueTestTag) else it }
        )
    }
}

internal fun sampleReferenceOwnerDetailPiutangState(
    today: LocalDate = LocalDate.of(2026, 12, 2)
): ReceivableCustomerDetailUiState {
    val receivables = sampleReferenceOwnerReceivables(today).take(2)
    val payments = listOf(
        ReceivablePaymentHistory(
            id = "pay-1",
            paymentNumber = "PAY-20261124-001",
            receivableId = "rcv-1",
            customerId = "cust-1",
            customerName = "TB Sumber Rejeki",
            transactionId = "TRX-20261120-001",
            source = "SALE",
            amount = BigDecimal("750000"),
            method = "transfer",
            reference = "TRF-9012",
            notes = "Cicilan tahap 1",
            paidAt = "2026-11-24T09:15:00Z",
            paymentDate = today.minusDays(8).toString(),
            entryType = "PAYMENT",
            reversedPaymentId = null,
            receivedBy = "u1",
            receivedByName = "Petugas Kasir",
            balanceBefore = BigDecimal("2500000"),
            balanceAfter = BigDecimal("1750000"),
            isReversed = false,
            receivableStatus = "PARTIAL",
            receivableRemainingAmount = BigDecimal("1750000")
        )
    )
    return ReceivableCustomerDetailUiState(
        isLoading = false,
        customerPhone = "0800-0000-0000",
        receivables = receivables,
        payments = payments
    )
}

@Preview(
    name = "Owner Detail Piutang - Ponsel",
    widthDp = 390,
    heightDp = 960,
    showBackground = true
)
@Composable
internal fun OwnerDetailPiutangPhonePreview() {
    TbterminalappTheme {
        val today = LocalDate.of(2026, 12, 2)
        OwnerDetailPiutangRoute(
            uiState = sampleReferenceOwnerDetailPiutangState(today),
            onRetry = {},
            onPayAllClick = {},
            onPayReceivable = {},
            onQuickBillClick = {},
            onDismissMessage = {},
            onBack = {},
            onDashboardClick = {},
            onReceivablesClick = {},
            today = today
        )
    }
}

@Preview(
    name = "Owner Detail Piutang - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerDetailPiutangTabletPreview() {
    TbterminalappTheme {
        val today = LocalDate.of(2026, 12, 2)
        OwnerDetailPiutangRoute(
            uiState = sampleReferenceOwnerDetailPiutangState(today),
            onRetry = {},
            onPayAllClick = {},
            onPayReceivable = {},
            onQuickBillClick = {},
            onDismissMessage = {},
            onBack = {},
            onDashboardClick = {},
            onReceivablesClick = {},
            today = today
        )
    }
}
