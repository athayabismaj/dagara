package id.dagara.app.ui.settings.pages

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.ui.components.notifications.rememberCopiedFlag
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.salestransactions.OfflineCapableReceiptImage
import id.dagara.app.ui.settings.IdentityField
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.StoreIdentityUiState
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File

private const val EMPTY_VALUE = "Belum diisi"

internal data class StoreIdentityActions(
    val onOpen: (IdentityField) -> Unit = {},
    val onType: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onUploadLogo: (Uri) -> Unit = {},
    val onDeleteLogo: () -> Unit = {},
)

/** Daftar yang langsung terbaca; mengubah satu data dilakukan di lembar isiannya sendiri. */
@Composable
internal fun ColumnScope.StoreIdentityContent(
    state: StoreIdentityUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: StoreIdentityActions,
) {
    if (state.isStale) {
        SettingsHint("Tidak bisa memuat yang terbaru. Ini data terakhir di HP ini.", colors, Modifier.testTag("identity-stale"))
    }
    LogoCard(state, colors, actions)

    IdentityGroup("Profil toko", colors) {
        IdentityField.entries.forEachIndexed { index, field ->
            if (index > 0) HorizontalDivider(color = colors.garis)
            IdentityRow(
                label = field.label,
                value = state.value(field),
                colors = colors,
                testTag = "identity-row-${field.name}",
                maxLines = 2,
                onClick = { actions.onOpen(field) },
            )
        }
    }

    IdentityGroup("Lainnya", colors) {
        val clipboard = LocalClipboardManager.current
        val copied = rememberCopiedFlag()
        IdentityRow(
            label = "Kode usaha",
            hint = "Dipakai kasir untuk masuk",
            value = state.businessCode,
            emptyValue = "Belum tersedia",
            colors = colors,
            testTag = "identity-code",
        ) {
            if (state.businessCode.isNotBlank()) {
                TextAction(
                    text = if (copied.isCopied) "Tersalin" else "Salin",
                    colors = colors,
                    modifier = Modifier.testTag("identity-copy-code"),
                ) {
                    clipboard.setText(AnnotatedString(state.businessCode))
                    copied.mark()
                }
            }
        }
        HorizontalDivider(color = colors.garis)
        IdentityRow(
            label = "Zona waktu",
            hint = "Menentukan tanggal di laporan",
            value = state.timezone,
            emptyValue = "Belum tersedia",
            colors = colors,
            testTag = "identity-timezone",
        )
    }

    state.editing?.let { IdentitySheet(it, state, isTablet, colors, actions) }
}

@Composable
private fun LogoCard(state: StoreIdentityUiState, colors: DagaraColorTokens, actions: StoreIdentityActions) {
    val file = remember(state.logoFilePath, state.logoVersion) {
        state.logoFilePath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
    }
    val exists = file != null || !state.logoUrl.isNullOrBlank()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) actions.onUploadLogo(uri)
    }

    IdentityGroup("Logo", colors) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val frame = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(8.dp))
                // Logo dicetak di kertas putih, jadi latarnya terang juga di mode gelap.
                .background(if (exists) LightDagaraColors.permukaan else colors.disentuh)
                .border(1.dp, colors.garis, RoundedCornerShape(8.dp))
            if (exists) {
                Box(modifier = frame.padding(4.dp).testTag("identity-logo")) {
                    key(state.logoVersion) {
                        OfflineCapableReceiptImage(
                            localFile = file,
                            remoteUrl = state.logoUrl,
                            contentDescription = "Logo toko",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                Box(modifier = frame.testTag("identity-logo-empty"), contentAlignment = Alignment.Center) {
                    Icon(OwnerIcons.Storefront, contentDescription = "Belum ada logo", tint = colors.teksKedua, modifier = Modifier.size(32.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsOutlineButton(
                    text = if (exists) "Ganti" else "Unggah logo",
                    onClick = { picker.launch("image/*") },
                    colors = colors,
                    isLoading = state.isLogoBusy,
                    modifier = Modifier.testTag("identity-upload-logo"),
                )
                if (exists) {
                    SettingsOutlineButton(
                        text = "Hapus",
                        onClick = { confirmDelete = true },
                        colors = colors,
                        enabled = !state.isLogoBusy,
                        contentColor = colors.merah,
                        modifier = Modifier.testTag("identity-delete-logo"),
                    )
                }
            }
            Text(
                text = "PNG atau JPEG, maksimal ${ReceiptMediaKind.LOGO.maxSizeLabel}.",
                style = profileTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                textAlign = TextAlign.Center,
            )
            SettingsError(state.logoError, colors)
        }
    }

    if (confirmDelete) {
        ProfileConfirmDialog(
            title = "Hapus logo?",
            message = "Logo tidak lagi tampil di struk.",
            confirmLabel = "Hapus",
            dismissLabel = "Batal",
            isDanger = true,
            colors = colors,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                actions.onDeleteLogo()
            },
            confirmTestTag = "identity-delete-logo-confirm",
        )
    }
}

@Composable
private fun IdentityGroup(title: String, colors: DagaraColorTokens, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = profileTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.semantics { heading() },
        )
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

/** Nama di kiri, nilai di kanan. Baris yang bisa diubah punya [onClick] dan panah. */
@Composable
private fun IdentityRow(
    label: String,
    value: String,
    colors: DagaraColorTokens,
    testTag: String,
    hint: String? = null,
    emptyValue: String = EMPTY_VALUE,
    maxLines: Int = Int.MAX_VALUE,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = if (onClick != null) 12.dp else 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Nama pendek selebar teksnya dan nilai memakai sisanya; baris berpenjelasan sebaliknya.
        Column(modifier = if (hint == null) Modifier else Modifier.weight(1f)) {
            Text(label, style = profileTextStyle(14.sp, 20.sp, color = colors.teks))
            hint?.let { Text(it, style = profileTextStyle(12.sp, 16.sp, color = colors.teksKedua)) }
        }
        Text(
            text = value.ifBlank { emptyValue },
            style = profileTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                color = if (value.isBlank()) colors.teksKedua else colors.teks,
            ),
            textAlign = TextAlign.End,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = (if (hint == null) Modifier.weight(1f) else Modifier.widthIn(max = 140.dp)).testTag("$testTag-value"),
        )
        trailing()
        if (onClick != null) {
            Icon(OwnerIcons.ChevronRight, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun TextAction(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(text, style = profileTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan))
    }
}

@Composable
private fun IdentitySheet(
    field: IdentityField,
    state: StoreIdentityUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: StoreIdentityActions,
) {
    SettingsFormSheet(
        title = "Ubah ${field.label.lowercase()}",
        isTablet = isTablet,
        colors = colors,
        onDismiss = actions.onClose,
        onSubmit = actions.onSave,
        testTag = "identity-sheet",
        isBusy = state.isSaving,
    ) {
        if (field == IdentityField.ADDRESS) {
            SettingsMultilineField(
                label = field.label,
                value = state.draft,
                onValueChange = actions.onType,
                colors = colors,
                placeholder = "Alamat lengkap toko",
                errorMessage = state.fieldError,
                fieldTestTag = "identity-input",
            )
        } else {
            ProfileFormField(
                label = field.label,
                value = state.draft,
                onValueChange = actions.onType,
                colors = colors,
                placeholder = when (field) {
                    IdentityField.PHONE -> "Nomor telepon atau WhatsApp toko"
                    IdentityField.BRANCH -> "Contoh: Cabang Bandung"
                    else -> ""
                },
                helperText = when (field) {
                    IdentityField.BUSINESS_NAME -> "Berubah di semua perangkat. Kode usaha untuk masuk kasir tetap sama."
                    IdentityField.STORE_NAME -> "Tampil di struk, faktur, dan surat jalan."
                    IdentityField.BRANCH -> "Tampil di bawah nama toko pada faktur dan surat jalan " +
                        "(${DocumentSettingsValidator.codePointLength(state.draft)}/${DocumentSettingsValidator.MAX_BRANCH_LABEL_LENGTH})."
                    else -> null
                },
                errorMessage = state.fieldError,
                keyboardOptions = if (field == IdentityField.PHONE) {
                    KeyboardOptions(keyboardType = KeyboardType.Phone)
                } else {
                    KeyboardOptions.Default
                },
                fieldTestTag = "identity-input",
            )
        }
    }
}
