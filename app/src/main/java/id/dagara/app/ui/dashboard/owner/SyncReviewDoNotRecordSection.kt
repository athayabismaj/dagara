package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.sync.v1.SyncDeadEnd
import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.theme.LocalDagaraColors

private const val MIN_REASON_LENGTH = 5

/** Teks keputusan "jangan catat" per jenis data; `null` bila pilihan itu tidak boleh ditawarkan. */
internal data class DoNotRecordText(val action: String, val consequence: String)

internal fun doNotRecordText(kind: String, amountText: String?): DoNotRecordText? {
    val nominal = amountText?.let { " $it" }.orEmpty()
    return when (kind.trim().uppercase()) {
        "CHECKOUT" -> DoNotRecordText(
            action = "Jangan catat transaksi ini",
            consequence = "Penjualan$nominal tidak masuk omzet, dan stok barangnya tidak berkurang. " +
                "Uang tunai yang sudah diterima kasir akan terlihat sebagai selisih kas.",
        )
        "CASH_EXPENSE" -> DoNotRecordText(
            action = "Jangan catat pengeluaran ini",
            consequence = "Pengeluaran$nominal tidak masuk laporan. " +
                "Uang yang sudah keluar dari laci akan terlihat sebagai selisih kas.",
        )
        "CASH_SESSION_CLOSE" -> DoNotRecordText(
            action = "Jangan catat penutupan shift ini",
            consequence = "Hitungan kas akhir$nominal dari HP kasir tidak dipakai. " +
                "Pilih ini hanya bila shift-nya memang sudah tertutup di server.",
        )
        else -> null
    }
}

@Composable
internal fun SyncReviewDoNotRecordSection(
    reviewId: String,
    kind: String,
    reasonCode: String,
    amountText: String?,
    isActionRunning: Boolean,
    onConfirm: (String) -> Unit,
) {
    val colors = LocalDagaraColors.current
    val text = doNotRecordText(kind, amountText)
    if (text == null) {
        Text(
            text = "Buka shift tidak bisa dilewati, karena semua penjualan pada shift itu ikut tertahan.",
            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua),
            modifier = Modifier.testTag("sync-review-dismiss-unavailable"),
        )
        return
    }
    var confirming by rememberSaveable(reviewId) { mutableStateOf(false) }
    var reason by rememberSaveable(reviewId) { mutableStateOf("") }
    if (!confirming) {
        OutlinedButton(
            onClick = { confirming = true },
            enabled = !isActionRunning,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sync-review-open-dismiss-btn"),
        ) {
            Text(text.action, color = colors.merah)
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, colors.merah.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${text.action}?",
            style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
        )
        Text(
            text = text.consequence,
            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teks),
            modifier = Modifier.testTag("sync-review-dismiss-consequence"),
        )
        Text(
            text = if (SyncDeadEnd.isReviewDeadEnd(reasonCode)) {
                "Sebaiknya biarkan dulu. Keputusan ini tidak bisa dibatalkan."
            } else {
                "Keputusan ini tidak bisa dibatalkan."
            },
            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
        )
        OutlinedTextField(
            value = reason,
            onValueChange = { reason = it.limitChars(ServerTextLimit.REVIEW_NOTE) },
            label = { Text("Alasan (wajib)") },
            singleLine = false,
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sync-review-dismiss-reason-input"),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { confirming = false }, enabled = !isActionRunning) {
                Text("Batal", color = colors.teks)
            }
            Button(
                onClick = { onConfirm(reason) },
                enabled = !isActionRunning && reason.trim().length >= MIN_REASON_LENGTH,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.tombolMerah,
                    contentColor = colors.teksTombolMerah,
                ),
                modifier = Modifier.testTag("sync-review-confirm-dismiss-btn"),
            ) {
                Text("Jangan catat")
            }
        }
    }
}

@Composable
internal fun SyncReviewDeadEndNote() {
    val colors = LocalDagaraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.latarKuning)
            .padding(12.dp)
            .testTag("sync-review-dead-end"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(SyncDeadEnd.TITLE, style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teksPeringatan))
        Text(SyncDeadEnd.OWNER_ADVICE, style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksPeringatan))
    }
}

@Preview(showBackground = true)
@Composable
private fun SyncReviewDoNotRecordSectionPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
        SyncReviewDeadEndNote()
        SyncReviewDoNotRecordSection("1", "CHECKOUT", "RECEIPT_NUMBER_CONFLICT", "Rp 125.000", false) {}
        SyncReviewDoNotRecordSection("2", "CASH_SESSION_OPEN", "TERMINAL_DEVICE_MISMATCH", null, false) {}
    }
}
