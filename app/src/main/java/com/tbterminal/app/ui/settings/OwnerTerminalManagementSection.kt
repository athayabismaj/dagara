package com.tbterminal.app.ui.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.local.receipt.ReceiptNumberFormatter
import com.tbterminal.app.data.model.PosTerminalDto
import com.tbterminal.app.ui.components.AppAlertDialog
import com.tbterminal.app.ui.dashboard.owner.ownerTextStyle
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerAmberBg
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.TbAmber
import com.tbterminal.app.ui.theme.TbError
import com.tbterminal.app.ui.theme.TbGreen
import com.tbterminal.app.ui.theme.TbGreenLight
import com.tbterminal.app.ui.theme.TbOutline
import com.tbterminal.app.ui.theme.TbSurfaceMuted
import com.tbterminal.app.ui.theme.TbText
import com.tbterminal.app.ui.theme.TbTextMuted

@Composable
internal fun OwnerTerminalManagementSection(
    uiState: SettingsUiState,
    onCreateTerminal: (code: String, label: String?) -> Unit,
    onRenameTerminal: (code: String, label: String) -> Unit,
    onSetTerminalActive: (code: String, isActive: Boolean) -> Unit,
    onReassignTerminal: (targetCode: String, label: String?) -> Unit,
    onOpenDeviceHistory: (code: String) -> Unit,
    onLoadMoreDeviceHistory: () -> Unit,
    onDismissDeviceHistory: () -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PosTerminalDto?>(null) }
    var toggleTarget by remember { mutableStateOf<PosTerminalDto?>(null) }
    var reassignTarget by remember { mutableStateOf<PosTerminalDto?>(null) }

    val busy = uiState.isTerminalSubmitting || uiState.isTerminalSyncing

    HorizontalDivider(color = OwnerDivider)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Daftar Terminal (${uiState.registeredTerminals.size})",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = TbText,
        )
        TextButton(
            onClick = { showAddDialog = true },
            enabled = !busy,
            modifier = Modifier.testTag("owner-terminal-add-button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text("Tambah terminal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (uiState.registeredTerminals.isEmpty()) {
        Text(
            text = "Belum ada terminal terdaftar untuk usaha ini.",
            fontSize = 12.sp,
            color = TbTextMuted,
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("owner-terminal-list"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            uiState.registeredTerminals.forEach { terminal ->
                val isCurrentDevice = uiState.deviceId.isNotBlank() && terminal.deviceId == uiState.deviceId
                Surface(
                    color = TbSurfaceMuted,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TbOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner-terminal-row-${terminal.terminalCode}"),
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
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = terminal.terminalCode,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = TbText,
                                )
                                Text(
                                    text = terminal.label?.takeIf { it.isNotBlank() } ?: "Tanpa nama",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TbText,
                                )
                            }
                            Surface(
                                color = if (terminal.isActive) TbGreenLight else OwnerAmberBg,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = if (terminal.isActive) "Aktif" else "Nonaktif",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (terminal.isActive) TbGreen else OwnerAmberInk,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }

                        val deviceMeta = buildList {
                            if (isCurrentDevice) add("Perangkat ini")
                            if (terminal.deviceId.isNotBlank()) add("ID: ${terminal.deviceId.take(12)}…")
                            terminal.appVersion?.takeIf { it.isNotBlank() }?.let { add("v$it") }
                        }.joinToString(" • ")
                        if (deviceMeta.isNotBlank()) {
                            Text(
                                text = deviceMeta,
                                fontSize = 11.sp,
                                color = TbTextMuted,
                            )
                        }

                        TerminalActionWrapRow(
                            horizontalSpacing = 6.dp,
                            verticalSpacing = 4.dp,
                        ) {
                            TextButton(
                                onClick = { renameTarget = terminal },
                                enabled = !busy,
                                modifier = Modifier.testTag("terminal-rename-${terminal.terminalCode}"),
                            ) {
                                Text("Ubah nama", fontSize = 12.sp, color = Brand)
                            }
                            TextButton(
                                onClick = { toggleTarget = terminal },
                                enabled = !busy,
                                modifier = Modifier.testTag("terminal-toggle-${terminal.terminalCode}"),
                            ) {
                                Text(
                                    text = if (terminal.isActive) "Nonaktifkan" else "Aktifkan",
                                    fontSize = 12.sp,
                                    color = if (terminal.isActive) TbError else TbGreen,
                                )
                            }
                            TextButton(
                                onClick = { onOpenDeviceHistory(terminal.terminalCode) },
                                enabled = !busy,
                                modifier = Modifier.testTag("terminal-device-history-${terminal.terminalCode}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.History,
                                    contentDescription = null,
                                    tint = Brand,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Riwayat perangkat", fontSize = 12.sp, color = Brand)
                            }
                            if (!isCurrentDevice) {
                                TextButton(
                                    onClick = { reassignTarget = terminal },
                                    enabled = !busy,
                                    modifier = Modifier.testTag("terminal-reassign-${terminal.terminalCode}"),
                                ) {
                                    Text("Pindah ke HP ini", fontSize = 12.sp, color = TbAmber)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.deviceHistoryTerminalCode?.let { historyCode ->
        TerminalDeviceHistoryDialog(
            terminalCode = historyCode,
            timezone = uiState.timezone,
            items = uiState.deviceHistoryItems,
            isLoading = uiState.isDeviceHistoryLoading,
            errorMessage = uiState.deviceHistoryError,
            hasMore = uiState.deviceHistoryHasMore,
            onLoadMore = onLoadMoreDeviceHistory,
            onDismiss = onDismissDeviceHistory,
        )
    }

    if (showAddDialog) {
        val suggestedCode = ReceiptNumberFormatter.nextAvailableTerminalCode(
            uiState.registeredTerminals.map { it.terminalCode }.toSet(),
        ).orEmpty()
        var codeInput by remember { mutableStateOf(suggestedCode) }
        var labelInput by remember { mutableStateOf("") }
        var errorText by remember { mutableStateOf<String?>(null) }

        AppAlertDialog(
            title = "Tambah terminal baru",
            onDismiss = { showAddDialog = false },
            confirmText = "Daftarkan",
            onConfirm = {
                val trimmed = codeInput.trim()
                val padded = if (trimmed.length == 1 && trimmed[0].isDigit()) "0$trimmed" else trimmed
                if (!ReceiptNumberFormatter.isValidTerminalCode(padded)) {
                    errorText = "Kode terminal harus 2 digit angka antara 01 dan 99."
                } else {
                    showAddDialog = false
                    onCreateTerminal(padded, labelInput.trim().takeIf { it.isNotBlank() })
                }
            },
            dismissText = "Batal",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Perangkat ini akan didaftarkan sebagai terminal dengan kode yang dipilih.",
                    style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = Muted),
                )
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = {
                        codeInput = it.filter(Char::isDigit).take(2)
                        errorText = null
                    },
                    label = { Text("Kode terminal (01–99)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = errorText != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it.take(60) },
                    label = { Text("Nama / label terminal (opsional)") },
                    placeholder = { Text("HP Kasir 2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Text(text = errorText.orEmpty(), fontSize = 12.sp, color = TbError)
                }
            }
        }
    }

    renameTarget?.let { target ->
        var labelInput by remember(target.terminalCode) { mutableStateOf(target.label.orEmpty()) }
        var errorText by remember(target.terminalCode) { mutableStateOf<String?>(null) }
        AppAlertDialog(
            title = "Ubah nama terminal ${target.terminalCode}",
            onDismiss = { renameTarget = null },
            confirmText = "Simpan",
            onConfirm = {
                val trimmed = labelInput.trim()
                if (trimmed.isEmpty()) {
                    errorText = "Nama terminal wajib diisi."
                } else {
                    renameTarget = null
                    onRenameTerminal(target.terminalCode, trimmed)
                }
            },
            dismissText = "Batal",
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = {
                        labelInput = it.take(60)
                        errorText = null
                    },
                    label = { Text("Nama / label terminal") },
                    singleLine = true,
                    isError = errorText != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Text(text = errorText.orEmpty(), fontSize = 12.sp, color = TbError)
                }
            }
        }
    }

    toggleTarget?.let { target ->
        val nextActive = !target.isActive
        AppAlertDialog(
            title = if (nextActive) {
                "Aktifkan terminal ${target.terminalCode}?"
            } else {
                "Nonaktifkan terminal ${target.terminalCode}?"
            },
            onDismiss = { toggleTarget = null },
            confirmText = if (nextActive) "Aktifkan" else "Nonaktifkan",
            onConfirm = {
                toggleTarget = null
                onSetTerminalActive(target.terminalCode, nextActive)
            },
            dismissText = "Batal",
            confirmContainerColor = if (nextActive) Brand else TbError,
        ) {
            Text(
                text = if (nextActive) {
                    "Terminal ${target.terminalCode} akan diaktifkan kembali dan dapat dipakai transaksi kasir."
                } else {
                    "Perangkat yang terikat ke terminal ${target.terminalCode} tidak lagi dapat membuat transaksi baru sebelum diaktifkan kembali."
                },
                style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted),
            )
        }
    }

    reassignTarget?.let { target ->
        AppAlertDialog(
            title = "Pindahkan terminal ${target.terminalCode} ke perangkat ini?",
            onDismiss = { reassignTarget = null },
            confirmText = "Pindahkan",
            onConfirm = {
                reassignTarget = null
                onReassignTerminal(target.terminalCode, target.label)
            },
            dismissText = "Batal",
            confirmContainerColor = TbAmber,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = OwnerAmberBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "HANYA untuk HP lama yang rusak atau hilang. Semua antrean transaksi offline di HP lama yang belum tersinkron akan ditolak server.",
                        style = ownerTextStyle(fontSize = 12.sp, lineHeight = 17.sp, color = OwnerAmberInk),
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}

/**
 * Stable left-to-right wrapping row built on [Layout] to avoid binary incompatibilities
 * between Compose Foundation BOM versions of experimental FlowRow.
 */
@Composable
internal fun TerminalActionWrapRow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 6.dp,
    verticalSpacing: Dp = 6.dp,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<List<Placeable>>()
        var currentRow = mutableListOf<Placeable>()
        var currentWidth = 0

        measurables.forEach { measurable ->
            val placeable = measurable.measure(childConstraints)
            val needed = if (currentRow.isEmpty()) placeable.width else hGap + placeable.width
            if (currentRow.isNotEmpty() && currentWidth + needed > maxWidth) {
                rows.add(currentRow)
                currentRow = mutableListOf(placeable)
                currentWidth = placeable.width
            } else {
                currentRow.add(placeable)
                currentWidth += needed
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
        }

        val rowHeights = rows.map { row -> row.maxOfOrNull { it.height } ?: 0 }
        val totalHeight = if (rowHeights.isEmpty()) {
            0
        } else {
            rowHeights.sum() + vGap * (rowHeights.size - 1)
        }
        val widestRow = rows.maxOfOrNull { row ->
            if (row.isEmpty()) 0 else row.sumOf { it.width } + hGap * (row.size - 1)
        } ?: 0
        val layoutWidth = if (constraints.hasBoundedWidth) {
            maxOf(constraints.minWidth, minOf(constraints.maxWidth, widestRow))
        } else {
            maxOf(constraints.minWidth, widestRow)
        }
        val layoutHeight = totalHeight.coerceIn(constraints.minHeight, constraints.maxHeight)

        layout(layoutWidth, layoutHeight) {
            var y = 0
            rows.forEachIndexed { index, row ->
                var x = 0
                val rowHeight = rowHeights[index]
                row.forEach { placeable ->
                    placeable.placeRelative(x, y)
                    x += placeable.width + hGap
                }
                y += rowHeight + vGap
            }
        }
    }
}
