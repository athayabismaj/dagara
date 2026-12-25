package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk

/** Penjelasan untuk pemilik saat nota tertahan karena pelanggannya dibuat kasir sebagai kontraktor. */
@Composable
internal fun SyncReviewContractorNote(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(OwnerAmberBg)
            .border(1.dp, OwnerAmberInk.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("sync-review-contractor-note"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "Pelanggan ini aslinya dibuat sebagai kontraktor",
            style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, OwnerAmberInk),
        )
        Text(
            text = "Kasir membuatnya saat offline, dan pembeli sudah membayar harga kontraktor. " +
                "Kasir tidak bisa mendaftarkan kontraktor, jadi server menyimpannya sebagai pelanggan umum.",
            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink),
        )
        Text(
            text = "Pilih Terima nilai kasir untuk memakai harga yang sudah dibayar. " +
                "Bila memang kontraktor, tandai juga di data pelanggannya.",
            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink),
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun SyncReviewContractorNotePreview() {
    DagaraTheme { SyncReviewContractorNote(Modifier.padding(16.dp)) }
}
