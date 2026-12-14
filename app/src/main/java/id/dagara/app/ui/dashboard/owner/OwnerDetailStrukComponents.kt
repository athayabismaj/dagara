package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.printer.DeliveryOrderFormatter
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.salestransactions.activeCheckoutPayments
import id.dagara.app.ui.salestransactions.computeNoteDiscount
import id.dagara.app.ui.salestransactions.formatReceiptPaymentMethod
import id.dagara.app.ui.salestransactions.formatTransactionQty
import id.dagara.app.ui.salestransactions.formatTransactionQtyWithOptionalUnit
import id.dagara.app.ui.salestransactions.hasVisibleTax
import id.dagara.app.ui.salestransactions.resolveSummaryTotalUnitLabel
import id.dagara.app.ui.salestransactions.taxRateLabel
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

private val RECEIPT_DETAIL_WIB_ZONE = ZoneId.of("Asia/Jakarta")
private val ReceiptHeroLunasDotColor = Color(0xFF8FE3BD)
private val ReceiptHeroAmberDotColor = Color(0xFFF2C14E)
private val ReceiptHeroVoidDotColor = Color(0xFFFCA5A5)

@Immutable
internal data class OwnerReceiptStatusStyle(
    val label: String,
    val dotColor: Color,
    val isVoided: Boolean,
    val isRefunded: Boolean,
    val isSettled: Boolean
)

@Immutable
internal data class OwnerReceiptBreakdown(
    val statusStyle: OwnerReceiptStatusStyle,
    val grossSubtotal: BigDecimal,
    val totalItemSubtotal: BigDecimal,
    val itemDiscount: BigDecimal,
    val noteDiscount: BigDecimal,
    val deliveryFee: BigDecimal,
    val hasTax: Boolean,
    val isIncludeTax: Boolean,
    val taxLabelText: String,
    val taxableBase: BigDecimal,
    val taxAmount: BigDecimal,
    val roundingAmount: BigDecimal,
    val total: BigDecimal,
    val paidAmount: BigDecimal,
    val rawRemainingAmount: BigDecimal,
    val heroRemainingAmount: BigDecimal,
    val tenderedAmount: BigDecimal,
    val changeAmount: BigDecimal,
    val isCash: Boolean,
    val paymentMethodSummary: String,
    val checkoutPayments: List<TransactionPaymentDetail>,
    val deliveryInfo: DeliveryOrderFormatter.DeliveryParsedInfo,
    val plainNote: String?,
    val itemSummaryLabel: String
)

internal fun resolveOwnerReceiptStatusStyle(
    status: String,
    rawRemaining: BigDecimal
): OwnerReceiptStatusStyle {
    val lower = status.trim().lowercase(Locale.ROOT)
    return when {
        lower in setOf("voided", "void", "cancelled", "dibatalkan") -> OwnerReceiptStatusStyle(
            label = "Batal / Void",
            dotColor = ReceiptHeroVoidDotColor,
            isVoided = true,
            isRefunded = false,
            isSettled = false
        )
        lower in setOf("refunded", "refund") -> OwnerReceiptStatusStyle(
            label = "Refund",
            dotColor = ReceiptHeroVoidDotColor,
            isVoided = false,
            isRefunded = true,
            isSettled = false
        )
        rawRemaining <= BigDecimal.ZERO -> OwnerReceiptStatusStyle(
            label = "Lunas",
            dotColor = ReceiptHeroLunasDotColor,
            isVoided = false,
            isRefunded = false,
            isSettled = true
        )
        lower in setOf("dp", "partial", "pending") -> OwnerReceiptStatusStyle(
            label = "DP",
            dotColor = ReceiptHeroAmberDotColor,
            isVoided = false,
            isRefunded = false,
            isSettled = false
        )
        else -> OwnerReceiptStatusStyle(
            label = "Hutang",
            dotColor = ReceiptHeroAmberDotColor,
            isVoided = false,
            isRefunded = false,
            isSettled = false
        )
    }
}

internal fun extractPlainReceiptNote(notes: String?): String? {
    val raw = notes?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val cleanedLines = raw.lines()
        .mapNotNull { line ->
            val trimmedLine = line.trim()
            if (trimmedLine.isEmpty()) {
                null
            } else {
                val tagIndex = trimmedLine.indexOf("[PENGIRIMAN]", ignoreCase = true)
                when {
                    tagIndex < 0 -> trimmedLine
                    tagIndex == 0 -> null
                    else -> trimmedLine.substring(0, tagIndex).trim().takeIf { it.isNotEmpty() }
                }
            }
        }
    return cleanedLines.joinToString("\n").trim().takeIf { it.isNotEmpty() }
}

internal fun resolveOwnerReceiptBreakdown(transaction: CashTransactionDetail): OwnerReceiptBreakdown {
    val rawRemaining = transaction.remainingAmount()
    val statusStyle = resolveOwnerReceiptStatusStyle(transaction.status, rawRemaining)
    val heroRemaining = if (statusStyle.isVoided || statusStyle.isRefunded) {
        BigDecimal.ZERO
    } else {
        rawRemaining
    }

    val grossSubtotal = transaction.items.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.priceAtTransaction.multiply(item.quantity))
    }
    val totalItemSubtotal = transaction.items.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.subtotal)
    }
    val itemDiscount = grossSubtotal.subtract(totalItemSubtotal).coerceAtLeast(BigDecimal.ZERO)
    val deliveryInfo = DeliveryOrderFormatter.parseDeliveryInfo(transaction.notes)
    val deliveryFee = deliveryInfo.deliveryFeeText
        ?.replace("Rp", "", ignoreCase = true)
        ?.replace(".", "")
        ?.replace(",", ".")
        ?.trim()
        ?.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val noteDiscount = transaction.computeNoteDiscount(totalItemSubtotal, deliveryFee)

    val checkoutPayments = transaction.activeCheckoutPayments()
    val isSettled = rawRemaining <= BigDecimal.ZERO
    val effectiveMethods = when {
        checkoutPayments.isNotEmpty() -> checkoutPayments.map { it.method }.distinct()
        isSettled -> transaction.paymentMethods
            .filterNot { it.lowercase(Locale.ROOT) in setOf("hutang", "credit", "dp", "down_payment") }
            .ifEmpty { listOf("tunai") }
        else -> transaction.paymentMethods.ifEmpty { listOf("tunai") }
    }
    val paymentMethodSummary = effectiveMethods.joinToString(" + ") { formatReceiptPaymentMethod(it) }
    val isCash = effectiveMethods.any {
        it.equals("tunai", ignoreCase = true) || it.equals("cash", ignoreCase = true)
    }
    val tenderedAmount = when {
        transaction.amountTendered > BigDecimal.ZERO -> transaction.amountTendered
        isCash && transaction.paidAmount > BigDecimal.ZERO -> transaction.paidAmount
        else -> BigDecimal.ZERO
    }

    val totalQty = transaction.items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.quantity) }
    val qtyText = formatTransactionQty(totalQty)
    val unitLabel = resolveSummaryTotalUnitLabel(transaction.items)
    val itemSummaryLabel = buildString {
        append("${transaction.items.size} macam")
        if (transaction.items.isNotEmpty()) {
            append(" \u00B7 $qtyText")
            if (unitLabel.isNotBlank()) append(" $unitLabel")
        }
    }

    return OwnerReceiptBreakdown(
        statusStyle = statusStyle,
        grossSubtotal = grossSubtotal,
        totalItemSubtotal = totalItemSubtotal,
        itemDiscount = itemDiscount,
        noteDiscount = noteDiscount,
        deliveryFee = deliveryFee,
        hasTax = transaction.hasVisibleTax(),
        isIncludeTax = transaction.taxMode.equals("INCLUDE", ignoreCase = true),
        taxLabelText = transaction.taxRateLabel(),
        taxableBase = transaction.taxableBase,
        taxAmount = transaction.taxAmount,
        roundingAmount = transaction.roundingAmount,
        total = transaction.total.coerceAtLeast(BigDecimal.ZERO),
        paidAmount = transaction.paidAmount.coerceAtLeast(BigDecimal.ZERO),
        rawRemainingAmount = rawRemaining,
        heroRemainingAmount = heroRemaining,
        tenderedAmount = tenderedAmount,
        changeAmount = transaction.changeAmount.coerceAtLeast(BigDecimal.ZERO),
        isCash = isCash,
        paymentMethodSummary = paymentMethodSummary,
        checkoutPayments = checkoutPayments,
        deliveryInfo = deliveryInfo,
        plainNote = extractPlainReceiptNote(transaction.notes),
        itemSummaryLabel = itemSummaryLabel
    )
}

internal fun formatOwnerReceiptDateTime(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "-"
    runCatching {
        val zdt = OffsetDateTime.parse(trimmed).atZoneSameInstant(RECEIPT_DETAIL_WIB_ZONE)
        val dateText = formatIndonesianDateShort(zdt.toLocalDate())
        val timeText = String.format(Locale.ROOT, "%02d:%02d", zdt.hour, zdt.minute)
        return "$dateText, $timeText"
    }
    runCatching {
        val zdt = Instant.parse(trimmed).atZone(RECEIPT_DETAIL_WIB_ZONE)
        val dateText = formatIndonesianDateShort(zdt.toLocalDate())
        val timeText = String.format(Locale.ROOT, "%02d:%02d", zdt.hour, zdt.minute)
        return "$dateText, $timeText"
    }
    runCatching {
        val ldt = LocalDateTime.parse(trimmed)
        val dateText = formatIndonesianDateShort(ldt.toLocalDate())
        val timeText = String.format(Locale.ROOT, "%02d:%02d", ldt.hour, ldt.minute)
        return "$dateText, $timeText"
    }
    runCatching {
        val date = LocalDate.parse(trimmed.take(10))
        return formatIndonesianDateShort(date)
    }
    return trimmed
}

@Composable
internal fun DetailStrukTopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val title = "Detail struk"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val startOutsetPx = 12.dp.roundToPx()
                val expandedWidth = if (constraints.hasBoundedWidth) {
                    constraints.maxWidth + startOutsetPx
                } else {
                    constraints.maxWidth
                }
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = if (constraints.hasFixedWidth) expandedWidth else 0,
                        maxWidth = expandedWidth,
                        minHeight = constraints.minHeight,
                        maxHeight = constraints.maxHeight
                    )
                )
                val layoutWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                layout(layoutWidth, placeable.height) {
                    placeable.placeRelative(x = -startOutsetPx, y = 0)
                }
            }
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onBack
                )
                .semantics { contentDescription = "Kembali" }
                .testTag("detail-receipt-back-btn"),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronLeft,
                tint = OnBrand,
                size = 24.dp
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            var maxTitleWidthPx by remember { mutableIntStateOf(0) }
            val titleSize = remember(maxTitleWidthPx, density.fontScale) {
                if (maxTitleWidthPx <= 0) {
                    18.sp
                } else {
                    listOf(18f, 17f, 16f, 15f, 14f, 13f).firstOrNull { sizeSp ->
                        textMeasurer.measure(
                            text = title,
                            style = ownerTextStyle(
                                fontSize = sizeSp.sp,
                                lineHeight = if (sizeSp == 18f) 22.sp else (sizeSp * 1.22f).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OnBrand,
                                letterSpacing = (-0.01).em
                            ),
                            maxLines = 1,
                            softWrap = false
                        ).size.width <= maxTitleWidthPx
                    }?.sp ?: 13.sp
                }
            }
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = titleSize,
                    lineHeight = if (titleSize == 18.sp) 22.sp else (titleSize.value * 1.22f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand,
                    letterSpacing = (-0.01).em
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { maxTitleWidthPx = it.width }
                    .semantics { heading() }
            )
        }
    }
}

@Composable
internal fun DetailStrukQuickActionStrip(
    onWhatsAppClick: () -> Unit,
    onPrintPdfClick: () -> Unit,
    onDeliveryOrderClick: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuickActionCircleItem(
            label = "WhatsApp",
            icon = Icons.AutoMirrored.Outlined.Chat,
            iconTint = Brand,
            containerColor = Color(0xFFEAF5F0),
            borderColor = Brand.copy(alpha = 0.25f),
            onClick = onWhatsAppClick,
            modifier = Modifier
                .weight(1f)
                .testTag("receipt-action-whatsapp")
        )
        QuickActionCircleItem(
            label = "Cetak PDF",
            icon = Icons.Outlined.PictureAsPdf,
            iconTint = Ink,
            containerColor = ChipBg,
            borderColor = OwnerBorder,
            onClick = onPrintPdfClick,
            modifier = Modifier
                .weight(1f)
                .testTag("receipt-action-pdf")
        )
        QuickActionCircleItem(
            label = "Surat jalan",
            icon = Icons.Outlined.LocalShipping,
            iconTint = Ink,
            containerColor = ChipBg,
            borderColor = OwnerBorder,
            onClick = onDeliveryOrderClick,
            modifier = Modifier
                .weight(1f)
                .testTag("receipt-action-delivery-order")
        )
        QuickActionCircleItem(
            label = "Bagikan",
            icon = Icons.Outlined.Share,
            iconTint = Ink,
            containerColor = ChipBg,
            borderColor = OwnerBorder,
            onClick = onShareClick,
            modifier = Modifier
                .weight(1f)
                .testTag("receipt-action-share")
        )
    }
}

@Composable
private fun QuickActionCircleItem(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    containerColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            ),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun ReceiptDetailHeroHeader(
    transaction: CashTransactionDetail?,
    breakdown: OwnerReceiptBreakdown?,
    isLoading: Boolean,
    onCopyReceiptNo: (String) -> Unit,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    if (transaction == null || breakdown == null) {
        Column(modifier = modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(20.dp))
            Spacer(modifier = Modifier.height(20.dp))
            OwnerHistoryHeroSummary(
                totalLabel = if (isLoading) "Memuat detail struk..." else "Total penjualan",
                totalAmount = BigDecimal.ZERO,
                totalTestTag = "detail-receipt-total-amount",
                metrics = listOf(
                    OwnerHistoryHeroMetric("Dibayar", "Rp 0", "detail-receipt-paid"),
                    OwnerHistoryHeroMetric("Sisa piutang", "Rp 0", "detail-receipt-receivable")
                ),
                isTablet = isTablet
            )
        }
        return
    }

    val rawReceiptNo = transaction.receiptNumber().trim()
    val hasReceiptNo = rawReceiptNo.isNotEmpty()
    val receiptDisplay = if (hasReceiptNo) rawReceiptNo else "Tanpa nomor struk"

    Column(modifier = modifier.fillMaxWidth()) {
        OwnerReceiptStatusLine(
            statusStyle = breakdown.statusStyle,
            receiptDisplay = receiptDisplay,
            canCopyReceipt = hasReceiptNo,
            onCopyClick = { if (hasReceiptNo) onCopyReceiptNo(rawReceiptNo) }
        )

        Spacer(modifier = Modifier.height(20.dp))

        OwnerHistoryHeroSummary(
            totalLabel = "Total penjualan",
            totalAmount = breakdown.total,
            totalTestTag = "detail-receipt-total-amount",
            metrics = listOf(
                OwnerHistoryHeroMetric(
                    label = "Dibayar",
                    value = formatSalesColumnCompactRupiah(breakdown.paidAmount),
                    valueTestTag = "detail-receipt-paid"
                ),
                OwnerHistoryHeroMetric(
                    label = "Sisa piutang",
                    value = formatSalesColumnCompactRupiah(breakdown.heroRemainingAmount),
                    valueTestTag = "detail-receipt-receivable"
                )
            ),
            isTablet = isTablet
        )
    }
}

@Composable
internal fun OwnerReceiptStatusLine(
    statusStyle: OwnerReceiptStatusStyle,
    receiptDisplay: String,
    canCopyReceipt: Boolean,
    onCopyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    var rowWidthPx by remember { mutableIntStateOf(0) }
    val statusAndFixedWidthPx = remember(statusStyle.label, canCopyReceipt, density.fontScale) {
        val statusW = textMeasurer.measure(
            text = "${statusStyle.label} \u00B7 ",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnBrand
            ),
            maxLines = 1,
            softWrap = false
        ).size.width
        val extraPx = with(density) { (8.dp + 16.dp + if (canCopyReceipt) 28.dp else 0.dp).roundToPx() }
        statusW + extraPx
    }
    val availableReceiptPx = (rowWidthPx - statusAndFixedWidthPx).coerceAtLeast(1)
    val receiptTextSize = remember(receiptDisplay, rowWidthPx, availableReceiptPx, density.fontScale) {
        if (rowWidthPx <= 0) {
            14.sp
        } else {
            listOf(14f, 13f, 12f, 11f).firstOrNull { sizeSp ->
                textMeasurer.measure(
                    text = receiptDisplay,
                    style = ownerTextStyle(
                        fontSize = sizeSp.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerOnGreenMuted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    softWrap = false
                ).size.width <= availableReceiptPx
            }?.sp ?: 11.sp
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { rowWidthPx = it.width },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(statusStyle.dotColor)
                .testTag("detail-receipt-status-dot")
        )
        Text(
            text = statusStyle.label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnBrand
            ),
            maxLines = 1,
            modifier = Modifier
                .cssLineBoxHeight(20.dp)
                .testTag("detail-receipt-status")
        )
        Text(
            text = "\u00B7",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerOnGreenMuted
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
        Text(
            text = receiptDisplay,
            style = ownerTextStyle(
                fontSize = receiptTextSize,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerOnGreenMuted,
                tabularNumbers = true
            ),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .cssLineBoxHeight(20.dp)
                .testTag("detail-receipt-number")
        )
        if (canCopyReceipt) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .wrapContentSize(align = Alignment.Center, unbounded = true)
                    .offset(x = (-4).dp)
                    .size(28.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onCopyClick
                    )
                    .semantics { contentDescription = "Salin nomor struk" }
                    .testTag("detail-receipt-copy-btn"),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Copy,
                    tint = OwnerOnGreenMuted,
                    size = 18.dp
                )
            }
        }
    }
}

@Composable
internal fun ReceiptInfoSection(
    transaction: CashTransactionDetail,
    breakdown: OwnerReceiptBreakdown,
    onCustomerClick: ((String) -> Unit)?
) {
    val customerDisplay = transaction.customerName?.trim()?.takeIf { it.isNotEmpty() } ?: "Pelanggan Umum"
    val customerId = transaction.customerId?.trim()?.takeIf { it.isNotEmpty() }
    val cashierDisplay = transaction.cashierName?.trim()?.takeIf { it.isNotEmpty() } ?: "-"
    val dateDisplay = formatOwnerReceiptDateTime(transaction.createdAt)

    Text(
        text = "Informasi transaksi",
        style = ownerTextStyle(
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ink
        ),
        modifier = Modifier
            .padding(bottom = 4.dp)
            .cssLineBoxHeight(20.dp)
            .semantics { heading() }
    )

    CustomerLinkInfoRow(
        customerName = customerDisplay,
        onClick = if (onCustomerClick != null && customerId != null) {
            { onCustomerClick(customerId) }
        } else {
            null
        }
    )

    ReceiptHairlineDivider()

    InfoRow(
        label = "Kasir",
        value = cashierDisplay,
        tabularValue = false,
        valueTestTag = "detail-receipt-cashier"
    )

    ReceiptHairlineDivider()

    InfoRow(
        label = "Tanggal",
        value = dateDisplay,
        tabularValue = true,
        valueTestTag = "detail-receipt-date"
    )

    ReceiptHairlineDivider()

    InfoRow(
        label = "Metode bayar",
        value = breakdown.paymentMethodSummary,
        tabularValue = false,
        valueTestTag = "detail-receipt-payment-method"
    )

    if (breakdown.plainNote != null) {
        ReceiptHairlineDivider()
        MultilineInfoRow(
            label = "Catatan",
            value = breakdown.plainNote,
            isPlaceholder = false,
            valueTestTag = "detail-receipt-notes"
        )
    }
}

@Composable
internal fun CustomerLinkInfoRow(
    customerName: String,
    onClick: (() -> Unit)?
) {
    val valueColor = if (onClick != null) Brand else Ink
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .let { base ->
                if (onClick != null) {
                    base.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                } else {
                    base
                }
            }
            .testTag("detail-receipt-customer-row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Pelanggan",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = customerName,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = valueColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .cssLineBoxHeight(20.dp)
                    .testTag("detail-receipt-customer")
            )

            if (onClick != null) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.ChevronRight,
                    tint = Brand,
                    size = 20.dp
                )
            }
        }
    }
}

@Composable
internal fun ReceiptDeliverySection(deliveryInfo: DeliveryOrderFormatter.DeliveryParsedInfo) {
    val rows = buildList {
        deliveryInfo.recipientPhone?.takeIf { it.isNotBlank() }?.let { add("Telepon penerima" to (it to false)) }
        deliveryInfo.address?.takeIf { it.isNotBlank() }?.let { add("Alamat kirim" to (it to true)) }
        deliveryInfo.courier?.takeIf { it.isNotBlank() }?.let { add("Kurir / Armada" to (it to false)) }
        deliveryInfo.vehiclePlate?.takeIf { it.isNotBlank() }?.let { add("No. polisi" to (it to false)) }
        deliveryInfo.specialInstructions?.takeIf { it.isNotBlank() }?.let { add("Instruksi kirim" to (it to true)) }
    }
    if (rows.isEmpty()) return

    Spacer(modifier = Modifier.height(28.dp))

    Text(
        text = "Informasi pengiriman",
        style = ownerTextStyle(
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ink
        ),
        modifier = Modifier
            .padding(bottom = 4.dp)
            .cssLineBoxHeight(20.dp)
            .semantics { heading() }
    )

    rows.forEachIndexed { index, (label, spec) ->
        if (index > 0) ReceiptHairlineDivider()
        val (value, isMultiline) = spec
        if (isMultiline) {
            MultilineInfoRow(
                label = label,
                value = value,
                isPlaceholder = false
            )
        } else {
            InfoRow(
                label = label,
                value = value,
                tabularValue = false
            )
        }
    }
}

@Composable
internal fun ReceiptLineItemsSection(
    items: List<CashTransactionItem>,
    summaryLabel: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Daftar barang",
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
            text = summaryLabel,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = Muted,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .cssLineBoxHeight(18.dp)
                .testTag("detail-receipt-item-count")
        )
    }

    if (items.isEmpty()) {
        Text(
            text = "Tidak ada item barang pada struk ini.",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            modifier = Modifier.padding(vertical = 16.dp)
        )
    } else {
        items.forEachIndexed { index, item ->
            ReceiptLineItemRow(item = item, index = index)
            if (index < items.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp)
                        .height(1.dp)
                        .background(OwnerDivider)
                )
            }
        }
    }
}

@Composable
internal fun ReceiptLineItemRow(
    item: CashTransactionItem,
    index: Int,
    modifier: Modifier = Modifier
) {
    val itemTitle = item.productName.trim().ifEmpty { "Barang #${item.productId.takeLast(4)}" }
    val qtyUnitText = formatTransactionQtyWithOptionalUnit(item.quantity, item.unitName)
    val unitPriceText = formatRupiahWhole(item.priceAtTransaction)
    val subtotalText = formatRupiahWhole(item.subtotal)
    val lineGross = item.priceAtTransaction.multiply(item.quantity)
    val lineDiscount = lineGross.subtract(item.subtotal).coerceAtLeast(BigDecimal.ZERO)
    val noteText = item.note?.trim()?.takeIf { it.isNotBlank() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(vertical = 16.dp)
            .testTag("detail-receipt-item-$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SurfaceWhite)
                .border(1.dp, OwnerBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Box,
                tint = Brand,
                size = 22.dp
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = itemTitle,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$qtyUnitText \u00D7 $unitPriceText",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (lineDiscount > BigDecimal.ZERO) {
                Text(
                    text = "Diskon -${formatRupiahWhole(lineDiscount)}",
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Brand,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (noteText != null) {
                Text(
                    text = "Catatan: $noteText",
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = subtotalText,
            style = ownerTextStyle(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                tabularNumbers = true
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
    }
}

@Composable
internal fun ReceiptPaymentBreakdownSection(
    transaction: CashTransactionDetail,
    breakdown: OwnerReceiptBreakdown
) {
    Text(
        text = "Rincian pembayaran",
        style = ownerTextStyle(
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ink
        ),
        modifier = Modifier
            .padding(bottom = 8.dp)
            .cssLineBoxHeight(20.dp)
            .semantics { heading() }
    )

    ReceiptBreakdownRow(
        label = "Subtotal",
        value = formatRupiahWhole(breakdown.grossSubtotal)
    )

    if (breakdown.itemDiscount > BigDecimal.ZERO) {
        ReceiptBreakdownRow(
            label = "Diskon item",
            value = "-${formatRupiahWhole(breakdown.itemDiscount)}",
            valueColor = Brand
        )
    }

    if (breakdown.noteDiscount > BigDecimal.ZERO) {
        ReceiptBreakdownRow(
            label = "Diskon nota",
            value = "-${formatRupiahWhole(breakdown.noteDiscount)}",
            valueColor = Brand
        )
    }

    if (breakdown.deliveryFee > BigDecimal.ZERO) {
        ReceiptBreakdownRow(
            label = "Ongkos kirim",
            value = "+${formatRupiahWhole(breakdown.deliveryFee)}"
        )
    }

    if (breakdown.hasTax) {
        if (breakdown.taxableBase > BigDecimal.ZERO) {
            ReceiptBreakdownRow(
                label = "DPP",
                value = formatRupiahWhole(breakdown.taxableBase)
            )
        }
        val taxLabel = if (breakdown.isIncludeTax) {
            "${breakdown.taxLabelText} (Sudah termasuk)"
        } else {
            breakdown.taxLabelText
        }
        val taxValue = if (breakdown.isIncludeTax) {
            formatRupiahWhole(breakdown.taxAmount)
        } else {
            "+${formatRupiahWhole(breakdown.taxAmount)}"
        }
        ReceiptBreakdownRow(
            label = taxLabel,
            value = taxValue
        )
    }

    if (breakdown.roundingAmount.compareTo(BigDecimal.ZERO) != 0) {
        val sign = if (breakdown.roundingAmount > BigDecimal.ZERO) "+" else "-"
        ReceiptBreakdownRow(
            label = "Pembulatan tunai",
            value = "$sign${formatRupiahWhole(breakdown.roundingAmount.abs())}"
        )
    }

    ReceiptHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))

    ReceiptBreakdownRow(
        label = "Total penjualan",
        value = formatRupiahWhole(breakdown.total),
        labelColor = Ink,
        valueColor = Ink,
        isBold = true,
        valueTestTag = "detail-receipt-summary-total"
    )

    if (breakdown.checkoutPayments.size > 1 ||
        breakdown.checkoutPayments.any { !it.reference.isNullOrBlank() }
    ) {
        breakdown.checkoutPayments.forEach { payment ->
            val refText = payment.reference?.trim()?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
            ReceiptBreakdownRow(
                label = "${formatReceiptPaymentMethod(payment.method)}$refText",
                value = formatRupiahWhole(payment.amount)
            )
        }
    }

    if (breakdown.tenderedAmount > BigDecimal.ZERO) {
        ReceiptBreakdownRow(
            label = "Uang diterima",
            value = formatRupiahWhole(breakdown.tenderedAmount)
        )
    } else if (breakdown.rawRemainingAmount > BigDecimal.ZERO || breakdown.paidAmount > BigDecimal.ZERO) {
        ReceiptBreakdownRow(
            label = if (breakdown.rawRemainingAmount > BigDecimal.ZERO) "Sudah dibayar" else "Dibayar",
            value = formatRupiahWhole(breakdown.paidAmount)
        )
    }

    if (breakdown.changeAmount > BigDecimal.ZERO ||
        (breakdown.isCash && breakdown.tenderedAmount >= breakdown.total)
    ) {
        ReceiptBreakdownRow(
            label = "Kembalian",
            value = formatRupiahWhole(breakdown.changeAmount),
            valueColor = Brand,
            isBold = true
        )
    }

    if (breakdown.rawRemainingAmount > BigDecimal.ZERO && !breakdown.statusStyle.isVoided && !breakdown.statusStyle.isRefunded) {
        ReceiptBreakdownRow(
            label = "Sisa piutang",
            value = formatRupiahWhole(breakdown.rawRemainingAmount),
            labelColor = OwnerAmberInk,
            valueColor = OwnerAmberInk,
            isBold = true,
            valueTestTag = "detail-receipt-summary-remaining"
        )
    }
}

@Composable
private fun ReceiptBreakdownRow(
    label: String,
    value: String,
    labelColor: Color = Muted,
    valueColor: Color = Ink,
    isBold: Boolean = false,
    valueTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = if (isBold) 15.sp else 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Normal,
                color = labelColor
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = if (isBold) 16.sp else 15.sp,
                lineHeight = 20.sp,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            modifier = Modifier
                .cssLineBoxHeight(20.dp)
                .let { if (valueTestTag != null) it.testTag(valueTestTag) else it }
        )
    }
}

@Composable
internal fun ReceiptVoidSection(transaction: CashTransactionDetail) {
    Spacer(modifier = Modifier.height(28.dp))
    Text(
        text = "Informasi pembatalan",
        style = ownerTextStyle(
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = FieldErrorColor
        ),
        modifier = Modifier
            .padding(bottom = 4.dp)
            .cssLineBoxHeight(20.dp)
            .semantics { heading() }
    )
    val rows = buildList<@Composable () -> Unit> {
        transaction.voidedAt?.takeIf { it.isNotBlank() }?.let { raw ->
            add { InfoRow(label = "Waktu batal", value = formatOwnerReceiptDateTime(raw), tabularValue = true) }
        }
        transaction.voidedByName?.takeIf { it.isNotBlank() }?.let { byName ->
            add { InfoRow(label = "Dibatalkan oleh", value = byName, tabularValue = false) }
        }
        transaction.voidReason?.takeIf { it.isNotBlank() }?.let { reason ->
            add {
                MultilineInfoRow(
                    label = "Alasan void",
                    value = reason,
                    isPlaceholder = false,
                    valueTestTag = "detail-receipt-void-reason"
                )
            }
        }
    }
    rows.forEachIndexed { index, row ->
        if (index > 0) ReceiptHairlineDivider()
        row()
    }
}

@Composable
internal fun ReceiptRefundSection(refund: TransactionRefundResult) {
    Spacer(modifier = Modifier.height(28.dp))
    Text(
        text = "Informasi refund",
        style = ownerTextStyle(
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = FieldErrorColor
        ),
        modifier = Modifier
            .padding(bottom = 4.dp)
            .cssLineBoxHeight(20.dp)
            .semantics { heading() }
    )
    InfoRow(
        label = "Nomor refund",
        value = refund.refundNumber,
        tabularValue = true,
        valueTestTag = "detail-receipt-refund-number"
    )
    ReceiptHairlineDivider()
    InfoRow(
        label = "Nominal refund",
        value = formatRupiahWhole(refund.refundedAmount),
        tabularValue = true
    )
    ReceiptHairlineDivider()
    InfoRow(
        label = "Kondisi barang",
        value = refund.returnDisposition.displayName,
        tabularValue = false
    )
    if (refund.reason.isNotBlank()) {
        ReceiptHairlineDivider()
        MultilineInfoRow(
            label = "Alasan refund",
            value = refund.reason,
            isPlaceholder = false
        )
    }
    ReceiptHairlineDivider()
    InfoRow(
        label = "Tanggal refund",
        value = formatOwnerReceiptDateTime(refund.createdAt),
        tabularValue = true
    )
}

@Composable
internal fun ReceiptHairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
internal fun DetailStrukSkeleton() {
    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(4) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBox(
                    modifier = Modifier
                        .width(96.dp)
                        .height(14.dp),
                    shape = RoundedCornerShape(6.dp)
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(136.dp)
                        .height(16.dp),
                    shape = RoundedCornerShape(6.dp)
                )
            }
            if (index < 3) ReceiptHairlineDivider()
        }

        Spacer(modifier = Modifier.height(32.dp))

        repeat(2) { index ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp)
                        .height(1.dp)
                        .background(OwnerDivider)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SkeletonBox(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(16.dp),
                        shape = RoundedCornerShape(6.dp)
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(13.dp),
                        shape = RoundedCornerShape(6.dp)
                    )
                }
                SkeletonBox(
                    modifier = Modifier
                        .width(84.dp)
                        .height(15.dp),
                    shape = RoundedCornerShape(6.dp)
                )
            }
        }
    }
}

@Composable
internal fun DetailStrukErrorBlock(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp)
            .testTag("detail-receipt-error-block"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(ChipBg),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ErrorCircle,
                tint = FieldErrorColor,
                size = 28.dp
            )
        }
        Text(
            text = "Detail struk gagal dimuat",
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brand)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onRetry
                )
                .padding(horizontal = 24.dp)
                .testTag("detail-receipt-retry-btn"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Muat ulang",
                style = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                )
            )
        }
    }
}

internal fun sampleReferenceReceiptLunas(): CashTransactionDetail = CashTransactionDetail(
    id = "trx-owner-1",
    receiptId = "TRX-20261123-0042",
    sessionId = "sess-1",
    customerId = "cust-1",
    customerName = "Pelanggan Contoh",
    userId = "usr-kasir-1",
    cashierName = "Rina Kasir",
    paymentMethods = listOf("tunai"),
    payments = listOf(
        TransactionPaymentDetail(
            id = "pay-1",
            method = "tunai",
            amount = BigDecimal("475000"),
            paymentSource = "CHECKOUT",
            paidAt = "2026-11-23T11:32:00Z"
        )
    ),
    type = "PENJUALAN",
    status = "completed",
    total = BigDecimal("475000"),
    paidAmount = BigDecimal("475000"),
    amountTendered = BigDecimal("500000"),
    changeAmount = BigDecimal("25000"),
    createdAt = "2026-11-23T11:32:00Z",
    notes = null,
    items = listOf(
        CashTransactionItem(
            productId = "prod-1",
            productName = "Semen Gresik 50kg",
            unitId = "u-zak",
            unitName = "Zak",
            quantity = BigDecimal("5"),
            priceAtTransaction = BigDecimal("63000"),
            subtotal = BigDecimal("315000")
        ),
        CashTransactionItem(
            productId = "prod-2",
            productName = "Cat Tembok Dulux 5kg",
            unitId = "u-galon",
            unitName = "Galon",
            quantity = BigDecimal("1"),
            priceAtTransaction = BigDecimal("160000"),
            subtotal = BigDecimal("160000")
        )
    )
)

internal fun sampleReferenceReceiptHutang(): CashTransactionDetail = CashTransactionDetail(
    id = "trx-owner-2",
    receiptId = "TRX-20261122-0019",
    sessionId = "sess-2",
    customerId = "cust-2",
    customerName = "CV Karya Mandiri",
    userId = "usr-kasir-2",
    cashierName = "Agus Pratama",
    paymentMethods = listOf("dp", "transfer"),
    payments = listOf(
        TransactionPaymentDetail(
            id = "pay-2",
            method = "transfer",
            amount = BigDecimal("1000000"),
            reference = "TRF-9981",
            paymentSource = "CHECKOUT",
            paidAt = "2026-11-22T09:41:00Z"
        )
    ),
    type = "PENJUALAN",
    status = "dp",
    transactionDiscountAmount = BigDecimal("50000"),
    total = BigDecimal("2550000"),
    paidAmount = BigDecimal("1000000"),
    amountTendered = BigDecimal.ZERO,
    changeAmount = BigDecimal.ZERO,
    createdAt = "2026-11-22T09:41:00Z",
    notes = "Mohon konfirmasi sebelum kirim sore.",
    items = listOf(
        CashTransactionItem(
            productId = "prod-3",
            productName = "Besi Beton Ulir 10mm",
            unitId = "u-btg",
            unitName = "Batang",
            quantity = BigDecimal("20"),
            priceAtTransaction = BigDecimal("95000"),
            subtotal = BigDecimal("1900000")
        ),
        CashTransactionItem(
            productId = "prod-4",
            productName = "Kawat Bendrat Roll",
            unitId = "u-kg",
            unitName = "Kg",
            quantity = BigDecimal("35"),
            priceAtTransaction = BigDecimal("20000"),
            subtotal = BigDecimal("700000")
        )
    )
)
