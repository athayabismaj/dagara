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
import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.StoreSettingsField
import id.dagara.app.ui.settings.StoreSettingsForm
import id.dagara.app.ui.settings.StoreSettingsLimits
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
internal fun ColumnScope.StoreIdentityContent(
    state: StoreSettingsUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onEdit: EditStoreSettings,
    onSave: () -> Unit,
    onRenameBusiness: (String) -> Unit,
) {
    var showRename by remember { mutableStateOf(false) }
    val form = state.form
    val errors = state.fieldErrors

    SettingsCard(
        title = "Informasi toko",
        description = "Tampil di struk, faktur, dan surat jalan.",
        colors = colors,
        modifier = Modifier.testTag("settings-section-store"),
    ) {
        ProfileFormField(
            label = "Nama toko",
            value = form.storeName,
            onValueChange = { onEdit(StoreSettingsField.NAME) { copy(storeName = it) } },
            colors = colors,
            errorMessage = errors[StoreSettingsField.NAME],
            fieldTestTag = "settings-store-name",
        )
        ProfileFormField(
            label = "Nomor telepon",
            value = form.phone,
            onValueChange = { onEdit(StoreSettingsField.PHONE) { copy(phone = it) } },
            colors = colors,
            placeholder = "Nomor telepon atau WhatsApp toko",
            errorMessage = errors[StoreSettingsField.PHONE],
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            fieldTestTag = "settings-store-phone",
        )
        SettingsMultilineField(
            label = "Alamat",
            value = form.address,
            onValueChange = { onEdit(StoreSettingsField.ADDRESS) { copy(address = it) } },
            colors = colors,
            placeholder = "Alamat lengkap toko",
            errorMessage = errors[StoreSettingsField.ADDRESS],
            fieldTestTag = "settings-store-address",
        )
        val branchLength = DocumentSettingsValidator.codePointLength(form.branchLabel)
        ProfileFormField(
            label = "Label cabang (opsional)",
            value = form.branchLabel,
            onValueChange = { onEdit(StoreSettingsField.BRANCH_LABEL) { copy(branchLabel = it) } },
            colors = colors,
            placeholder = "Contoh: Cabang Bandung",
            helperText = "Tampil di bawah nama toko pada faktur dan surat jalan " +
                "($branchLength/${DocumentSettingsValidator.MAX_BRANCH_LABEL_LENGTH}).",
            errorMessage = errors[StoreSettingsField.BRANCH_LABEL],
            fieldTestTag = "settings-branch-label",
        )
        SettingsSaveButton(state.isSaving, state.hasChanges, onSave, colors, "settings-store-save")
    }

    SettingsCard(title = "Usaha", colors = colors) {
        SettingsValue("Nama usaha", state.businessName.ifBlank { "Belum tersedia" }, colors, valueTestTag = "settings-tenant-name-value")
        SettingsValue("Zona waktu", state.timezone.ifBlank { "Belum tersedia" }, colors)
        SettingsHint("Zona waktu menentukan tanggal di laporan dan tidak bisa diubah.", colors)
        SettingsOutlineButton(
            text = "Ubah nama usaha",
            onClick = { showRename = true },
            colors = colors,
            isLoading = state.isRenamingBusiness,
            modifier = Modifier.testTag("settings-edit-tenant-name-btn"),
        )
    }

    if (showRename) {
        RenameBusinessSheet(
            currentName = state.businessName,
            isTablet = isTablet,
            colors = colors,
            onDismiss = { showRename = false },
            onConfirm = {
                showRename = false
                onRenameBusiness(it)
            },
        )
    }
}

@Composable
private fun RenameBusinessSheet(
    currentName: String,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(currentName) }
    var error by remember { mutableStateOf<String?>(null) }
    SettingsFormSheet(
        title = "Ubah nama usaha",
        isTablet = isTablet,
        colors = colors,
        onDismiss = onDismiss,
        onSubmit = {
            val clean = name.trim()
            when {
                clean.isEmpty() -> error = "Nama usaha tidak boleh kosong."
                clean.length > StoreSettingsLimits.NAME -> error = "Nama usaha maksimal ${StoreSettingsLimits.NAME} huruf."
                else -> onConfirm(clean)
            }
        },
        testTag = "settings-rename-business",
    ) {
        ProfileFormField(
            label = "Nama usaha",
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            colors = colors,
            helperText = "Berubah di semua perangkat. Kode usaha untuk masuk kasir tetap sama.",
            errorMessage = error,
            fieldTestTag = "settings-tenant-name-input",
        )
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
        ProfileFormField(
            label = "NPWP toko (opsional)",
            value = form.npwp,
            onValueChange = { onEdit(StoreSettingsField.NPWP) { copy(npwp = it) } },
            colors = colors,
            errorMessage = errors[StoreSettingsField.NPWP],
            fieldTestTag = "settings-npwp",
        )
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
internal fun ColumnScope.CashierRulesContent(
    state: StoreSettingsUiState,
    colors: DagaraColorTokens,
    onEdit: EditStoreSettings,
    onSave: () -> Unit,
) {
    val form = state.form
    val errors = state.fieldErrors

    SettingsCard(
        title = "Pembulatan tunai",
        description = "Membulatkan total saat pelanggan membayar tunai.",
        colors = colors,
        modifier = Modifier.testTag("settings-section-cashier-rules"),
    ) {
        SettingsChoices(
            options = listOf(0 to "Tanpa pembulatan", 100 to "Rp100", 500 to "Rp500", 1000 to "Rp1.000"),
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
    }

    SettingsCard(title = "Diskon dan persetujuan", colors = colors) {
        NumberField(
            label = "Batas diskon kasir (%)",
            value = form.cashierDiscountLimit,
            helper = "Diskon di atas batas ini perlu persetujuan pemilik. Isi 0 bila semua diskon perlu persetujuan.",
            error = errors[StoreSettingsField.CASHIER_DISCOUNT],
            testTag = "settings-discount-limit",
            colors = colors,
            keyboardType = KeyboardType.Decimal,
        ) { onEdit(StoreSettingsField.CASHIER_DISCOUNT) { copy(cashierDiscountLimit = it) } }
        NumberField(
            label = "Batas waktu persetujuan (menit)",
            value = form.approvalMinutes,
            helper = "Setelah lewat, kasir harus meminta persetujuan lagi. 1 sampai 15 menit.",
            error = errors[StoreSettingsField.APPROVAL_MINUTES],
            testTag = "settings-manager-approval-ttl",
            colors = colors,
        ) { onEdit(StoreSettingsField.APPROVAL_MINUTES) { copy(approvalMinutes = it.filter(Char::isDigit)) } }
    }

    SettingsCard(title = "Masuk tanpa internet", colors = colors) {
        NumberField(
            label = "Masa berlaku PIN offline (hari)",
            value = form.offlinePinDays,
            helper = "Setelah lewat, HP kasir harus tersambung internet dulu untuk membuka kunci. 1 sampai 30 hari.",
            error = errors[StoreSettingsField.OFFLINE_PIN_DAYS],
            testTag = "settings-offline-pin-valid-days",
            colors = colors,
        ) { onEdit(StoreSettingsField.OFFLINE_PIN_DAYS) { copy(offlinePinDays = it.filter(Char::isDigit)) } }
    }

    SettingsSaveButton(state.isSaving, state.hasChanges, onSave, colors, "settings-rules-save")
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    helper: String,
    error: String?,
    testTag: String,
    colors: DagaraColorTokens,
    keyboardType: KeyboardType = KeyboardType.Number,
    onValueChange: (String) -> Unit,
) = ProfileFormField(
    label = label,
    value = value,
    onValueChange = onValueChange,
    colors = colors,
    helperText = helper,
    errorMessage = error,
    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    fieldTestTag = testTag,
    modifier = Modifier.fillMaxWidth(),
)
