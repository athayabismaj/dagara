package id.dagara.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.model.DocumentSettingsValidator
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LocalDagaraColors

@Composable
internal fun DocumentSettingsCard(
    uiState: DocumentSettingsUiState,
    onRetry: () -> Unit,
    onInvoiceFooterChanged: (String) -> Unit,
    onAddTerm: () -> Unit,
    onUpdateTerm: (Int, String) -> Unit,
    onRemoveTerm: (Int) -> Unit,
    onAddFleet: () -> Unit,
    onUpdateFleet: (Int, String) -> Unit,
    onRemoveFleet: (Int) -> Unit,
    onAddInstruction: () -> Unit,
    onUpdateInstruction: (Int, String) -> Unit,
    onRemoveInstruction: (Int) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = LocalDagaraColors.current,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings-document-card"),
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.pilihanTerpilih),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = colors.tautan,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dokumen (faktur & surat jalan)",
                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.Bold, colors.teks),
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Dipakai di faktur penjualan A5, surat jalan, dan pesan WhatsApp.",
                        style = keuanganTextStyle(12.sp, 18.sp, FontWeight.Normal, colors.teksKedua),
                    )
                }
            }

            when {
                uiState.isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.tautan,
                        )
                        Text(
                            text = "Memuat pengaturan dokumen...",
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        )
                    }
                }
                !uiState.isLoadedFromServer -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.disentuh)
                            .padding(14.dp)
                            .testTag("settings-document-load-error"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = uiState.loadError
                                ?: "Pengaturan dokumen belum berhasil dimuat dari server.",
                            style = keuanganTextStyle(13.sp, 19.sp, FontWeight.Medium, colors.teks),
                        )
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.garisHeader),
                            modifier = Modifier.testTag("settings-document-retry"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = colors.teks,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Coba lagi",
                                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
                            )
                        }
                    }
                }
                else -> {
                    DocumentListEditor(
                        title = "Ketentuan faktur",
                        helper = "Kosongkan bila tidak ingin menampilkan bagian ketentuan pada faktur.",
                        placeholder = "Contoh: Barang yang sudah dibeli tidak dapat ditukar",
                        items = uiState.invoiceTerms,
                        sectionError = uiState.invoiceTermsError,
                        itemErrors = uiState.invoiceTermErrors,
                        maxItems = DocumentSettingsValidator.MAX_INVOICE_TERMS,
                        maxLength = DocumentSettingsValidator.MAX_INVOICE_TERM_LENGTH,
                        addLabel = "Tambah ketentuan",
                        tagPrefix = "doc-term",
                        colors = colors,
                        onAdd = onAddTerm,
                        onUpdate = onUpdateTerm,
                        onRemove = onRemoveTerm,
                    )

                    HorizontalDivider(color = colors.garis, thickness = 1.dp)

                    // Catatan kaki faktur
                    val footerCount = DocumentSettingsValidator.codePointLength(uiState.invoiceFooter)
                    val footerOver = footerCount > DocumentSettingsValidator.MAX_INVOICE_FOOTER_LENGTH
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Catatan kaki faktur",
                                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
                            )
                            Text(
                                text = "$footerCount/${DocumentSettingsValidator.MAX_INVOICE_FOOTER_LENGTH}",
                                style = keuanganTextStyle(
                                    12.sp,
                                    16.sp,
                                    FontWeight.Medium,
                                    if (footerOver) colors.merah else colors.teksKedua,
                                ),
                            )
                        }
                        OutlinedTextField(
                            value = uiState.invoiceFooter,
                            onValueChange = { next ->
                                onInvoiceFooterChanged(next.replace('\n', ' ').replace('\r', ' '))
                            },
                            placeholder = {
                                Text(
                                    text = "Contoh: Terima kasih telah berbelanja di toko kami",
                                    style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksContoh),
                                )
                            },
                            singleLine = false,
                            maxLines = 4,
                            isError = footerOver || uiState.invoiceFooterError != null,
                            colors = documentFieldColors(colors),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("doc-footer-input"),
                        )
                        if (!uiState.invoiceFooterError.isNullOrBlank()) {
                            Text(
                                text = uiState.invoiceFooterError,
                                style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Medium, colors.merah),
                                modifier = Modifier.testTag("doc-footer-error"),
                            )
                        }
                        Text(
                            text = "Satu baris tanpa enter. Kosongkan bila tidak ingin ditampilkan.",
                            style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua),
                        )
                    }

                    HorizontalDivider(color = colors.garis, thickness = 1.dp)

                    DocumentListEditor(
                        title = "Pilihan armada",
                        helper = "Bila kosong, memakai bawaan: ${DocumentBusinessProfile.DEFAULT_FLEET_OPTIONS.joinToString(", ")}. Ambil sendiri selalu ada di akhir.",
                        placeholder = "Contoh: Pick-up toko",
                        items = uiState.fleetOptions,
                        sectionError = uiState.fleetOptionsError,
                        itemErrors = uiState.fleetOptionErrors,
                        maxItems = DocumentSettingsValidator.MAX_FLEET_OPTIONS,
                        maxLength = DocumentSettingsValidator.MAX_FLEET_OPTION_LENGTH,
                        addLabel = "Tambah armada",
                        tagPrefix = "doc-fleet",
                        colors = colors,
                        onAdd = onAddFleet,
                        onUpdate = onUpdateFleet,
                        onRemove = onRemoveFleet,
                    )

                    HorizontalDivider(color = colors.garis, thickness = 1.dp)

                    DocumentListEditor(
                        title = "Instruksi cepat sopir",
                        helper = "Bila kosong, memakai bawaan: ${DocumentBusinessProfile.DEFAULT_DRIVER_INSTRUCTIONS.joinToString(", ")}.",
                        placeholder = "Contoh: Hubungi sebelum tiba",
                        items = uiState.driverInstructions,
                        sectionError = uiState.driverInstructionsError,
                        itemErrors = uiState.driverInstructionErrors,
                        maxItems = DocumentSettingsValidator.MAX_DRIVER_INSTRUCTIONS,
                        maxLength = DocumentSettingsValidator.MAX_DRIVER_INSTRUCTION_LENGTH,
                        addLabel = "Tambah instruksi",
                        tagPrefix = "doc-instruction",
                        colors = colors,
                        onAdd = onAddInstruction,
                        onUpdate = onUpdateInstruction,
                        onRemove = onRemoveInstruction,
                    )
                }
            }

            if (!uiState.saveError.isNullOrBlank()) {
                Text(
                    text = uiState.saveError,
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                    modifier = Modifier.testTag("settings-document-save-error"),
                )
            }
            if (!uiState.saveMessage.isNullOrBlank()) {
                Text(
                    text = uiState.saveMessage,
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.hijau),
                    modifier = Modifier.testTag("settings-document-save-message"),
                )
            }

            Button(
                onClick = onSave,
                enabled = uiState.canSave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.tombolHijau,
                    contentColor = colors.teksTombolHijau,
                    disabledContainerColor = colors.disentuh,
                    disabledContentColor = colors.teksKedua,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings-document-save"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (uiState.isSaving) "Menyimpan..." else "Simpan dokumen",
                    style = keuanganTextStyle(
                        14.sp,
                        20.sp,
                        FontWeight.SemiBold,
                        if (uiState.canSave) colors.teksTombolHijau else colors.teksKedua,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DocumentListEditor(
    title: String,
    helper: String,
    placeholder: String,
    items: List<String>,
    sectionError: String?,
    itemErrors: Map<Int, String>,
    maxItems: Int,
    maxLength: Int,
    addLabel: String,
    tagPrefix: String,
    colors: DagaraColorTokens,
    onAdd: () -> Unit,
    onUpdate: (Int, String) -> Unit,
    onRemove: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
            )
            Text(
                text = "${items.size}/$maxItems",
                style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Medium, colors.teksKedua),
            )
        }
        Text(
            text = helper,
            style = keuanganTextStyle(12.sp, 17.sp, color = colors.teksKedua),
        )
        if (!sectionError.isNullOrBlank()) {
            Text(
                text = sectionError,
                style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Medium, colors.merah),
                modifier = Modifier.testTag("$tagPrefix-error"),
            )
        }
        items.forEachIndexed { index, value ->
            val count = DocumentSettingsValidator.codePointLength(value)
            val isOver = count > maxLength
            val itemError = itemErrors[index]
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { next ->
                            onUpdate(index, next.replace('\n', ' ').replace('\r', ' '))
                        },
                        placeholder = {
                            Text(
                                text = placeholder,
                                style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksContoh),
                            )
                        },
                        singleLine = false,
                        maxLines = 4,
                        isError = isOver || itemError != null,
                        colors = documentFieldColors(colors),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("$tagPrefix-input-$index"),
                    )
                    IconButton(
                        onClick = { onRemove(index) },
                        modifier = Modifier.testTag("$tagPrefix-remove-$index"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Hapus butir ${index + 1}",
                            tint = colors.teksKedua,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 52.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    if (!itemError.isNullOrBlank()) {
                        Text(
                            text = itemError,
                            style = keuanganTextStyle(11.sp, 15.sp, FontWeight.Medium, colors.merah),
                            modifier = Modifier.weight(1f).padding(end = 8.dp).testTag("$tagPrefix-error-$index"),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Text(
                        text = "$count/$maxLength",
                        style = keuanganTextStyle(
                            11.sp,
                            14.sp,
                            FontWeight.Medium,
                            if (isOver || itemError != null) colors.merah else colors.teksKedua,
                        ),
                    )
                }
            }
        }
        if (items.size < maxItems) {
            TextButton(
                onClick = onAdd,
                modifier = Modifier.testTag("$tagPrefix-add"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = colors.tautan,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = addLabel,
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.tautan),
                )
            }
        }
    }
}

@Composable
private fun documentFieldColors(colors: DagaraColorTokens) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = colors.teks,
    unfocusedTextColor = colors.teks,
    focusedContainerColor = colors.permukaan,
    unfocusedContainerColor = colors.disentuh,
    focusedBorderColor = colors.fokus,
    unfocusedBorderColor = colors.garisKolom,
    errorBorderColor = colors.merah,
    cursorColor = colors.fokus,
)
