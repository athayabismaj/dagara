package id.dagara.app.ui.keuangan.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.typeRupiah
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

internal const val NEEDS_INTERNET_TITLE = "Butuh internet"
internal const val PIUTANG_NEEDS_INTERNET = "Bayar piutang hanya bisa saat ada internet. Nyalakan internet, lalu coba lagi."
internal const val HUTANG_NEEDS_INTERNET = "Bayar hutang hanya bisa saat ada internet. Nyalakan internet, lalu coba lagi."

@Composable
internal fun TagihanPayOfflineBanner(
    message: String,
    colors: DagaraColorTokens,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.latarMerah)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = KeuanganIcons.Info,
            contentDescription = null,
            tint = colors.merah,
            modifier = Modifier.padding(top = 1.dp).size(18.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = NEEDS_INTERNET_TITLE,
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Bold, colors.merah),
            )
            Text(
                text = message,
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
            )
        }
    }
}

/** Tampil hanya selama pembayaran yang sudah dikirim belum pasti tersimpan. */
@Composable
internal fun TagihanUncertainPaymentNotice(
    amount: Long,
    method: TagihanPaymentMethod,
    isOnline: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
) {
    val next = if (isOnline) "Ketuk Periksa lagi untuk memastikannya." else "Sambungkan internet, lalu ketuk Periksa lagi."
    ProdukNoticeCard(
        title = "Pembayaran belum pasti tersimpan",
        message = "${formatRupiahFull(amount)} · ${method.label}. $next Jangan dicatat ulang.",
        isWarning = true,
        colors = colors,
        testTag = testTag,
        modifier = Modifier.padding(bottom = 16.dp),
    )
}

private fun Modifier.lockedLook(isLocked: Boolean): Modifier = if (isLocked) alpha(0.6f) else this

@Composable
internal fun TagihanPayFormCard(
    amountDigits: String,
    enteredAmount: Long,
    preview: FifoAllocationPreview,
    method: TagihanPaymentMethod,
    reference: String,
    notes: String,
    validationError: String?,
    submitError: String?,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    testTagPrefix: String,
    onAmountChanged: (String) -> Unit,
    onSelectPresetOverdue: () -> Unit,
    onSelectPresetFull: () -> Unit,
    onMethodChanged: (TagihanPaymentMethod) -> Unit,
    onReferenceChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    isLocked: Boolean = false,
) {
    val showFieldError = validationError != null && enteredAmount > 0L

    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(if (isTablet) 20.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Jumlah dibayar + pilihan cepat teks biasa
            Column(modifier = Modifier.lockedLook(isLocked)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Jumlah dibayar",
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val hasOverduePreset = preview.overdueSelectedRemaining > 0L &&
                            preview.overdueSelectedRemaining < preview.totalSelectedRemaining
                        if (hasOverduePreset) {
                            val overdueMatched = enteredAmount == preview.overdueSelectedRemaining
                            QuickAmountLink(
                                label = "Lewat tempo",
                                matched = overdueMatched,
                                colors = colors,
                                enabled = !isLocked,
                                onClick = onSelectPresetOverdue,
                                testTag = "$testTagPrefix-preset-overdue",
                            )
                            Text(
                                text = "·",
                                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                            )
                        }
                        val fullMatched = preview.totalSelectedRemaining > 0L &&
                            enteredAmount == preview.totalSelectedRemaining
                        QuickAmountLink(
                            label = "Lunasi semua",
                            matched = fullMatched,
                            colors = colors,
                            enabled = !isLocked,
                            onClick = onSelectPresetFull,
                            testTag = "$testTagPrefix-preset-full",
                        )
                    }
                }
                TagihanAmountInputBox(
                    digits = amountDigits,
                    isError = showFieldError,
                    colors = colors,
                    testTag = "$testTagPrefix-amount-input",
                    enabled = !isLocked,
                    onValueChange = onAmountChanged,
                )
                if (showFieldError) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = KeuanganIcons.Info,
                            contentDescription = null,
                            tint = colors.merah,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = validationError.orEmpty(),
                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.merah),
                            modifier = Modifier.testTag("$testTagPrefix-validation-error"),
                        )
                    }
                }
            }

            // Metode: Tunai | Transfer | QRIS
            Column(modifier = Modifier.lockedLook(isLocked)) {
                Text(
                    text = "Metode",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.disentuh)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TagihanPaymentMethod.entries.forEach { m ->
                        val active = method == m
                        val icon = when (m) {
                            TagihanPaymentMethod.TUNAI -> KeuanganIcons.Wallet
                            TagihanPaymentMethod.TRANSFER -> KeuanganIcons.Swap
                            TagihanPaymentMethod.QRIS -> KeuanganIcons.Receipt
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .segmentPillStyle(active = active, colors = colors)
                                .clickable(enabled = !isLocked, role = Role.RadioButton) { onMethodChanged(m) }
                                .semantics {
                                    role = Role.RadioButton
                                    this.selected = active
                                }
                                .testTag("$testTagPrefix-method-${m.name}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (active) colors.teks else colors.teksKedua,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = m.label,
                                style = keuanganTextStyle(
                                    14.sp,
                                    20.sp,
                                    FontWeight.SemiBold,
                                    if (active) colors.teks else colors.teksKedua,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Referensi (hanya Transfer / QRIS)
            if (method != TagihanPaymentMethod.TUNAI) {
                Column(modifier = Modifier.lockedLook(isLocked)) {
                    Text(
                        text = "Referensi (opsional)",
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    SingleFocusField(
                        value = reference,
                        enabled = !isLocked,
                        onValueChange = onReferenceChanged,
                        placeholder = if (method == TagihanPaymentMethod.QRIS) {
                            "Misalnya nomor transaksi QRIS"
                        } else {
                            "Misalnya nomor transfer"
                        },
                        keyboardType = KeyboardType.Text,
                        colors = colors,
                        testTag = "$testTagPrefix-reference-input",
                    )
                }
            }

            // Catatan (opsional)
            Column(modifier = Modifier.lockedLook(isLocked)) {
                Text(
                    text = "Catatan (opsional)",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                SingleFocusField(
                    value = notes,
                    enabled = !isLocked,
                    onValueChange = onNotesChanged,
                    placeholder = "Catatan untuk pembayaran ini",
                    keyboardType = KeyboardType.Text,
                    colors = colors,
                    testTag = "$testTagPrefix-notes-input",
                )
            }

            if (!submitError.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.latarMerah)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = KeuanganIcons.Info,
                        contentDescription = null,
                        tint = colors.merah,
                        modifier = Modifier.padding(top = 1.dp).size(16.dp),
                    )
                    Text(
                        text = submitError,
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                        modifier = Modifier.testTag("$testTagPrefix-submit-error"),
                    )
                }
            }
        }
    }
}

@Composable
internal fun TagihanFifoNotesHeader(
    allSelected: Boolean,
    colors: DagaraColorTokens,
    testTagPrefix: String,
    onToggleSelectAll: () -> Unit,
    isLocked: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp).lockedLook(isLocked),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Nota yang dibayar",
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        Text(
            text = if (allSelected) "Batal pilih semua" else "Pilih semua",
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(enabled = !isLocked, role = Role.Button, onClick = onToggleSelectAll)
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("$testTagPrefix-toggle-all"),
        )
    }
}

@Composable
internal fun TagihanFifoNotesCard(
    notes: List<FifoNoteInput>,
    selectedIds: Set<String>,
    preview: FifoAllocationPreview,
    today: LocalDate,
    colors: DagaraColorTokens,
    testTagPrefix: String,
    onToggleNote: (String) -> Unit,
    isLocked: Boolean = false,
    /** Nomor nota menjadi judul baris, dan nota yang terbayar sebagian menyebut sisanya. */
    showsNumbers: Boolean = false,
) {
    ListCard(colors = colors, modifier = Modifier.lockedLook(isLocked)) {
        notes.forEachIndexed { idx, invoice ->
            if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
            val isChecked = invoice.id in selectedIds
            val allocated = preview.allocatedById[invoice.id] ?: 0L
            val noteStatus = preview.statusById[invoice.id] ?: FifoNotePreviewStatus.TIDAK_DIBAYAR
            FifoNoteRow(
                invoice = invoice,
                checked = isChecked,
                allocatedAmount = allocated,
                previewStatus = noteStatus,
                today = today,
                colors = colors,
                testTag = "$testTagPrefix-note-${invoice.id}",
                enabled = !isLocked,
                showsNumber = showsNumbers,
                onClick = { onToggleNote(invoice.id) },
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Pembayaran masuk ke nota dengan tempo paling lama dulu.",
        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
internal fun TagihanPayBottomBar(
    isOnline: Boolean,
    /** Sebelum notanya termuat, belum ada yang bisa dinilai di atas tombol. */
    hasNotes: Boolean,
    isSubmitting: Boolean,
    canSubmit: Boolean,
    enteredAmount: Long,
    selectedEmpty: Boolean,
    validationError: String?,
    remainingAfterPayment: Long,
    isTablet: Boolean,
    gutter: Dp,
    colors: DagaraColorTokens,
    testTagPrefix: String,
    onSubmit: () -> Unit,
    isUncertain: Boolean = false,
    /** Yang harus dilakukan dulu sebelum bisa menyimpan. */
    waitingText: String? = null,
) {
    Surface(
        color = colors.permukaan,
        modifier = Modifier.fillMaxWidth().testTag("$testTagPrefix-footer"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = gutter,
                        end = gutter,
                        top = 12.dp,
                        bottom = if (isTablet) 20.dp else 16.dp,
                    ),
            ) {
                val footerBad = !isOnline || validationError != null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 2.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when {
                        !hasNotes && !isUncertain -> Unit
                        isUncertain -> Text(
                            text = "Belum pasti tersimpan",
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksPeringatan),
                        )
                        validationError != null -> Text(
                            text = if (selectedEmpty) "Pilih nota yang dibayar" else "Periksa jumlah dibayar",
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                        )
                        waitingText != null -> Text(
                            text = waitingText,
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                            modifier = Modifier.testTag("$testTagPrefix-waiting"),
                        )
                        else -> {
                            Text(
                                text = "Sisa setelah dibayar",
                                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                            )
                            Text(
                                text = if (remainingAfterPayment == 0L) {
                                    "Lunas"
                                } else {
                                    formatRupiahFull(remainingAfterPayment)
                                },
                                style = keuanganTextStyle(
                                    16.sp,
                                    22.sp,
                                    FontWeight.Bold,
                                    colors.teks,
                                    tabularNumbers = true,
                                ),
                                modifier = Modifier.testTag("$testTagPrefix-remaining-after"),
                            )
                        }
                    }
                }
                val buttonLabel = when {
                    isUncertain -> if (isSubmitting) "Memeriksa..." else "Periksa lagi"
                    isSubmitting -> "Menyimpan..."
                    !footerBad && enteredAmount > 0L ->
                        "Simpan pembayaran · ${formatRupiahFull(enteredAmount)}"
                    else -> "Simpan pembayaran"
                }
                PrimarySheetButton(
                    label = buttonLabel,
                    enabled = canSubmit,
                    colors = colors,
                    icon = if (isSubmitting) null else KeuanganIcons.Check,
                    height = 52.dp,
                    cornerRadius = 12.dp,
                    onClick = onSubmit,
                    testTag = "$testTagPrefix-submit-btn",
                    modifier = Modifier.widthIn(max = 880.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickAmountLink(
    label: String,
    matched: Boolean,
    colors: DagaraColorTokens,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Text(
        text = label,
        style = keuanganTextStyle(
            13.sp,
            18.sp,
            FontWeight.SemiBold,
            if (matched) colors.teksKedua else colors.teks,
        ).copy(
            textDecoration = if (matched) TextDecoration.None else TextDecoration.Underline,
        ),
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(enabled = enabled && !matched, role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 2.dp)
            .testTag(testTag),
    )
}

@Composable
private fun TagihanAmountInputBox(
    digits: String,
    isError: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val display = remember(digits) { formatAmountInputWithDots(digits) }
    val borderWidth = if (isError || focused) 2.dp else 0.dp
    val borderColor = when {
        isError -> colors.merah
        focused -> colors.fokus
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.disentuh)
            .border(width = borderWidth, color = borderColor, shape = RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Rp",
            style = keuanganTextStyle(17.sp, 24.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        BasicTextField(
            value = display,
            onValueChange = { next -> onValueChange(typeRupiah(display, next).text) },
            enabled = enabled,
            singleLine = true,
            interactionSource = interactionSource,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = keuanganTextStyle(26.sp, 34.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
            cursorBrush = SolidColor(colors.fokus),
            modifier = Modifier.weight(1f).testTag(testTag),
            decorationBox = { inner ->
                if (display.isEmpty()) {
                    Text(
                        text = "0",
                        style = keuanganTextStyle(26.sp, 34.sp, FontWeight.Bold, colors.teksContoh, tabularNumbers = true),
                    )
                }
                inner()
            },
        )
    }
}

@Composable
private fun FifoNoteRow(
    invoice: FifoNoteInput,
    checked: Boolean,
    allocatedAmount: Long,
    previewStatus: FifoNotePreviewStatus,
    today: LocalDate,
    colors: DagaraColorTokens,
    testTag: String,
    enabled: Boolean,
    showsNumber: Boolean,
    onClick: () -> Unit,
) {
    val debtDate = parseLocalDate(invoice.debtDate) ?: parseLocalDate(invoice.createdAt)
    val dueDate = parseLocalDate(invoice.dueDate)
    val overdueDays = daysOverdue(invoice.dueDate, today)
    val isOverdue = overdueDays > 0L
    val tempoLabel = when {
        overdueDays == 0L && dueDate != null -> "Tempo hari ini"
        dueDate != null -> "Tempo ${formatDateShort(dueDate)}"
        else -> "Tanpa jatuh tempo"
    }
    val dateTitle = "Nota ${debtDate?.let(::formatDateShort) ?: invoice.debtDate.take(10)}"
    val (resultText, resultColor, resultWeight) = when (previewStatus) {
        FifoNotePreviewStatus.TIDAK_DIBAYAR -> Triple("Tidak dibayar", colors.teksKedua, FontWeight.Normal)
        FifoNotePreviewStatus.LUNAS -> Triple("Lunas", colors.teks, FontWeight.SemiBold)
        FifoNotePreviewStatus.SEBAGIAN -> Triple("Dibayar ${formatRupiahFull(allocatedAmount)}", colors.kuning, FontWeight.Medium)
        FifoNotePreviewStatus.BELUM_TERBAYAR -> Triple("Belum terbayar", colors.teksKedua, FontWeight.Normal)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .semantics {
                role = Role.Checkbox
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) colors.tombolHijau else Color.Transparent)
                .then(
                    if (!checked) Modifier.border(2.dp, colors.garisHeader, RoundedCornerShape(6.dp))
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = KeuanganIcons.Check,
                    contentDescription = null,
                    tint = colors.teksTombolHijau,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        val amounts = @Composable {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatRupiahFull(invoice.remainingAmount.coerceAtLeast(0L)),
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                    maxLines = 1,
                )
                Text(
                    text = resultText,
                    style = keuanganTextStyle(13.sp, 18.sp, resultWeight, resultColor),
                    maxLines = 1,
                )
                if (showsNumber && previewStatus == FifoNotePreviewStatus.SEBAGIAN) {
                    Text(
                        text = "Sisa ${formatRupiahFull(invoice.remainingAmount - allocatedAmount)}",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                        maxLines = 1,
                        modifier = Modifier.testTag("$testTag-sisa"),
                    )
                }
            }
        }
        val tempoStyle = keuanganTextStyle(13.sp, 18.sp, color = if (isOverdue) colors.merah else colors.teksKedua)
        if (showsNumber) {
            // Nomor nota dan sisanya harus terbaca utuh, juga dengan huruf besar.
            FlowRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(text = invoice.displayNumber, style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
                    Text(text = "$dateTitle · $tempoLabel", style = tempoStyle)
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    // Nominal yang tidak muat turun ke baris berikutnya, bukan terpotong.
                    Box(modifier = Modifier.width(IntrinsicSize.Max)) { amounts() }
                }
            }
        } else {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateTitle,
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = tempoLabel, style = tempoStyle, maxLines = 1)
            }
            amounts()
        }
    }
}
