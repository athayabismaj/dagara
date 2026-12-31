package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.ScreenLockForm
import id.dagara.app.ui.settings.ScreenLockPinUiState
import id.dagara.app.ui.settings.ScreenLockUiState
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

internal data class ScreenLockActions(
    val onRetry: () -> Unit,
    val onEdit: (ScreenLockForm.() -> ScreenLockForm) -> Unit,
    val onSave: () -> Unit,
    val onCancelPin: () -> Unit,
    val onCreatePin: (password: String, pin: String, confirm: String) -> Unit,
    val onVerifyPin: (String) -> Unit,
)

@Composable
internal fun ColumnScope.ScreenLockContent(
    state: ScreenLockUiState,
    actions: ScreenLockActions,
    isOwner: Boolean,
    canUseBiometric: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) {
    if (!state.isLoaded) {
        if (state.error == null) SettingsLoading(colors) else SettingsLoadFailed(state.error, actions.onRetry, colors)
        return
    }
    SettingsHint("Aplikasi meminta PIN setelah tidak dipakai selama waktu ini. Berlaku untuk semua akun di HP ini.", colors)
    ScreenLockCard(state.form, isOwner, canUseBiometric, colors, actions.onEdit)
    SettingsError(state.error, colors)
    SettingsSaveButton(state.isSaving, state.hasChanges, actions.onSave, colors, "settings-lock-save")

    state.pinSetup?.let { ScreenLockPinSheet(it, isTablet, colors, actions) }
}

@Composable
private fun ScreenLockCard(
    form: ScreenLockForm,
    isOwner: Boolean,
    canUseBiometric: Boolean,
    colors: DagaraColorTokens,
    onEdit: (ScreenLockForm.() -> ScreenLockForm) -> Unit,
) {
    SettingsCard(
        title = "Kunci otomatis",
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
    actions: ScreenLockActions,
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
        title = "PIN untuk kunci aplikasi",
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

@Preview(widthDp = 412, heightDp = 600)
@Composable
private fun ScreenLockPreview() {
    DagaraTheme {
        val colors = rememberDagaraColors()
        SettingsPageFrame(title = "Kunci aplikasi", sidebar = null, colors = colors, onBack = {}) { isTablet ->
            ScreenLockContent(
                ScreenLockUiState(isLoaded = true), ScreenLockActions({}, {}, {}, {}, { _, _, _ -> }, {}),
                isOwner = true, canUseBiometric = true, isTablet = isTablet, colors = colors,
            )
        }
    }
}
