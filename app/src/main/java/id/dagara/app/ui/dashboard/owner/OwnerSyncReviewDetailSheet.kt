package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.SyncReviewCashImpact
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

@Composable
internal fun OwnerSyncReviewDetailDialog(
    review: OwnerSyncReviewItem,
    isDetailLoading: Boolean,
    isActionRunning: Boolean,
    actionError: String?,
    lastCashImpact: SyncReviewCashImpact?,
    onDismissDialog: () -> Unit,
    onRetry: () -> Unit,
    onAcceptClientValues: (String) -> Unit,
    onAcceptAdjustedTime: (String) -> Unit,
    onDismissReview: (String) -> Unit,
) {
    var noteInput by rememberSaveable(review.id) { mutableStateOf("") }
    var dismissReasonInput by rememberSaveable(review.id) { mutableStateOf("") }
    var showDismissConfirm by rememberSaveable(review.id) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isActionRunning) onDismissDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 580.dp)
                .testTag("sync-review-detail-dialog"),
            shape = RoundedCornerShape(20.dp),
            color = SurfaceWhite,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formatSyncReviewKindLabel(review.kind),
                            style = ownerTextStyle(18.sp, 24.sp, FontWeight.SemiBold, Ink),
                        )
                        Text(
                            text = "Kasir: ${review.cashierName.ifBlank { "Kasir" }} · ${formatAuditFullDateTime(review.createdAt)}",
                            style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, Muted),
                        )
                    }
                    SyncReviewStatusPill(status = review.status)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(OwnerAmberBg)
                        .border(1.dp, OwnerAmberInk.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = review.summary.reasonLabel,
                            style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, OwnerAmberInk),
                        )
                        Text(
                            text = "Kode: ${review.reasonCode}",
                            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, OwnerAmberInk),
                        )
                        review.summary.explanation?.takeIf { it.isNotBlank() }?.let { explanation ->
                            Text(
                                text = explanation,
                                style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink),
                            )
                        }
                    }
                }

                if (review.customerMadeAsContractor) SyncReviewContractorNote()

                if (isDetailLoading) {
                    Text(
                        text = "Memuat detail terbaru...",
                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted),
                    )
                }

                if (review.summary.payloadSummary.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(OwnerPageBg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Ringkasan data",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink),
                        )
                        review.summary.payloadSummary.forEach { line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = line.label,
                                    style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, Muted),
                                )
                                Text(
                                    text = line.value,
                                    style = ownerTextStyle(12.sp, 17.sp, FontWeight.Medium, Ink),
                                )
                            }
                        }
                    }
                }

                if (review.summary.priceDiffs.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Selisih harga / nilai per baris",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink),
                        )
                        review.summary.priceDiffs.forEach { diff ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = diff.label,
                                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, Ink),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Kasir: ${diff.clientValue}",
                                        style = ownerTextStyle(12.sp, 17.sp, FontWeight.Medium, OwnerAmberInk),
                                    )
                                    Text(
                                        text = "Server: ${diff.serverValue}",
                                        style = ownerTextStyle(12.sp, 17.sp, FontWeight.Medium, Brand),
                                    )
                                }
                            }
                            HorizontalDivider(color = OwnerBorder)
                        }
                    }
                }

                if (!review.resolutionNote.isNullOrBlank() || !review.resolvedByName.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(BrandTint)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Hasil resolusi",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Brand),
                        )
                        review.resolvedByName?.let { by ->
                            val at = review.resolvedAt?.let { formatAuditFullDateTime(it) }.orEmpty()
                            Text(
                                text = if (at.isNotBlank()) "Oleh $by · $at" else "Oleh $by",
                                style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, Ink),
                            )
                        }
                        review.resolutionNote?.let { note ->
                            Text(
                                text = note,
                                style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink),
                            )
                        }
                    }
                }

                lastCashImpact?.let { impact ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(OwnerAmberBg)
                            .border(1.dp, OwnerAmberInk.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                            .testTag("sync-review-cash-impact"),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Dampak kas shift",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, OwnerAmberInk),
                        )
                        Text(
                            text = "Penjualan kas: ${formatRupiahWhole(BigDecimal.valueOf(impact.cashSalesImpact))} · Pengeluaran: ${formatRupiahWhole(BigDecimal.valueOf(impact.cashExpenseImpact))}",
                            style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, Ink),
                        )
                        Text(
                            text = "Dampak bersih: ${formatRupiahWhole(BigDecimal.valueOf(impact.netCashImpact))}",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink),
                        )
                        if (impact.note.isNotBlank()) {
                            Text(
                                text = impact.note,
                                style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, Muted),
                            )
                        }
                    }
                }

                if (!actionError.isNullOrBlank()) {
                    Text(
                        text = actionError,
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, FieldErrorColor),
                        modifier = Modifier.testTag("sync-review-action-error"),
                    )
                }

                if (review.status.equals("PENDING", ignoreCase = true)) {
                    HorizontalDivider(color = OwnerBorder)

                    Button(
                        onClick = onRetry,
                        enabled = !isActionRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync-review-retry-btn"),
                    ) {
                        Text(if (isActionRunning) "Memproses..." else "Coba ulang sinkronisasi")
                    }

                    if (review.summary.canAcceptClientValues || review.summary.canAcceptAdjustedTime) {
                        OutlinedTextField(
                            value = noteInput,
                            onValueChange = { noteInput = it },
                            label = {
                                Text("Catatan / alasan persetujuan (wajib)")
                            },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync-review-note-input"),
                        )
                    }

                    if (review.summary.canAcceptClientValues) {
                        OutlinedButton(
                            onClick = { onAcceptClientValues(noteInput) },
                            enabled = !isActionRunning && noteInput.trim().isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync-review-accept-client-btn"),
                        ) {
                            Text("Terima nilai kasir", color = Brand)
                        }
                    }

                    if (review.summary.canAcceptAdjustedTime) {
                        OutlinedButton(
                            onClick = { onAcceptAdjustedTime(noteInput) },
                            enabled = !isActionRunning && noteInput.trim().isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync-review-accept-time-btn"),
                        ) {
                            Text("Terima waktu disesuaikan", color = Brand)
                        }
                    }

                    if (!showDismissConfirm) {
                        OutlinedButton(
                            onClick = { showDismissConfirm = true },
                            enabled = !isActionRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync-review-open-dismiss-btn"),
                        ) {
                            Text("Abaikan item", color = FieldErrorColor)
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, FieldErrorColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Mengabaikan item akan menandainya selesai tanpa disimpan ke transaksi/stok, dan dapat memengaruhi selisih kas shift.",
                                style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, FieldErrorColor),
                            )
                            OutlinedTextField(
                                value = dismissReasonInput,
                                onValueChange = { dismissReasonInput = it },
                                label = { Text("Alasan pengabaian (min. 5 karakter)") },
                                singleLine = false,
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sync-review-dismiss-reason-input"),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = { showDismissConfirm = false },
                                    enabled = !isActionRunning,
                                ) {
                                    Text("Batal")
                                }
                                Button(
                                    onClick = { onDismissReview(dismissReasonInput) },
                                    enabled = !isActionRunning && dismissReasonInput.trim().length >= 5,
                                    colors = ButtonDefaults.buttonColors(containerColor = FieldErrorColor, contentColor = SurfaceWhite),
                                    modifier = Modifier.testTag("sync-review-confirm-dismiss-btn"),
                                ) {
                                    Text("Konfirmasi abaikan")
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismissDialog,
                        enabled = !isActionRunning,
                        modifier = Modifier.testTag("sync-review-close-dialog-btn"),
                    ) {
                        Text("Tutup")
                    }
                }
            }
        }
    }
}
