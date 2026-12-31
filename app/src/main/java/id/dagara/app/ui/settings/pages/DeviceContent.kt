package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.dagara.app.data.printer.PrinterConnectionType
import id.dagara.app.data.printer.PrinterDeviceItem
import id.dagara.app.ui.settings.DeviceSettingsForm
import id.dagara.app.ui.settings.DeviceSettingsUiState
import id.dagara.app.ui.theme.DagaraColorTokens

internal data class DeviceSettingsActions(
    val onRetry: () -> Unit,
    val onEdit: (DeviceSettingsForm.() -> DeviceSettingsForm) -> Unit,
    val onSelectConnection: (PrinterConnectionType) -> Unit,
    val onSelectPrinter: (PrinterDeviceItem) -> Unit,
    val onScan: () -> Unit,
    val onTestPrint: () -> Unit,
    val onTestDrawer: () -> Unit,
    val onSave: () -> Unit,
)

@Composable
internal fun ColumnScope.DeviceSettingsContent(
    state: DeviceSettingsUiState,
    actions: DeviceSettingsActions,
    /** Pemilik tidak berjualan dari akunnya, jadi pengaturan yang hanya terasa di Kasir diberi keterangan. */
    isOwner: Boolean,
    colors: DagaraColorTokens,
) {
    if (!state.isLoaded) {
        if (state.error == null) SettingsLoading(colors) else SettingsLoadFailed(state.error, actions.onRetry, colors)
        return
    }
    SettingsHint("Hanya berlaku di HP ini.", colors)
    PrinterCard(state, actions, isOwner, colors)
    SettingsCard(
        title = "Pemindai barcode",
        description = SALES_ONLY_HINT.takeIf { isOwner },
        colors = colors,
    ) {
        SettingsSwitchRow("Bunyi saat barcode terbaca", state.form.scannerSound, { actions.onEdit { copy(scannerSound = it) } }, colors)
        SettingsSwitchRow("Getar saat barcode terbaca", state.form.scannerVibrate, { actions.onEdit { copy(scannerVibrate = it) } }, colors)
    }
    SettingsError(state.error, colors)
    SettingsSaveButton(state.isSaving, state.hasChanges, actions.onSave, colors, "settings-device-save")
}

@Composable
private fun PrinterCard(state: DeviceSettingsUiState, actions: DeviceSettingsActions, isOwner: Boolean, colors: DagaraColorTokens) {
    val form = state.form
    var hasSearched by rememberSaveable(form.connectionType) { mutableStateOf(false) }
    val bluetooth = rememberBluetoothSearch {
        hasSearched = true
        actions.onScan()
    }
    val isNothingFound = hasSearched && !state.isScanningPrinters && state.availablePrinters.isEmpty() &&
        state.error == null && bluetooth.obstacle == null

    SettingsCard(title = "Printer struk", colors = colors, modifier = Modifier.testTag("settings-section-device")) {
        SettingsChoices(
            options = listOf(
                PrinterConnectionType.BLUETOOTH to "Bluetooth",
                PrinterConnectionType.USB to "Kabel USB",
                PrinterConnectionType.SYSTEM to "Printer bawaan Android",
            ),
            selected = form.connectionType,
            onSelect = actions.onSelectConnection,
            colors = colors,
            optionTestTag = { "settings-printer-${it.name}" },
        )
        when (form.connectionType) {
            PrinterConnectionType.BLUETOOTH -> {
                SettingsValue("Printer dipilih", form.printerName.ifBlank { "Belum dipilih" }, colors)
                if (isNothingFound) {
                    SettingsWarning(
                        "Printer belum ditemukan. Pasangkan printer di pengaturan Bluetooth HP dulu.", colors, Modifier.testTag("settings-no-printer"),
                    )
                } else {
                    SettingsHint("Pasangkan printer lewat pengaturan Bluetooth HP dulu, lalu cari di sini.", colors)
                }
                bluetooth.obstacle?.let { BluetoothObstacleNotice(it, bluetooth.solve, colors) }
                SettingsOutlineButton(
                    text = if (isNothingFound) "Cari lagi" else "Cari printer",
                    onClick = bluetooth.search,
                    colors = colors,
                    modifier = Modifier.testTag("settings-scan-printers"),
                    isLoading = state.isScanningPrinters,
                )
                if (state.availablePrinters.isNotEmpty()) {
                    SettingsChoices(
                        options = state.availablePrinters.map { it.address to it.name.ifBlank { it.address } },
                        selected = form.printerAddress,
                        onSelect = { address ->
                            state.availablePrinters.firstOrNull { it.address == address }?.let(actions.onSelectPrinter)
                        },
                        colors = colors,
                        perRow = 1,
                    )
                }
            }
            PrinterConnectionType.USB -> {
                SettingsHint(
                    text = state.availablePrinters.firstOrNull()?.let { "Printer terdeteksi: ${it.name}" }
                        ?: "Sambungkan printer ke HP dengan kabel USB (OTG).",
                    colors = colors,
                )
                SettingsOutlineButton(
                    "Periksa kabel USB", actions.onScan, colors, Modifier.testTag("settings-scan-printers"),
                    isLoading = state.isScanningPrinters,
                )
            }
            PrinterConnectionType.SYSTEM ->
                SettingsHint("Struk dicetak lewat jendela cetak Android. Potong kertas dan buka laci otomatis tidak tersedia.", colors)
        }
        SettingsLabel("Ukuran kertas", colors)
        SettingsChoices(
            options = listOf("58mm" to "58 mm", "80mm" to "80 mm"),
            selected = form.paperSize,
            onSelect = { actions.onEdit { copy(paperSize = it) } },
            colors = colors,
            perRow = 2,
        )
        val hasDirectPrinter = form.connectionType != PrinterConnectionType.SYSTEM
        SettingsSwitchRow(
            title = "Cetak struk otomatis",
            description = when {
                !hasDirectPrinter -> "Tidak tersedia untuk printer bawaan Android, karena Android selalu meminta konfirmasi."
                isOwner -> "Setiap pembayaran selesai. $SALES_ONLY_HINT"
                else -> "Setiap pembayaran selesai."
            },
            checked = form.autoPrintReceipt && hasDirectPrinter,
            onCheckedChange = { actions.onEdit { copy(autoPrintReceipt = it) } },
            colors = colors,
            modifier = Modifier.testTag("settings-auto-print"),
            enabled = hasDirectPrinter,
        )
        if (hasDirectPrinter) {
            SettingsSwitchRow(
                title = "Potong kertas otomatis",
                description = "Untuk printer yang punya pemotong kertas.",
                checked = form.autoCutPaper,
                onCheckedChange = { actions.onEdit { copy(autoCutPaper = it) } },
                colors = colors,
            )
            SettingsSwitchRow(
                title = "Buka laci uang otomatis",
                description = "Laci yang tersambung ke printer terbuka saat uang tunai masuk atau keluar.",
                checked = form.openCashDrawer,
                onCheckedChange = { actions.onEdit { copy(openCashDrawer = it) } },
                colors = colors,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsOutlineButton(
                "Uji cetak struk", actions.onTestPrint, colors, Modifier.weight(1f).testTag("settings-test-print"), !state.isTesting,
            )
            if (hasDirectPrinter) {
                SettingsOutlineButton(
                    "Uji buka laci", actions.onTestDrawer, colors, Modifier.weight(1f).testTag("settings-test-drawer"), !state.isTesting,
                )
            }
        }
    }
}

private const val SALES_ONLY_HINT = "Dipakai saat berjualan di Kasir."
