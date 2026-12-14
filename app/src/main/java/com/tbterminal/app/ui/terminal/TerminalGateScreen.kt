package com.tbterminal.app.ui.terminal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tbterminal.app.data.local.receipt.TerminalReceiptSequenceManager
import com.tbterminal.app.ui.common.viewModelFactory

/**
 * Gate kasir setelah login: `GET /terminals/me`. Hanya perangkat yang terdaftar sebagai terminal
 * aktif yang boleh masuk POS.
 */
@Composable
fun TerminalGateRoute(
    terminalManager: TerminalReceiptSequenceManager,
    onRegistered: () -> Unit,
    onLogout: () -> Unit,
) {
    val viewModel: TerminalGateViewModel = viewModel(
        factory = viewModelFactory { TerminalGateViewModel(terminalManager) },
    )
    val state by viewModel.state.collectAsState()
    if (state is TerminalGateState.Registered) {
        LaunchedEffect(state) { onRegistered() }
    }
    TerminalGateScreen(state = state, onRetry = viewModel::check, onLogout = onLogout)
}

@Composable
fun TerminalGateScreen(
    state: TerminalGateState,
    onRetry: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            when (state) {
                TerminalGateState.Checking, is TerminalGateState.Registered -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    CircularProgressIndicator()
                    Text("Memeriksa pendaftaran perangkat…", style = MaterialTheme.typography.bodyMedium)
                }
                is TerminalGateState.Unregistered -> UnregisteredDeviceContent(
                    title = "Perangkat belum terdaftar",
                    description = "Perangkat ini belum didaftarkan sebagai terminal kasir. Minta pemilik toko login di " +
                        "perangkat ini lalu buka Pengaturan Perangkat › Daftarkan perangkat ini sebagai terminal, " +
                        "atau daftarkan Device ID di bawah dari backoffice.",
                    deviceId = state.deviceId,
                    onRetry = onRetry,
                    onLogout = onLogout,
                )
                is TerminalGateState.Inactive -> UnregisteredDeviceContent(
                    title = "Terminal dinonaktifkan",
                    description = state.message,
                    deviceId = state.deviceId,
                    onRetry = onRetry,
                    onLogout = onLogout,
                )
                is TerminalGateState.Error -> UnregisteredDeviceContent(
                    title = "Status terminal belum bisa diperiksa",
                    description = state.message.ifBlank { "Periksa koneksi ke server lalu coba lagi." },
                    deviceId = state.deviceId,
                    onRetry = onRetry,
                    onLogout = onLogout,
                )
            }
        }
    }
}

@Composable
private fun UnregisteredDeviceContent(
    title: String,
    description: String,
    deviceId: String,
    onRetry: () -> Unit,
    onLogout: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.PhonelinkLock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(48.dp),
        )
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Device ID", style = MaterialTheme.typography.labelMedium)
                    Text(deviceId.ifBlank { "-" }, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                }
                TextButton(
                    onClick = { clipboard.setText(AnnotatedString(deviceId)) },
                    enabled = deviceId.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Salin", modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Periksa lagi")
        }
        OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Keluar")
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TerminalGateScreenUnregisteredPreview() {
    MaterialTheme {
        TerminalGateScreen(
            state = TerminalGateState.Unregistered("android-1a2b3c4d5e6f7a8b"),
            onRetry = {},
            onLogout = {},
        )
    }
}
