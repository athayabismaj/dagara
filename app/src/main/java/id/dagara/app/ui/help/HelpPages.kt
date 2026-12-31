package id.dagara.app.ui.help

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.BuildConfig
import id.dagara.app.data.remote.AppVersionInfo
import id.dagara.app.data.repository.CashierSyncSnapshot
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.LocalTerminalIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.settings.pages.Frame
import id.dagara.app.ui.settings.pages.SettingsCard
import id.dagara.app.ui.settings.pages.SettingsError
import id.dagara.app.ui.settings.pages.SettingsHint
import id.dagara.app.ui.settings.pages.SettingsOutlineButton
import id.dagara.app.ui.settings.pages.SettingsPageFrame
import id.dagara.app.ui.settings.pages.SettingsPageHost
import id.dagara.app.ui.settings.pages.SettingsValue
import id.dagara.app.ui.settings.pages.SettingsWarning
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun HelpRoute(
    host: SettingsPageHost,
    onSyncClick: () -> Unit,
    /** `null` = akun ini tidak menyiapkan toko. */
    onSetupGuideClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val container = host.container
    val colors = rememberDagaraColors()
    val syncFlow = remember(container) { container.cashierSyncRepository.observeSnapshot() }
    val sync by syncFlow.collectAsState(initial = null)
    val deviceCode = LocalTerminalIdentity.current.terminalCode
    val storeName = LocalStoreIdentity.current.displayStoreName()
    val info = remember(sync, deviceCode, host.user) {
        SupportInfo.create(
            appVersion = "${AppVersionInfo.versionName} (${AppVersionInfo.versionCode})",
            phoneModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE,
            user = host.user,
            deviceCode = deviceCode,
            deviceNumber = container.terminalReceiptSequenceManager.getDeviceId(),
            sync = sync ?: CashierSyncSnapshot(),
        )
    }
    val contact = remember { SupportContact.from(BuildConfig.SUPPORT_WHATSAPP, BuildConfig.SUPPORT_EMAIL) }
    var openError by remember { mutableStateOf<String?>(null) }

    // Kasir punya satu halaman bantuan; pemilik membuka Tentang dari menunya sendiri.
    val isCashier = !host.hasOwnerSidebar
    host.Frame(title = if (isCashier) "Bantuan & tentang" else "Bantuan & dukungan", colors = colors) {
        HelpContent(
            info = info.takeIf { sync != null },
            contact = contact,
            error = openError,
            colors = colors,
            onSyncClick = onSyncClick,
            onSetupGuideClick = onSetupGuideClick,
            onWhatsAppClick = { number ->
                val uri = Uri.parse("https://wa.me/$number").buildUpon().appendQueryParameter("text", info.asText()).build()
                openError = "WhatsApp tidak bisa dibuka di HP ini.".takeUnless { context.open(Intent(Intent.ACTION_VIEW, uri)) }
            },
            onEmailClick = { address ->
                val uri = Uri.parse("mailto:$address?subject=${Uri.encode("Bantuan Dagara")}&body=${Uri.encode(info.asText())}")
                openError = "Aplikasi email tidak bisa dibuka di HP ini.".takeUnless { context.open(Intent(Intent.ACTION_SENDTO, uri)) }
            },
        )
        if (isCashier) {
            AboutContent(
                versionName = AppVersionInfo.versionName,
                colors = colors,
                storeName = listOfNotNull(storeName, host.user.outletName).distinct().joinToString(" · "),
                terminalCode = deviceCode,
            )
        }
    }
}

private fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** [info] `null` = jumlah data belum terkirim masih dihitung. */
@Composable
internal fun ColumnScope.HelpContent(
    info: SupportInfo?,
    contact: SupportContact,
    error: String?,
    colors: DagaraColorTokens,
    onSyncClick: () -> Unit,
    onSetupGuideClick: (() -> Unit)?,
    onWhatsAppClick: (String) -> Unit,
    onEmailClick: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var isCopied by remember(info) { mutableStateOf(false) }

    if (info != null && info.unsentCount > 0) {
        SettingsCard(title = "${info.unsentCount} data belum terkirim", colors = colors, modifier = Modifier.testTag("help-unsent")) {
            SettingsWarning(
                "Datanya aman di HP ini. Jangan hapus aplikasi, jangan hapus data aplikasi, dan jangan catat ulang penjualannya.",
                colors,
            )
            SettingsOutlineButton("Buka Pengiriman data", onSyncClick, colors, Modifier.fillMaxWidth().testTag("help-open-sync"))
        }
    }

    if (contact.whatsAppNumber != null || contact.email != null) {
        SettingsCard(
            title = "Hubungi kami",
            description = "Info di bawah ikut disertakan. Kamu bisa membacanya sebelum mengirim.",
            colors = colors,
            modifier = Modifier.testTag("help-contact"),
        ) {
            contact.whatsAppNumber?.let {
                SettingsOutlineButton("WhatsApp", { onWhatsAppClick(it) }, colors, Modifier.fillMaxWidth().testTag("help-whatsapp"))
            }
            contact.email?.let {
                SettingsOutlineButton("Email", { onEmailClick(it) }, colors, Modifier.fillMaxWidth().testTag("help-email"))
            }
            SettingsError(error, colors)
        }
    }

    SettingsCard(
        title = "Info untuk bantuan",
        description = "Salin lalu kirim saat meminta bantuan. Tidak berisi kata sandi, PIN, atau data pelanggan.",
        colors = colors,
        modifier = Modifier.testTag("help-info"),
    ) {
        if (info == null) {
            SettingsHint("Memuat info…", colors)
        } else {
            info.rows.forEach { (label, value) -> SettingsValue(label, value, colors) }
            SettingsOutlineButton(
                text = if (isCopied) "Tersalin" else "Salin info",
                onClick = {
                    clipboard.setText(AnnotatedString(info.asText()))
                    isCopied = true
                },
                colors = colors,
                modifier = Modifier.fillMaxWidth().testTag("help-copy"),
            )
        }
    }

    if (onSetupGuideClick != null) {
        SettingsCard(
            title = "Panduan memulai",
            description = "Lihat lagi langkah menyiapkan toko.",
            colors = colors,
        ) {
            SettingsOutlineButton("Buka panduan", onSetupGuideClick, colors, Modifier.fillMaxWidth().testTag("help-setup-guide"))
        }
    }
}

@Composable
internal fun AboutRoute(host: SettingsPageHost) {
    val colors = rememberDagaraColors()
    host.Frame(title = "Tentang Dagara", colors = colors) { AboutContent(AppVersionInfo.versionName, colors) }
}

@Composable
internal fun ColumnScope.AboutContent(
    versionName: String,
    colors: DagaraColorTokens,
    /** Hanya untuk kasir, supaya bisa disebut saat menelepon pemilik. */
    storeName: String? = null,
    terminalCode: String? = null,
) {
    SettingsCard(title = "Dagara", description = "Catatan dagang untuk toko bangunan.", colors = colors) {
        SettingsValue("Versi aplikasi", versionName, colors, valueTestTag = "about-version")
        storeName?.takeIf(String::isNotBlank)?.let { SettingsValue("Toko", it, colors) }
        terminalCode?.takeIf(String::isNotBlank)?.let { SettingsValue("Kasir", it, colors) }
        SettingsHint("Penjualan tetap bisa dicatat saat offline dan dikirim sendiri setelah HP tersambung.", colors)
    }
}

internal val previewSupportInfo = SupportInfo(
    appVersion = "1.0.0 (1)",
    phoneModel = "Samsung SM-A155F",
    androidVersion = "14",
    businessCode = "MAJUJAYA",
    outletCode = "PUSAT",
    deviceCode = "01",
    deviceNumber = "android-1a2b3c4d5e6f",
    role = "Kasir",
    unsentCount = 2,
    lastSync = "25 Des 2026, 10.32",
    lastProblemCode = "TERMINAL_DEVICE_MISMATCH",
)

@Preview(widthDp = 412, heightDp = 1100)
@Composable
private fun HelpPreview() {
    DagaraTheme {
        val colors = rememberDagaraColors()
        SettingsPageFrame(title = "Bantuan & dukungan", sidebar = null, colors = colors, onBack = {}) {
            HelpContent(previewSupportInfo, SupportContact("6281234567890", "bantuan@contoh.id"), null, colors, {}, {}, {}, {})
        }
    }
}
