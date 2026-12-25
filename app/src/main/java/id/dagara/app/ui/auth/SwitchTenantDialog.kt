package id.dagara.app.ui.auth

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.data.remote.TenantOption
import id.dagara.app.ui.settings.ProfileDimens
import id.dagara.app.ui.settings.pages.SettingsHint
import id.dagara.app.ui.settings.pages.SettingsLabel
import id.dagara.app.ui.settings.pages.SettingsLoading
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

internal val LocalOwnerSwitchTenant = staticCompositionLocalOf<(() -> Unit)?> { null }
internal val LocalLogoutAllDevices = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun SwitchTenantModalDialog(
    viewModel: AuthViewModel,
    currentTenantCode: String?,
    onSwitched: () -> Unit,
    onSyncFirstClick: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val state by viewModel.switchTenantState.collectAsState()
    var blockedForRecovery by remember { mutableStateOf<TenantIsolationResult.Blocked?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadOwnerTenantsForSwitch()
    }

    LaunchedEffect(state) {
        if (state is SwitchTenantState.Switched) {
            viewModel.dismissSwitchTenantState()
            onDismiss()
            onSwitched()
        }
    }

    blockedForRecovery?.let { targetBlocked ->
        TenantRecoveryEscapeHatchDialog(
            blocked = targetBlocked,
            onCompleted = {
                blockedForRecovery = null
                viewModel.dismissSwitchTenantState()
                onDismiss()
            },
            onDismiss = {
                blockedForRecovery = null
            },
        )
        return
    }

    val blockedState = (state as? SwitchTenantState.Blocked)?.blocked
    if (blockedState != null) {
        TenantIsolationBlockedDialog(
            blocked = blockedState,
            onSyncFirstClick = if (onSyncFirstClick != null) {
                {
                    viewModel.dismissSwitchTenantState()
                    onDismiss()
                    onSyncFirstClick()
                }
            } else {
                null
            },
            onExportAndClearClick = {
                blockedForRecovery = blockedState
            },
            onDismiss = {
                viewModel.dismissSwitchTenantState()
                onDismiss()
            },
        )
        return
    }

    val tenants: List<TenantOption> = when (val st = state) {
        is SwitchTenantState.LoadingList -> st.tenants
        is SwitchTenantState.Ready -> st.tenants
        is SwitchTenantState.Switching -> st.tenants
        is SwitchTenantState.Blocked -> st.tenants
        is SwitchTenantState.Error -> st.tenants
        else -> emptyList()
    }
    val isBusy = state is SwitchTenantState.LoadingList || state is SwitchTenantState.Switching
    val errorMsg = (state as? SwitchTenantState.Error)?.message

    val colors = rememberDagaraColors()
    val close = {
        viewModel.dismissSwitchTenantState()
        onDismiss()
    }
    TenantDialog(title = "Pindah usaha", colors = colors, onDismiss = close, dismissLabel = "Tutup", canDismiss = !isBusy) {
        if (isBusy) SettingsLoading(colors)
        when {
            !errorMsg.isNullOrBlank() -> TenantDialogText(errorMsg, colors, color = colors.merah)
            !isBusy && tenants.isEmpty() -> TenantDialogText("Belum ada usaha lain di akun ini.", colors, color = colors.teksKedua)
        }
        tenants.forEach { tenant ->
            TenantOptionRow(
                tenant = tenant,
                isCurrent = !currentTenantCode.isNullOrBlank() && tenant.code.equals(currentTenantCode, ignoreCase = true),
                enabled = !isBusy,
                colors = colors,
                onClick = { viewModel.switchToTenant(tenant.code) },
            )
        }
    }
}

@Composable
private fun TenantOptionRow(
    tenant: TenantOption,
    isCurrent: Boolean,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(ProfileDimens.buttonCorner)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, if (isCurrent) colors.tautan else colors.garisKolom, shape)
            .clickable(enabled = enabled && !isCurrent, role = Role.Button, onClick = onClick)
            .padding(12.dp)
            .testTag("switch-tenant-option-${tenant.code}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.Storefront, contentDescription = null, tint = if (isCurrent) colors.tautan else colors.teksKedua)
        Column(modifier = Modifier.weight(1f)) {
            SettingsLabel(tenant.name.ifBlank { tenant.code }, colors)
            SettingsHint(if (isCurrent) "Kode ${tenant.code} · sedang dibuka" else "Kode ${tenant.code}", colors)
        }
    }
}
