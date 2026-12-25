package id.dagara.app.ui.security

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.pages.SettingsCard
import id.dagara.app.ui.settings.pages.SettingsError
import id.dagara.app.ui.settings.pages.SettingsHint
import id.dagara.app.ui.settings.pages.SettingsLoading
import id.dagara.app.ui.settings.pages.SettingsOutlineButton
import id.dagara.app.ui.settings.pages.SettingsPageFrame
import id.dagara.app.ui.settings.pages.SettingsValue
import id.dagara.app.ui.settings.pages.formatDeviceTime
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** HP yang sedang masuk ke akun ini. Mengeluarkan semuanya sekaligus hanya ada di Pengaturan. */
@Composable
internal fun ColumnScope.ActiveSessionsContent(
    state: ActiveSessionsUiState,
    timezone: String,
    colors: DagaraColorTokens,
    onRefresh: () -> Unit,
    onRevokeSession: (String) -> Unit,
) {
    var pendingRevoke by remember { mutableStateOf<DeviceSessionDto?>(null) }

    SettingsError(state.errorMessage, colors)
    if (state.isLoading && state.sessions.isEmpty()) {
        SettingsLoading(colors)
        return
    }
    if (state.sessions.isEmpty() && state.errorMessage == null) {
        SettingsHint("Tidak ada HP yang sedang masuk.", colors)
    }
    state.sessions.forEach { session ->
        SettingsCard(
            title = session.displayName(),
            description = if (session.current) "HP ini" else null,
            colors = colors,
            modifier = Modifier.testTag("session-card-${session.familyId}"),
        ) {
            SettingsValue("Nomor perangkat", session.deviceId, colors)
            SettingsValue("Terakhir dipakai", formatDeviceTime(session.lastUsedAt, timezone), colors)
            if (!session.current) {
                SettingsOutlineButton(
                    text = "Keluarkan HP ini",
                    onClick = { pendingRevoke = session },
                    colors = colors,
                    modifier = Modifier.fillMaxWidth().testTag("revoke-session-${session.familyId}"),
                    enabled = state.revokingFamilyId == null,
                    isLoading = state.revokingFamilyId == session.familyId,
                    contentColor = colors.merah,
                )
            }
        }
    }
    SettingsOutlineButton(
        text = "Muat ulang",
        onClick = onRefresh,
        colors = colors,
        modifier = Modifier.testTag("sessions-refresh"),
        isLoading = state.isLoading,
    )

    pendingRevoke?.let { session ->
        ProfileConfirmDialog(
            title = "Keluarkan ${session.displayName()}?",
            message = "HP itu harus masuk lagi. Transaksi yang belum terkirim di sana tidak terhapus dan bisa dikirim setelah masuk lagi.",
            confirmLabel = "Keluarkan",
            dismissLabel = "Batal",
            isDanger = true,
            colors = colors,
            onDismiss = { pendingRevoke = null },
            onConfirm = {
                pendingRevoke = null
                onRevokeSession(session.familyId)
            },
            dialogTestTag = "session-revoke-dialog",
            confirmTestTag = "session-revoke-confirm",
        )
    }
}

private fun DeviceSessionDto.displayName(): String =
    listOfNotNull(terminalCode, terminalLabel).filter(String::isNotBlank).joinToString(" · ").ifEmpty { "HP lain".takeUnless { current } ?: "HP ini" }

internal val previewSessions = listOf(
    DeviceSessionDto(
        familyId = "fam-1",
        deviceId = "android-1a2b3c4d",
        clientType = "android",
        terminalCode = "01",
        terminalLabel = "HP Pemilik",
        createdAt = "2026-12-10T08:00:00Z",
        lastUsedAt = "2026-12-13T10:00:00Z",
        expiresAt = "2026-12-20T08:00:00Z",
        current = true,
    ),
    DeviceSessionDto(
        familyId = "fam-2",
        deviceId = "android-5e6f7a8b",
        clientType = "android",
        terminalCode = "02",
        terminalLabel = "Kasir depan",
        createdAt = "2026-12-11T08:00:00Z",
        lastUsedAt = "2026-12-13T09:15:00Z",
        expiresAt = "2026-12-21T08:00:00Z",
    ),
)

@Preview(widthDp = 412, heightDp = 800)
@Composable
private fun ActiveSessionsPreview() {
    DagaraTheme {
        val colors = rememberDagaraColors()
        SettingsPageFrame(title = "Sesi login aktif", sidebar = null, colors = colors, onBack = {}) {
            ActiveSessionsContent(ActiveSessionsUiState(isLoading = false, sessions = previewSessions), "Asia/Jakarta", colors, {}, {})
        }
    }
}
