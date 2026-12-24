package id.dagara.app.ui.kategorisatuan.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.kategorisatuan.KategoriSatuanDimens
import id.dagara.app.ui.kategorisatuan.KategoriSatuanFormState
import id.dagara.app.ui.kategorisatuan.KategoriSatuanIcons
import id.dagara.app.ui.kategorisatuan.KategoriSatuanLimits
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import id.dagara.app.ui.kategorisatuan.kategoriSatuanDeleteBlockedText
import id.dagara.app.ui.kategorisatuan.kategoriSatuanPricePreview
import id.dagara.app.ui.kategorisatuan.kategoriSatuanSymbolCounter
import id.dagara.app.ui.settings.ProfileErrorMessageRow
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.settings.ProfilePrimaryButton
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/**
 * Lembar tambah/ubah: lembar bawah di HP, jendela 440 di tengah di tablet (pola Profil).
 * [focusDeleteOnOpen]: dibuka lagi dari dialog hapus (Batal/Mengerti), fokus di tombol Hapus.
 * [usedByProducts]: jumlah produk pemakai; bila terisi tombol Hapus mati dan alasannya ditulis.
 */
@Composable
internal fun KategoriSatuanFormSheet(
    form: KategoriSatuanFormState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    focusDeleteOnOpen: Boolean,
    onNameChange: (String) -> Unit,
    onSymbolChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    onRequestDelete: () -> Unit,
    usedByProducts: Long? = null,
) {
    ProfileModalSheetOrDialog(
        isTablet = isTablet,
        dismissEnabled = !form.saving,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "kategori-satuan-form",
        tabletBottomPadding = 24.dp,
    ) {
        KategoriSatuanFormContent(
            form = form,
            colors = colors,
            focusDeleteOnOpen = focusDeleteOnOpen,
            usedByProducts = usedByProducts,
            onNameChange = onNameChange,
            onSymbolChange = onSymbolChange,
            onSubmit = onSubmit,
            onDismiss = onDismiss,
            onRequestDelete = onRequestDelete,
        )
    }
}

@Composable
internal fun KategoriSatuanFormContent(
    form: KategoriSatuanFormState,
    colors: DagaraColorTokens,
    focusDeleteOnOpen: Boolean,
    usedByProducts: Long?,
    onNameChange: (String) -> Unit,
    onSymbolChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val tab = form.tab
    val nameFocus = remember { FocusRequester() }
    val symbolFocus = remember { FocusRequester() }
    val deleteFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { if (focusDeleteOnOpen && form.isEdit) deleteFocus.requestFocus() else nameFocus.requestFocus() }
    }
    // Setelah diperiksa: fokus pindah ke kolom pertama yang salah.
    LaunchedEffect(form.nameError, form.symbolError) {
        runCatching {
            when {
                form.nameError != null -> nameFocus.requestFocus()
                form.symbolError != null -> symbolFocus.requestFocus()
            }
        }
    }
    val fieldsAlpha = if (form.locked) 0.6f else 1f
    val ignoreWhileLocked: ((String) -> Unit) -> (String) -> Unit = { change -> { value -> if (!form.locked) change(value) } }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = (if (form.isEdit) "Ubah " else "Tambah ") + tab.one,
                style = profileTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
                    .testTag("kategori-satuan-form-title"),
            )
            KategoriSatuanSheetCloseButton(colors = colors, enabled = !form.saving, onClick = onDismiss)
        }

        Spacer(modifier = Modifier.height(16.dp))
        ProfileFormField(
            label = "Nama ${tab.one}",
            value = form.name,
            onValueChange = ignoreWhileLocked(onNameChange),
            colors = colors,
            placeholder = if (tab == KategoriSatuanTab.KATEGORI) "Contoh: Cat & Pelapis" else "Contoh: Kilogram",
            errorMessage = form.nameError,
            focusRequester = nameFocus,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (tab == KategoriSatuanTab.SATUAN) ImeAction.Next else ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onNext = { runCatching { symbolFocus.requestFocus() } },
                onDone = { onSubmit() },
            ),
            fieldTestTag = "kategori-satuan-name-input",
            clearTestTag = "kategori-satuan-name-clear",
            errorTestTag = "kategori-satuan-name-error",
            modifier = Modifier.alpha(fieldsAlpha),
        )

        if (tab == KategoriSatuanTab.SATUAN) {
            Spacer(modifier = Modifier.height(16.dp))
            ProfileFormField(
                label = "Singkatan di struk",
                value = form.symbol,
                onValueChange = ignoreWhileLocked(onSymbolChange),
                colors = colors,
                placeholder = "Contoh: kg",
                helperAnnotated = buildAnnotatedString {
                    append("Paling banyak ${KategoriSatuanLimits.UNIT_SYMBOL_MAX} karakter. Tampil di harga: ")
                    withStyle(SpanStyle(color = colors.teks, fontWeight = FontWeight.SemiBold)) {
                        append(kategoriSatuanPricePreview(form.symbol))
                    }
                },
                errorMessage = form.symbolError,
                trailingHeaderAction = {
                    Text(
                        text = kategoriSatuanSymbolCounter(form.symbol),
                        style = profileTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = colors.teksKedua,
                            tabularNumbers = true,
                        ),
                        modifier = Modifier
                            .clearAndSetSemantics { }
                            .testTag("kategori-satuan-symbol-counter"),
                    )
                },
                focusRequester = symbolFocus,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                fieldTestTag = "kategori-satuan-symbol-input",
                clearTestTag = "kategori-satuan-symbol-clear",
                errorTestTag = "kategori-satuan-symbol-error",
                modifier = Modifier.alpha(fieldsAlpha),
            )
        }

        if (usedByProducts != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = kategoriSatuanDeleteBlockedText(tab, usedByProducts),
                style = profileTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua),
                modifier = Modifier.testTag("kategori-satuan-delete-blocked"),
            )
        }

        val alert = form.alert
        if (alert != null) {
            Spacer(modifier = Modifier.height(16.dp))
            ProfileErrorMessageRow(message = alert, colors = colors, testTag = "kategori-satuan-form-alert")
        }

        Spacer(modifier = Modifier.height(if (alert != null) 16.dp else 24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (form.isEdit) {
                KategoriSatuanDeleteButton(
                    enabled = !form.locked && usedByProducts == null,
                    description = "Hapus ${tab.one}",
                    colors = colors,
                    onClick = onRequestDelete,
                    modifier = Modifier.focusRequester(deleteFocus),
                )
            }
            ProfilePrimaryButton(
                text = when {
                    form.unverified -> "Periksa lagi"
                    form.isEdit -> "Simpan"
                    else -> "Simpan ${tab.one}"
                },
                loadingText = if (form.unverified) "Memeriksa…" else "Menyimpan…",
                isLoading = form.saving,
                enabled = form.canSubmit,
                colors = colors,
                onClick = onSubmit,
                testTag = "kategori-satuan-submit",
                accentColor = colors.tombolHijau,
                accentPressedColor = colors.tombolHijauTekan,
                onAccentColor = colors.teksTombolHijau,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun KategoriSatuanSheetCloseButton(colors: DagaraColorTokens, enabled: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            // Tombol 40 menjorok 8 ke tepi kanan isi lembar.
            .offset(x = 8.dp)
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "Tutup" }
            .testTag("kategori-satuan-form-close"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = KategoriSatuanIcons.Close,
            contentDescription = null,
            tint = if (pressed) colors.teks else colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Tombol "Hapus" bergaris di kiri Simpan; pudar bila mati. */
@Composable
private fun KategoriSatuanDeleteButton(
    enabled: Boolean,
    description: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(KategoriSatuanDimens.buttonCorner)
    Box(
        modifier = modifier
            .height(KategoriSatuanDimens.button)
            .widthIn(min = 104.dp)
            .clip(shape)
            .background(if (pressed) colors.latarMerah else Color.Transparent)
            .border(1.dp, colors.garis, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .padding(horizontal = 16.dp)
            .testTag("kategori-satuan-delete"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Hapus",
            style = profileTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.merah),
            maxLines = 1,
            modifier = Modifier.alpha(if (enabled) 1f else 0.5f),
        )
    }
}
