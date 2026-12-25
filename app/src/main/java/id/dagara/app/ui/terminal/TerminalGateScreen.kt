package id.dagara.app.ui.terminal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.ui.common.viewModelFactory
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/**
 * Penjaga halaman Kasir (`GET /terminals/me`). HP yang pernah terdaftar langsung masuk, juga saat offline;
 * yang ditahan hanya HP yang menurut server belum terdaftar atau dinonaktifkan.
 */
@Composable
internal fun TerminalGate(
    terminalManager: TerminalReceiptSequenceManager,
    onLogout: () -> Unit,
    content: @Composable () -> Unit,
) {
    val viewModel: TerminalGateViewModel = viewModel(
        factory = viewModelFactory { TerminalGateViewModel(terminalManager) },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state is TerminalGateState.Registered) {
        content()
    } else {
        TerminalGateScreen(state = state, onRetry = viewModel::check, onLogout = onLogout)
    }
}

@Composable
internal fun TerminalGateScreen(
    state: TerminalGateState,
    onRetry: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .safeDrawingPadding()
            .testTag("terminal-gate"),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            TerminalGateState.Checking, is TerminalGateState.Registered -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator(color = colors.hijau, trackColor = colors.garis)
                Text(
                    text = "Memeriksa pendaftaran perangkat…",
                    style = berandaTextStyle(15.sp, 22.sp, color = colors.teksKedua),
                )
            }
            is TerminalGateState.Unregistered -> BlockedDeviceContent(
                title = "HP ini belum terdaftar",
                description = "Penjualan hanya bisa dari perangkat kasir yang didaftarkan pemilik.",
                steps = listOf(
                    "Salin nomor perangkat di bawah, lalu kirim ke pemilik.",
                    "Pemilik membuka Pengaturan, Perangkat kasir, lalu mendaftarkan nomor itu.",
                    "Setelah didaftarkan, tekan Periksa lagi.",
                ),
                deviceId = state.deviceId,
                colors = colors,
                onRetry = onRetry,
                onLogout = onLogout,
            )
            is TerminalGateState.Inactive -> BlockedDeviceContent(
                title = "HP ini dinonaktifkan",
                description = state.message,
                steps = listOf(
                    "Minta pemilik membuka Pengaturan, Perangkat kasir, lalu mengaktifkan HP ini lagi.",
                    "Setelah diaktifkan, tekan Periksa lagi.",
                ),
                deviceId = state.deviceId,
                colors = colors,
                onRetry = onRetry,
                onLogout = onLogout,
            )
            is TerminalGateState.Error -> BlockedDeviceContent(
                title = "Pendaftaran HP ini belum bisa diperiksa",
                description = "HP yang baru pertama kali dipakai perlu internet untuk memastikan sudah didaftarkan pemilik.",
                steps = listOf("Sambungkan HP ke internet, lalu tekan Periksa lagi."),
                deviceId = state.deviceId,
                colors = colors,
                onRetry = onRetry,
                onLogout = onLogout,
            )
        }
    }
}

@Composable
private fun BlockedDeviceContent(
    title: String,
    description: String,
    steps: List<String>,
    deviceId: String,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
    onLogout: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(colors.latarKuning),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.PhonelinkLock,
                contentDescription = null,
                tint = colors.teksPeringatan,
                modifier = Modifier.size(28.dp),
            )
        }
        Text(
            text = title,
            style = berandaTextStyle(20.sp, 28.sp, FontWeight.Bold, colors.teks).copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        )
        Text(
            text = description,
            style = berandaTextStyle(15.sp, 22.sp, color = colors.teksKedua).copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = 6.dp),
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.permukaan,
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                steps.forEachIndexed { index, step ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (steps.size > 1) {
                            Text("${index + 1}.", style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
                        }
                        Text(step, style = berandaTextStyle(15.sp, 22.sp, color = colors.teks))
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.permukaan,
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Nomor perangkat", style = berandaTextStyle(13.sp, 18.sp, color = colors.teksKedua))
                    SelectionContainer {
                        Text(
                            text = deviceId.ifBlank { "Tidak terbaca" },
                            style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                        )
                    }
                }
                TextButton(
                    onClick = { clipboard.setText(AnnotatedString(deviceId)) },
                    enabled = deviceId.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("terminal-gate-copy"),
                ) {
                    Icon(OwnerIcons.Copy, contentDescription = null, tint = colors.tautan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Salin",
                        style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.tautan),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        PrimarySheetButton(
            label = "Periksa lagi",
            enabled = true,
            colors = colors,
            onClick = onRetry,
            testTag = "terminal-gate-retry",
            modifier = Modifier.padding(top = 24.dp),
        )
        TextButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).testTag("terminal-gate-logout"),
        ) {
            Text("Keluar", style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.merah))
        }
    }
}

@Preview(widthDp = 390, heightDp = 760)
@Composable
private fun TerminalGateUnregisteredPreview() {
    DagaraTheme {
        TerminalGateScreen(
            state = TerminalGateState.Unregistered("android-1a2b3c4d5e6f7a8b"),
            onRetry = {},
            onLogout = {},
        )
    }
}
