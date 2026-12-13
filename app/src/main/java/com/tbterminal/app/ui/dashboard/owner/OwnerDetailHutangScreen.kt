package com.tbterminal.app.ui.dashboard.owner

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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.SupplierPayable
import com.tbterminal.app.ui.auth.DotsPattern
import com.tbterminal.app.ui.auth.RingsPattern
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.LocalBackofficePageNavigation
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.payables.SupplierDebtDetailUiState
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerOnGreenMuted
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val DetailHutangWibZone = ZoneId.of("Asia/Jakarta")
private val DetailHutangOverdueDotColor = Color(0xFFE11D48)

internal fun resolveSupplierPayableDisplayTitle(payable: SupplierPayable): String {
    payable.payableNumber?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
    payable.purchaseNumber?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
    val purchaseRef = payable.purchaseId.trim()
    if (purchaseRef.isNotEmpty() && !purchaseRef.matches(Regex("[0-9a-fA-F-]{32,}"))) return purchaseRef
    val shortId = payable.id.trim().takeLast(6).uppercase(Locale.ROOT)
    return if (shortId.isNotEmpty()) "NOTA-$shortId" else "Nota hutang"
}

private fun resolvePayableRowStatusSpec(
    payable: SupplierPayable,
    today: LocalDate
): Triple<String, Color, Color> {
    if (payable.remainingAmount <= BigDecimal.ZERO || payable.status.equals("lunas", ignoreCase = true)) {
        return Triple("Lunas", Brand, OwnerHistoryLunasDotColor)
    }
    val due = runCatching { LocalDate.parse(payable.dueDate.take(10)) }.getOrNull()
    return when {
        due != null && due.isBefore(today) ->
            Triple("Lewat tempo", FieldErrorColor, DetailHutangOverdueDotColor)
        due != null && due.isEqual(today) ->
            Triple("Tempo hari ini", OwnerAmberInk, OwnerHistoryAmberDotColor)
        payable.status.equals("sebagian", ignoreCase = true) ->
            Triple("Sebagian", OwnerAmberInk, OwnerHistoryAmberDotColor)
        else ->
            Triple("Belum lunas", OwnerAmberInk, OwnerHistoryAmberDotColor)
    }
}

/**
 * Route Owner untuk halaman Detail Hutang Supplier yang selaras dengan Detail Piutang:
 * hero hijau sisa hutang + status & 3 metrik, aksi Bayar hutang (white bg + thin green border),
 * ringkasan hutang, serta daftar nota hutang supplier.
 */
@Composable
internal fun OwnerDetailHutangRoute(
    uiState: SupplierDebtDetailUiState,
    onRetry: () -> Unit,
    onPayPayable: (SupplierPayable) -> Unit,
    onDismissMessage: () -> Unit,
    onBack: (() -> Unit)?,
    onDashboardClick: () -> Unit,
    onSupplierDebtsClick: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(DetailHutangWibZone),
    listState: LazyListState = rememberLazyListState(),
    onReversePayment: ((com.tbterminal.app.data.model.SupplierPaymentEntry) -> Unit)? = null,
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: onBack ?: onSupplierDebtsClick
    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                onSupplierDebtsClick()
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU ->
                destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }

    BackHandler { navigateBack() }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerDetailHutangScreen(
            uiState = uiState,
            today = today,
            listState = listState,
            onBack = navigateBack,
            onRetry = onRetry,
            onPayPayable = onPayPayable,
            onNavSelect = handleNavSelect,
            onReversePayment = onReversePayment,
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
                    .testTag("supplier-debt-detail-toast")
            )
        }
    }
}

@Composable
internal fun OwnerDetailHutangScreen(
    uiState: SupplierDebtDetailUiState,
    today: LocalDate,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPayPayable: (SupplierPayable) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onReversePayment: ((com.tbterminal.app.data.model.SupplierPaymentEntry) -> Unit)? = null,
) {
    val showContent = !uiState.isLoading && (uiState.errorMessage == null || uiState.payables.isNotEmpty())

    OwnerSecondaryLazyDetailScaffold(
        title = "Detail hutang",
        listTestTag = "supplier-debt-detail-lazy-list",
        topBar = {
            OwnerSecondaryBackTopBar(
                title = "Detail hutang",
                onBack = onBack,
                backTestTag = "supplier-debt-detail-back-btn"
            )
        },
        summaryContent = { isTablet ->
            DetailHutangHeroSummary(
                uiState = uiState,
                today = today,
                isTablet = isTablet
            )
        },
        onNavSelect = onNavSelect,
        listState = listState,
        activeNavDestination = DashboardNavDestination.KEUANGAN,
        modifier = modifier.testTag("owner-detail-hutang-screen")
    ) { isTablet ->
        val horizontalPadding = if (isTablet) 0.dp else 21.dp
        if (!showContent) {
            item(key = "supplier-debt-detail-unavailable") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                ) {
                    DetailHutangUnavailableState(
                        uiState = uiState,
                        onRetry = onRetry
                    )
                }
            }
        } else {
            item(key = "supplier-debt-detail-summary") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                ) {
                    DetailHutangSummarySection(
                        uiState = uiState,
                        today = today,
                        onPayPayable = onPayPayable
                    )
                }
            }

            detailHutangRecordItems(
                uiState = uiState,
                today = today,
                horizontalPadding = horizontalPadding,
                onPayPayable = onPayPayable,
                onReversePayment = onReversePayment,
            )
        }
    }
}

@Composable
private fun DetailHutangHeroSummary(
    uiState: SupplierDebtDetailUiState,
    today: LocalDate,
    isTablet: Boolean
) {
    if (uiState.isLoading && uiState.payables.isEmpty()) {
        OwnerHistoryHeroSummary(
            totalLabel = "Memuat hutang...",
            totalAmount = BigDecimal.ZERO,
            totalTestTag = "supplier-debt-detail-hero-amount",
            metrics = listOf(
                OwnerHistoryHeroMetric("Total tagihan", "Rp 0", "supplier-debt-detail-hero-total"),
                OwnerHistoryHeroMetric("Sudah dibayar", "Rp 0", "supplier-debt-detail-hero-paid"),
                OwnerHistoryHeroMetric("Nota aktif", "0 nota", "supplier-debt-detail-hero-active")
            ),
            isTablet = isTablet
        )
        return
    }

    val activePayables = uiState.payables.filter { it.remainingAmount > BigDecimal.ZERO }
    val hasOverdue = activePayables.any { item ->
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
        hasOverdue -> DetailHutangOverdueDotColor
        else -> OwnerHistoryAmberDotColor
    }

    val supplierMetaLabel = if (activePayables.isNotEmpty()) {
        "${activePayables.size} nota aktif"
    } else {
        "Supplier terdaftar"
    }
    val totalCompact = remember(uiState.totalAmount) { formatSalesColumnCompactRupiah(uiState.totalAmount) }
    val paidCompact = remember(uiState.totalPaid) { formatSalesColumnCompactRupiah(uiState.totalPaid) }
    val activeText = formatHistoryCountLabel(activePayables.size.toLong(), "nota")

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = uiState.supplierName,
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
                    .testTag("supplier-debt-detail-hero-supplier")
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
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("supplier-debt-detail-hero-status")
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
                text = supplierMetaLabel,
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
            )

            Text(
                text = "${uiState.payables.size} nota tercatat",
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
            totalLabel = if (allPaid) "Sisa tagihan" else "Sisa hutang",
            totalAmount = uiState.totalRemaining.coerceAtLeast(BigDecimal.ZERO),
            totalTestTag = "supplier-debt-detail-hero-amount",
            metrics = listOf(
                OwnerHistoryHeroMetric("Total tagihan", totalCompact, "supplier-debt-detail-hero-total"),
                OwnerHistoryHeroMetric("Sudah dibayar", paidCompact, "supplier-debt-detail-hero-paid"),
                OwnerHistoryHeroMetric("Nota aktif", activeText, "supplier-debt-detail-hero-active")
            ),
            isTablet = isTablet
        )
    }
}

@Composable
private fun DetailHutangUnavailableState(
    uiState: SupplierDebtDetailUiState,
    onRetry: () -> Unit
) {
    when {
        uiState.isLoading -> DetailStrukSkeleton()
        uiState.errorMessage != null -> CatalogErrorPanel(
            message = uiState.errorMessage,
            retryTestTag = "supplier-debt-detail-retry",
            onRetry = onRetry
        )
    }
}

@Composable
private fun DetailHutangSummarySection(
    uiState: SupplierDebtDetailUiState,
    today: LocalDate,
    onPayPayable: (SupplierPayable) -> Unit
) {
    val activePayables = remember(uiState.payables) {
        uiState.payables
            .filter { it.remainingAmount > BigDecimal.ZERO }
            .sortedWith(compareBy<SupplierPayable> { it.dueDate }.thenBy { it.createdAt })
    }
    val nextPayable = activePayables.firstOrNull()
    val allPaid = nextPayable == null || uiState.totalRemaining <= BigDecimal.ZERO
    val hasOverdue = activePayables.any { item ->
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
        DetailLedgerActionChip(
            label = if (allPaid) "Semua hutang lunas" else "Bayar hutang",
            icon = OwnerIcons.Wallet,
            enabled = !allPaid,
            isPrimary = !allPaid,
            onClick = { nextPayable?.let(onPayPayable) },
            testTag = "supplier-debt-detail-pay-btn",
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ringkasan hutang",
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
            label = "Supplier",
            value = uiState.supplierName,
            valueWeight = FontWeight.Medium,
            valueTestTag = "supplier-debt-detail-summary-name"
        )
        DetailLedgerDivider()
        DetailLedgerSummaryRow(
            label = "Jumlah nota",
            value = "${uiState.payables.size} nota (${activePayables.size} aktif)",
            valueWeight = FontWeight.Normal,
            valueTestTag = "supplier-debt-detail-summary-count"
        )
        DetailLedgerDivider()
        DetailLedgerSummaryRow(
            label = "Total tagihan",
            value = formatRupiahWhole(uiState.totalAmount),
            valueTestTag = "supplier-debt-detail-summary-total"
        )
        DetailLedgerDivider()
        DetailLedgerSummaryRow(
            label = "Sudah dibayar",
            value = formatRupiahWhole(uiState.totalPaid),
            valueColor = Brand,
            valueTestTag = "supplier-debt-detail-summary-paid"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerBorder)
        )

        DetailLedgerSummaryRow(
            label = "Sisa hutang",
            value = formatRupiahWhole(uiState.totalRemaining.coerceAtLeast(BigDecimal.ZERO)),
            labelWeight = FontWeight.SemiBold,
            labelColor = Ink,
            valueColor = remainingColor,
            valueWeight = FontWeight.Bold,
            valueSize = 16.sp,
            valueTestTag = "supplier-debt-detail-summary-remaining"
        )
    }
}

private fun LazyListScope.detailHutangRecordItems(
    uiState: SupplierDebtDetailUiState,
    today: LocalDate,
    horizontalPadding: Dp,
    onPayPayable: (SupplierPayable) -> Unit,
    onReversePayment: ((com.tbterminal.app.data.model.SupplierPaymentEntry) -> Unit)? = null,
) {
    item(key = "supplier-debt-detail-invoices-header") {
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
                    text = "Daftar nota hutang",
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
                    text = "${uiState.payables.size} nota",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(18.dp)
                        .testTag("supplier-debt-detail-invoice-count")
                )
            }
            if (uiState.payables.isEmpty()) {
                Text(
                    text = "Belum ada nota hutang untuk supplier ini.",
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

    if (uiState.payables.isNotEmpty()) {
        itemsIndexed(
            items = uiState.payables,
            key = { _, p -> "supplier-debt-invoice-${p.id}" }
        ) { index, payable ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding)
            ) {
                DetailHutangPayableRow(
                    payable = payable,
                    today = today,
                    onPayClick = { onPayPayable(payable) }
                )
                if (index < uiState.payables.lastIndex) {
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

        item(key = "supplier-debt-detail-footer") {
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
                    endText = "Semua nota hutang sudah ditampilkan",
                    footerTestTag = "supplier-debt-detail-footer",
                    retryTestTag = "supplier-debt-detail-footer-retry"
                )
            }
        }
    }

    if (uiState.payments.isNotEmpty()) {
        item(key = "supplier-debt-payments-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding)
            ) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Riwayat pembayaran (${uiState.payments.size})",
                    style = ownerTextStyle(16.sp, 20.sp, FontWeight.SemiBold, Ink),
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
        itemsIndexed(
            items = uiState.payments,
            key = { _, entry -> "supplier-payment-history-${entry.id}" },
        ) { _, entry ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = horizontalPadding, vertical = 5.dp),
            ) {
                SupplierPaymentEntryRow(
                    entry = entry,
                    isLatestReversible = onReversePayment != null && entry.id == uiState.latestReversiblePaymentId,
                    onReverseClick = { onReversePayment?.invoke(entry) },
                )
            }
        }
    }
}

@Composable
private fun DetailHutangPayableRow(
    payable: SupplierPayable,
    today: LocalDate,
    onPayClick: () -> Unit
) {
    val isPaid = payable.remainingAmount <= BigDecimal.ZERO || payable.status.equals("lunas", ignoreCase = true)
    val title = remember(payable) { resolveSupplierPayableDisplayTitle(payable) }
    val amountText = remember(payable.remainingAmount, isPaid) {
        if (isPaid) "Rp 0" else formatRupiahWhole(payable.remainingAmount)
    }
    val subtitleText = remember(payable.amount, payable.dueDate, today, isPaid) {
        if (isPaid) {
            "Tagihan ${formatRupiahWhole(payable.amount)}"
        } else {
            "${formatSalesColumnCompactRupiah(payable.amount)} \u00B7 Tempo ${formatReceivableShortDate(payable.dueDate, today)}"
        }
    }
    val (statusText, statusColor, dotColor) = remember(payable.remainingAmount, payable.dueDate, payable.status, today) {
        resolvePayableRowStatusSpec(payable, today)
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
                        onClickLabel = "Bayar nota hutang",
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
            .testTag("supplier-debt-detail-invoice-${payable.id}"),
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

internal fun sampleReferenceOwnerDetailHutangState(
    today: LocalDate = LocalDate.of(2026, 12, 2)
): SupplierDebtDetailUiState = SupplierDebtDetailUiState(
    isLoading = false,
    payables = sampleReferenceOwnerSupplierPayables(today).take(2)
)

@Preview(
    name = "Owner Detail Hutang - Ponsel",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerDetailHutangPhonePreview() {
    TbterminalappTheme {
        val today = LocalDate.of(2026, 12, 2)
        OwnerDetailHutangRoute(
            uiState = sampleReferenceOwnerDetailHutangState(today),
            onRetry = {},
            onPayPayable = {},
            onDismissMessage = {},
            onBack = {},
            onDashboardClick = {},
            onSupplierDebtsClick = {},
            today = today
        )
    }
}

@Preview(
    name = "Owner Detail Hutang - Tablet",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerDetailHutangTabletPreview() {
    TbterminalappTheme {
        val today = LocalDate.of(2026, 12, 2)
        OwnerDetailHutangRoute(
            uiState = sampleReferenceOwnerDetailHutangState(today),
            onRetry = {},
            onPayPayable = {},
            onDismissMessage = {},
            onBack = {},
            onDashboardClick = {},
            onSupplierDebtsClick = {},
            today = today
        )
    }
}
