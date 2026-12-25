package id.dagara.app.ui.cashier.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.receiptNumber
import id.dagara.app.data.model.remainingAmount
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.validation.charCount
import id.dagara.app.ui.common.parseWholeRupiahOrExactRemainingInput
import id.dagara.app.ui.common.toWholeRupiahInputText
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.managerapproval.ManagerApprovalDialog
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

@Composable
internal fun TransactionActionDialogs(
    state: CashierTransactionHistoryUiState,
    managerApprovalRepository: ManagerApprovalRepository,
    onDismissVoid: () -> Unit,
    onVoidReasonChanged: (String) -> Unit,
    onConfirmVoid: () -> Unit,
    onDismissRefund: () -> Unit,
    onRefundReasonChanged: (String) -> Unit,
    onRefundDispositionChanged: (RefundDisposition) -> Unit,
    onConfirmRefund: () -> Unit,
    onApprovalGranted: (ManagerApprovalGrant) -> Unit,
    onApprovalDismissed: () -> Unit,
) {
    if (state.isVoidDialogOpen) {
        VoidTransactionBottomSheet(
            targetReceiptNumber = state.selectedTransaction?.receiptNumber()?.ifBlank { state.selectedTransaction?.id.orEmpty() } ?: "-",
            reason = state.voidReasonInput,
            error = state.voidErrorMessage,
            submitting = state.isSubmittingVoid,
            ambiguous = state.isVoidOutcomeAmbiguous,
            onReasonChanged = onVoidReasonChanged,
            onDismiss = onDismissVoid,
            onConfirm = onConfirmVoid,
        )
    }
    if (state.isRefundDialogOpen) {
        RefundTransactionBottomSheet(
            targetReceiptNumber = state.selectedTransaction?.receiptNumber()?.ifBlank { state.selectedTransaction?.id.orEmpty() } ?: "-",
            disposition = state.refundDisposition,
            reason = state.refundReasonInput,
            error = state.refundErrorMessage,
            submitting = state.isSubmittingRefund,
            ambiguous = state.isRefundOutcomeAmbiguous,
            onDispositionChanged = onRefundDispositionChanged,
            onReasonChanged = onRefundReasonChanged,
            onDismiss = onDismissRefund,
            onConfirm = onConfirmRefund,
        )
    }
    val action = state.pendingManagerApprovalAction
    val transaction = state.selectedTransaction
    if (action != null && transaction != null) {
        ManagerApprovalDialog(
            context = ManagerApprovalContext(action = action, resourceId = transaction.id),
            repository = managerApprovalRepository,
            onDismiss = onApprovalDismissed,
            onApproved = onApprovalGranted,
        )
    }
}

@Composable
private fun VoidTransactionBottomSheet(
    targetReceiptNumber: String,
    reason: String,
    error: String?,
    submitting: Boolean,
    ambiguous: Boolean,
    onReasonChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val canConfirm = !submitting && reason.trim().charCount() >= 5
    AppSheetModal(
        title = "Void transaksi?",
        subtitle = "ID: $targetReceiptNumber",
        onDismiss = { if (!submitting) onDismiss() },
        dismissOnClickOutside = !submitting,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = if (ambiguous) "Periksa status" else "Konfirmasi",
                onPrimaryClick = onConfirm,
                secondaryText = "Batal",
                onSecondaryClick = onDismiss,
                primaryEnabled = canConfirm,
                secondaryEnabled = !submitting,
                isLoading = submitting,
                isDestructive = true
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Informative Helper Alert Box
            TransactionNoticeAlert(
                title = "Ketentuan Pembatalan (Void)",
                message = "Transaksi akan ditandai Batal dan tetap tersimpan sebagai arsip riwayat. Stok barang otomatis dikembalikan ke inventaris toko dan catatan kas disesuaikan.",
                icon = Icons.Outlined.Info,
            )

            // Form Input: Alasan Void
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Alasan pembatalan",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
                    )
                    Text(
                        text = " *",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.Bold, FieldErrorColor),
                    )
                }

                // Quick Preset Chips
                val presets = listOf(
                    "Salah input barang",
                    "Pelanggan batal beli",
                    "Input dobel",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        val isSelected = reason == preset
                        Surface(
                            onClick = {
                                if (!submitting && !ambiguous) {
                                    onReasonChanged(preset)
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSelected) BrandTint else ChipBg,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Brand.copy(alpha = 0.45f) else OwnerBorder
                            ),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = preset,
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) Brand else Ink
                                    ),
                                )
                            }
                        }
                    }
                }

                // Text Input Field
                val isReasonError = error != null
                OutlinedTextField(
                    value = reason,
                    onValueChange = onReasonChanged,
                    placeholder = {
                        Text(
                            text = "Tuliskan alasan detail void transaksi...",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted),
                        )
                    },
                    minLines = 3,
                    maxLines = 4,
                    enabled = !submitting && !ambiguous,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, Ink),
                    isError = isReasonError,
                    supportingText = error?.let {
                        { Text(text = it, style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, FieldErrorColor)) }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (isReasonError) FieldErrorColor else Brand,
                        unfocusedBorderColor = if (isReasonError) FieldErrorColor else OwnerBorder,
                        focusedContainerColor = if (isReasonError) FieldErrorColor.copy(alpha = 0.06f) else SurfaceWhite,
                        unfocusedContainerColor = if (isReasonError) FieldErrorColor.copy(alpha = 0.06f) else SurfaceWhite,
                        errorBorderColor = FieldErrorColor,
                        errorContainerColor = FieldErrorColor.copy(alpha = 0.06f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (ambiguous) {
                    Text(
                        text = "Alasan dikunci agar retry memakai request dan idempotency key yang sama.",
                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, FieldErrorColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun RefundTransactionBottomSheet(
    targetReceiptNumber: String,
    disposition: RefundDisposition,
    reason: String,
    error: String?,
    submitting: Boolean,
    ambiguous: Boolean,
    onDispositionChanged: (RefundDisposition) -> Unit,
    onReasonChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val canConfirm = !submitting && reason.trim().charCount() >= 5
    AppSheetModal(
        title = "Full refund?",
        subtitle = "ID: $targetReceiptNumber",
        onDismiss = { if (!submitting) onDismiss() },
        dismissOnClickOutside = !submitting,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = if (ambiguous) "Periksa status" else "Konfirmasi",
                onPrimaryClick = onConfirm,
                secondaryText = "Batal",
                onSecondaryClick = onDismiss,
                primaryEnabled = canConfirm,
                secondaryEnabled = !submitting,
                isLoading = submitting
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Informative Notice Box
            TransactionNoticeAlert(
                title = "Ketentuan Pengembalian Dana",
                message = "Nominal refund dihitung otomatis sesuai total pembayaran transaksi. Stok barang akan disesuaikan berdasarkan kondisi barang yang Anda pilih di bawah.",
                icon = Icons.Outlined.Warning,
            )

            // Kondisi Barang Radio Options
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Kondisi barang",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
                    )
                    Text(
                        text = " *",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.Bold, FieldErrorColor),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, OwnerBorder),
                    color = SurfaceWhite,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val dispositions = listOf(
                            RefundDisposition.RETURN_TO_STOCK to "Kembali ke stok",
                            RefundDisposition.NOT_RETURNED to "Barang tidak kembali",
                            RefundDisposition.DAMAGED to "Barang rusak / afkir",
                        )
                        dispositions.forEachIndexed { index, (itemDisposition, label) ->
                            if (index > 0) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = OwnerDivider,
                                )
                            }
                            val isSelected = disposition == itemDisposition
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected) BrandTint.copy(alpha = 0.5f) else SurfaceWhite)
                                    .clickable(
                                        enabled = !submitting && !ambiguous,
                                        onClick = { onDispositionChanged(itemDisposition) },
                                    )
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceWhite)
                                        .border(
                                            width = 2.dp,
                                            color = if (isSelected) Brand else OwnerBorder,
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(Brand)
                                        )
                                    }
                                }
                                Text(
                                    text = label,
                                    style = ownerTextStyle(
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = Ink
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Alasan Refund Input with Quick Preset Chips
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Alasan refund",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
                    )
                    Text(
                        text = " *",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.Bold, FieldErrorColor),
                    )
                }

                val presets = listOf(
                    "Salah beli",
                    "Barang cacat",
                    "Pelanggan batal",
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        val isSelected = reason == preset
                        Surface(
                            onClick = {
                                if (!submitting && !ambiguous) {
                                    onReasonChanged(preset)
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSelected) BrandTint else ChipBg,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Brand.copy(alpha = 0.45f) else OwnerBorder
                            ),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = preset,
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) Brand else Ink
                                    ),
                                )
                            }
                        }
                    }
                }

                // Text Input Field
                val isReasonError = error != null
                OutlinedTextField(
                    value = reason,
                    onValueChange = onReasonChanged,
                    placeholder = {
                        Text(
                            text = "Tuliskan alasan detail refund...",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted),
                        )
                    },
                    minLines = 3,
                    maxLines = 4,
                    enabled = !submitting && !ambiguous,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, Ink),
                    isError = isReasonError,
                    supportingText = error?.let {
                        { Text(text = it, style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, FieldErrorColor)) }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (isReasonError) FieldErrorColor else Brand,
                        unfocusedBorderColor = if (isReasonError) FieldErrorColor else OwnerBorder,
                        focusedContainerColor = if (isReasonError) FieldErrorColor.copy(alpha = 0.06f) else SurfaceWhite,
                        unfocusedContainerColor = if (isReasonError) FieldErrorColor.copy(alpha = 0.06f) else SurfaceWhite,
                        errorBorderColor = FieldErrorColor,
                        errorContainerColor = FieldErrorColor.copy(alpha = 0.06f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (ambiguous) {
                    Text(
                        text = "Alasan dikunci agar retry memakai request dan idempotency key yang sama.",
                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, FieldErrorColor),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CashierPayDebtDialog(
    state: CashierTransactionHistoryUiState,
    onDismiss: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onMethodChanged: (String) -> Unit,
    onConfirm: () -> Unit,
) {
    val submitting = state.isSubmittingDebt
    val remaining = state.selectedTransaction?.remainingAmount() ?: BigDecimal.ZERO
    val remainingFormatted = "Rp " + DecimalFormat("#,###", DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))).format(remaining)
    val amountValid = (parseWholeRupiahOrExactRemainingInput(state.payDebtAmountInput, remaining) ?: BigDecimal.ZERO) > BigDecimal.ZERO

    AppSheetModal(
        title = "Terima pelunasan",
        subtitle = "Masukkan nominal pelunasan sisa tagihan",
        onDismiss = { if (!submitting) onDismiss() },
        dismissOnClickOutside = !submitting,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Simpan",
                onPrimaryClick = onConfirm,
                secondaryText = "Batal",
                onSecondaryClick = onDismiss,
                primaryEnabled = !submitting && amountValid,
                secondaryEnabled = !submitting,
                isLoading = submitting
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Sisa Tagihan Minimalist Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ChipBg, RoundedCornerShape(12.dp))
                    .border(BorderStroke(1.dp, OwnerBorder), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sisa tagihan",
                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, Muted),
                )
                Text(
                    text = remainingFormatted,
                    style = ownerTextStyle(15.sp, 20.sp, FontWeight.Bold, Ink, tabularNumbers = true),
                )
            }

            // Input Field: Nominal bayar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Nominal bayar",
                    style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .background(SurfaceWhite, RoundedCornerShape(12.dp))
                        .border(BorderStroke(1.dp, OwnerBorder), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Rp",
                        style = ownerTextStyle(16.sp, 20.sp, FontWeight.SemiBold, Muted),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (state.payDebtAmountInput.isEmpty()) {
                            Text(
                                text = "0",
                                style = ownerTextStyle(18.sp, 22.sp, FontWeight.Bold, Muted.copy(alpha = 0.5f)),
                            )
                        }
                        BasicTextField(
                            value = state.payDebtAmountInput,
                            onValueChange = onAmountChanged,
                            enabled = !submitting,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            ),
                            textStyle = ownerTextStyle(18.sp, 22.sp, FontWeight.Bold, Ink, tabularNumbers = true),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (state.payDebtAmountInput.isNotEmpty() && !submitting) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable { onAmountChanged("") },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Bersihkan",
                                tint = Muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Quick Amount Shortcuts (Chips)
            val remainingLong = remaining.toLong()
            val chips = remember(remaining) {
                buildList {
                    add("Bayar penuh" to remaining.toWholeRupiahInputText())
                    if (remainingLong >= 20000L) {
                        val half = (remainingLong / 2L / 1000L) * 1000L
                        if (half > 0 && half != remainingLong) {
                            val formatted = "Rp " + DecimalFormat("#,###", DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))).format(half)
                            add(formatted to half.toString())
                        }
                    }
                    if (remainingLong >= 50000L) {
                        val smaller = (remainingLong / 5L / 1000L) * 1000L
                        if (smaller > 0 && smaller != remainingLong) {
                            val formatted = "Rp " + DecimalFormat("#,###", DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))).format(smaller)
                            add(formatted to smaller.toString())
                        }
                    } else if (remainingLong > 10000L) {
                        add("Rp 10.000" to "10000")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                chips.forEach { (label, value) ->
                    val isSelected = state.payDebtAmountInput == value
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) BrandTint else ChipBg)
                            .border(
                                BorderStroke(1.dp, if (isSelected) Brand.copy(alpha = 0.45f) else OwnerBorder),
                                RoundedCornerShape(10.dp),
                            )
                            .clickable(enabled = !submitting) { onAmountChanged(value) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) Brand else Ink
                            ),
                        )
                    }
                }
            }

            // Metode Penerimaan Segmented Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Metode penerimaan",
                    style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChipBg, RoundedCornerShape(12.dp))
                        .border(BorderStroke(1.dp, OwnerBorder), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val methods = listOf(
                        Triple("TUNAI", "Tunai", Icons.Outlined.Payments),
                        Triple("TRANSFER", "Transfer", Icons.Outlined.AccountBalance),
                        Triple("QRIS", "QRIS", Icons.Outlined.QrCodeScanner),
                    )
                    methods.forEach { (key, label, icon) ->
                        val isSelected = state.payDebtMethodInput.equals(key, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) Brand else Color.Transparent)
                                .clickable(enabled = !submitting) { onMethodChanged(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isSelected) OnBrand else Muted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = label,
                                    style = ownerTextStyle(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) OnBrand else Ink
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            state.payDebtError?.takeIf(String::isNotBlank)?.let { errorMsg ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FieldErrorColor.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, FieldErrorColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMsg,
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, FieldErrorColor),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionNoticeAlert(
    title: String,
    message: String,
    icon: ImageVector = Icons.Outlined.Info,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = OwnerAmberBg,
        border = BorderStroke(1.dp, OwnerAmberInk.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OwnerAmberInk,
                modifier = Modifier
                    .size(18.dp)
                    .padding(top = 1.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, OwnerAmberInk),
                )
                Text(
                    text = message,
                    style = ownerTextStyle(12.sp, 18.sp, FontWeight.Normal, Ink),
                )
            }
        }
    }
}

