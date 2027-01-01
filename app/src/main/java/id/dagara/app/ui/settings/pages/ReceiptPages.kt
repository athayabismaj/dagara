package id.dagara.app.ui.settings.pages

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.salestransactions.OfflineCapableReceiptImage
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ReceiptMediaUiState
import id.dagara.app.ui.settings.StoreSettingsForm
import id.dagara.app.ui.settings.StoreSettingsUiState
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File

private const val IMAGE_MIME = "image/*"

internal data class ImageActions(val onUpload: (Uri) -> Unit, val onDelete: () -> Unit)

private data class ReceiptImage(val file: File?, val url: String?) {
    val exists: Boolean get() = file != null || !url.isNullOrBlank()
}

@Composable
private fun rememberImage(path: String?, url: String?, fallbackFile: File?): ReceiptImage = remember(path, url, fallbackFile) {
    ReceiptImage(file = path?.let(::File)?.takeIf { it.isFile && it.length() > 0L } ?: fallbackFile.takeIf { url != null }, url = url)
}

@Composable
internal fun ColumnScope.ReceiptTextContent(
    state: StoreSettingsUiState,
    media: ReceiptMediaUiState,
    onShowLogoChanged: (Boolean) -> Unit,
    /** `null` = akun ini tidak boleh membuka Identitas toko. */
    onEditLogo: (() -> Unit)?,
    colors: DagaraColorTokens,
    onEdit: EditStoreSettings,
    onSave: () -> Unit,
) {
    // Dibaca dari sumber yang sama dengan struk, jadi sudah baru sepulang dari Identitas toko.
    val identity = LocalReceiptIdentity.current
    val logo = ReceiptImage(identity.logoFile, identity.receiptLogoUrl)
    val store = LocalStoreIdentity.current

    SettingsCard(title = "Teks struk", colors = colors, modifier = Modifier.testTag("settings-section-receipt")) {
        SettingsMultilineField(
            label = "Tulisan paling atas (opsional)",
            value = state.form.receiptHeader,
            onValueChange = { onEdit(null) { copy(receiptHeader = it) } },
            colors = colors,
            helperText = "Bila kosong, nama toko yang tampil.",
            fieldTestTag = "settings-receipt-header",
        )
        SettingsMultilineField(
            label = "Tulisan penutup (opsional)",
            value = state.form.receiptFooter,
            onValueChange = { onEdit(null) { copy(receiptFooter = it) } },
            colors = colors,
            placeholder = "Terima kasih sudah berbelanja",
            fieldTestTag = "settings-receipt-footer",
        )
        SettingsSaveButton(state.isSaving, state.hasChanges, onSave, colors, "settings-receipt-save")
    }

    SettingsCard(title = "Logo", colors = colors, modifier = Modifier.testTag("settings-receipt-media-card")) {
        SettingsSwitchRow(
            title = "Tampilkan logo",
            description = if (logo.exists) null else "Belum ada logo.",
            checked = media.showLogoOnReceipt,
            onCheckedChange = onShowLogoChanged,
            enabled = media.isLoaded && !media.isLogoBusy && (logo.exists || media.showLogoOnReceipt),
            colors = colors,
            modifier = Modifier.testTag("receipt-show-logo-switch"),
        )
        if (onEditLogo != null) {
            Box(
                modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onEditLogo).testTag("receipt-edit-logo"),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("Ubah logo", style = profileTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan))
            }
        }
        SettingsError(media.error, colors)
    }

    SettingsCard(title = "Contoh struk", description = "Barang dan angkanya hanya contoh.", colors = colors) {
        val form = if (store.storeName.isBlank()) {
            state.form
        } else {
            state.form.copy(storeName = store.storeName, address = store.address.orEmpty(), phone = store.phone.orEmpty())
        }
        ReceiptSample(form, state.paperSize, logo.takeIf { media.showLogoOnReceipt && it.exists })
    }
}

@Composable
internal fun ColumnScope.QrisContent(
    media: ReceiptMediaUiState,
    actions: ImageActions,
    onDismissUnreadable: () -> Unit,
    colors: DagaraColorTokens,
) {
    val qris = rememberImage(media.qrisFilePath, media.qrisUrl, LocalReceiptIdentity.current.qrisFile)
    SettingsCard(
        title = "QRIS",
        description = "Kasir baru bisa menerima QRIS setelah gambarnya diunggah. Gambar juga tampil di struk. PNG atau JPEG, maksimal 1 MB.",
        colors = colors,
        modifier = Modifier.testTag("settings-qris-card"),
    ) {
        ImagePicker(
            image = qris,
            name = "QRIS",
            isBusy = media.isQrisBusy,
            enabled = media.isLoaded,
            deleteMessage = "Gambar QRIS tidak lagi tampil di struk dan kasir tidak bisa memilih bayar QRIS.",
            tagPrefix = "receipt",
            tagSuffix = "qris",
            actions = actions,
            colors = colors,
        )
        if (media.isQrUnreadable) {
            SettingsWarning(
                text = "Gambar tersimpan, tetapi kode QR-nya tidak terbaca. Pastikan gambarnya jelas dan coba pindai sendiri dulu.",
                colors = colors,
                modifier = Modifier.testTag("receipt-qris-not-detected-warning"),
            )
            SettingsOutlineButton("Mengerti", onDismissUnreadable, colors)
        }
        SettingsError(media.error, colors)
    }
}

@Composable
private fun ImagePicker(
    image: ReceiptImage,
    name: String,
    isBusy: Boolean,
    enabled: Boolean,
    deleteMessage: String,
    tagPrefix: String,
    tagSuffix: String,
    actions: ImageActions,
    colors: DagaraColorTokens,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) actions.onUpload(uri)
    }
    if (image.exists) {
        OfflineCapableReceiptImage(
            localFile = image.file,
            remoteUrl = image.url,
            contentDescription = "Gambar $name",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LightDagaraColors.permukaan)
                .border(1.dp, colors.garis, RoundedCornerShape(8.dp))
                .padding(4.dp),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsOutlineButton(
            text = if (image.exists) "Ganti $name" else "Unggah $name",
            onClick = { picker.launch(IMAGE_MIME) },
            colors = colors,
            enabled = enabled,
            isLoading = isBusy,
            modifier = Modifier.testTag("$tagPrefix-upload-$tagSuffix-btn"),
        )
        if (image.exists) {
            SettingsOutlineButton(
                text = "Hapus",
                onClick = { confirmDelete = true },
                colors = colors,
                enabled = enabled && !isBusy,
                contentColor = colors.merah,
                modifier = Modifier.testTag("$tagPrefix-delete-$tagSuffix-btn"),
            )
        }
    }
    if (confirmDelete) {
        ProfileConfirmDialog(
            title = "Hapus $name?",
            message = deleteMessage,
            confirmLabel = "Hapus",
            dismissLabel = "Batal",
            isDanger = true,
            colors = colors,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                actions.onDelete()
            },
        )
    }
}

/** Kertas struk selalu terang, termasuk saat aplikasi memakai mode gelap. */
@Composable
private fun ReceiptSample(form: StoreSettingsForm, paperSize: String, logo: ReceiptImage?) {
    val paper = LightDagaraColors
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = if (paperSize == "80mm") 320.dp else 260.dp)
                .fillMaxWidth()
                .background(paper.permukaan)
                .border(1.dp, paper.garis)
                .padding(16.dp)
                .testTag("settings-receipt-preview"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (logo != null) {
                OfflineCapableReceiptImage(
                    localFile = logo.file,
                    remoteUrl = logo.url,
                    contentDescription = "Logo di struk",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.widthIn(max = 120.dp).heightIn(max = 44.dp),
                )
            }
            PaperText("CONTOH", paper, FontWeight.Bold)
            PaperText(form.receiptHeader.trim().ifEmpty { form.storeName.trim() }, paper, FontWeight.Bold)
            PaperText(form.address.trim(), paper)
            PaperText(form.phone.trim(), paper)
            HorizontalDivider(color = paper.garisKolom)
            PaperRow("1 x Semen 40 kg", "Rp50.000", paper)
            PaperRow("2 x Paku 5 cm", "Rp20.000", paper)
            HorizontalDivider(color = paper.garisKolom)
            PaperRow("Total", "Rp70.000", paper, FontWeight.Bold)
            PaperRow("Tunai", "Rp100.000", paper)
            PaperRow("Kembali", "Rp30.000", paper)
            HorizontalDivider(color = paper.garisKolom)
            PaperText(form.receiptFooter.trim(), paper)
        }
    }
}

@Composable
private fun PaperText(text: String, paper: DagaraColorTokens, weight: FontWeight = FontWeight.Normal) {
    if (text.isEmpty()) return
    Text(text = text, textAlign = TextAlign.Center, style = profileTextStyle(12.sp, 16.sp, weight, paper.teks))
}

@Composable
private fun PaperRow(label: String, value: String, paper: DagaraColorTokens, weight: FontWeight = FontWeight.Normal) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = profileTextStyle(12.sp, 16.sp, weight, paper.teks), modifier = Modifier.weight(1f))
        Text(value, style = profileTextStyle(12.sp, 16.sp, weight, paper.teks, tabularNumbers = true))
    }
}
