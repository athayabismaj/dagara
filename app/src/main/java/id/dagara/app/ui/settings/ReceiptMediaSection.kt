package id.dagara.app.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.components.AppAlertDialog
import id.dagara.app.ui.salestransactions.OfflineCapableReceiptImage
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.TbError
import id.dagara.app.ui.theme.TbOutline
import id.dagara.app.ui.theme.TbSurfaceMuted
import java.io.ByteArrayOutputStream
import java.io.File

data class ReceiptMediaActions(
    val onUploadLogo: (Uri) -> Unit,
    val onDeleteLogo: () -> Unit,
    val onToggleShowLogoOnReceipt: (Boolean) -> Unit,
    val onUploadQris: (Uri) -> Unit,
    val onDeleteQris: () -> Unit,
    val onDismissQrisWarning: () -> Unit,
)

@Composable
internal fun ReceiptMediaSection(
    uiState: SettingsUiState,
    actions: ReceiptMediaActions,
) {
    val receiptIdentity = LocalReceiptIdentity.current
    val logoFile = remember(uiState.receiptLogoFilePath, receiptIdentity.logoFile) {
        uiState.receiptLogoFilePath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
            ?: receiptIdentity.logoFile
    }
    val qrisFile = remember(uiState.qrisFilePath, receiptIdentity.qrisFile) {
        uiState.qrisFilePath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
            ?: receiptIdentity.qrisFile
    }
    val logoUrl = uiState.receiptLogoUrl ?: receiptIdentity.receiptLogoUrl
    val qrisUrl = uiState.qrisUrl ?: receiptIdentity.qrisUrl
    val hasLogo = logoFile != null || !logoUrl.isNullOrBlank()
    val hasQris = qrisFile != null || !qrisUrl.isNullOrBlank()

    var confirmDeleteLogo by remember { mutableStateOf(false) }
    var confirmDeleteQris by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) actions.onUploadLogo(uri)
    }
    val qrisPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) actions.onUploadQris(uri)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings-receipt-media-card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, TbOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Logo Struk & QRIS Statis",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Ink,
            )

            // 1. Logo Struk
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = TbSurfaceMuted,
                        border = BorderStroke(1.dp, TbOutline),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (hasLogo) {
                                OfflineCapableReceiptImage(
                                    localFile = logoFile,
                                    remoteUrl = logoUrl,
                                    contentDescription = "Pratinjau logo struk",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(52.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Storefront,
                                    contentDescription = null,
                                    tint = Muted,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Logo Struk",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                        )
                        Text(
                            text = "PNG atau JPEG, maks. 512 KB. Disimpan lokal untuk cetak offline.",
                            fontSize = 11.5.sp,
                            color = Muted,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { logoPicker.launch("image/*") },
                        enabled = !uiState.isUploadingLogo && !uiState.isSaving,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Brand),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand),
                        modifier = Modifier.testTag("receipt-upload-logo-btn"),
                    ) {
                        if (uiState.isUploadingLogo) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Brand,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Upload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (hasLogo) "Ganti logo" else "Unggah logo",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (hasLogo) {
                        TextButton(
                            onClick = { confirmDeleteLogo = true },
                            enabled = !uiState.isUploadingLogo && !uiState.isSaving,
                            modifier = Modifier.testTag("receipt-delete-logo-btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = TbError,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Hapus", fontSize = 12.sp, color = TbError)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(TbSurfaceMuted)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tampilkan logo di struk",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Ink,
                        )
                        Text(
                            text = "Cetak logo di bagian atas struk thermal & digital",
                            fontSize = 11.sp,
                            color = Muted,
                        )
                    }
                    Switch(
                        checked = uiState.showLogoOnReceipt,
                        onCheckedChange = actions.onToggleShowLogoOnReceipt,
                        enabled = !uiState.isUploadingLogo && !uiState.isSaving,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Brand,
                        ),
                        modifier = Modifier.testTag("receipt-show-logo-switch"),
                    )
                }
            }

            HorizontalDivider(color = TbOutline)

            // 2. QRIS Statis
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = TbSurfaceMuted,
                        border = BorderStroke(1.dp, TbOutline),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (hasQris) {
                                OfflineCapableReceiptImage(
                                    localFile = qrisFile,
                                    remoteUrl = qrisUrl,
                                    contentDescription = "Pratinjau QRIS statis",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(52.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.QrCode2,
                                    contentDescription = null,
                                    tint = Muted,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "QRIS Statis Outlet",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                        )
                        Text(
                            text = "PNG atau JPEG, maks. 1 MB. Tercetak di struk bila tersedia. Pilihan bayar QRIS baru tampil di kasir setelah gambarnya diunggah.",
                            fontSize = 11.5.sp,
                            color = Muted,
                        )
                    }
                }

                if (uiState.qrisWarnings.any { it.equals("QR_NOT_DETECTED", ignoreCase = true) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(OwnerAmberBg)
                            .border(1.dp, OwnerAmberInk.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .testTag("receipt-qris-not-detected-warning"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = OwnerAmberInk,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Kode QR EMVCo tidak terdeteksi pada gambar. Gambar tetap tersimpan; pastikan QRIS jelas dan dapat dipindai pelanggan.",
                            fontSize = 11.5.sp,
                            color = OwnerAmberInk,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = actions.onDismissQrisWarning,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Tutup peringatan",
                                tint = OwnerAmberInk,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { qrisPicker.launch("image/*") },
                        enabled = !uiState.isUploadingQris && !uiState.isSaving,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Brand),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand),
                        modifier = Modifier.testTag("receipt-upload-qris-btn"),
                    ) {
                        if (uiState.isUploadingQris) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Brand,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Upload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (hasQris) "Ganti QRIS" else "Unggah QRIS",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (hasQris) {
                        TextButton(
                            onClick = { confirmDeleteQris = true },
                            enabled = !uiState.isUploadingQris && !uiState.isSaving,
                            modifier = Modifier.testTag("receipt-delete-qris-btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = TbError,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Hapus", fontSize = 12.sp, color = TbError)
                        }
                    }
                }
            }
        }
    }

    if (confirmDeleteLogo) {
        AppAlertDialog(
            title = "Hapus logo struk?",
            onDismiss = { confirmDeleteLogo = false },
            confirmText = "Hapus",
            onConfirm = {
                confirmDeleteLogo = false
                actions.onDeleteLogo()
            },
            dismissText = "Batal",
            confirmContainerColor = TbError,
        ) {
            Text(
                text = "Logo struk akan dihapus dari server dan cache offline perangkat ini.",
                fontSize = 13.sp,
                color = Muted,
            )
        }
    }

    if (confirmDeleteQris) {
        AppAlertDialog(
            title = "Hapus gambar QRIS statis?",
            onDismiss = { confirmDeleteQris = false },
            confirmText = "Hapus",
            onConfirm = {
                confirmDeleteQris = false
                actions.onDeleteQris()
            },
            dismissText = "Batal",
            confirmContainerColor = TbError,
        ) {
            Text(
                text = "Gambar QRIS statis akan dihapus dari server, tidak lagi tercetak di struk, dan pilihan bayar QRIS hilang dari kasir.",
                fontSize = 13.sp,
                color = Muted,
            )
        }
    }
}

@Composable
internal fun ReceiptPreviewMediaHeader(uiState: SettingsUiState) {
    val receiptIdentity = LocalReceiptIdentity.current
    val logoFile = remember(uiState.receiptLogoFilePath, receiptIdentity.logoFile) {
        uiState.receiptLogoFilePath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
            ?: receiptIdentity.logoFile
    }
    val logoUrl = uiState.receiptLogoUrl ?: receiptIdentity.receiptLogoUrl
    if (uiState.showLogoOnReceipt && (logoFile != null || !logoUrl.isNullOrBlank())) {
        OfflineCapableReceiptImage(
            localFile = logoFile,
            remoteUrl = logoUrl,
            contentDescription = "Logo struk pratinjau",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .widthIn(max = 120.dp)
                .heightIn(max = 44.dp)
                .padding(bottom = 4.dp),
        )
    }
}

@Composable
internal fun ReceiptPreviewBankAndQrisFooter(uiState: SettingsUiState) {
    val receiptIdentity = LocalReceiptIdentity.current
    val qrisFile = remember(uiState.qrisFilePath, receiptIdentity.qrisFile) {
        uiState.qrisFilePath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
            ?: receiptIdentity.qrisFile
    }
    val qrisUrl = uiState.qrisUrl ?: receiptIdentity.qrisUrl
    val bankAccounts = receiptIdentity.bankAccounts
    if (bankAccounts.isEmpty() && qrisFile == null && qrisUrl.isNullOrBlank()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (bankAccounts.isNotEmpty()) {
            Text(
                text = "Pembayaran transfer:",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                textAlign = TextAlign.Center,
            )
            bankAccounts.forEach { acc ->
                Text(
                    text = "${acc.bankName} ${acc.accountNumber} a.n. ${acc.accountHolder}",
                    fontSize = 9.5.sp,
                    color = Muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (qrisFile != null || !qrisUrl.isNullOrBlank()) {
            Text(
                text = "Scan QRIS untuk pembayaran:",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                textAlign = TextAlign.Center,
            )
            OfflineCapableReceiptImage(
                localFile = qrisFile,
                remoteUrl = qrisUrl,
                contentDescription = "QRIS statis pratinjau",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(84.dp),
            )
        }
    }
}

internal fun readReceiptMediaUploadBytes(
    context: Context,
    uri: Uri,
    kind: ReceiptMediaKind,
): Pair<ByteArray, String?> {
    val resolver = context.contentResolver
    val fileName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
    val maxRead = kind.maxBytes + 16
    val bytes = resolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxRead) {
            val read = stream.read(buf, 0, minOf(buf.size, maxRead - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        out.toByteArray()
    } ?: ByteArray(0)
    return bytes to fileName
}
