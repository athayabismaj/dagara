package id.dagara.app.ui.piutang

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.Receivable
import id.dagara.app.ui.dashboard.cashier.LocalCashierScreenChrome
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SingleFocusField
import id.dagara.app.ui.keuangan.shared.formatDateShort
import id.dagara.app.ui.keuangan.shared.nameInitials
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.LocalDate

@Composable
internal fun PiutangBayarScreen(
    state: PiutangBayarUiState,
    onBack: () -> Unit,
    onAmountChanged: (String) -> Unit,
    onSelectPresetOverdue: () -> Unit,
    onSelectPresetFull: () -> Unit,
    onMethodChanged: (PiutangPaymentMethod) -> Unit,
    onReferenceChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onToggleInvoice: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onSubmit: () -> Unit,
    onRetryLoad: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
    modifier: Modifier = Modifier,
) {
    val cashierChrome = LocalCashierScreenChrome.current
    val preview = state.preview
    val validationError = state.validationError
    val showFieldError = validationError != null && state.enteredAmount > 0L

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("piutang-bayar-screen"),
    ) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val showCashierRail = isTablet && cashierChrome != null

        Row(modifier = Modifier.fillMaxSize()) {
            if (showCashierRail) {
                cashierChrome?.tabletSidebar?.invoke()
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxSize()) {
                val gutter = if (isTablet) maxOf(32.dp, (maxWidth - 880.dp) / 2) else 16.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    // Header putih
                    Surface(
                        color = colors.headerSidebarBilahBawah,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.statusBarsPadding()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                                    .padding(
                                        start = if (isTablet) gutter - 10.dp else 6.dp,
                                        end = if (isTablet) gutter else 8.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                HeaderIconButton(
                                    icon = KeuanganIcons.ChevronLeft,
                                    description = "Kembali",
                                    tint = colors.teks,
                                    colors = colors,
                                    onClick = onBack,
                                    testTag = "piutang-bayar-back",
                                )
                                Text(
                                    text = "Bayar piutang",
                                    style = keuanganTextStyle(
                                        if (isTablet) 20.sp else 17.sp,
                                        if (isTablet) 28.sp else 24.sp,
                                        FontWeight.Bold,
                                        colors.teks,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = if (isTablet) 4.dp else 0.dp)
                                        .semantics { heading() },
                                )
                            }
                            HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                        }
                    }

                    if (!state.loadError.isNullOrBlank() && state.invoices.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            EmptyStateBlock(
                                icon = KeuanganIcons.Alert,
                                title = "Nota belum bisa dimuat",
                                message = state.loadError,
                                actionLabel = "Coba lagi",
                                onAction = onRetryLoad,
                                colors = colors,
                                actionTestTag = "piutang-bayar-retry",
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(
                                start = gutter,
                                end = gutter,
                                top = if (isTablet) 24.dp else 16.dp,
                                bottom = 24.dp,
                            ),
                        ) {
                            // (1) Kepala pelanggan
                            item(key = "pay-head") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(bottom = 16.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.disentuh),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = nameInitials(state.customerName),
                                            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.teks),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = state.customerName.ifBlank { "Pelanggan" },
                                            style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Sisa piutang ${formatRupiahFull(state.totalCustomerRemaining)}",
                                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                        )
                                    }
                                }
                            }

                            // Pesan wajib online
                            if (!state.isOnline) {
                                item(key = "pay-offline") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 16.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.latarMerah)
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                            .testTag("piutang-bayar-offline-banner"),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(
                                            imageVector = KeuanganIcons.Info,
                                            contentDescription = null,
                                            tint = colors.merah,
                                            modifier = Modifier.padding(top = 1.dp).size(18.dp),
                                        )
                                        Text(
                                            text = "Pembayaran piutang memerlukan koneksi internet. Sambungkan jaringan lalu coba lagi.",
                                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                                        )
                                    }
                                }
                            }

                            // (2) Satu kartu formulir Pembayaran
                            item(key = "pay-form-label") {
                                Text(
                                    text = "Pembayaran",
                                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                                )
                            }
                            item(key = "pay-form-card") {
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
                                        Column {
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
                                                        val overdueMatched = state.enteredAmount == preview.overdueSelectedRemaining
                                                        QuickAmountLink(
                                                            label = "Lewat tempo",
                                                            matched = overdueMatched,
                                                            colors = colors,
                                                            onClick = onSelectPresetOverdue,
                                                            testTag = "piutang-bayar-preset-overdue",
                                                        )
                                                        Text(
                                                            text = "·",
                                                            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                                        )
                                                    }
                                                    val fullMatched = preview.totalSelectedRemaining > 0L &&
                                                        state.enteredAmount == preview.totalSelectedRemaining
                                                    QuickAmountLink(
                                                        label = "Lunasi semua",
                                                        matched = fullMatched,
                                                        colors = colors,
                                                        onClick = onSelectPresetFull,
                                                        testTag = "piutang-bayar-preset-full",
                                                    )
                                                }
                                            }
                                            AmountInputBox(
                                                digits = state.amountDigits,
                                                isError = showFieldError,
                                                colors = colors,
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
                                                        modifier = Modifier.testTag("piutang-bayar-validation-error"),
                                                    )
                                                }
                                            }
                                        }

                                        // Metode: Tunai | Transfer | QRIS
                                        Column {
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
                                                PiutangPaymentMethod.entries.forEach { method ->
                                                    val active = state.method == method
                                                    val icon = when (method) {
                                                        PiutangPaymentMethod.TUNAI -> KeuanganIcons.Wallet
                                                        PiutangPaymentMethod.TRANSFER -> KeuanganIcons.Swap
                                                        PiutangPaymentMethod.QRIS -> KeuanganIcons.Receipt
                                                    }
                                                    Row(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxHeight()
                                                            .clip(RoundedCornerShape(9.dp))
                                                            .background(if (active) colors.permukaan else Color.Transparent)
                                                            .clickable(role = Role.RadioButton) { onMethodChanged(method) }
                                                            .semantics {
                                                                role = Role.RadioButton
                                                                this.selected = active
                                                            }
                                                            .testTag("piutang-bayar-method-${method.name}"),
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
                                                            text = method.label,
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
                                        if (state.method != PiutangPaymentMethod.TUNAI) {
                                            Column {
                                                Text(
                                                    text = "Referensi (opsional)",
                                                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                                                    modifier = Modifier.padding(bottom = 8.dp),
                                                )
                                                SingleFocusField(
                                                    value = state.reference,
                                                    onValueChange = onReferenceChanged,
                                                    placeholder = if (state.method == PiutangPaymentMethod.QRIS) {
                                                        "Misalnya nomor transaksi QRIS"
                                                    } else {
                                                        "Misalnya nomor transfer"
                                                    },
                                                    keyboardType = KeyboardType.Text,
                                                    colors = colors,
                                                    testTag = "piutang-bayar-reference-input",
                                                )
                                            }
                                        }

                                        // Catatan (opsional)
                                        Column {
                                            Text(
                                                text = "Catatan (opsional)",
                                                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                                                modifier = Modifier.padding(bottom = 8.dp),
                                            )
                                            SingleFocusField(
                                                value = state.notes,
                                                onValueChange = onNotesChanged,
                                                placeholder = "Catatan untuk pembayaran ini",
                                                keyboardType = KeyboardType.Text,
                                                colors = colors,
                                                testTag = "piutang-bayar-notes-input",
                                            )
                                        }

                                        if (!state.submitError.isNullOrBlank()) {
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
                                                    text = state.submitError,
                                                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                                                    modifier = Modifier.testTag("piutang-bayar-submit-error"),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // (3) Nota yang dibayar (pratinjau FIFO)
                            item(key = "pay-notes-header") {
                                Spacer(modifier = Modifier.height(20.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Nota yang dibayar",
                                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                                    )
                                    val allSelected = state.selectedIds.size == state.invoices.size && state.invoices.isNotEmpty()
                                    Text(
                                        text = if (allSelected) "Batal pilih semua" else "Pilih semua",
                                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(role = Role.Button, onClick = onToggleSelectAll)
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .testTag("piutang-bayar-toggle-all"),
                                    )
                                }
                            }

                            item(key = "pay-notes-card") {
                                ListCard(colors = colors) {
                                    state.invoices.forEachIndexed { idx, invoice ->
                                        if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                        val isChecked = invoice.id in state.selectedIds
                                        val allocated = preview.allocatedById[invoice.id] ?: 0L
                                        val noteStatus = preview.statusById[invoice.id] ?: FifoNotePreviewStatus.TIDAK_DIBAYAR
                                        FifoInvoiceRow(
                                            invoice = invoice,
                                            checked = isChecked,
                                            allocatedAmount = allocated,
                                            previewStatus = noteStatus,
                                            today = state.today,
                                            colors = colors,
                                            onClick = { onToggleInvoice(invoice.id) },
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
                        }
                    }

                    // (4) Bilah bawah tetap: "Sisa setelah dibayar" + tombol Simpan
                    Surface(
                        color = colors.permukaan,
                        modifier = Modifier.fillMaxWidth().testTag("piutang-bayar-footer"),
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
                                val footerBad = !state.isOnline || validationError != null
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 2.dp, end = 2.dp, bottom = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    when {
                                        !state.isOnline -> Text(
                                            text = "Koneksi internet terputus",
                                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                                        )
                                        validationError != null -> Text(
                                            text = if (state.selectedIds.isEmpty()) "Pilih nota yang dibayar" else "Periksa jumlah dibayar",
                                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                                        )
                                        else -> {
                                            Text(
                                                text = "Sisa setelah dibayar",
                                                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                            )
                                            Text(
                                                text = if (preview.remainingAfterPayment == 0L) {
                                                    "Lunas"
                                                } else {
                                                    formatRupiahFull(preview.remainingAfterPayment)
                                                },
                                                style = keuanganTextStyle(
                                                    16.sp,
                                                    22.sp,
                                                    FontWeight.Bold,
                                                    colors.teks,
                                                    tabularNumbers = true,
                                                ),
                                                modifier = Modifier.testTag("piutang-bayar-remaining-after"),
                                            )
                                        }
                                    }
                                }
                                val buttonLabel = when {
                                    state.isSubmitting -> "Menyimpan..."
                                    !footerBad && state.enteredAmount > 0L ->
                                        "Simpan pembayaran · ${formatRupiahFull(state.enteredAmount)}"
                                    else -> "Simpan pembayaran"
                                }
                                PrimarySheetButton(
                                    label = buttonLabel,
                                    enabled = state.canSubmit,
                                    colors = colors,
                                    icon = if (state.isSubmitting) null else KeuanganIcons.Check,
                                    height = 52.dp,
                                    cornerRadius = 12.dp,
                                    onClick = onSubmit,
                                    testTag = "piutang-bayar-submit-btn",
                                    modifier = Modifier.widthIn(max = 880.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAmountLink(
    label: String,
    matched: Boolean,
    colors: DagaraColorTokens,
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
            .clickable(enabled = !matched, role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 2.dp)
            .testTag(testTag),
    )
}

@Composable
private fun AmountInputBox(
    digits: String,
    isError: Boolean,
    colors: DagaraColorTokens,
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
            onValueChange = { next -> onValueChange(next.filter { it.isDigit() }) },
            singleLine = true,
            interactionSource = interactionSource,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = keuanganTextStyle(26.sp, 34.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
            cursorBrush = SolidColor(colors.fokus),
            modifier = Modifier.weight(1f).testTag("piutang-bayar-amount-input"),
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
private fun FifoInvoiceRow(
    invoice: Receivable,
    checked: Boolean,
    allocatedAmount: Long,
    previewStatus: FifoNotePreviewStatus,
    today: LocalDate,
    colors: DagaraColorTokens,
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
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics {
                role = Role.Checkbox
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("piutang-bayar-note-${invoice.id}"),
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Nota ${debtDate?.let(::formatDateShort) ?: invoice.debtDate.take(10)}",
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = tempoLabel,
                style = keuanganTextStyle(13.sp, 18.sp, color = if (isOverdue) colors.merah else colors.teksKedua),
                maxLines = 1,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatRupiahFull(invoice.remainingAmount.toLong().coerceAtLeast(0L)),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Text(
                text = resultText,
                style = keuanganTextStyle(13.sp, 18.sp, resultWeight, resultColor),
                maxLines = 1,
            )
        }
    }
}

@Preview(name = "Bayar piutang - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun PiutangBayarPhoneLightPreview() {
    PiutangBayarScreen(
        state = samplePiutangBayarUiState(isOnline = true),
        onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
        onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
        onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = {}, onRetryLoad = {},
        colors = LightDagaraColors,
    )
}

@Preview(name = "Bayar piutang offline - HP gelap", widthDp = 390, heightDp = 844)
@Composable
internal fun PiutangBayarPhoneDarkOfflinePreview() {
    PiutangBayarScreen(
        state = samplePiutangBayarUiState(isOnline = false),
        onBack = {}, onAmountChanged = {}, onSelectPresetOverdue = {}, onSelectPresetFull = {},
        onMethodChanged = {}, onReferenceChanged = {}, onNotesChanged = {},
        onToggleInvoice = {}, onToggleSelectAll = {}, onSubmit = {}, onRetryLoad = {},
        colors = DarkDagaraColors,
    )
}
