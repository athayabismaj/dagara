package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.dagara.app.data.repository.v1.BankAccount
import id.dagara.app.data.repository.v1.BankAccountUpsertCommand
import id.dagara.app.ui.settings.BankAccountsUiState
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.theme.DagaraColorTokens

private const val MAX_BANK_NAME = 60
private const val MAX_ACCOUNT_NUMBER = 40
private const val MAX_ACCOUNT_HOLDER = 100

internal data class BankAccountActions(
    val onRetry: () -> Unit,
    val onCreate: (BankAccountUpsertCommand) -> Unit,
    val onUpdate: (String, BankAccountUpsertCommand) -> Unit,
    val onDelete: (String) -> Unit,
    val onShownOnReceiptChanged: (BankAccount, Boolean) -> Unit,
    val onMove: (index: Int, delta: Int) -> Unit,
)

@Composable
internal fun ColumnScope.BankAccountsContent(
    state: BankAccountsUiState,
    actions: BankAccountActions,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) {
    var isAdding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BankAccount?>(null) }
    var deleting by remember { mutableStateOf<BankAccount?>(null) }

    SettingsCard(
        title = "Rekening transfer",
        description = "Dipakai kasir saat pelanggan membayar lewat transfer. Rekening pilihan tampil di struk.",
        colors = colors,
        modifier = Modifier.testTag("settings-bank-accounts-card"),
    ) {
        when {
            state.loadError != null -> {
                SettingsError(state.loadError, colors)
                SettingsOutlineButton("Coba lagi", actions.onRetry, colors)
            }
            state.isLoading && state.accounts.isEmpty() -> SettingsHint("Memuat daftar rekening…", colors)
            state.accounts.isEmpty() -> SettingsHint("Belum ada rekening.", colors)
        }
        state.accounts.forEachIndexed { index, account ->
            if (index > 0) HorizontalDivider(color = colors.garis)
            BankAccountRow(
                account = account,
                isFirst = index == 0,
                isLast = index == state.accounts.lastIndex,
                enabled = !state.isBusy,
                colors = colors,
                onEdit = { editing = account },
                onDelete = { deleting = account },
                onShownChanged = { actions.onShownOnReceiptChanged(account, it) },
                onMove = { delta -> actions.onMove(index, delta) },
            )
        }
        SettingsError(state.error, colors)
        SettingsOutlineButton(
            text = "Tambah rekening",
            onClick = { isAdding = true },
            colors = colors,
            enabled = !state.isBusy && state.loadError == null,
            isLoading = state.isSaving,
            modifier = Modifier.testTag("bank-account-add-btn"),
        )
    }

    if (isAdding || editing != null) {
        val target = editing
        BankAccountSheet(
            account = target,
            nextSortOrder = (state.accounts.maxOfOrNull(BankAccount::sortOrder) ?: -1) + 1,
            isTablet = isTablet,
            colors = colors,
            onDismiss = {
                isAdding = false
                editing = null
            },
            onSubmit = { command ->
                isAdding = false
                editing = null
                if (target == null) actions.onCreate(command) else actions.onUpdate(target.id, command)
            },
        )
    }
    deleting?.let { account ->
        ProfileConfirmDialog(
            title = "Hapus rekening ${account.bankName}?",
            message = "${account.accountNumber} atas nama ${account.accountHolder} tidak lagi tampil di kasir dan struk.",
            confirmLabel = "Hapus",
            dismissLabel = "Batal",
            isDanger = true,
            colors = colors,
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                actions.onDelete(account.id)
            },
        )
    }
}

@Composable
private fun BankAccountRow(
    account: BankAccount,
    isFirst: Boolean,
    isLast: Boolean,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShownChanged: (Boolean) -> Unit,
    onMove: (Int) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("bank-account-row-${account.id}"),
    ) {
        SettingsLabel("${account.bankName} · ${account.accountNumber}", colors)
        SettingsHint(
            text = "Atas nama ${account.accountHolder}" + if (account.isActive) "" else " · Nonaktif",
            colors = colors,
        )
        SettingsSwitchRow(
            title = "Tampilkan di struk",
            checked = account.showOnReceipt,
            onCheckedChange = onShownChanged,
            enabled = enabled && account.isActive,
            colors = colors,
            modifier = Modifier.testTag("bank-account-show-switch-${account.id}"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val cell = Modifier.weight(1f)
            SettingsOutlineButton("Ubah", onEdit, colors, cell.testTag("bank-account-edit-${account.id}"), enabled)
            SettingsOutlineButton(
                "Hapus", onDelete, colors, cell.testTag("bank-account-delete-${account.id}"), enabled, contentColor = colors.merah,
            )
        }
        if (!(isFirst && isLast)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val cell = Modifier.weight(1f)
                SettingsOutlineButton(
                    "Naikkan", { onMove(-1) }, colors, cell.testTag("bank-account-up-${account.id}"), enabled && !isFirst,
                )
                SettingsOutlineButton(
                    "Turunkan", { onMove(1) }, colors, cell.testTag("bank-account-down-${account.id}"), enabled && !isLast,
                )
            }
        }
    }
}

@Composable
private fun BankAccountSheet(
    account: BankAccount?,
    nextSortOrder: Int,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onSubmit: (BankAccountUpsertCommand) -> Unit,
) {
    var bankName by remember { mutableStateOf(account?.bankName.orEmpty()) }
    var number by remember { mutableStateOf(account?.accountNumber.orEmpty()) }
    var holder by remember { mutableStateOf(account?.accountHolder.orEmpty()) }
    var isShown by remember { mutableStateOf(account?.showOnReceipt ?: true) }
    var isActive by remember { mutableStateOf(account?.isActive ?: true) }
    var error by remember { mutableStateOf<String?>(null) }

    SettingsFormSheet(
        title = if (account == null) "Tambah rekening" else "Ubah rekening",
        isTablet = isTablet,
        colors = colors,
        error = error,
        onDismiss = onDismiss,
        onSubmit = {
            when {
                bankName.isBlank() -> error = "Nama bank wajib diisi."
                number.isBlank() -> error = "Nomor rekening wajib diisi."
                holder.isBlank() -> error = "Nama pemilik rekening wajib diisi."
                else -> onSubmit(
                    BankAccountUpsertCommand(
                        outletId = account?.outletId,
                        bankName = bankName.trim(),
                        accountNumber = number.trim(),
                        accountHolder = holder.trim(),
                        showOnReceipt = isShown,
                        sortOrder = account?.sortOrder ?: nextSortOrder,
                        isActive = isActive,
                    ),
                )
            }
        },
        testTag = "bank-account-sheet",
    ) {
        ProfileFormField(
            label = "Nama bank",
            value = bankName,
            onValueChange = {
                bankName = it.take(MAX_BANK_NAME)
                error = null
            },
            colors = colors,
            placeholder = "Contoh: BCA",
            fieldTestTag = "bank-account-name",
        )
        ProfileFormField(
            label = "Nomor rekening",
            value = number,
            onValueChange = {
                number = it.take(MAX_ACCOUNT_NUMBER)
                error = null
            },
            colors = colors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            fieldTestTag = "bank-account-number",
        )
        ProfileFormField(
            label = "Atas nama",
            value = holder,
            onValueChange = {
                holder = it.take(MAX_ACCOUNT_HOLDER)
                error = null
            },
            colors = colors,
            fieldTestTag = "bank-account-holder",
        )
        SettingsSwitchRow("Tampilkan di struk", isShown, { isShown = it }, colors)
        if (account != null) SettingsSwitchRow("Rekening dipakai", isActive, { isActive = it }, colors)
    }
}
