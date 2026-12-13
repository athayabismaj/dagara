package com.tbterminal.app.ui.dashboard.owner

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.model.SupplierPaymentEntry
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.SurfaceWhite

@Composable
internal fun SupplierPaymentEntryRow(
    entry: SupplierPaymentEntry,
    isLatestReversible: Boolean,
    onReverseClick: () -> Unit,
) {
    val isReversal = entry.entryType.equals("REVERSAL", ignoreCase = true)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("supplier-payment-row-${entry.id}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = buildString {
                    append(entry.paymentNumber.ifBlank { "Pembayaran" })
                    if (isReversal) append(" (Dibatalkan)")
                    else if (entry.isReversed) append(" (Sudah dibatalkan)")
                },
                style = ownerTextStyle(
                    14.sp,
                    18.sp,
                    FontWeight.SemiBold,
                    if (isReversal || entry.isReversed) Muted else Ink,
                ),
            )
            Text(
                text = formatRupiahWhole(entry.amount),
                style = ownerTextStyle(
                    14.sp,
                    18.sp,
                    FontWeight.SemiBold,
                    if (isReversal) FieldErrorColor else Brand,
                    tabularNumbers = true,
                ),
            )
        }
        Text(
            text = "${entry.method.uppercase()} \u00B7 Sisa ${formatRupiahWhole(entry.balanceBefore)} \u2192 ${formatRupiahWhole(entry.balanceAfter)}",
            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted, tabularNumbers = true),
        )
        if (!entry.notes.isNullOrBlank()) {
            Text(
                text = entry.notes,
                style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted),
            )
        }
        if (isLatestReversible) {
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, FieldErrorColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onReverseClick)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("supplier-payment-reverse-btn"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Batalkan pembayaran terakhir",
                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, FieldErrorColor),
                )
            }
        }
    }
}

@Composable
internal fun ReverseSupplierPaymentDialog(
    payment: SupplierPaymentEntry,
    reasonInput: String,
    isSubmitting: Boolean,
    errorMessage: String?,
    onReasonChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val reasonValid = reasonInput.trim().length >= 5
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Batalkan pembayaran?",
                style = ownerTextStyle(18.sp, 24.sp, FontWeight.Bold, Ink),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pembayaran ${payment.paymentNumber.ifBlank { formatRupiahWhole(payment.amount) }} sebesar ${formatRupiahWhole(payment.amount)} akan dibalik dan sisa hutang supplier bertambah kembali.",
                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted),
                )
                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = onReasonChange,
                    label = { Text("Alasan pembatalan (min. 5 karakter)") },
                    enabled = !isSubmitting,
                    singleLine = false,
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("supplier-payment-reverse-reason"),
                )
                if (!reasonValid && reasonInput.isNotEmpty()) {
                    Text(
                        text = "Minimal 5 karakter.",
                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, FieldErrorColor),
                    )
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, FieldErrorColor),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = reasonValid && !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = FieldErrorColor),
                modifier = Modifier.testTag("supplier-payment-reverse-confirm"),
            ) {
                Text(if (isSubmitting) "Memproses..." else "Batalkan pembayaran")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text("Tutup")
            }
        },
    )
}
