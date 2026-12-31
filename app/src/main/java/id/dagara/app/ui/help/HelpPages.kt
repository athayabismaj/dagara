package id.dagara.app.ui.help

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.BuildConfig
import id.dagara.app.data.remote.AppVersionInfo
import id.dagara.app.data.repository.CashierSyncSnapshot
import id.dagara.app.ui.common.LocalTerminalIdentity
import id.dagara.app.ui.components.notifications.rememberCopiedFlag
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ProfileDimens
import id.dagara.app.ui.settings.pages.Frame
import id.dagara.app.ui.settings.pages.SettingsError
import id.dagara.app.ui.settings.pages.SettingsLabel
import id.dagara.app.ui.settings.pages.SettingsOutlineButton
import id.dagara.app.ui.settings.pages.SettingsPageFrame
import id.dagara.app.ui.settings.pages.SettingsPageHost
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

@Composable
internal fun HelpRoute(
    host: SettingsPageHost,
    /** `null` = akun ini tidak menyiapkan toko. */
    onSetupGuideClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val container = host.container
    val colors = rememberDagaraColors()
    val syncFlow = remember(container) { container.cashierSyncRepository.observeSnapshot() }
    val sync by syncFlow.collectAsState(initial = null)
    val deviceCode = LocalTerminalIdentity.current.terminalCode
    val info = remember(sync, deviceCode, host.user) {
        SupportInfo.create(
            appVersion = "${AppVersionInfo.versionName} (${AppVersionInfo.versionCode})",
            phoneModel = phoneModelName(Build.BRAND, Build.MODEL),
            androidVersion = Build.VERSION.RELEASE,
            user = host.user,
            deviceCode = deviceCode,
            deviceNumber = container.terminalReceiptSequenceManager.getDeviceId(),
            sync = sync ?: CashierSyncSnapshot(),
        )
    }
    var openError by remember { mutableStateOf<String?>(null) }

    host.Frame(title = "Bantuan & info", colors = colors) {
        HelpContent(
            versionName = AppVersionInfo.versionName,
            info = info,
            isInfoReady = sync != null,
            whatsAppNumber = remember { supportWhatsAppNumber(BuildConfig.SUPPORT_WHATSAPP) },
            error = openError,
            colors = colors,
            isOwner = host.hasOwnerSidebar,
            onSetupGuideClick = onSetupGuideClick,
            onWhatsAppClick = { number ->
                val uri = Uri.parse("https://wa.me/$number").buildUpon().appendQueryParameter("text", info.asText()).build()
                openError = "WhatsApp tidak bisa dibuka di HP ini.".takeUnless { context.open(Intent(Intent.ACTION_VIEW, uri)) }
            },
        )
    }
}

private fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** Satu daftar: nama di kiri, nilai atau tombol di kanan. */
@Composable
internal fun ColumnScope.HelpContent(
    versionName: String,
    info: SupportInfo,
    /** `false` = jumlah data belum terkirim masih dihitung, jadi infonya belum bisa disalin atau dikirim. */
    isInfoReady: Boolean,
    /** `null` = nomornya tidak diatur. */
    whatsAppNumber: String?,
    error: String?,
    colors: DagaraColorTokens,
    /** Kasir tidak bisa menonaktifkan HP, jadi tidak melihat "HP hilang?". */
    isOwner: Boolean,
    /** `null` = akun ini tidak menyiapkan toko. */
    onSetupGuideClick: (() -> Unit)?,
    onWhatsAppClick: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val copied = rememberCopiedFlag()
    var showLostPhone by rememberSaveable { mutableStateOf(false) }

    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(ProfileDimens.cardRadius),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().testTag("help-list"),
    ) {
        Column {
            HelpValueRow("Versi aplikasi", versionName, colors, "help-version")
            HelpDivider(colors)
            HelpValueRow("HP ini", "${info.phoneModel}, Android ${info.androidVersion}", colors, "help-phone")
            HelpDivider(colors)
            HelpValueRow("Kode usaha", info.businessCode, colors, "help-business-code")
            HelpDivider(colors)
            HelpValueRow("Nomor kasir", info.deviceCode, colors, "help-cashier-number")
            if (onSetupGuideClick != null) {
                HelpDivider(colors)
                HelpActionRow("Panduan memulai", "Mulai", onSetupGuideClick, colors, "help-setup-guide")
            }
            if (isOwner) {
                HelpDivider(colors)
                HelpActionRow("HP hilang?", "Lihat", { showLostPhone = true }, colors, "help-lost-phone")
            }
            if (whatsAppNumber != null) {
                HelpDivider(colors)
                HelpActionRow("Hubungi kami", "WhatsApp", { onWhatsAppClick(whatsAppNumber) }, colors, "help-whatsapp", isInfoReady)
            }
            HelpDivider(colors)
            HelpActionRow(
                title = "Info untuk bantuan",
                action = if (copied.isCopied) "Tersalin" else "Salin",
                onClick = {
                    clipboard.setText(AnnotatedString(info.asText()))
                    copied.mark()
                },
                colors = colors,
                testTag = "help-copy",
                enabled = isInfoReady,
            )
        }
    }
    SettingsError(error, colors)

    if (showLostPhone) {
        ProfileConfirmDialog(
            title = "HP hilang?",
            message = "Bila HP-mu hilang, segera ganti kata sandi di Profil. Bila HP kasir hilang, nonaktifkan di HP kasir.",
            confirmLabel = null,
            dismissLabel = "Tutup",
            isDanger = false,
            colors = colors,
            onDismiss = { showLostPhone = false },
            onConfirm = {},
            dialogTestTag = "help-lost-phone-dialog",
        )
    }
}

@Composable
private fun HelpDivider(colors: DagaraColorTokens) = HorizontalDivider(thickness = 1.dp, color = colors.garis)

@Composable
private fun HelpValueRow(title: String, value: String, colors: DagaraColorTokens, testTag: String) {
    HelpRow(title, colors, Modifier.semantics(mergeDescendants = true) {}.testTag(testTag)) {
        Text(
            text = value.trim().ifEmpty { "Belum ada" },
            style = profileTextStyle(14.sp, 20.sp, color = colors.teksKedua).copy(textAlign = TextAlign.End),
            modifier = Modifier.weight(VALUE_WEIGHT),
        )
    }
}

@Composable
private fun HelpActionRow(
    title: String,
    action: String,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    testTag: String,
    enabled: Boolean = true,
) {
    HelpRow(title, colors) {
        SettingsOutlineButton(action, onClick, colors, Modifier.widthIn(min = 104.dp).testTag(testTag), enabled = enabled)
    }
}

@Composable
private fun HelpRow(
    title: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) { SettingsLabel(title, colors) }
        trailing()
    }
}

/** Nilai panjang seperti nama HP mendapat ruang lebih daripada judulnya. */
private const val VALUE_WEIGHT = 1.4f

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

@Preview(widthDp = 412, heightDp = 760)
@Composable
private fun HelpPreview() {
    DagaraTheme {
        val colors = rememberDagaraColors()
        SettingsPageFrame(title = "Bantuan & info", sidebar = null, colors = colors, onBack = {}) {
            HelpContent("1.0.0", previewSupportInfo, true, "6281234567890", null, colors, isOwner = true, onSetupGuideClick = {}, onWhatsAppClick = {})
        }
    }
}
