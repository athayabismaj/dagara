package com.tbterminal.app.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.remote.dto.DeviceSessionDto
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbError
import com.tbterminal.app.ui.theme.TbGreen
import com.tbterminal.app.ui.theme.TbGreenLight
import com.tbterminal.app.ui.theme.TbterminalappTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveSessionsScreen(
    uiState: ActiveSessionsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRevokeSession: (String) -> Unit,
    onLogoutAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingRevoke by remember { mutableStateOf<DeviceSessionDto?>(null) }
    var showLogoutAllConfirm by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFFF6F7F5),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Sesi login aktif",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Ink,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Ink,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !uiState.isLoading) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Muat ulang",
                            tint = Ink,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceWhite),
            )
        },
        bottomBar = {
            Surface(color = SurfaceWhite, shadowElevation = 4.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Button(
                        onClick = { showLogoutAllConfirm = true },
                        enabled = !uiState.isMutating && !uiState.isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TbError,
                            contentColor = OnBrand,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sessions-logout-all-button"),
                    ) {
                        Text(
                            text = if (uiState.isMutating) "Mengeluarkan semua sesi..." else "Keluar dari semua perangkat",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            uiState.actionMessage?.let { msg ->
                Surface(
                    color = TbGreenLight,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        color = TbGreen,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    color = Color(0xFFFDF0F3),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        color = TbError,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            when {
                uiState.isLoading && uiState.sessions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Brand)
                    }
                }
                uiState.sessions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Tidak ada sesi login aktif.",
                            color = Muted,
                            fontSize = 14.sp,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("active-sessions-list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(uiState.sessions, key = { it.familyId }) { session ->
                            DeviceSessionCard(
                                session = session,
                                isRevoking = uiState.revokingFamilyId == session.familyId,
                                revokeEnabled = uiState.revokingFamilyId == null && !uiState.isMutating,
                                onRevokeClick = { pendingRevoke = session },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingRevoke?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRevoke = null },
            title = { Text(text = "Cabut sesi perangkat?") },
            text = {
                Text(
                    text = "Perangkat ${target.terminalLabel ?: target.deviceId} akan keluar secara paksa.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.familyId
                        pendingRevoke = null
                        onRevokeSession(id)
                    },
                ) {
                    Text(text = "Cabut", color = TbError)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevoke = null }) {
                    Text(text = "Batal")
                }
            },
        )
    }

    if (showLogoutAllConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutAllConfirm = false },
            title = { Text(text = "Keluar dari semua perangkat?") },
            text = {
                Text(
                    text = "Semua perangkat termasuk perangkat ini akan keluar. Pastikan transaksi offline sudah disinkronkan.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutAllConfirm = false
                        onLogoutAll()
                    },
                ) {
                    Text(text = "Keluar semua", color = TbError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutAllConfirm = false }) {
                    Text(text = "Batal")
                }
            },
        )
    }
}

@Composable
private fun DeviceSessionCard(
    session: DeviceSessionDto,
    isRevoking: Boolean,
    revokeEnabled: Boolean,
    onRevokeClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("session-card-${session.familyId}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        border = BorderStroke(1.dp, OwnerBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Devices,
                        contentDescription = null,
                        tint = Brand,
                        modifier = Modifier.size(18.dp),
                    )
                    val title = listOfNotNull(
                        session.terminalLabel?.takeIf { it.isNotBlank() },
                        session.terminalCode?.takeIf { it.isNotBlank() },
                    ).joinToString(" • ").ifBlank { session.clientType.uppercase() }
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                    )
                }
                if (session.current) {
                    Surface(
                        color = TbGreenLight,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "Perangkat ini",
                            color = TbGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Text(
                text = "ID perangkat: ${session.deviceId}",
                fontSize = 12.sp,
                color = Muted,
            )
            Text(
                text = "Terakhir aktif: ${session.lastUsedAt}",
                fontSize = 12.sp,
                color = Muted,
            )

            if (!session.current) {
                OutlinedButton(
                    onClick = onRevokeClick,
                    enabled = revokeEnabled,
                    border = BorderStroke(1.dp, TbError),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TbError),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("revoke-session-${session.familyId}"),
                ) {
                    Text(
                        text = if (isRevoking) "Mencabut sesi..." else "Cabut sesi ini",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ActiveSessionsScreenPreview() {
    TbterminalappTheme {
        ActiveSessionsScreen(
            uiState = ActiveSessionsUiState(
                isLoading = false,
                sessions = listOf(
                    DeviceSessionDto(
                        familyId = "fam-1",
                        deviceId = "android-dev-01",
                        clientType = "android",
                        terminalCode = "01",
                        terminalLabel = "HP Owner",
                        createdAt = "2026-12-10T08:00:00Z",
                        lastUsedAt = "2026-12-13T10:00:00Z",
                        expiresAt = "2026-12-20T08:00:00Z",
                        current = true,
                    ),
                    DeviceSessionDto(
                        familyId = "fam-2",
                        deviceId = "android-dev-02",
                        clientType = "android",
                        terminalCode = "02",
                        terminalLabel = "Kasir Depan",
                        createdAt = "2026-12-11T08:00:00Z",
                        lastUsedAt = "2026-12-13T09:15:00Z",
                        expiresAt = "2026-12-21T08:00:00Z",
                        current = false,
                    ),
                ),
            ),
            onBack = {},
            onRefresh = {},
            onRevokeSession = {},
            onLogoutAll = {},
        )
    }
}
