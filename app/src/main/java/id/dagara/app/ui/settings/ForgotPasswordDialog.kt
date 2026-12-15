package id.dagara.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.AppAlertDialog
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted

/**
 * Dialog bantuan lupa kata sandi untuk alur ubah kredensial di Profil.
 */
@Composable
fun ForgotPasswordDialog(
    onDismiss: () -> Unit,
    onContactAdmin: (() -> Unit)? = null
) {
    AppAlertDialog(
        title = "Lupa kata sandi?",
        onDismiss = onDismiss,
        confirmText = if (onContactAdmin != null) "Hubungi owner toko" else "Tutup",
        onConfirm = {
            if (onContactAdmin != null) {
                onContactAdmin()
            }
            onDismiss()
        },
        dismissText = if (onContactAdmin != null) "Tutup" else null,
        onDismissClick = if (onContactAdmin != null) onDismiss else null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Untuk menjaga keamanan transaksi toko, pengaturan ulang kata sandi kasir dilakukan langsung oleh Owner toko.",
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = Ink
                )
            )
            Text(
                text = "Silakan hubungi owner toko untuk mendapatkan kredensial baru.",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = Muted
                )
            )
        }
    }
}
