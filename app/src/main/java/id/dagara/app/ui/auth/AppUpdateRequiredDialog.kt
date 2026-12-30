package id.dagara.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import id.dagara.app.ui.components.window.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.RadiusControl
import id.dagara.app.ui.theme.SurfaceWhite

/**
 * Blocking dialog shown for HTTP 426 `APP_UPDATE_REQUIRED` or `GET /api/v1/app-config` min version failure.
 */
@Composable
fun AppUpdateRequiredDialog(
    message: String,
    minVersion: String? = null,
    latestVersion: String? = null,
    onRetryCheck: () -> Unit,
    onCloseApp: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        containerColor = SurfaceWhite,
        title = {
            Text(
                text = "Pembaruan Aplikasi Diperlukan",
                fontFamily = KawanSans,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = message,
                    fontFamily = KawanSans,
                    fontSize = 14.sp,
                    color = Ink,
                )
                if (!minVersion.isNullOrBlank() || !latestVersion.isNullOrBlank()) {
                    val versionDetails = buildString {
                        if (!minVersion.isNullOrBlank()) append("Versi minimum: $minVersion")
                        if (!latestVersion.isNullOrBlank()) {
                            if (isNotEmpty()) append("\n")
                            append("Versi terbaru: $latestVersion")
                        }
                    }
                    Text(
                        text = versionDetails,
                        fontFamily = KawanSans,
                        fontSize = 12.sp,
                        color = Muted,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onRetryCheck,
                shape = RoundedCornerShape(RadiusControl),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Brand,
                    contentColor = OnBrand,
                ),
            ) {
                Text("Periksa Ulang", fontFamily = KawanSans)
            }
        },
        dismissButton = {
            Button(
                onClick = onCloseApp,
                shape = RoundedCornerShape(RadiusControl),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Muted.copy(alpha = 0.14f),
                    contentColor = Ink,
                ),
                modifier = Modifier.fillMaxWidth(0.45f),
            ) {
                Text("Tutup", fontFamily = KawanSans)
            }
        },
    )
}
