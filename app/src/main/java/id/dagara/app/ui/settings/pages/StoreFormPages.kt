package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.StoreSettingsField
import id.dagara.app.ui.settings.StoreSettingsForm
import id.dagara.app.ui.settings.StoreSettingsUiState
import id.dagara.app.ui.theme.DagaraColorTokens

internal typealias EditStoreSettings = (StoreSettingsField?, StoreSettingsForm.() -> StoreSettingsForm) -> Unit

/** Isi halaman setelah data termuat, atau status memuat/gagal. */
@Composable
internal fun ColumnScope.StoreSettingsBody(
    state: StoreSettingsUiState,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    when {
        state.isLoaded -> {
            content()
            SettingsError(state.error, colors)
        }
        state.isLoading -> SettingsLoading(colors)
        else -> SettingsLoadFailed(state.loadError ?: "Pengaturan gagal dimuat.", onRetry, colors)
    }
}

@Composable
internal fun ColumnScope.TaxSettingsContent(
    state: StoreSettingsUiState,
    colors: DagaraColorTokens,
    onEdit: EditStoreSettings,
    onSave: () -> Unit,
) {
    var confirmTax by remember { mutableStateOf(false) }
    val form = state.form
    val errors = state.fieldErrors

    SettingsCard(colors = colors, modifier = Modifier.testTag("settings-section-tax")) {
        SettingsSwitchRow(
            title = "Pakai pajak penjualan",
            description = "Matikan bila toko tidak memungut PPN.",
            checked = form.taxEnabled,
            onCheckedChange = { onEdit(null) { copy(taxEnabled = it) } },
            colors = colors,
            modifier = Modifier.testTag("settings-tax-enabled"),
        )
        if (form.taxEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsLabel("Cara menghitung", colors)
                SettingsChoices(
                    options = listOf("EXCLUDE" to "Ditambahkan ke harga", "INCLUDE" to "Harga sudah termasuk pajak"),
                    selected = form.taxMode,
                    onSelect = { onEdit(null) { copy(taxMode = it) } },
                    colors = colors,
                    perRow = 2,
                    optionTestTag = { "settings-tax-mode-$it" },
                )
            }
            ProfileFormField(
                label = "Tarif (%)",
                value = form.taxRate,
                onValueChange = { onEdit(StoreSettingsField.TAX_RATE) { copy(taxRate = it) } },
                colors = colors,
                errorMessage = errors[StoreSettingsField.TAX_RATE],
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                fieldTestTag = "settings-tax-rate",
            )
            ProfileFormField(
                label = "Nama pajak di struk",
                value = form.taxLabel,
                onValueChange = { onEdit(StoreSettingsField.TAX_LABEL) { copy(taxLabel = it) } },
                colors = colors,
                placeholder = "PPN",
                errorMessage = errors[StoreSettingsField.TAX_LABEL],
                fieldTestTag = "settings-tax-label",
            )
        } else {
            errors[StoreSettingsField.TAX_RATE]?.let { SettingsError(it, colors) }
        }
        SettingsSaveButton(
            isSaving = state.isSaving,
            enabled = state.hasChanges,
            onClick = { if (state.hasTaxChanges) confirmTax = true else onSave() },
            colors = colors,
            testTag = "settings-tax-save",
        )
    }

    if (confirmTax) {
        ProfileConfirmDialog(
            title = "Simpan perubahan pajak?",
            message = "Total belanja di kasir dan isi struk akan memakai pengaturan pajak yang baru. " +
                "Penjualan yang sudah tercatat tidak berubah.",
            confirmLabel = "Simpan",
            dismissLabel = "Batal",
            isDanger = false,
            colors = colors,
            onDismiss = { confirmTax = false },
            onConfirm = {
                confirmTax = false
                onSave()
            },
            confirmTestTag = "settings-tax-confirm",
        )
    }
}

@Composable
internal fun ColumnScope.CashierDiscountContent(
    state: StoreSettingsUiState,
    colors: DagaraColorTokens,
    onEdit: EditStoreSettings,
    onSave: () -> Unit,
) {
    SettingsHint("Diskon paling besar yang boleh diberikan kasir tanpa izinmu.", colors)
    SettingsCard(colors = colors, modifier = Modifier.testTag("settings-section-discount")) {
        ProfileFormField(
            label = "Batas diskon kasir (%)",
            value = state.form.cashierDiscountLimit,
            onValueChange = { onEdit(StoreSettingsField.CASHIER_DISCOUNT) { copy(cashierDiscountLimit = it) } },
            colors = colors,
            helperText = "Isi 0 bila semua diskon harus dengan izinmu.",
            errorMessage = state.fieldErrors[StoreSettingsField.CASHIER_DISCOUNT],
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            fieldTestTag = "settings-discount-limit",
            modifier = Modifier.fillMaxWidth(),
        )
        SettingsSaveButton(state.isSaving, state.hasChanges, onSave, colors, "settings-discount-save")
    }
}

@Composable
internal fun ColumnScope.CashRoundingContent(
    state: StoreSettingsUiState,
    colors: DagaraColorTokens,
    onEdit: EditStoreSettings,
    onSave: () -> Unit,
) {
    val form = state.form
    SettingsHint("Total dibulatkan saat pelanggan membayar tunai, supaya mudah memberi kembalian.", colors)
    SettingsCard(colors = colors, modifier = Modifier.testTag("settings-section-rounding")) {
        SettingsChoices(
            options = listOf(0 to "Tidak dibulatkan", 100 to "Ke Rp 100", 500 to "Ke Rp 500", 1000 to "Ke Rp 1.000"),
            selected = form.cashRoundingUnit,
            onSelect = { onEdit(null) { copy(cashRoundingUnit = it) } },
            colors = colors,
            perRow = 2,
            optionTestTag = { "settings-rounding-$it" },
        )
        if (form.cashRoundingUnit > 0) {
            SettingsLabel("Arah pembulatan", colors)
            SettingsChoices(
                options = listOf("NEAREST" to "Terdekat", "DOWN" to "Ke bawah", "UP" to "Ke atas"),
                selected = form.cashRoundingRule,
                onSelect = { onEdit(null) { copy(cashRoundingRule = it) } },
                colors = colors,
            )
        }
        SettingsSaveButton(state.isSaving, state.hasChanges, onSave, colors, "settings-rounding-save")
    }
}
