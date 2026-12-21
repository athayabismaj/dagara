package id.dagara.app.ui.piutang.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.data.model.BatchReversalBlockerItem
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.DetailKeyValueList
import id.dagara.app.ui.keuangan.shared.DetailSectionBlock
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.keuangan.shared.SingleFocusField
import id.dagara.app.ui.keuangan.shared.formatRelativeDateTime
import id.dagara.app.ui.keuangan.shared.nameInitials
import id.dagara.app.ui.piutang.paymentDocumentLabel
import id.dagara.app.ui.piutang.paymentIsPaidFull
import id.dagara.app.ui.piutang.paymentMethodDisplay
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun PiutangPaymentDetailSheet(
    payment: ReceivablePaymentHistory,
    today: LocalDate,
    isTablet: Boolean,
    canCancel: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onRequestCancel: (ReceivablePaymentHistory) -> Unit,
    onPrintReceipt: (ReceivablePaymentHistory) -> Unit,
) {
    val isPaidFull = paymentIsPaidFull(payment)
    val (statusLabel, showDot, statusColor) = when {
        payment.isReversed -> Triple("Dibatalkan", false, colors.teksKedua)
        isPaidFull -> Triple("Lunas", false, colors.teksKedua)
        else -> Triple("Sebagian", true, colors.kuning)
    }
    val methodLabel = paymentMethodDisplay(payment.method)
    val canShowCancelButton = canCancel &&
        !payment.isReversed &&
        !payment.entryType.equals("REVERSAL", ignoreCase = true)

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "piutang-payment-detail-sheet",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Detail pembayaran",
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SheetIconButton(
                icon = KeuanganIcons.Close,
                description = "Tutup",
                tint = colors.teks,
                colors = colors,
                onClick = onDismiss,
                testTag = "piutang-payment-detail-close",
            )
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .testTag("piutang-payment-detail-scroll")
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
        ) {
            // Kepala inisial 44dp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.disentuh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = nameInitials(payment.customerName),
                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.teks),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = payment.customerName,
                        style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Pembayaran piutang · ${formatRelativeDateTime(payment.paidAt, today)}",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Kotak jumlah dibayar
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
                    Text(
                        text = "Jumlah dibayar",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showDot) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                        }
                        Text(
                            text = statusLabel,
                            style = keuanganTextStyle(
                                13.sp,
                                18.sp,
                                if (showDot) FontWeight.SemiBold else FontWeight.Medium,
                                statusColor,
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatRupiahFull(payment.amount.toLong()),
                    style = keuanganTextStyle(
                        28.sp,
                        36.sp,
                        FontWeight.Bold,
                        if (payment.isReversed) colors.teksKedua else colors.teks,
                        letterSpacing = (-0.01).em,
                        tabularNumbers = true,
                    ).copy(
                        textDecoration = if (payment.isReversed) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$methodLabel · diterima oleh ${payment.receivedByName.ifBlank { "-" }}",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }

            // Rincian urutan uang dulu
            val afterBalance = if (payment.isReversed) payment.balanceBefore.toLong() else payment.balanceAfter.toLong()
            val detailRows = buildList {
                add("Sisa piutang sebelum" to formatRupiahFull(payment.balanceBefore.toLong()))
                add("Sisa piutang sesudah" to formatRupiahFull(afterBalance))
                add("Nota" to paymentDocumentLabel(payment))
                if (!payment.reference.isNullOrBlank()) add("Referensi" to payment.reference)
                if (!payment.notes.isNullOrBlank()) add("Catatan" to payment.notes)
                if (payment.isReversed) {
                    val revBy = payment.reversedByName?.takeIf(String::isNotBlank)
                    val revTime = payment.reversedAt?.let { formatRelativeDateTime(it, today) }
                    val revLabel = listOfNotNull(revTime, revBy?.let { "oleh $it" }).joinToString(" ")
                    if (revLabel.isNotBlank()) add("Dibatalkan" to revLabel)
                    if (!payment.reversalReason.isNullOrBlank()) add("Alasan" to payment.reversalReason)
                }
                add("Kode" to payment.paymentNumber.ifBlank { payment.id })
            }
            DetailSectionBlock(title = "Rincian", isTablet = isTablet, colors = colors) {
                DetailKeyValueList(
                    rows = detailRows,
                    isTablet = isTablet,
                    colors = colors,
                    emphasizedIndices = setOf(1),
                )
            }

            if (payment.allocations.size > 1) {
                val allocRows = payment.allocations.map { alloc ->
                    val label = alloc.receivableNumber
                        ?: alloc.transactionReceiptNumber
                        ?: "Nota ${alloc.allocationOrder}"
                    label to formatRupiahFull(alloc.amount.toLong())
                }
                DetailSectionBlock(title = "Alokasi nota", isTablet = isTablet, colors = colors) {
                    DetailKeyValueList(rows = allocRows, isTablet = isTablet, colors = colors)
                }
            }

            if (payment.isReversed) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.disentuh)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = KeuanganIcons.Info,
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.padding(top = 1.dp).size(20.dp),
                    )
                    Text(
                        text = "Tidak dihitung lagi. Sisa piutang sudah dikembalikan.",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                }
            }

            if (canShowCancelButton) {
                Spacer(modifier = Modifier.height(16.dp))
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                Row(
                    modifier = Modifier
                        .testTag("piutang-payment-cancel-btn")
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (pressed) colors.latarMerah else colors.permukaan)
                        .border(1.dp, colors.garis, RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = { onRequestCancel(payment) },
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = KeuanganIcons.Undo,
                        contentDescription = null,
                        tint = colors.merah,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Batalkan pembayaran",
                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.merah),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
        ) {
            PrimarySheetButton(
                label = "Cetak bukti",
                enabled = true,
                colors = colors,
                icon = KeuanganIcons.Printer,
                onClick = { onPrintReceipt(payment) },
                testTag = "piutang-payment-print-btn",
            )
        }
    }
}

@Composable
internal fun PiutangCancelPaymentDialog(
    payment: ReceivablePaymentHistory,
    isSubmitting: Boolean,
    errorMessage: String?,
    blockingItems: List<BatchReversalBlockerItem>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var reason by remember(payment.id) { mutableStateOf("") }
    val trimmed = reason.trim()
    val canConfirm = trimmed.length >= 5 && !isSubmitting
    val restoredBalance = payment.balanceBefore.toLong().coerceAtLeast(0L)

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.lapisanGelap)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isSubmitting) onDismiss() },
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .testTag("piutang-cancel-dialog"),
            ) {
                Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)) {
                Text(
                    text = "Batalkan pembayaran?",
                    style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${formatRupiahFull(payment.amount.toLong())} dari ${payment.customerName}. Sisa piutang kembali jadi ${formatRupiahFull(restoredBalance)}.",
                    style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
                )
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Alasan",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
                )
                Spacer(modifier = Modifier.height(6.dp))
                SingleFocusField(
                    value = reason,
                    onValueChange = { if (it.length <= 80) reason = it },
                    placeholder = "Misalnya salah nominal",
                    keyboardType = KeyboardType.Text,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canConfirm) onConfirm(reason) }),
                    isError = !errorMessage.isNullOrBlank(),
                    colors = colors,
                    testTag = "piutang-cancel-reason-input",
                )
                if (trimmed.isNotEmpty() && trimmed.length < 5) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Minimal 5 karakter.",
                        style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.latarMerah)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = errorMessage,
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                            modifier = Modifier.testTag("piutang-cancel-error"),
                        )
                        blockingItems.forEach { blocker ->
                            val doc = blocker.documentNumber.ifBlank { "Nota" }
                            val payNo = blocker.latestPaymentNumber.ifBlank { "-" }
                            Text(
                                text = "• $doc (pembayaran $payNo)",
                                style = keuanganTextStyle(12.sp, 16.sp, FontWeight.SemiBold, colors.merah),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isSubmitting, onClick = onDismiss)
                            .padding(horizontal = 16.dp)
                            .testTag("piutang-cancel-back-btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Kembali", style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks))
                    }
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (canConfirm) colors.tombolMerah else colors.garis)
                            .clickable(enabled = canConfirm) { onConfirm(reason) }
                            .padding(horizontal = 16.dp)
                            .testTag("piutang-cancel-confirm-btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isSubmitting) "Membatalkan..." else "Batalkan",
                            style = keuanganTextStyle(
                                14.sp,
                                20.sp,
                                FontWeight.SemiBold,
                                color = if (canConfirm) colors.teksTombolMerah else colors.teksKedua,
                            ),
                        )
                    }
                }
                }
            }
        }
    }
}
