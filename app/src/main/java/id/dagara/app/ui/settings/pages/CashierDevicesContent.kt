package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.PosTerminalDto
import id.dagara.app.ui.components.notifications.rememberCopiedFlag
import id.dagara.app.ui.settings.CashierDeviceUiState
import id.dagara.app.ui.settings.DeviceHistoryUiState
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MAX_DEVICE_NAME = 100
private const val CODE_LENGTH = 2
private const val MOVE_WARNING = "Hanya untuk HP lama yang rusak atau hilang. Transaksi yang belum terkirim di HP lama akan ditolak " +
    "server. Bila HP lama masih menyala, kirim dulu semua transaksinya."

internal data class CashierDeviceActions(
    val onRefresh: () -> Unit,
    val onRegister: (code: String, name: String) -> Unit,
    val onMoveHere: (code: String, name: String?) -> Unit,
    val onRename: (code: String, name: String) -> Unit,
    val onSetActive: (code: String, isActive: Boolean) -> Unit,
    val onOpenHistory: (String) -> Unit,
    val onLoadMoreHistory: () -> Unit,
    val onCloseHistory: () -> Unit,
    val onDismissMoveWarning: () -> Unit,
    val onRefreshedShown: () -> Unit = {},
)

/** Status HP ini; tampil untuk pemilik dan kasir. */
@Composable
internal fun ThisDeviceCard(
    state: CashierDeviceUiState,
    colors: DagaraColorTokens,
    timezone: String,
    onRefresh: () -> Unit,
    unregisteredHint: String,
    onRefreshedShown: () -> Unit = {},
    extraAction: (@Composable () -> Unit)? = null,
) {
    val clipboard = LocalClipboardManager.current
    val copied = rememberCopiedFlag()
    val refreshed = rememberCopiedFlag()
    LaunchedEffect(state.isRefreshed) {
        if (state.isRefreshed) {
            refreshed.mark()
            onRefreshedShown()
        }
    }
    SettingsCard(title = "HP ini", colors = colors, modifier = Modifier.testTag("settings-terminal-card")) {
        if (state.isRegistered) {
            SettingsValue(
                label = "Kode dan nama",
                value = listOfNotNull(state.ownCode, state.ownLabel?.takeIf(String::isNotBlank)).joinToString(" · "),
                colors = colors,
                valueTestTag = "terminal-code-value",
            )
        } else {
            SettingsWarning("HP ini belum terdaftar sebagai HP kasir. $unregisteredHint", colors)
        }
        SettingsValue("Nomor perangkat", state.deviceId, colors)
        state.syncedAtMillis?.let {
            SettingsHint("Terakhir diperiksa ${formatDeviceTime(Instant.ofEpochMilli(it), timezone)}", colors)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsOutlineButton(
                text = if (copied.isCopied) "Disalin" else "Salin nomor",
                onClick = {
                    clipboard.setText(AnnotatedString(state.deviceId))
                    copied.mark()
                },
                colors = colors,
                modifier = Modifier.weight(1f).testTag("terminal-copy-device-id"),
            )
            SettingsOutlineButton(
                text = if (refreshed.isCopied) "Diperbarui" else "Periksa status",
                onClick = onRefresh,
                colors = colors,
                isLoading = state.isSyncing,
                modifier = Modifier.weight(1f).testTag("terminal-refresh"),
            )
        }
        extraAction?.invoke()
    }
}

@Composable
internal fun ColumnScope.CashierDevicesContent(
    state: CashierDeviceUiState,
    actions: CashierDeviceActions,
    isTablet: Boolean,
    timezone: String,
    colors: DagaraColorTokens,
) {
    var dialog by remember { mutableStateOf<DeviceDialog?>(null) }
    val devices = state.devices

    SettingsHint("Hanya HP yang didaftarkan di sini yang bisa dipakai berjualan.", colors)
    ThisDeviceCard(
        state = state,
        colors = colors,
        timezone = timezone,
        onRefresh = actions.onRefresh,
        unregisteredHint = "Daftarkan supaya bisa dipakai berjualan.",
        onRefreshedShown = actions.onRefreshedShown,
    ) {
        if (!state.isRegistered) {
            SettingsOutlineButton(
                text = "Daftarkan HP ini",
                onClick = { dialog = DeviceDialog.Register },
                colors = colors,
                enabled = devices != null && !state.isSubmitting,
                isLoading = state.isSubmitting,
                modifier = Modifier.testTag("terminal-register"),
            )
        }
    }
    SettingsError(state.error, colors)

    SettingsCard(
        title = "Semua HP kasir",
        description = "Untuk menambah HP lain, masuk sebagai pemilik di HP itu lalu daftarkan dari halaman ini.",
        colors = colors,
        modifier = Modifier.testTag("owner-terminal-list"),
    ) {
        when {
            state.listError != null -> {
                SettingsError(state.listError, colors)
                SettingsOutlineButton("Coba lagi", actions.onRefresh, colors, isLoading = state.isSyncing)
            }
            devices == null -> SettingsHint("Memuat daftar HP kasir…", colors)
            devices.isEmpty() -> SettingsHint("Belum ada HP kasir.", colors)
        }
        devices.orEmpty().forEachIndexed { index, device ->
            if (index > 0) HorizontalDivider(color = colors.garis)
            DeviceRow(
                device = device,
                isThisDevice = device.deviceId == state.deviceId,
                enabled = !state.isSubmitting,
                colors = colors,
                onOpenHistory = actions.onOpenHistory,
                onAction = { dialog = it },
            )
        }
    }

    DeviceDialogs(dialog, state, actions, isTablet, colors) { dialog = null }
    state.history?.let { DeviceHistorySheet(it, isTablet, timezone, colors, actions) }
    state.moveWarning?.let { warning ->
        ProfileConfirmDialog(
            title = "Kode dipindahkan",
            message = warning,
            confirmLabel = null,
            dismissLabel = "Mengerti",
            isDanger = false,
            colors = colors,
            onDismiss = actions.onDismissMoveWarning,
            onConfirm = actions.onDismissMoveWarning,
            dialogTestTag = "terminal-reassign-warning",
        )
    }
}

private sealed interface DeviceDialog {
    data object Register : DeviceDialog
    data class Rename(val device: PosTerminalDto) : DeviceDialog
    data class Toggle(val device: PosTerminalDto) : DeviceDialog
    data class Move(val device: PosTerminalDto) : DeviceDialog
}

@Composable
private fun DeviceRow(
    device: PosTerminalDto,
    isThisDevice: Boolean,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onOpenHistory: (String) -> Unit,
    onAction: (DeviceDialog) -> Unit,
) {
    val code = device.terminalCode
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("owner-terminal-row-$code")) {
        SettingsLabel("$code · ${device.label?.takeIf(String::isNotBlank) ?: "Tanpa nama"}", colors)
        SettingsHint(
            text = listOfNotNull(
                if (device.isActive) "Aktif" else "Nonaktif",
                "HP ini".takeIf { isThisDevice },
                device.appVersion?.takeIf(String::isNotBlank)?.let { "Versi $it" },
            ).joinToString(" · "),
            colors = colors,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsOutlineButton(
                "Ubah nama", { onAction(DeviceDialog.Rename(device)) }, colors, Modifier.weight(1f).testTag("terminal-rename-$code"), enabled,
            )
            SettingsOutlineButton(
                text = if (device.isActive) "Nonaktifkan" else "Aktifkan",
                onClick = { onAction(DeviceDialog.Toggle(device)) },
                colors = colors,
                modifier = Modifier.weight(1f).testTag("terminal-toggle-$code"),
                enabled = enabled,
                contentColor = if (device.isActive) colors.merah else colors.teks,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsOutlineButton(
                "Riwayat HP", { onOpenHistory(code) }, colors,
                Modifier.weight(1f).testTag("terminal-device-history-$code"), enabled,
            )
            if (!isThisDevice) {
                SettingsOutlineButton(
                    "Pindah ke HP ini", { onAction(DeviceDialog.Move(device)) }, colors,
                    Modifier.weight(1f).testTag("terminal-reassign-$code"), enabled,
                )
            }
        }
    }
}

@Composable
private fun DeviceDialogs(
    dialog: DeviceDialog?,
    state: CashierDeviceUiState,
    actions: CashierDeviceActions,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClose: () -> Unit,
) {
    when (dialog) {
        null -> Unit
        DeviceDialog.Register -> DeviceNameSheet(
            title = "Daftarkan HP ini",
            initialCode = state.suggestedCode,
            initialName = "",
            isTablet = isTablet,
            colors = colors,
            onDismiss = onClose,
        ) { code, name ->
            onClose()
            actions.onRegister(code, name)
        }
        is DeviceDialog.Rename -> DeviceNameSheet(
            title = "Ubah nama HP ${dialog.device.terminalCode}",
            initialCode = null,
            initialName = dialog.device.label.orEmpty(),
            isTablet = isTablet,
            colors = colors,
            onDismiss = onClose,
        ) { _, name ->
            onClose()
            actions.onRename(dialog.device.terminalCode, name)
        }
        is DeviceDialog.Toggle -> {
            val willActivate = !dialog.device.isActive
            val code = dialog.device.terminalCode
            ProfileConfirmDialog(
                title = if (willActivate) "Aktifkan HP $code?" else "Nonaktifkan HP $code?",
                message = if (willActivate) {
                    "HP ini bisa dipakai berjualan lagi."
                } else {
                    "HP dengan kode ini tidak bisa berjualan sampai diaktifkan lagi. Pastikan semua transaksinya sudah terkirim."
                },
                confirmLabel = if (willActivate) "Aktifkan" else "Nonaktifkan",
                dismissLabel = "Batal",
                isDanger = !willActivate,
                colors = colors,
                onDismiss = onClose,
                onConfirm = {
                    onClose()
                    actions.onSetActive(code, willActivate)
                },
            )
        }
        is DeviceDialog.Move -> ProfileConfirmDialog(
            title = "Pindahkan kode ${dialog.device.terminalCode} ke HP ini?",
            message = MOVE_WARNING,
            confirmLabel = "Pindahkan",
            dismissLabel = "Batal",
            isDanger = true,
            colors = colors,
            onDismiss = onClose,
            onConfirm = {
                onClose()
                actions.onMoveHere(dialog.device.terminalCode, dialog.device.label)
            },
        )
    }
}

@Composable
private fun DeviceNameSheet(
    title: String,
    initialCode: String?,
    initialName: String,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onSubmit: (code: String, name: String) -> Unit,
) {
    var code by remember { mutableStateOf(initialCode.orEmpty()) }
    var name by remember { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }
    val needsCode = initialCode != null
    SettingsFormSheet(
        title = title,
        isTablet = isTablet,
        colors = colors,
        error = error,
        onDismiss = onDismiss,
        onSubmit = {
            when {
                needsCode && (code.toIntOrNull() ?: 0) == 0 -> error = "Kode perangkat harus 2 angka, dari 01 sampai 99."
                !needsCode && name.isBlank() -> error = "Nama HP wajib diisi."
                else -> onSubmit(code, name.trim())
            }
        },
        testTag = "terminal-name-sheet",
    ) {
        if (needsCode) {
            ProfileFormField(
                label = "Kode perangkat",
                value = code,
                onValueChange = {
                    code = it.filter(Char::isDigit).take(CODE_LENGTH)
                    error = null
                },
                colors = colors,
                helperText = "Dua angka yang ikut tampil di nomor nota.",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                fieldTestTag = "terminal-code-input",
            )
        }
        ProfileFormField(
            label = if (needsCode) "Nama HP (opsional)" else "Nama HP",
            value = name,
            onValueChange = {
                name = it.take(MAX_DEVICE_NAME)
                error = null
            },
            colors = colors,
            placeholder = "Contoh: HP kasir depan",
            fieldTestTag = "terminal-label-input",
        )
    }
}

@Composable
private fun DeviceHistorySheet(
    history: DeviceHistoryUiState,
    isTablet: Boolean,
    timezone: String,
    colors: DagaraColorTokens,
    actions: CashierDeviceActions,
) {
    ProfileModalSheetOrDialog(
        isTablet = isTablet,
        dismissEnabled = true,
        colors = colors,
        onDismiss = actions.onCloseHistory,
        testTag = "terminal-device-history-dialog",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsLabel("HP yang pernah memakai kode ${history.terminalCode}", colors)
            if (history.items.isEmpty() && !history.isLoading && history.error == null) SettingsHint("Belum ada riwayat.", colors)
            history.items.forEach { item ->
                Column {
                    SettingsLabel(item.deviceId, colors)
                    val until = item.validTo?.takeIf(String::isNotBlank)?.let { formatDeviceTime(it, timezone) } ?: "sekarang"
                    SettingsHint("${formatDeviceTime(item.validFrom, timezone)} sampai $until", colors)
                    item.changedByName?.takeIf(String::isNotBlank)?.let { SettingsHint("Diubah oleh $it", colors) }
                }
            }
            SettingsError(history.error, colors)
            if (history.isLoading) {
                SettingsHint("Memuat riwayat…", colors)
            } else if (history.hasMore || history.error != null) {
                SettingsOutlineButton(
                    if (history.error == null) "Muat lagi" else "Coba lagi",
                    actions.onLoadMoreHistory,
                    colors,
                    Modifier.testTag("terminal-device-history-load-more"),
                )
            }
            SettingsOutlineButton("Tutup", actions.onCloseHistory, colors, Modifier.testTag("terminal-device-history-close"))
        }
    }
}

private val DEVICE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))
private const val DEFAULT_ZONE = "Asia/Jakarta"

internal fun formatDeviceTime(isoTime: String, timezone: String): String =
    runCatching { formatDeviceTime(Instant.parse(isoTime), timezone) }.getOrDefault(isoTime)

internal fun formatDeviceTime(instant: Instant, timezone: String): String {
    val zone = runCatching { ZoneId.of(timezone) }.getOrElse { ZoneId.of(DEFAULT_ZONE) }
    return instant.atZone(zone).format(DEVICE_TIME)
}
