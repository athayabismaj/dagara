package id.dagara.app.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.LogoutConfirmation
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.settings.ProfileAvatarCircle
import id.dagara.app.ui.settings.ProfileDimens
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.settings.formatProfileInitials
import id.dagara.app.ui.settings.formatProfileRoleLabel
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Popup akun untuk pemilik dan kasir. Isi lain ada di Pengaturan (pemilik) atau Menu (kasir). */
@Composable
internal fun AccountSheet(
    userName: String,
    role: String,
    unsentCount: Int,
    onDismiss: () -> Unit,
    onProfileClick: () -> Unit,
    onLockScreen: (() -> Unit)?,
    onSyncClick: () -> Unit,
    onLogout: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    var isConfirmingLogout by remember { mutableStateOf(false) }
    if (isConfirmingLogout) {
        LogoutConfirmation(
            onDismiss = {
                isConfirmingLogout = false
                onDismiss()
            },
            onLogout = onLogout,
            colors = colors,
        )
        return
    }

    fun closeThen(action: () -> Unit): () -> Unit = {
        onDismiss()
        action()
    }

    val roleLabel = formatProfileRoleLabel(role)
    ProfileModalSheetOrDialog(
        isTablet = LocalConfiguration.current.screenWidthDp.dp >= ProfileDimens.hpBreakpoint,
        dismissEnabled = true,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "account-sheet",
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 12.dp),
        ) {
            ProfileAvatarCircle(formatProfileInitials(userName), 44.dp, 16.sp, 22.sp, colors)
            Column(modifier = Modifier.weight(1f)) {
                Text(userName, style = profileTextStyle(16.sp, 22.sp, FontWeight.SemiBold, colors.teks), maxLines = 1)
                Text(roleLabel, style = profileTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua))
            }
        }
        HorizontalDivider(color = colors.garis)
        AccountRow("Profil", OwnerIcons.UserSingle, closeThen(onProfileClick), colors, "account-row-profile")
        onLockScreen?.let { AccountRow("Kunci layar", OwnerIcons.LockClosed, closeThen(it), colors, "account-row-lock") }
        AccountRow(
            label = "Pengiriman data",
            icon = OwnerIcons.SyncArrows,
            onClick = closeThen(onSyncClick),
            colors = colors,
            testTag = "account-row-sync",
            detail = if (unsentCount > 0) "Belum terkirim ($unsentCount)" else "Terkirim",
            detailColor = if (unsentCount > 0) colors.teksPeringatan else colors.teksKedua,
        )
        HorizontalDivider(color = colors.garis)
        AccountRow("Keluar", OwnerIcons.Logout, { isConfirmingLogout = true }, colors, "account-row-logout", labelColor = colors.merah)
    }
}

@Composable
private fun AccountRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    testTag: String,
    labelColor: Color = colors.teks,
    detail: String? = null,
    detailColor: Color = colors.teksKedua,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = labelColor, modifier = Modifier.size(20.dp))
        Text(label, style = profileTextStyle(15.sp, 22.sp, FontWeight.Medium, labelColor), modifier = Modifier.weight(1f))
        detail?.let { Text(it, style = profileTextStyle(13.sp, 18.sp, FontWeight.Medium, detailColor)) }
    }
}

@Preview(widthDp = 412, heightDp = 600)
@Composable
private fun AccountSheetPreview() {
    DagaraTheme { AccountSheet("Rina", "KASIR", 2, {}, {}, {}, {}, {}) }
}
