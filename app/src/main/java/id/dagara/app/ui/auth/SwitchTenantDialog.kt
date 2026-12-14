package id.dagara.app.ui.auth

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.remote.DevServerConfigStore
import id.dagara.app.data.remote.TenantOption
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldBorder
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.RadiusControl
import id.dagara.app.ui.theme.SurfaceWhite

internal val LocalOwnerSwitchTenant = staticCompositionLocalOf<(() -> Unit)?> { null }
internal val LocalLogoutAllDevices = staticCompositionLocalOf<(() -> Unit)?> { null }
internal val LocalDevServerConfigStore = staticCompositionLocalOf<DevServerConfigStore?> { null }

@Composable
fun SwitchTenantModalDialog(
    viewModel: AuthViewModel,
    currentTenantCode: String?,
    onSwitched: () -> Unit,
    onSyncFirstClick: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val state by viewModel.switchTenantState.collectAsState()
    var blockedForRecovery by remember { mutableStateOf<id.dagara.app.data.local.isolation.TenantIsolationResult.Blocked?>(null) }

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

    AlertDialog(
        onDismissRequest = {
            if (!isBusy) {
                viewModel.dismissSwitchTenantState()
                onDismiss()
            }
        },
        containerColor = SurfaceWhite,
        title = {
            Text(
                text = "Pindah Usaha",
                fontFamily = KawanSans,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Ink,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            color = Brand,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = if (state is SwitchTenantState.Switching) "Berpindah usaha..." else "Memuat daftar usaha...",
                            fontFamily = KawanSans,
                            fontSize = 13.sp,
                            color = Muted,
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg,
                        fontFamily = KawanSans,
                        fontSize = 13.sp,
                        color = FieldErrorColor,
                    )
                }

                if (!isBusy && tenants.isEmpty() && errorMsg.isNullOrBlank()) {
                    Text(
                        text = "Tidak ada daftar usaha lain yang tersedia.",
                        fontFamily = KawanSans,
                        fontSize = 13.sp,
                        color = Muted,
                    )
                }

                tenants.forEach { tenant ->
                    val isCurrent = !currentTenantCode.isNullOrBlank() &&
                        tenant.code.equals(currentTenantCode, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(RadiusControl))
                            .border(
                                width = 1.dp,
                                color = if (isCurrent) Brand else FieldBorder,
                                shape = RoundedCornerShape(RadiusControl),
                            )
                            .clickable(enabled = !isBusy && !isCurrent) {
                                viewModel.switchToTenant(tenant.code)
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("switch-tenant-option-${tenant.code}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storefront,
                            contentDescription = null,
                            tint = if (isCurrent) Brand else Muted,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tenant.name.ifBlank { tenant.code },
                                fontFamily = KawanSans,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink,
                            )
                            Text(
                                text = if (isCurrent) "Kode: ${tenant.code} (Aktif)" else "Kode: ${tenant.code}",
                                fontFamily = KawanSans,
                                fontSize = 12.sp,
                                color = if (isCurrent) Brand else Muted,
                            )
                        }
                        if (!isCurrent) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Muted,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = {
                    viewModel.dismissSwitchTenantState()
                    onDismiss()
                },
                enabled = !isBusy,
            ) {
                Text("Tutup", fontFamily = KawanSans, color = Ink)
            }
        },
    )
}
