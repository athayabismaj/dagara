package id.dagara.app.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.ui.settings.ProfileDimens
import id.dagara.app.ui.settings.ProfilePrimaryButton
import id.dagara.app.ui.settings.pages.SettingsOutlineButton
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

/** Data usaha sebelumnya di HP ini belum terkirim, sehingga masuk atau pindah usaha ditahan dulu. */
@Composable
fun TenantIsolationBlockedDialog(
    blocked: TenantIsolationResult.Blocked,
    onSyncFirstClick: (() -> Unit)? = null,
    onExportAndClearClick: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = rememberDagaraColors()
    // Transaksi diparkir tidak punya kiriman, jadi "Kirim dulu" tidak akan menyelesaikannya.
    val onSend = onSyncFirstClick.takeUnless { blocked.isOnlyParkedOrders }
    TenantDialog(
        title = if (blocked.isOnlyParkedOrders) "Masih ada transaksi diparkir" else "Data usaha sebelumnya belum terkirim",
        colors = colors,
        onDismiss = onDismiss,
        confirmLabel = if (onSend != null) "Kirim dulu" else "Mengerti",
        onConfirm = onSend ?: onDismiss,
        dismissLabel = "Batal".takeIf { onSend != null },
    ) {
        TenantDialogText(blocked.toIndonesianMessage(), colors)
        if (onExportAndClearClick != null) {
            TenantDialogText("Tidak bisa masuk lagi ke usaha itu? Simpan salinan datanya dulu, baru hapus dari HP ini.", colors)
            SettingsOutlineButton(
                text = "Simpan salinan lalu hapus",
                onClick = onExportAndClearClick,
                colors = colors,
                modifier = Modifier.fillMaxWidth().testTag("tenant-isolation-export-clear-button"),
            )
        }
    }
}

/** Bingkai dialog usaha: isi bisa digulir, tombol selalu terlihat di bawahnya. */
@Composable
internal fun TenantDialog(
    title: String,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmLabel: String? = null,
    onConfirm: () -> Unit = {},
    confirmEnabled: Boolean = true,
    isDanger: Boolean = false,
    dismissLabel: String? = null,
    canDismiss: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(colors.lapisanGelap).safeDrawingPadding().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(ProfileDimens.confirmDialogCorner),
                border = BorderStroke(1.dp, colors.garis),
                modifier = modifier.widthIn(max = ProfileDimens.confirmDialogMaxWidth).fillMaxWidth().testTag("tenant-dialog"),
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(title, style = profileTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks))
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(vertical = 16.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content,
                    )
                    if (confirmLabel != null) {
                        ProfilePrimaryButton(
                            text = confirmLabel,
                            loadingText = confirmLabel,
                            isLoading = false,
                            enabled = confirmEnabled,
                            colors = colors,
                            onClick = onConfirm,
                            testTag = "tenant-dialog-confirm",
                            accentColor = if (isDanger) colors.merah else colors.tombol,
                            accentPressedColor = if (isDanger) colors.merah else colors.tombolTekan,
                            onAccentColor = if (isDanger) colors.permukaan else colors.teksTombol,
                        )
                    }
                    if (dismissLabel != null) {
                        SettingsOutlineButton(
                            text = dismissLabel,
                            onClick = onDismiss,
                            colors = colors,
                            enabled = canDismiss,
                            modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TenantDialogText(
    text: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    color: Color = colors.teks,
) {
    Text(text = text, style = profileTextStyle(14.sp, 20.sp, color = color), modifier = modifier)
}
