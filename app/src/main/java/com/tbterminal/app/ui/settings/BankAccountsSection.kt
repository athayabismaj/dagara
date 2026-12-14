package com.tbterminal.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.repository.v1.BankAccount
import com.tbterminal.app.data.repository.v1.BankAccountUpsertCommand
import com.tbterminal.app.ui.components.AppAlertDialog
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerAmberBg
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.TbError
import com.tbterminal.app.ui.theme.TbGreen
import com.tbterminal.app.ui.theme.TbGreenLight
import com.tbterminal.app.ui.theme.TbOutline
import com.tbterminal.app.ui.theme.TbSurfaceMuted

data class BankAccountActions(
    val onRefresh: () -> Unit,
    val onCreate: (BankAccountUpsertCommand) -> Unit,
    val onUpdate: (id: String, BankAccountUpsertCommand) -> Unit,
    val onDelete: (id: String) -> Unit,
    val onToggleShowOnReceipt: (BankAccount, Boolean) -> Unit,
    val onMoveUp: (Int) -> Unit,
    val onMoveDown: (Int) -> Unit,
)

@Composable
internal fun BankAccountsSection(
    uiState: SettingsUiState,
    actions: BankAccountActions,
) {
    var editingTarget by remember { mutableStateOf<BankAccount?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<BankAccount?>(null) }

    val busy = uiState.isBankAccountsMutating || uiState.isBankAccountsLoading

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings-bank-accounts-card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, TbOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountBalance,
                        contentDescription = null,
                        tint = Brand,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Rekening Bank Transfer (${uiState.bankAccounts.size})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                        )
                        Text(
                            text = "Rekening yang diaktifkan akan tampil di struk & tetap tersedia offline.",
                            fontSize = 11.5.sp,
                            color = Muted,
                        )
                    }
                }
                TextButton(
                    onClick = { showCreateDialog = true },
                    enabled = !busy,
                    modifier = Modifier.testTag("bank-account-add-btn"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (uiState.isBankAccountsLoading && uiState.bankAccounts.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = Brand, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Memuat daftar rekening...", fontSize = 12.sp, color = Muted)
                }
            } else if (uiState.bankAccounts.isEmpty()) {
                Text(
                    text = "Belum ada rekening bank terdaftar.",
                    fontSize = 12.sp,
                    color = Muted,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank-account-list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    uiState.bankAccounts.forEachIndexed { index, account ->
                        Surface(
                            color = TbSurfaceMuted,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TbOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bank-account-row-${account.id}"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = account.bankName,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Ink,
                                        )
                                        Text(
                                            text = account.accountNumber,
                                            fontSize = 13.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Ink,
                                        )
                                        Text(
                                            text = "a.n. ${account.accountHolder}",
                                            fontSize = 12.sp,
                                            color = Muted,
                                        )
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Surface(
                                            color = if (account.isActive && account.showOnReceipt) TbGreenLight else OwnerAmberBg,
                                            shape = RoundedCornerShape(999.dp),
                                        ) {
                                            Text(
                                                text = when {
                                                    !account.isActive -> "Nonaktif"
                                                    account.showOnReceipt -> "Tampil di struk"
                                                    else -> "Disembunyikan"
                                                },
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (account.isActive && account.showOnReceipt) TbGreen else OwnerAmberInk,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                        Text(
                                            text = "Urutan #${account.sortOrder}",
                                            fontSize = 10.5.sp,
                                            color = Muted,
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Tampilkan di struk", fontSize = 12.sp, color = Ink)
                                    Switch(
                                        checked = account.showOnReceipt,
                                        onCheckedChange = { checked ->
                                            actions.onToggleShowOnReceipt(account, checked)
                                        },
                                        enabled = !busy,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = Brand,
                                        ),
                                        modifier = Modifier.testTag("bank-account-show-switch-${account.id}"),
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        IconButton(
                                            onClick = { actions.onMoveUp(index) },
                                            enabled = !busy && index > 0,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("bank-account-up-${account.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ArrowUpward,
                                                contentDescription = "Naikkan urutan",
                                                tint = if (index > 0) Brand else Muted.copy(alpha = 0.4f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { actions.onMoveDown(index) },
                                            enabled = !busy && index < uiState.bankAccounts.lastIndex,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("bank-account-down-${account.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.ArrowDownward,
                                                contentDescription = "Turunkan urutan",
                                                tint = if (index < uiState.bankAccounts.lastIndex) Brand else Muted.copy(alpha = 0.4f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }

                                    Row {
                                        TextButton(
                                            onClick = { editingTarget = account },
                                            enabled = !busy,
                                            modifier = Modifier.testTag("bank-account-edit-${account.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = null,
                                                tint = Brand,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Ubah", fontSize = 12.sp, color = Brand)
                                        }
                                        TextButton(
                                            onClick = { deleteTarget = account },
                                            enabled = !busy,
                                            modifier = Modifier.testTag("bank-account-delete-${account.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = TbError,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Hapus", fontSize = 12.sp, color = TbError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        val nextSortOrder = (uiState.bankAccounts.maxOfOrNull { it.sortOrder } ?: -1) + 1
        BankAccountFormDialog(
            title = "Tambah rekening bank",
            initial = null,
            defaultSortOrder = nextSortOrder,
            onDismiss = { showCreateDialog = false },
            onSubmit = { cmd ->
                showCreateDialog = false
                actions.onCreate(cmd)
            },
        )
    }

    editingTarget?.let { target ->
        BankAccountFormDialog(
            title = "Ubah rekening bank",
            initial = target,
            defaultSortOrder = target.sortOrder,
            onDismiss = { editingTarget = null },
            onSubmit = { cmd ->
                editingTarget = null
                actions.onUpdate(target.id, cmd)
            },
        )
    }

    deleteTarget?.let { target ->
        AppAlertDialog(
            title = "Hapus rekening ${target.bankName}?",
            onDismiss = { deleteTarget = null },
            confirmText = "Hapus",
            onConfirm = {
                deleteTarget = null
                actions.onDelete(target.id)
            },
            dismissText = "Batal",
            confirmContainerColor = TbError,
        ) {
            Text(
                text = "Rekening ${target.bankName} (${target.accountNumber} a.n. ${target.accountHolder}) akan dihapus dan tidak lagi tampil di struk.",
                fontSize = 13.sp,
                color = Muted,
            )
        }
    }
}

@Composable
private fun BankAccountFormDialog(
    title: String,
    initial: BankAccount?,
    defaultSortOrder: Int,
    onDismiss: () -> Unit,
    onSubmit: (BankAccountUpsertCommand) -> Unit,
) {
    var bankName by remember(initial) { mutableStateOf(initial?.bankName.orEmpty()) }
    var accountNumber by remember(initial) { mutableStateOf(initial?.accountNumber.orEmpty()) }
    var accountHolder by remember(initial) { mutableStateOf(initial?.accountHolder.orEmpty()) }
    var sortOrderText by remember(initial) { mutableStateOf((initial?.sortOrder ?: defaultSortOrder).toString()) }
    var showOnReceipt by remember(initial) { mutableStateOf(initial?.showOnReceipt ?: true) }
    var isActive by remember(initial) { mutableStateOf(initial?.isActive ?: true) }
    var validationError by remember(initial) { mutableStateOf<String?>(null) }

    AppAlertDialog(
        title = title,
        onDismiss = onDismiss,
        confirmText = "Simpan",
        onConfirm = {
            val cleanBank = bankName.trim()
            val cleanNumber = accountNumber.trim()
            val cleanHolder = accountHolder.trim()
            val sortOrder = sortOrderText.trim().toIntOrNull()
            when {
                cleanBank.isEmpty() -> validationError = "Nama bank wajib diisi."
                cleanNumber.isEmpty() -> validationError = "Nomor rekening wajib diisi."
                cleanHolder.isEmpty() -> validationError = "Nama pemilik rekening wajib diisi."
                sortOrder == null || sortOrder < 0 -> validationError = "Urutan harus berupa angka 0 atau lebih."
                else -> onSubmit(
                    BankAccountUpsertCommand(
                        outletId = initial?.outletId,
                        bankName = cleanBank,
                        accountNumber = cleanNumber,
                        accountHolder = cleanHolder,
                        showOnReceipt = showOnReceipt,
                        sortOrder = sortOrder,
                        isActive = isActive,
                    )
                )
            }
        },
        dismissText = "Batal",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = bankName,
                onValueChange = {
                    bankName = it.take(60)
                    validationError = null
                },
                label = { Text("Nama bank (mis. BCA, Mandiri)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = accountNumber,
                onValueChange = {
                    accountNumber = it.take(40)
                    validationError = null
                },
                label = { Text("Nomor rekening") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = accountHolder,
                onValueChange = {
                    accountHolder = it.take(100)
                    validationError = null
                },
                label = { Text("Atas nama") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = sortOrderText,
                onValueChange = {
                    sortOrderText = it.filter(Char::isDigit).take(4)
                    validationError = null
                },
                label = { Text("Urutan tampil (0 = paling atas)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tampilkan di struk", fontSize = 13.sp, color = Ink)
                Switch(
                    checked = showOnReceipt,
                    onCheckedChange = { showOnReceipt = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Brand),
                )
            }
            if (initial != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Rekening aktif", fontSize = 13.sp, color = Ink)
                    Switch(
                        checked = isActive,
                        onCheckedChange = { isActive = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Brand),
                    )
                }
            }
            if (validationError != null) {
                Text(text = validationError.orEmpty(), fontSize = 12.sp, color = TbError)
            }
        }
    }
}
