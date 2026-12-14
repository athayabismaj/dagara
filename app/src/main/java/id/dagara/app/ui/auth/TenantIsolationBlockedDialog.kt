package id.dagara.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.RadiusControl
import id.dagara.app.ui.theme.SurfaceWhite

/**
 * Warning dialog shown when switching or logging into a different tenant while local
 * `PENDING`/`FAILED`/`IN_REVIEW` sync items or an `OPEN` cash session still exist.
 */
@Composable
fun TenantIsolationBlockedDialog(
    blocked: TenantIsolationResult.Blocked,
    onSyncFirstClick: (() -> Unit)? = null,
    onExportAndClearClick: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        title = {
            Text(
                text = "Selesaikan Data Usaha Sebelumnya",
                fontFamily = KawanSans,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = blocked.toIndonesianMessage(),
                    fontFamily = KawanSans,
                    fontSize = 14.sp,
                    color = Ink,
                )
                val breakdown = buildString {
                    if (blocked.totalBlockingSyncCount > 0) {
                        append("Antrean sinkronisasi: ${blocked.totalBlockingSyncCount}")
                    }
                    if (blocked.openCashSessionsCount > 0) {
                        if (isNotEmpty()) append("\n")
                        append("Sesi kas terbuka: ${blocked.openCashSessionsCount}")
                    }
                }
                if (breakdown.isNotEmpty()) {
                    Text(
                        text = breakdown,
                        fontFamily = KawanSans,
                        fontSize = 12.sp,
                        color = Muted,
                    )
                }
                if (onExportAndClearClick != null) {
                    OutlinedButton(
                        onClick = onExportAndClearClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tenant-isolation-export-clear-button"),
                        shape = RoundedCornerShape(RadiusControl),
                    ) {
                        Text(
                            text = "Ekspor data lokal lalu hapus",
                            fontFamily = KawanSans,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (onSyncFirstClick != null) {
                Button(
                    onClick = onSyncFirstClick,
                    shape = RoundedCornerShape(RadiusControl),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Brand,
                        contentColor = OnBrand,
                    ),
                ) {
                    Text("Sinkronkan Dulu", fontFamily = KawanSans)
                }
            } else {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(RadiusControl),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Brand,
                        contentColor = OnBrand,
                    ),
                ) {
                    Text("Mengerti", fontFamily = KawanSans)
                }
            }
        },
        dismissButton = {
            if (onSyncFirstClick != null) {
                TextButton(onClick = onDismiss) {
                    Text("Batal", fontFamily = KawanSans, color = Ink)
                }
            }
        },
    )
}
