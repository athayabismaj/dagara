package id.dagara.app.ui.dev

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.dagara.app.data.remote.DevServerConfigStore
import id.dagara.app.ui.auth.DevServerConfigDialog
import id.dagara.app.ui.theme.LocalDagaraColors

/** Pintu ganti server di layar Masuk. Berkas ini hanya ada di `src/debug`. */
internal fun loginDeveloperFooter(): (@Composable () -> Unit)? = {
    DevServerButton(tag = "login-dev-server-button", modifier = Modifier.padding(top = 20.dp))
}

/** Bagian khusus pengembang di ujung Pengaturan pemilik. */
internal fun settingsDeveloperSection(): (@Composable () -> Unit)? = {
    DevServerButton(tag = "settings-dev-server-button")
}

@Composable
private fun DevServerButton(tag: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember(context) { DevServerConfigStore(context) }
    val colors = LocalDagaraColors.current
    var showDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(
            onClick = { showDialog = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag(tag),
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = null, tint = colors.teksKedua)
            Text("Pengaturan server dev", color = colors.teksKedua, modifier = Modifier.padding(start = 6.dp))
        }
    }
    if (showDialog) {
        DevServerConfigDialog(store = store, onDismiss = { showDialog = false })
    }
}
