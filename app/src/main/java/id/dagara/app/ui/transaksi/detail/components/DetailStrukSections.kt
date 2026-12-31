package id.dagara.app.ui.transaksi.detail.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Outbox
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.oldReceiptNumber
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.printer.DELIVERY_FEE_LABEL
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_LABEL
import id.dagara.app.data.printer.receiptTotals
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.data.transactions.moneyToReturn
import id.dagara.app.ui.components.notifications.rememberCopiedFlag
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.formatRelativeDateTime
import id.dagara.app.ui.keuangan.shared.nameInitials
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.TransaksiStatusDisplay
import id.dagara.app.ui.transaksi.detail.goodsLabel
import id.dagara.app.ui.transaksi.formatDynamicTaxLabel
import id.dagara.app.ui.transaksi.formatPaymentMethodId
import id.dagara.app.ui.transaksi.formatQtyClean
import id.dagara.app.ui.transaksi.formatReviewFlagLabel
import id.dagara.app.ui.transaksi.isBusinessHoursFlag
import id.dagara.app.ui.transaksi.formatRoundedRupiah
import id.dagara.app.ui.transaksi.formatSaleMethodsLabel
import id.dagara.app.ui.transaksi.isWalkInCustomer
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun DetailEntityHeader(
    name: String,
    numberLabel: String,
    useReceiptIcon: Boolean,
    colors: DagaraColorTokens,
    onCopyNumber: () -> Unit,
    testTag: String,
    oldNumber: String? = null,
) {
    val copied = rememberCopiedFlag()
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.disentuh),
            contentAlignment = Alignment.Center,
        ) {
            if (useReceiptIcon) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                    contentDescription = null,
                    tint = colors.teksKedua,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(
                    text = nameInitials(name),
                    style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.teks),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = name,
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button) {
                        onCopyNumber()
                        copied.mark()
                    }
                    .padding(end = 4.dp, top = 1.dp, bottom = 1.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = numberLabel,
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = if (copied.isCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    contentDescription = if (copied.isCopied) "Disalin" else "Salin nomor",
                    tint = colors.teksKedua,
                    modifier = Modifier.size(13.dp),
                )
            }
            oldNumber?.let {
                Text(
                    text = "No. lama: $it",
                    style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua, tabularNumbers = true),
                    modifier = Modifier.testTag("detail-struk-old-number"),
                )
            }
        }
    }
}

@Composable
internal fun DetailTotalHeroCard(
    label: String,
    amountText: String,
    status: TransaksiStatusDisplay,
    footerText: String,
    secondaryFooterText: String? = null,
    secondaryFooterColor: Color? = null,
    colors: DagaraColorTokens,
    testTag: String,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (status.showDot) {
                        Box(
                            modifier = Modifier.size(6.dp).clip(CircleShape).background(status.color),
                        )
                    }
                    Text(
                        text = status.label,
                        style = keuanganTextStyle(
                            13.sp,
                            18.sp,
                            if (status.showDot) FontWeight.SemiBold else FontWeight.Medium,
                            status.color,
                        ),
                    )
                }
            }
            Text(
                text = amountText,
                style = keuanganTextStyle(
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (status.isStruckThrough) colors.teksKedua else colors.teks,
                    tabularNumbers = true,
                ).copy(
                    textDecoration = if (status.isStruckThrough) TextDecoration.LineThrough else TextDecoration.None,
                ),
            )
            Text(
                text = footerText,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            )
            if (!secondaryFooterText.isNullOrBlank()) {
                Text(
                    text = secondaryFooterText,
                    style = keuanganTextStyle(
                        13.sp,
                        18.sp,
                        FontWeight.Medium,
                        secondaryFooterColor ?: colors.teksKedua,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun DetailQuickActionsBar(
    colors: DagaraColorTokens,
    onWhatsAppClick: () -> Unit,
    onPdfClick: () -> Unit,
    onDeliveryOrderClick: () -> Unit,
    onShareClick: () -> Unit,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().testTag("detail-struk-quick-actions"),
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(72.dp)) {
            QuickActionButton(
                icon = Icons.AutoMirrored.Outlined.Chat,
                label = "WhatsApp",
                colors = colors,
                onClick = onWhatsAppClick,
                modifier = Modifier.weight(1f).testTag("detail-struk-action-wa"),
            )
            VerticalDivider(thickness = 1.dp, color = colors.garis)
            QuickActionButton(
                icon = Icons.Outlined.Description,
                label = "Faktur PDF",
                colors = colors,
                onClick = onPdfClick,
                modifier = Modifier.weight(1f).testTag("detail-struk-action-pdf"),
            )
            VerticalDivider(thickness = 1.dp, color = colors.garis)
            QuickActionButton(
                icon = Icons.Outlined.LocalShipping,
                label = "Surat jalan",
                colors = colors,
                onClick = onDeliveryOrderClick,
                modifier = Modifier.weight(1f).testTag("detail-struk-action-sj"),
            )
            VerticalDivider(thickness = 1.dp, color = colors.garis)
            QuickActionButton(
                icon = Icons.Outlined.Share,
                label = "Bagikan",
                colors = colors,
                onClick = onShareClick,
                modifier = Modifier.weight(1f).testTag("detail-struk-action-share"),
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Column(
        modifier = modifier
            .height(72.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = keuanganTextStyle(12.sp, 16.sp, FontWeight.SemiBold, colors.teks),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun DetailSectionTitle(
    title: String,
    trailing: String? = null,
    colors: DagaraColorTokens,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = title,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua),
            )
        }
    }
}

@Composable
internal fun DetailItemsCard(
    items: List<CashTransactionItem>,
    colors: DagaraColorTokens,
) {
    ListCard(colors = colors) {
        items.forEachIndexed { idx, item ->
            if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.productName.ifBlank { "Produk" },
                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val unitPart = item.unitName?.takeIf(String::isNotBlank)?.let { " $it" }.orEmpty()
                    Text(
                        text = "${formatQtyClean(item.quantity)}$unitPart × ${formatRoundedRupiah(item.priceAtTransaction)}",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                    )
                    item.note?.trim()?.takeIf(String::isNotBlank)?.let { note ->
                        Text(
                            text = note,
                            style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                            maxLines = 2,
                        )
                    }
                }
                Text(
                    text = formatRoundedRupiah(item.subtotal),
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun DetailKeyValueCard(
    rows: List<Pair<String, String>>,
    emphasizedLabels: Set<String> = emptySet(),
    valueColorByLabel: Map<String, Color> = emptyMap(),
    clickableLabel: String? = null,
    onClickableRowClick: (() -> Unit)? = null,
    colors: DagaraColorTokens,
) {
    ListCard(colors = colors) {
        rows.forEachIndexed { idx, (label, value) ->
            if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
            val isStrong = label in emphasizedLabels
            val isClickable = clickableLabel != null && label == clickableLabel && onClickableRowClick != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = keuanganTextStyle(
                        14.sp,
                        20.sp,
                        if (isStrong) FontWeight.SemiBold else FontWeight.Normal,
                        if (isStrong) colors.teks else colors.teksKedua,
                    ),
                )
                Spacer(modifier = Modifier.width(16.dp))
                if (isClickable) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button, onClick = onClickableRowClick!!)
                            .padding(vertical = 2.dp, horizontal = 2.dp)
                            .testTag("detail-kv-link-$label"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = value,
                            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                        )
                        Icon(
                            imageVector = KeuanganIcons.ChevronRight,
                            contentDescription = null,
                            tint = colors.tautan,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    Text(
                        text = value,
                        style = keuanganTextStyle(
                            14.sp,
                            20.sp,
                            if (isStrong) FontWeight.Bold else FontWeight.Medium,
                            valueColorByLabel[label] ?: colors.teks,
                            tabularNumbers = true,
                        ),
                        textAlign = TextAlign.End,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DetailCorrectionButtons(
    canVoid: Boolean,
    canRefund: Boolean,
    disabled: Boolean,
    colors: DagaraColorTokens,
    onVoidClick: () -> Unit,
    onRefundClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (canVoid) {
            CorrectionActionRow(
                icon = Icons.AutoMirrored.Outlined.Undo,
                label = "Batalkan transaksi",
                tint = colors.merah,
                enabled = !disabled,
                colors = colors,
                onClick = onVoidClick,
                testTag = "detail-struk-void-btn",
            )
        }
        if (canRefund) {
            CorrectionActionRow(
                icon = Icons.Outlined.Outbox,
                label = "Refund penuh",
                tint = colors.teks,
                enabled = !disabled,
                colors = colors,
                onClick = onRefundClick,
                testTag = "detail-struk-refund-btn",
            )
        }
    }
}

@Composable
internal fun CorrectionActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    val activeTint = if (enabled) tint else colors.teksKedua.copy(alpha = 0.5f)
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = activeTint, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, activeTint),
            )
        }
    }
}

internal fun buildPaymentRows(tx: CashTransactionDetail): Pair<List<Pair<String, String>>, Set<String>> {
    val rows = mutableListOf<Pair<String, String>>()
    val totals = tx.receiptTotals()
    rows += "Subtotal" to formatRoundedRupiah(totals.subtotal)

    if (totals.hasDiscount) {
        rows += "Diskon" to "−${formatRoundedRupiah(totals.itemDiscount + totals.noteDiscount)}"
    }

    val taxLabel = formatDynamicTaxLabel(tx)
    if (taxLabel != null) {
        if (tx.taxableBase > BigDecimal.ZERO) {
            rows += "DPP" to formatRoundedRupiah(tx.taxableBase)
        }
        rows += taxLabel to formatRoundedRupiah(tx.taxAmount)
    }

    if (tx.roundingAmount.compareTo(BigDecimal.ZERO) != 0) {
        val sign = if (tx.roundingAmount > BigDecimal.ZERO) "+" else "−"
        rows += "Pembulatan tunai" to "$sign${formatRoundedRupiah(tx.roundingAmount.abs())}"
    }

    if (totals.deliveryFeeInTotal > BigDecimal.ZERO) {
        rows += DELIVERY_FEE_LABEL to "+${formatRoundedRupiah(totals.deliveryFeeInTotal)}"
    }
    rows += "Total" to formatRoundedRupiah(tx.total)
    if (totals.deliveryFeeOutsideTotal > BigDecimal.ZERO) {
        rows += DELIVERY_FEE_OUTSIDE_TOTAL_LABEL to formatRoundedRupiah(totals.deliveryFeeOutsideTotal)
    }

    val isCash = tx.paymentMethods.any { it.lowercase() in setOf("cash", "tunai") } || tx.amountTendered > BigDecimal.ZERO
    val atSale = tx.moneyToReturn()
    val paidAtSale = if (atSale.isEmpty()) tx.paidAmount else atSale.sumOf { it.amount }
    if (atSale.size > 1) {
        atSale.forEach { rows += formatPaymentMethodId(it.method) to formatRoundedRupiah(it.amount) }
    }
    if (isCash) {
        val cash = atSale.firstOrNull { it.isCash }?.amount ?: paidAtSale
        rows += "Uang diterima" to formatRoundedRupiah(if (tx.amountTendered > BigDecimal.ZERO) tx.amountTendered else cash)
        rows += "Kembalian" to formatRoundedRupiah(tx.changeAmount.coerceAtLeast(BigDecimal.ZERO))
    } else if (atSale.size <= 1) {
        rows += "Dibayar" to formatRoundedRupiah(paidAtSale)
    }
    val installments = tx.paidAmount - paidAtSale
    if (installments > BigDecimal.ZERO) {
        rows += "Cicilan piutang" to formatRoundedRupiah(installments)
    }
    val remaining = tx.remainingAmount()
    if (remaining > BigDecimal.ZERO && ReversalType.ofFinalStatus(tx.status) == null) {
        rows += "Sisa piutang" to formatRoundedRupiah(remaining)
    }

    return rows to setOf("Total")
}

internal fun buildInfoRows(
    tx: CashTransactionDetail,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
    /** Kasir juga melihat waktu koreksinya dan nasib barangnya. */
    isForCashier: Boolean = false,
): List<Pair<String, String>> = buildList {
    add("Tanggal" to formatRelativeDateTime(tx.createdAt, today, zone))
    add("Kasir" to (tx.cashierName?.ifBlank { "-" } ?: "-"))
    add("Metode" to formatSaleMethodsLabel(tx.paymentMethods))
    add("No. struk" to tx.receiptNumber())
    tx.oldReceiptNumber()?.let { add("No. lama" to it) }
    if (!isWalkInCustomer(tx.customerName)) {
        add("Pelanggan" to tx.customerName!!.trim())
    }
    val (hoursFlags, reviewFlags) = tx.flags.partition(::isBusinessHoursFlag)
    if (hoursFlags.isNotEmpty()) add("Waktu jual" to "Di luar jam buka")
    if (reviewFlags.isNotEmpty()) {
        add("Perlu ditinjau" to reviewFlags.joinToString(", ", transform = ::formatReviewFlagLabel))
    }
    if (tx.status.equals("VOIDED", ignoreCase = true) || tx.status.equals("VOID", ignoreCase = true)) {
        tx.voidNumber?.takeIf(String::isNotBlank)?.let { add("No. pembatalan" to it) }
        tx.voidedAt?.takeIf { isForCashier }?.let { add("Dibatalkan pada" to formatRelativeDateTime(it, today, zone)) }
        tx.voidedByName?.takeIf(String::isNotBlank)?.let { add("Dibatalkan oleh" to it) }
        tx.voidReason?.takeIf(String::isNotBlank)?.let { add("Alasan pembatalan" to it) }
    }
    if (tx.status.equals("REFUNDED", ignoreCase = true) || tx.status.equals("REFUND", ignoreCase = true)) {
        tx.refundNumber?.takeIf(String::isNotBlank)?.let { add("No. refund" to it) }
        tx.refundedAt?.takeIf { isForCashier }?.let { add("Direfund pada" to formatRelativeDateTime(it, today, zone)) }
        tx.refundRequestedByName?.takeIf(String::isNotBlank)?.let { add("Direfund oleh" to it) }
        tx.refundReason?.takeIf(String::isNotBlank)?.let { add("Alasan refund" to it) }
        RefundDisposition.entries.firstOrNull { isForCashier && it.apiValue.equals(tx.refundDisposition, ignoreCase = true) }?.let { add("Barangnya" to it.goodsLabel) }
    }
}

internal fun formatMarginPercent(profit: BigDecimal, revenue: BigDecimal): String? {
    if (revenue <= BigDecimal.ZERO) return null
    val pct = profit.multiply(BigDecimal(100))
        .divide(revenue, 1, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
        .replace('.', ',')
    return "$pct%"
}
