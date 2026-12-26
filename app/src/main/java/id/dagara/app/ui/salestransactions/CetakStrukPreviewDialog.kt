package id.dagara.app.ui.salestransactions

import id.dagara.app.data.model.PaymentReference
import id.dagara.app.ui.components.SkeletonBox
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.AssignmentReturn
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.oldReceiptNumber
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.printer.receiptAdjustments
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryViewModel
import id.dagara.app.ui.cashier.transactions.transactionActionAccess
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayContactLine
import id.dagara.app.ui.common.displayReceiptSubtitle
import id.dagara.app.ui.common.displayReceiptTitle
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.components.notifications.AppNotifier
import id.dagara.app.ui.components.notifications.LocalAppNotifier
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.FileOutputStream
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val BrandGreen = Color(0xFF10533C)
private val BrandGreenDark = Color(0xFF0D4331)
private val TextPrimary = Color(0xFF0F172A)
private val TextSlate800 = Color(0xFF1E293B)
private val TextSlate700 = Color(0xFF334155)
private val TextSecondary = Color(0xFF64748B)
private val TextMuted = Color(0xFF94A3B8)
private val BorderSlate200 = Color(0xFFE2E8F0)
private val SurfaceSlate100 = Color(0xFFF1F5F9)
private val SurfaceBackground = Color(0xFFF8FAFC)

internal fun String.formatReceiptDateTime(): String = formatOwnerReceiptDateTime(this)

internal data class StatusBadgeStyle(
    val label: String,
    val textColor: Color,
    val backgroundColor: Color,
    val borderColor: Color,
    val icon: ImageVector
)

internal fun getStatusBadgeStyle(status: String, remainingAmount: BigDecimal): StatusBadgeStyle {
    val lower = status.lowercase()
    if (lower in setOf("voided", "void")) {
        return StatusBadgeStyle(
            label = "BATAL / VOID",
            textColor = Color(0xFFDC2626),
            backgroundColor = Color(0xFFFEF2F2),
            borderColor = Color(0xFFFECACA),
            icon = Icons.Outlined.Cancel
        )
    }
    if (lower in setOf("refunded", "refund")) {
        return StatusBadgeStyle(
            label = "REFUND",
            textColor = Color(0xFFE11D48),
            backgroundColor = Color(0xFFFFF1F2),
            borderColor = Color(0xFFFECDD3),
            icon = Icons.AutoMirrored.Outlined.Undo
        )
    }
    if (remainingAmount <= BigDecimal.ZERO) {
        return StatusBadgeStyle(
            label = "LUNAS",
            textColor = Color(0xFF047857),
            backgroundColor = Color(0xFFECFDF5),
            borderColor = Color(0xFFA7F3D0),
            icon = Icons.Outlined.CheckCircle
        )
    }
    return when (lower) {
        "dp", "partial" -> StatusBadgeStyle(
            label = "DP / SEBAGIAN",
            textColor = Color(0xFFD97706),
            backgroundColor = Color(0xFFFFFBEB),
            borderColor = Color(0xFFFDE68A),
            icon = Icons.Outlined.Schedule
        )
        "hutang", "unpaid" -> StatusBadgeStyle(
            label = "HUTANG",
            textColor = Color(0xFFE11D48),
            backgroundColor = Color(0xFFFFF1F2),
            borderColor = Color(0xFFFECDD3),
            icon = Icons.Outlined.ErrorOutline
        )
        else -> StatusBadgeStyle(
            label = status.uppercase(),
            textColor = Color(0xFFD97706),
            backgroundColor = Color(0xFFFFFBEB),
            borderColor = Color(0xFFFDE68A),
            icon = Icons.Outlined.Info
        )
    }
}

@Composable
private fun DashedDivider(
    modifier: Modifier = Modifier,
    color: Color = BorderSlate200,
    thickness: Dp = 1.dp,
    dashWidth: Dp = 6.dp,
    gapWidth: Dp = 4.dp
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val strokeWidthPx = with(density) { thickness.toPx() }
    val dashWidthPx = with(density) { dashWidth.toPx() }
    val gapWidthPx = with(density) { gapWidth.toPx() }
    val pathEffect = remember(dashWidthPx, gapWidthPx) {
        PathEffect.dashPathEffect(floatArrayOf(dashWidthPx, gapWidthPx), 0f)
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
    ) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = strokeWidthPx,
            pathEffect = pathEffect
        )
    }
}

@Composable
internal fun ReceiptSummaryCard(
    transaction: CashTransactionDetail,
    refundResult: TransactionRefundResult?
) {
    val context = LocalContext.current
    val totalQty = transaction.items.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.quantity) }
    val totalQtyText = formatTransactionQty(totalQty)
    val summaryUnit = resolveSummaryTotalUnitLabel(transaction.items)

    val grossSubtotal = transaction.items.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.priceAtTransaction.multiply(item.quantity))
    }
    val totalItemSubtotal = transaction.items.fold(BigDecimal.ZERO) { acc, item ->
        acc.add(item.subtotal)
    }
    val itemDiscount = grossSubtotal.subtract(totalItemSubtotal).coerceAtLeast(BigDecimal.ZERO)
    val adjustments = transaction.receiptAdjustments()
    val diskonNota = adjustments.noteDiscount
    val deliveryFee = adjustments.deliveryFeeInTotal
    val hasTax = transaction.hasVisibleTax()
    val hasRounding = transaction.roundingAmount.compareTo(BigDecimal.ZERO) != 0

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFFBFC9C2).copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            // 1. Store Branding Emblem & Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val receiptIdentity = LocalReceiptIdentity.current
                ReceiptLogoOrEmblem(receiptIdentity = receiptIdentity) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFF2F3FF),
                        modifier = Modifier
                            .size(48.dp)
                            .padding(bottom = 4.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Storefront,
                                contentDescription = null,
                                tint = Color(0xFF10533C),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                val storeIdentity = LocalStoreIdentity.current
                val receiptStoreTitle = storeIdentity.displayReceiptTitle()
                val receiptStoreHeader = storeIdentity.displayReceiptSubtitle()
                val receiptStoreContact = storeIdentity.displayContactLine()
                if (receiptStoreTitle.isNotBlank()) {
                    Text(
                        text = receiptStoreTitle,
                        color = Color(0xFF131B2E),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                        textAlign = TextAlign.Center
                    )
                }
                if (receiptStoreHeader.isNotBlank()) {
                    Text(
                        text = receiptStoreHeader,
                        color = Color(0xFF404944),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center
                    )
                }
                if (receiptStoreContact.isNotBlank()) {
                    Text(
                        text = receiptStoreContact,
                        color = Color(0xFF64748B),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                // Status Pill
                val badge = getStatusBadgeStyle(transaction.status, transaction.remainingAmount())
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = badge.icon,
                        contentDescription = null,
                        tint = badge.textColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = badge.label,
                        color = badge.textColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            // Dotted Separator
            DashedDivider(
                color = Color(0xFFBFC9C2).copy(alpha = 0.4f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            // 2. Transaction Meta Data Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Receipt Transaction ID Box with Copy Action
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFBFC9C2).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, Color(0xFFBFC9C2).copy(alpha = 0.35f)),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                                        contentDescription = null,
                                        tint = Color(0xFF404944),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "NO. TRANSAKSI",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF64748B),
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = transaction.receiptNumber(),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF131B2E),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                transaction.oldReceiptNumber()?.let {
                                    Text(text = "No. lama: $it", fontSize = 11.sp, color = LightDagaraColors.teksKedua, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        val appNotifier = LocalAppNotifier.current
                        Surface(
                            onClick = { copyReceiptNumberToClipboard(context, transaction.receiptNumber(), notifier = appNotifier) },
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, Color(0xFFBFC9C2).copy(alpha = 0.35f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Salin nomor transaksi",
                                    tint = Color(0xFF404944),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 2x2 Metadata Grid: Waktu, Kasir, Pelanggan, Jenis Pembayaran
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Row 1: Waktu Transaksi & Kasir
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "WAKTU TRANSAKSI",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF64748B),
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = transaction.createdAt.formatReceiptDateTime(),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF131B2E),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "KASIR",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF64748B),
                                letterSpacing = 0.5.sp,
                                textAlign = TextAlign.End
                            )
                            Text(
                                text = transaction.cashierName?.takeIf { it.isNotBlank() } ?: "-",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF131B2E),
                                textAlign = TextAlign.End,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }

                    // Row 2: Pelanggan & Jenis Pembayaran
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PELANGGAN",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF64748B),
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = transaction.customerName?.takeIf { it.isNotBlank() } ?: "Pelanggan Umum",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF131B2E),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        val isSettled = transaction.remainingAmount() <= BigDecimal.ZERO
                        val effectiveMethods = if (isSettled) {
                            transaction.paymentMethods.filterNot { it.lowercase() in setOf("hutang", "credit", "dp", "down_payment") }
                                .ifEmpty { listOf("tunai") }
                        } else {
                            transaction.paymentMethods.ifEmpty { listOf("tunai") }
                        }
                        val paymentMethodText = effectiveMethods.joinToString(" + ") { m ->
                            when (m.lowercase()) {
                                "tunai", "cash" -> "Tunai"
                                "transfer", "bank_transfer" -> "Transfer Bank"
                                "qris" -> "QRIS"
                                "hutang", "credit" -> "Hutang"
                                "dp", "down_payment" -> "DP"
                                else -> m.replaceFirstChar { it.uppercase() }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "JENIS PEMBAYARAN",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF64748B),
                                letterSpacing = 0.5.sp,
                                textAlign = TextAlign.End
                            )
                            Text(
                                text = paymentMethodText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF006C4A),
                                textAlign = TextAlign.End,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }

            // Dotted Separator
            DashedDivider(
                color = Color(0xFFBFC9C2).copy(alpha = 0.4f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            // 3. Items Section (Daftar Barang)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "DAFTAR BARANG",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    letterSpacing = 0.5.sp
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    transaction.items.forEachIndexed { index, item ->
                        val qtyUnitText = formatTransactionQtyWithOptionalUnit(item.quantity, item.unitName)

                        val lineGross = item.priceAtTransaction.multiply(item.quantity)
                        val lineDiscount = lineGross.subtract(item.subtotal).coerceAtLeast(BigDecimal.ZERO)

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = item.productName.ifBlank { "Barang" },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF131B2E),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val discountText = if (lineDiscount > BigDecimal.ZERO) " (Diskon -${lineDiscount.formatReceiptMoney()})" else ""
                                Text(
                                    text = "$qtyUnitText × ${item.priceAtTransaction.formatReceiptMoney()}$discountText",
                                    fontSize = 12.sp,
                                    color = if (lineDiscount > BigDecimal.ZERO) Color(0xFF006C4A) else Color(0xFF64748B),
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                item.note?.trim()?.takeIf { it.isNotBlank() }?.let { note ->
                                    Text(
                                        text = "Catatan: $note",
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF475569),
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = item.subtotal.formatReceiptMoney(),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF131B2E)
                            )
                        }
                        DashedDivider(color = Color(0xFFBFC9C2).copy(alpha = 0.3f))
                    }

                    // Total Kuantitas Row
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Total Kuantitas",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF64748B)
                        )
                        Text(
                            text = "${transaction.items.size} Jenis • $totalQtyText $summaryUnit",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF131B2E)
                        )
                    }
                }
            }

            // Dotted Separator
            DashedDivider(
                color = Color(0xFFBFC9C2).copy(alpha = 0.4f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            // 4. Payment Breakdown Section (Rincian Pembayaran)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "RINCIAN PEMBAYARAN",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B),
                    letterSpacing = 0.5.sp
                )

                // Subtotal, Diskon Item, Diskon Nota, Ongkos Kirim
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Subtotal", color = Color(0xFF404944), fontSize = 13.sp)
                        Text(
                            grossSubtotal.formatReceiptMoney(),
                            color = Color(0xFF131B2E),
                            fontSize = 13.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (itemDiscount > BigDecimal.ZERO) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Diskon Item", color = Color(0xFF404944), fontSize = 13.sp)
                            Text(
                                "-${itemDiscount.formatReceiptMoney()}",
                                color = Color(0xFF006C4A),
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (diskonNota > BigDecimal.ZERO) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Diskon Nota", color = Color(0xFF404944), fontSize = 13.sp)
                            Text(
                                "-${diskonNota.formatReceiptMoney()}",
                                color = Color(0xFF006C4A),
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (deliveryFee > BigDecimal.ZERO) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ongkos Kirim", color = Color(0xFF404944), fontSize = 13.sp)
                            Text(
                                "+${deliveryFee.formatReceiptMoney()}",
                                color = Color(0xFF131B2E),
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (hasTax) {
                        if (transaction.taxableBase > BigDecimal.ZERO) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("DPP", color = Color(0xFF404944), fontSize = 13.sp)
                                Text(
                                    transaction.taxableBase.formatReceiptMoney(),
                                    color = Color(0xFF131B2E),
                                    fontSize = 13.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        val isIncludeTax = transaction.taxMode.equals("INCLUDE", ignoreCase = true)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isIncludeTax) "${transaction.taxRateLabel()} (Sudah Termasuk)" else transaction.taxRateLabel(),
                                color = Color(0xFF404944),
                                fontSize = 13.sp
                            )
                            Text(
                                text = if (isIncludeTax) transaction.taxAmount.formatReceiptMoney() else "+${transaction.taxAmount.formatReceiptMoney()}",
                                color = Color(0xFF131B2E),
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (hasRounding) {
                        val sign = if (transaction.roundingAmount > BigDecimal.ZERO) "+" else "-"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Pembulatan Tunai", color = Color(0xFF404944), fontSize = 13.sp)
                            Text(
                                "$sign${transaction.roundingAmount.abs().formatReceiptMoney()}",
                                color = Color(0xFF131B2E),
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                DashedDivider(color = Color(0xFFBFC9C2).copy(alpha = 0.4f))

                // Total Belanja Highlight
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TOTAL BELANJA",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF131B2E)
                    )
                    Text(
                        text = transaction.total.formatReceiptMoney(),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF10533C),
                        letterSpacing = (-0.5).sp
                    )
                }
                if (adjustments.deliveryFeeOutsideTotal > BigDecimal.ZERO) {
                    DeliveryFeeOutsideTotalRow(adjustments.deliveryFeeOutsideTotal.formatReceiptMoney())
                }

                DashedDivider(color = Color(0xFFBFC9C2).copy(alpha = 0.4f))

                // Payment Method & Tenders
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isSettled = transaction.remainingAmount() <= BigDecimal.ZERO
                    val checkoutPayments = transaction.activeCheckoutPayments()
                    val effectiveMethods = if (checkoutPayments.isNotEmpty()) {
                        checkoutPayments.map { it.method }.distinct()
                    } else if (isSettled) {
                        transaction.paymentMethods.filterNot { it.lowercase() in setOf("hutang", "credit", "dp", "down_payment") }
                            .ifEmpty { listOf("tunai") }
                    } else {
                        transaction.paymentMethods.ifEmpty { listOf("tunai") }
                    }
                    val method = effectiveMethods.joinToString(" + ") { formatReceiptPaymentMethod(it) }
                    val isCash = effectiveMethods.any { it.equals("tunai", ignoreCase = true) || it.equals("cash", ignoreCase = true) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Metode Pembayaran", color = Color(0xFF404944), fontSize = 13.sp)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Payments,
                                contentDescription = null,
                                tint = Color(0xFF006C4A),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = method,
                                color = Color(0xFF131B2E),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (checkoutPayments.size > 1 || checkoutPayments.any { !it.reference.isNullOrBlank() }) {
                        checkoutPayments.forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val refText = PaymentReference.parse(p.reference)?.parts?.joinToString(", ", " (", ")").orEmpty()
                                Text(
                                    text = "• ${formatReceiptPaymentMethod(p.method)}$refText",
                                    color = Color(0xFF64748B),
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = p.amount.formatReceiptMoney(),
                                    color = Color(0xFF131B2E),
                                    fontSize = 12.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    val tenderedAmount = if (transaction.amountTendered > BigDecimal.ZERO) {
                        transaction.amountTendered
                    } else if (isCash && transaction.paidAmount > BigDecimal.ZERO) {
                        transaction.paidAmount
                    } else {
                        BigDecimal.ZERO
                    }

                    if (tenderedAmount > BigDecimal.ZERO) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Uang Diterima", color = Color(0xFF404944), fontSize = 13.sp)
                            Text(
                                text = tenderedAmount.formatReceiptMoney(),
                                color = Color(0xFF131B2E),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (transaction.changeAmount > BigDecimal.ZERO || (isCash && tenderedAmount >= transaction.total)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Kembalian", color = Color(0xFF404944), fontSize = 13.sp)
                            Text(
                                text = transaction.changeAmount.formatReceiptMoney(),
                                color = Color(0xFF006C4A),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val remaining = transaction.remainingAmount()
                    if (remaining > BigDecimal.ZERO) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sudah Dibayar", color = Color(0xFF404944), fontSize = 13.sp)
                            Text(
                                text = transaction.paidAmount.formatReceiptMoney(),
                                color = Color(0xFF131B2E),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        DashedDivider(color = Color(0xFFBFC9C2).copy(alpha = 0.4f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sisa Tagihan / Hutang", color = Color(0xFFBA1A1A), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = remaining.formatReceiptMoney(),
                                color = Color(0xFFBA1A1A),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // Informasi Void jika dibatalkan
                if (transaction.status.equals("voided", true) || transaction.voidReason != null) {
                    DashedDivider(color = Color(0xFFFECDD3))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("INFORMASI PEMBATALAN", color = Color(0xFFBA1A1A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        transaction.voidedAt?.let {
                            ReceiptInfoRow("Dibatalkan", it.formatReceiptDateTime())
                        }
                        transaction.voidReason?.let {
                            ReceiptInfoRow("Alasan void", it, emphasized = true)
                        }
                    }
                }

                // Informasi Refund jika ada
                refundResult?.takeIf { it.transactionId == transaction.id }?.let { refund ->
                    DashedDivider(color = Color(0xFFFECDD3))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("INFORMASI REFUND", color = Color(0xFFBA1A1A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        ReceiptInfoRow("Nomor refund", refund.refundNumber)
                        ReceiptInfoRow("Nominal", refund.refundedAmount.formatReceiptMoney(), emphasized = true)
                        ReceiptInfoRow("Kondisi barang", refund.returnDisposition.displayName)
                        ReceiptInfoRow("Alasan", refund.reason)
                        ReceiptInfoRow("Tanggal", refund.createdAt.formatReceiptDateTime())
                    }
                }

                ReceiptBankAndQrisFooter(
                    receiptIdentity = LocalReceiptIdentity.current,
                    modifier = Modifier.padding(top = 6.dp),
                )

                // Catatan Kaki Struk (Receipt Footer with Simulated Barcode)
                DashedDivider(color = Color(0xFFBFC9C2).copy(alpha = 0.4f), modifier = Modifier.padding(top = 4.dp))

                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Terima kasih telah berbelanja",
                        fontSize = 12.sp,
                        color = Color(0xFF131B2E),
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Simpan struk ini sebagai bukti transaksi yang sah.",
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )

                    // Simulated Barcode
                    Column(
                        modifier = Modifier.padding(top = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BarcodeGraphic()
                        Text(
                            text = "REF: ${transaction.receiptNumber().takeLast(6).uppercase()}",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF64748B),
                            letterSpacing = 2.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BarcodeGraphic(modifier: Modifier = Modifier) {
    val barWidths = listOf(
        2.dp, 1.dp, 2.dp, 3.dp, 1.dp, 2.dp, 4.dp, 1.dp,
        3.dp, 1.dp, 2.dp, 4.dp, 1.dp, 3.dp, 2.dp, 1.dp, 4.dp, 1.dp, 2.dp
    )
    Row(
        modifier = modifier.height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        barWidths.forEach { w ->
            Box(
                modifier = Modifier
                    .width(w)
                    .fillMaxHeight()
                    .background(Color(0xFF131B2E).copy(alpha = 0.7f))
            )
        }
    }
}

@Composable
internal fun ReceiptInfoRow(
    label: String,
    value: String,
    emphasized: Boolean = false
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF64748B), fontSize = 13.sp, fontWeight = FontWeight.Normal)
        Text(
            value,
            color = if (emphasized) Color(0xFFBA1A1A) else Color(0xFF131B2E),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun CetakStrukPreviewDialog(
    transaction: CashTransactionDetail,
    onDismiss: () -> Unit,
    refundResult: TransactionRefundResult? = null
) {
    val context = LocalContext.current
    val appNotifier = LocalAppNotifier.current
    var printNotice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    ReceiptAdaptiveModalContainer(
        onDismiss = onDismiss,
        containerColor = id.dagara.app.ui.theme.SurfaceWhite,
        tabletMaxWidth = 460.dp,
        modalTestTag = "cetak-struk-preview-modal"
    ) { isTablet ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isTablet) 24.dp else 20.dp,
                    top = if (isTablet) 20.dp else 8.dp,
                    end = if (isTablet) 24.dp else 20.dp,
                    bottom = 24.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TopFloatingCapsule(
                message = printNotice?.takeIf { !it.second }?.first,
                error = printNotice?.takeIf { it.second }?.first,
                onDismiss = { printNotice = null },
                preferLocalRender = true,
                modifier = Modifier.fillMaxWidth(),
            )
            // Header Modal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pratinjau Struk Kasir",
                    style = id.dagara.app.ui.dashboard.owner.ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = id.dagara.app.ui.theme.Ink
                    )
                )
                androidx.compose.material3.IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Tutup" }
                ) {
                    id.dagara.app.ui.dashboard.owner.OwnerVectorIcon(
                        imageVector = id.dagara.app.ui.dashboard.owner.OwnerIcons.CloseX,
                        tint = id.dagara.app.ui.theme.Muted,
                        size = 24.dp
                    )
                }
            }

            // Desain struk kasir seragam dengan halaman Detail Struk role kasir
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                ReceiptSummaryCard(
                    transaction = transaction,
                    refundResult = refundResult
                )
            }

            // Tombol Aksi di Bawah Kertas Struk (Selalu Terlihat)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val storeIdentity = LocalStoreIdentity.current
                // Tombol 1: Cetak ke Printer Thermal
                Button(
                    onClick = {
                        printTransactionReceipt(
                            context = context,
                            transaction = transaction,
                            storeConfig = storeIdentity,
                            notifier = appNotifier,
                            onFeedback = { text, isError -> printNotice = text to isError },
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = id.dagara.app.ui.theme.Brand,
                        contentColor = id.dagara.app.ui.theme.OnBrand
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Icon(
                        Icons.Outlined.Print,
                        contentDescription = null,
                        tint = id.dagara.app.ui.theme.OnBrand,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (transaction.status.equals("voided", true)) "Cetak Struk Void" else "Cetak ke Printer Thermal",
                        style = id.dagara.app.ui.dashboard.owner.ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = id.dagara.app.ui.theme.OnBrand
                        )
                    )
                }

                // Tutup
                id.dagara.app.ui.components.AppModalSecondaryButton(
                    text = "Tutup",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
