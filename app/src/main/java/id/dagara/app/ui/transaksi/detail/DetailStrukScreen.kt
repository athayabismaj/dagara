package id.dagara.app.ui.transaksi.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.oldReceiptNumber
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.common.today
import id.dagara.app.ui.components.notifications.FailureBox
import id.dagara.app.ui.components.notifications.WarningBox
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.detail.components.DetailCorrectionButtons
import id.dagara.app.ui.transaksi.detail.components.DetailEntityHeader
import id.dagara.app.ui.transaksi.detail.components.DetailItemsCard
import id.dagara.app.ui.transaksi.detail.components.DetailKeyValueCard
import id.dagara.app.ui.transaksi.detail.components.DetailQuickActionsBar
import id.dagara.app.ui.transaksi.detail.components.DetailSectionTitle
import id.dagara.app.ui.transaksi.detail.components.DetailTotalHeroCard
import id.dagara.app.ui.transaksi.detail.components.buildInfoRows
import id.dagara.app.ui.transaksi.detail.components.buildPaymentRows
import id.dagara.app.ui.transaksi.detail.components.formatMarginPercent
import id.dagara.app.ui.transaksi.formatQtyClean
import id.dagara.app.ui.transaksi.formatRoundedRupiah
import id.dagara.app.ui.transaksi.formatSaleMethodsLabel
import id.dagara.app.ui.transaksi.isWalkInCustomer
import id.dagara.app.ui.transaksi.resolveSaleStatusDisplay
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

/** Tambahan halaman kasir pada layar yang dipakai bersama pemilik. */
@Immutable
internal class KasirDetailExtras(
    /** Pengganti bagian Koreksi milik pemilik. */
    val correction: @Composable () -> Unit,
    /** Lembar koreksi dan hasilnya. */
    val sheets: @Composable () -> Unit = {},
)

@Composable
internal fun DetailStrukScreen(
    transaction: CashTransactionDetail?,
    isLoading: Boolean,
    errorMessage: String?,
    offlineDataLabel: String?,
    isServerActionsDisabled: Boolean,
    serverActionsDisabledMessage: String?,
    canViewMargin: Boolean,
    canVoid: Boolean,
    canRefund: Boolean,
    canPayReceivable: Boolean,
    canOpenCustomer: Boolean,
    canReorder: Boolean,
    failure: String? = null,
    note: String? = null,
    onCloseFailure: () -> Unit = {},
    onCloseNote: () -> Unit = {},
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onCopyReceiptNo: (String) -> Unit,
    onWhatsAppClick: () -> Unit,
    onPdfClick: () -> Unit,
    onDeliveryOrderClick: () -> Unit,
    onShareClick: () -> Unit,
    onPrintClick: () -> Unit,
    onPayReceivableClick: () -> Unit,
    onCustomerClick: ((String) -> Unit)?,
    onReorderClick: (() -> Unit)?,
    onVoidClick: () -> Unit,
    onRefundClick: () -> Unit,
    zone: ZoneId = LocalBusinessZone.current,
    today: LocalDate = zone.today(),
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
    kasir: KasirDetailExtras? = null,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val scrollState = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scrollState.value > 8 } }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    val statusDisplay = transaction?.let { resolveSaleStatusDisplay(it.status, colors) }
    val isFinalCancelled = transaction != null && (
        transaction.status.equals("VOIDED", ignoreCase = true) ||
            transaction.status.equals("VOID", ignoreCase = true) ||
            transaction.status.equals("REFUNDED", ignoreCase = true) ||
            transaction.status.equals("REFUND", ignoreCase = true)
        )
    val showBottomPrintBar = transaction != null && !isFinalCancelled

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("detail-struk-screen"),
    ) {
        val isTablet = maxWidth >= 600.dp
        val gutter = if (isTablet) 32.dp else 16.dp

        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = colors.headerSidebarBilahBawah,
                shadowElevation = if (isScrolled) 4.dp else 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                            .padding(start = if (isTablet) 22.dp else 6.dp, end = if (isTablet) 32.dp else 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isTablet) 8.dp else 4.dp),
                    ) {
                        HeaderIconButton(
                            icon = KeuanganIcons.ChevronLeft,
                            description = "Kembali",
                            tint = colors.teks,
                            colors = colors,
                            onClick = onBack,
                            testTag = "detail-struk-back-btn",
                        )
                        Text(
                            text = "Detail struk",
                            style = keuanganTextStyle(
                                fontSize = if (isTablet) 20.sp else 17.sp,
                                lineHeight = if (isTablet) 28.sp else 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.teks,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                }
            }

            failure?.let {
                FailureBox(it, colors, Modifier.padding(start = gutter, end = gutter, top = 12.dp), "detail-struk-failure", onClose = onCloseFailure)
            }
            note?.let {
                WarningBox(it, colors, onCloseNote, Modifier.padding(start = gutter, end = gutter, top = 12.dp), "detail-struk-note")
            }

            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                when {
                    isLoading && transaction == null -> Column(
                        modifier = Modifier.widthIn(max = 944.dp).fillMaxSize().padding(top = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
                    }
                    transaction == null -> EmptyStateBlock(
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        title = "Detail struk gagal dimuat",
                        message = errorMessage ?: "Periksa internet, lalu coba lagi.",
                        actionLabel = "Coba lagi",
                        onAction = onRetry,
                        colors = colors,
                        actionTestTag = "detail-struk-retry-btn",
                    )
                    else -> {
                        val walkIn = isWalkInCustomer(transaction.customerName)
                        val customerDisplay = if (walkIn) "Pelanggan umum" else transaction.customerName!!.trim()
                        val (paymentRows, emphasized) = remember(transaction) { buildPaymentRows(transaction) }
                        val infoRows = remember(transaction, today, zone) { buildInfoRows(transaction, today, zone, isForCashier = kasir != null) }
                        val totalQty = remember(transaction.items) {
                            transaction.items.fold(BigDecimal.ZERO) { acc, it -> acc.add(it.quantity) }
                        }

                        Column(
                            modifier = Modifier
                                .widthIn(max = 944.dp)
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(horizontal = gutter, vertical = if (isTablet) 24.dp else 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (!offlineDataLabel.isNullOrBlank()) {
                                Text(
                                    text = offlineDataLabel,
                                    style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .testTag("detail-struk-offline-label"),
                                )
                            }

                            DetailEntityHeader(
                                name = customerDisplay,
                                numberLabel = transaction.receiptNumber(),
                                oldNumber = transaction.oldReceiptNumber(),
                                useReceiptIcon = walkIn,
                                colors = colors,
                                onCopyNumber = { onCopyReceiptNo(transaction.receiptNumber()) },
                                testTag = "detail-struk-copy-number",
                            )

                            DetailTotalHeroCard(
                                label = "Total penjualan",
                                amountText = formatRoundedRupiah(transaction.total),
                                status = statusDisplay!!,
                                footerText = transaction.heroFooter(),
                                secondaryFooterText = if (isServerActionsDisabled) serverActionsDisabledMessage else null,
                                secondaryFooterColor = colors.teksPeringatan,
                                colors = colors,
                                testTag = "detail-struk-hero",
                            )

                            DetailQuickActionsBar(
                                colors = colors,
                                onWhatsAppClick = onWhatsAppClick,
                                onPdfClick = onPdfClick,
                                onDeliveryOrderClick = onDeliveryOrderClick,
                                onShareClick = onShareClick,
                            )

                            if (canPayReceivable || (canReorder && onReorderClick != null)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (canPayReceivable) {
                                        PrimarySheetButton(
                                            label = "Bayar piutang",
                                            enabled = !isServerActionsDisabled,
                                            colors = colors,
                                            onClick = onPayReceivableClick,
                                            testTag = "detail-struk-pay-receivable-btn",
                                            icon = Icons.Outlined.Wallet,
                                            height = 44.dp,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (canReorder && onReorderClick != null) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(1.dp, colors.garisHeader, RoundedCornerShape(10.dp))
                                                .background(colors.permukaan)
                                                .clickable(role = Role.Button, onClick = onReorderClick)
                                                .testTag("detail-struk-reorder-btn"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Replay,
                                                contentDescription = null,
                                                tint = colors.tautan,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text(
                                                text = "Beli lagi",
                                                style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan),
                                            )
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DetailSectionTitle(
                                    title = "Barang",
                                    trailing = "${transaction.items.size} macam · ${formatQtyClean(totalQty)} satuan",
                                    colors = colors,
                                )
                                DetailItemsCard(items = transaction.items, colors = colors)
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DetailSectionTitle(title = "Pembayaran", colors = colors)
                                DetailKeyValueCard(
                                    rows = paymentRows,
                                    emphasizedLabels = emphasized,
                                    colors = colors,
                                )
                            }

                            if (canViewMargin && (transaction.totalCogs != null || transaction.grossProfit != null)) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.testTag("detail-struk-margin-section"),
                                ) {
                                    DetailSectionTitle(
                                        title = "Modal dan laba",
                                        trailing = "Hanya terlihat oleh pemilik",
                                        colors = colors,
                                    )
                                    val marginRows = buildList {
                                        transaction.totalCogs?.let { add("Modal (HPP)" to formatRoundedRupiah(it)) }
                                        transaction.grossProfit?.let { profit ->
                                            val pct = formatMarginPercent(profit, transaction.taxableBase)
                                            val valueText = if (pct != null) {
                                                "${formatRoundedRupiah(profit)} ($pct)"
                                            } else {
                                                formatRoundedRupiah(profit)
                                            }
                                            add("Laba kotor" to valueText)
                                        }
                                    }
                                    DetailKeyValueCard(
                                        rows = marginRows,
                                        valueColorByLabel = transaction.grossProfit?.takeIf { it < BigDecimal.ZERO }?.let {
                                            mapOf("Laba kotor" to colors.merah)
                                        }.orEmpty(),
                                        colors = colors,
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DetailSectionTitle(title = "Info transaksi", colors = colors)
                                val customerId = transaction.customerId
                                DetailKeyValueCard(
                                    rows = infoRows,
                                    clickableLabel = if (canOpenCustomer && customerId != null && onCustomerClick != null) "Pelanggan" else null,
                                    onClickableRowClick = customerId?.let { id -> { onCustomerClick?.invoke(id) } },
                                    colors = colors,
                                )
                            }

                            if (kasir != null) {
                                kasir.correction()
                            } else if (!isFinalCancelled && (canVoid || canRefund)) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DetailSectionTitle(title = "Koreksi", colors = colors)
                                    DetailCorrectionButtons(
                                        canVoid = canVoid,
                                        canRefund = canRefund,
                                        disabled = isServerActionsDisabled,
                                        colors = colors,
                                        onVoidClick = onVoidClick,
                                        onRefundClick = onRefundClick,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }

            if (showBottomPrintBar) {
                Surface(
                    color = colors.permukaan,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = gutter, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            PrimarySheetButton(
                                label = if (kasir == null) "Cetak struk" else "Cetak ulang",
                                enabled = true,
                                colors = colors,
                                onClick = onPrintClick,
                                testTag = "detail-struk-print-btn",
                                icon = Icons.Outlined.Print,
                                height = 52.dp,
                                cornerRadius = 12.dp,
                                modifier = Modifier.widthIn(max = 880.dp),
                            )
                        }
                    }
                }
            }
        }

    }
}

/** Kalimat di bawah total. Untuk refund yang disebut uang yang kembali, karena nota tempo hanya mengembalikan yang sudah dibayar. */
internal fun CashTransactionDetail.heroFooter(): String {
    val remaining = remainingAmount()
    val refunded = refundedAmount
    return when {
        status.equals("VOIDED", ignoreCase = true) -> "Transaksi ini sudah dibatalkan."
        status.equals("REFUNDED", ignoreCase = true) && refunded == null -> "Transaksi ini sudah direfund penuh."
        status.equals("REFUNDED", ignoreCase = true) && refunded != null ->
            if (refunded > BigDecimal.ZERO) "${formatRoundedRupiah(refunded)} sudah dikembalikan ke pembeli." else "Transaksi ini sudah direfund. Tidak ada uang yang dikembalikan."
        remaining > BigDecimal.ZERO -> "Dibayar ${formatRoundedRupiah(paidAmount)} · sisa ${formatRoundedRupiah(remaining)}"
        else -> "Dibayar ${formatSaleMethodsLabel(paymentMethods).lowercase()} ${formatRoundedRupiah(paidAmount)}"
    }
}
