package id.dagara.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.remote.DevServerConfigStore
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.SurfaceWhite

@Composable
internal fun DevServerConfigDialog(
    store: DevServerConfigStore,
    onDismiss: () -> Unit,
) {
    val effectiveDefaultUrl = remember(store) { store.resolveDefaultDebugBaseUrl() }
    var baseUrl by remember { mutableStateOf(store.getBaseUrlOverride().orEmpty()) }
    var deviceId by remember { mutableStateOf(store.getDebugDeviceIdOverride().orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        title = {
            Text(
                text = "Pengaturan Server Dev",
                fontFamily = KawanSans,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Default perangkat ini: $effectiveDefaultUrl. Kosongkan untuk kembali ke default.",
                    fontFamily = KawanSans,
                    fontSize = 12.sp,
                    color = Muted,
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        errorMsg = null
                    },
                    label = { Text("Base URL Server") },
                    placeholder = { Text(effectiveDefaultUrl) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = deviceId,
                    onValueChange = { deviceId = it },
                    label = { Text("Device ID Override (opsional)") },
                    placeholder = { Text("demo-android-pos-01") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = FieldErrorColor,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedUrl = baseUrl.trim()
                    if (trimmedUrl.isNotEmpty()) {
                        if (!trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) {
                            errorMsg = "URL harus diawali http:// atau https://"
                            return@Button
                        }
                        if (DevServerConfigStore.normalizeHttpUrlOrNull(trimmedUrl) == null) {
                            errorMsg = "Format URL tidak valid (contoh: http://192.168.1.7:8081)"
                            return@Button
                        }
                    }
                    store.setBaseUrlOverride(trimmedUrl.ifBlank { null })
                    store.setDebugDeviceIdOverride(deviceId.trim().ifBlank { null })
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Brand,
                    contentColor = OnBrand,
                ),
            ) {
                Text("Simpan", fontFamily = KawanSans)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", fontFamily = KawanSans, color = Ink)
            }
        },
    )
}
