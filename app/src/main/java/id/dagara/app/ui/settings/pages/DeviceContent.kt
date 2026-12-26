package id.dagara.app.ui.settings.pages

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.dagara.app.data.printer.PrinterConnectionType
import id.dagara.app.data.printer.PrinterDeviceItem
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.settings.DeviceSettingsForm
import id.dagara.app.ui.settings.DeviceSettingsUiState
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.ScreenLockPinUiState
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
    val onCancelPin: () -> Unit,
    val onCreatePin: (password: String, pin: String, confirm: String) -> Unit,
    val onVerifyPin: (String) -> Unit,
)

@Composable
internal fun ColumnScope.DeviceSettingsContent(
    state: DeviceSettingsUiState,
    actions: DeviceSettingsActions,
    isOwner: Boolean,
    canUseBiometric: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) {
    if (!state.isLoaded) {
        if (state.error == null) SettingsLoading(colors) else SettingsLoadFailed(state.error, actions.onRetry, colors)
        return
    }
    PrinterCard(state, actions, colors)
    SettingsCard(title = "Pemindai barcode", colors = colors) {
        SettingsSwitchRow("Bunyi saat barcode terbaca", state.form.scannerSound, { actions.onEdit { copy(scannerSound = it) } }, colors)
        SettingsSwitchRow("Getar saat barcode terbaca", state.form.scannerVibrate, { actions.onEdit { copy(scannerVibrate = it) } }, colors)
    }
    ScreenLockCard(state.form, isOwner, canUseBiometric, colors, actions.onEdit)
    SettingsError(state.error, colors)
    SettingsSaveButton(state.isSaving, state.hasChanges, actions.onSave, colors, "settings-device-save")

    state.pinSetup?.let { ScreenLockPinSheet(it, isTablet, colors, actions) }
}

@Composable
private fun PrinterCard(state: DeviceSettingsUiState, actions: DeviceSettingsActions, colors: DagaraColorTokens) {
    val form = state.form
    val scanBluetooth = rememberBluetoothScan(actions.onScan)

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
                SettingsHint("Pasangkan printer lewat pengaturan Bluetooth HP dulu, lalu cari di sini.", colors)
                SettingsOutlineButton(
                    "Cari printer", scanBluetooth, colors, Modifier.testTag("settings-scan-printers"), isLoading = state.isScanningPrinters,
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
            description = if (hasDirectPrinter) {
                "Setiap pembayaran selesai."
            } else {
                "Tidak tersedia untuk printer bawaan Android, karena Android selalu meminta konfirmasi."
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

/** Android 12+ meminta izin Bluetooth sebelum daftar printer bisa dibaca. */
@Composable
private fun rememberBluetoothScan(onScan: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onScan()
    }
    return {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) launcher.launch(Manifest.permission.BLUETOOTH_CONNECT) else onScan()
    }
}

@Composable
private fun ScreenLockCard(
    form: DeviceSettingsForm,
    isOwner: Boolean,
    canUseBiometric: Boolean,
    colors: DagaraColorTokens,
    onEdit: (DeviceSettingsForm.() -> DeviceSettingsForm) -> Unit,
) {
    SettingsCard(
        title = "Kunci layar otomatis",
        description = "Aplikasi meminta PIN setelah tidak dipakai selama waktu ini.",
        colors = colors,
    ) {
        SettingsChoices(
            options = listOf(0 to "Mati", 1 to "1 menit", 5 to "5 menit", 15 to "15 menit"),
            selected = form.autoLockMinutes,
            onSelect = { onEdit { copy(autoLockMinutes = it) } },
            colors = colors,
            perRow = 2,
            optionTestTag = { "settings-autolock-$it" },
        )
        if (isOwner) {
            SettingsSwitchRow(
                title = "Buka dengan sidik jari atau wajah",
                description = if (canUseBiometric) {
                    "Semua sidik jari dan wajah yang terdaftar di HP ini bisa membuka aplikasi."
                } else {
                    "Daftarkan sidik jari atau wajah di pengaturan HP dulu."
                },
                checked = form.ownerBiometricUnlock,
                onCheckedChange = { onEdit { copy(ownerBiometricUnlock = it) } },
                enabled = canUseBiometric && form.autoLockMinutes > 0,
                colors = colors,
                modifier = Modifier.testTag("settings-owner-biometric-toggle"),
            )
        }
    }
}

/** Sandi dan PIN hanya hidup di memori dan dikosongkan setelah dikirim, gagal, atau ditutup. */
@Composable
private fun ScreenLockPinSheet(
    state: ScreenLockPinUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: DeviceSettingsActions,
) {
    var isCreating by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }

    fun clear() {
        password = ""
        pin = ""
        confirmation = ""
    }
    DisposableEffect(Unit) { onDispose { clear() } }
    LaunchedEffect(state.error) { if (state.error != null) clear() }

    SettingsFormSheet(
        title = "PIN untuk kunci layar",
        isTablet = isTablet,
        colors = colors,
        isBusy = state.isSubmitting,
        error = state.error,
        onDismiss = {
            clear()
            actions.onCancelPin()
        },
        onSubmit = {
            val typedPassword = password
            val typedPin = pin
            val typedConfirmation = confirmation
            clear()
            if (isCreating) actions.onCreatePin(typedPassword, typedPin, typedConfirmation) else actions.onVerifyPin(typedPin)
        },
        testTag = "settings-pin-setup",
    ) {
        SettingsChoices(
            options = listOf(true to "Buat PIN baru", false to "Sudah punya PIN"),
            selected = isCreating,
            onSelect = {
                clear()
                isCreating = it
            },
            colors = colors,
            perRow = 2,
            enabled = !state.isSubmitting,
            optionTestTag = { creating -> if (creating) "settings-pin-mode-create" else "settings-pin-mode-verify" },
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (isCreating) {
                SecretField("Kata sandi akun", password, { password = it }, "settings-pin-create-password", KeyboardType.Password, colors, state)
                PinField("PIN baru (${CredentialValidator.PIN_EXACT_LENGTH} angka)", pin, { pin = it }, "settings-pin-create-new", colors, state)
                PinField("Ulangi PIN baru", confirmation, { confirmation = it }, "settings-pin-create-confirm", colors, state)
            } else {
                PinField("PIN akun", pin, { pin = it }, "settings-pin-verify-input", colors, state)
            }
        }
    }
}

@Composable
private fun PinField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String,
    colors: DagaraColorTokens,
    state: ScreenLockPinUiState,
) = SecretField(
    label = label,
    value = value,
    onValueChange = { onValueChange(it.filter(Char::isDigit).take(CredentialValidator.PIN_MAX_LENGTH)) },
    testTag = testTag,
    keyboardType = KeyboardType.NumberPassword,
    colors = colors,
    state = state,
)

@Composable
private fun SecretField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String,
    keyboardType: KeyboardType,
    colors: DagaraColorTokens,
    state: ScreenLockPinUiState,
) = ProfileFormField(
    label = label,
    value = value,
    onValueChange = onValueChange,
    colors = colors,
    enabled = !state.isSubmitting,
    isPassword = true,
    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    fieldTestTag = testTag,
)
