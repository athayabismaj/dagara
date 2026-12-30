package id.dagara.app.ui.transaksi.suratjalan

import id.dagara.app.ui.kasir.shared.printProblemText
import id.dagara.app.ui.common.whatsAppOpenedNotif
import id.dagara.app.ui.components.notifications.LocalNotifCenter
import id.dagara.app.ui.components.notifications.FailureBox
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.DagaraApplication
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.ui.common.DocumentWhatsAppSheet
import id.dagara.app.ui.common.typeRupiah
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SURAT_JALAN_TABLET_BREAKPOINT = 840.dp
private const val TAB_FORM = 0
private const val TAB_PREVIEW = 1

/**
 * Halaman Surat Jalan baru sesuai SPESIFIKASI.md poin 19–22.
 * - Tab `Formulir | Pratinjau` selalu terlihat di bawah header (menggantikan dropdown lama).
 * - TANPA harga, total rupiah, modal (HPP), atau laba di layar, PDF, thermal, dan WhatsApp.
 * - Ongkos kirim dicatat di formulir (disembunyikan saat Ambil sendiri), tidak menambah total struk,
 *   dan tampil satu baris "Ongkos kirim Rp …" di bagian Armada pada pratinjau, PDF, thermal, dan WhatsApp bila > 0.
 * - Draf disimpan per struk di [DocumentSessionStore] (terikat tenant) sehingga bertahan saat pindah tab
 *   atau layar diputar, dan bersih saat pindah usaha atau keluar.
 */
@Composable
internal fun SuratJalanScreen(
    transaction: CashTransactionDetail,
    profile: DocumentBusinessProfile,
    tenantId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    customerPhone: String? = null,
    thermalPrinterManager: ThermalPrinterManager? = null,
    colors: DagaraColorTokens = rememberDagaraColors(),
    initialTab: Int = TAB_FORM,
    onPrintPdfOverride: ((SuratJalanData) -> Unit)? = null,
    onPrintThermalOverride: ((SuratJalanData) -> Unit)? = null,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fleetOptions = remember(profile) { profile.effectiveFleetOptions() }
    val instructionPresets = remember(profile) { profile.effectiveDriverInstructions() }

    var activeTab by rememberSaveable(transaction.id) { mutableIntStateOf(initialTab) }
    var draft by remember(tenantId, transaction.id) {
        mutableStateOf(
            SuratJalanDraft.loadOrCreate(
                tenantId = tenantId,
                tx = transaction,
                profile = profile,
                customerPhone = customerPhone,
            ),
        )
    }

    // Jika customerPhone baru selesai dimuat dan draf belum punya nomor HP, isi otomatis tanpa menimpa input pengguna.
    LaunchedEffect(customerPhone, tenantId, transaction.id) {
        if (!customerPhone.isNullOrBlank() && draft.recipientPhone.isBlank()) {
            val next = draft.copy(recipientPhone = customerPhone.trim())
            draft = next
            SuratJalanDraft.save(tenantId, transaction.id, next)
        }
    }

    fun updateDraft(next: SuratJalanDraft) {
        draft = next
        SuratJalanDraft.save(tenantId, transaction.id, next)
    }

    val data = remember(transaction, profile, draft) {
        buildSuratJalanData(transaction, profile, draft)
    }

    var isPrintingThermal by remember { mutableStateOf(false) }
    var showWhatsAppSheet by rememberSaveable(transaction.id) { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var isAddressAsked by remember { mutableStateOf(false) }
    val notifCenter = LocalNotifCenter.current
    var pendingAddressFocus by remember { mutableStateOf(false) }
    val addressFocusRequester = remember { FocusRequester() }

    LaunchedEffect(activeTab, pendingAddressFocus, data.isSelfPickup) {
        if (pendingAddressFocus && activeTab == TAB_FORM && !data.isSelfPickup) {
            delay(60L)
            runCatching { addressFocusRequester.requestFocus() }
            pendingAddressFocus = false
        }
    }

    fun ensureReadyForPrint(): Boolean {
        failure = null
        if (data.isBlocked) {
            failure = data.blockedReason ?: SURAT_JALAN_VOIDED_REASON
            return false
        }
        if (!data.hasAddressForPrint) {
            activeTab = TAB_FORM
            pendingAddressFocus = true
            isAddressAsked = true
            return false
        }
        return true
    }

    // Ditulis di bawah kolomnya sampai diisi atau dipilih Ambil sendiri.
    val addressError = SURAT_JALAN_MISSING_ADDRESS_MESSAGE.takeIf { isAddressAsked && !data.hasAddressForPrint }

    fun handlePrintPdf() {
        if (!ensureReadyForPrint()) return
        if (onPrintPdfOverride != null) {
            onPrintPdfOverride(data)
            return
        }
        val started = printSuratJalanPdf(context, data)
        if (!started) {
            failure = data.blockedReason ?: SURAT_JALAN_MISSING_ADDRESS_MESSAGE
        }
    }

    fun handlePrintThermal() {
        if (isPrintingThermal || !ensureReadyForPrint()) return
        if (onPrintThermalOverride != null) {
            onPrintThermalOverride(data)
            return
        }
        isPrintingThermal = true
        scope.launch {
            val manager = thermalPrinterManager
                ?: (context.applicationContext as? DagaraApplication)?.appContainer?.thermalPrinterManager
            if (manager == null) {
                failure = "Printer belum siap. Coba lagi."
                isPrintingThermal = false
                return@launch
            }
            val paperSize = withContext(Dispatchers.IO) { manager.getPaperSize() }
            val bytes = buildSuratJalanThermalBytes(data, paperSize = paperSize)
            val result = manager.printCustomBytes(context, bytes)
            isPrintingThermal = false
            if (result is PrinterResult.Error) failure = "Surat jalan belum tercetak. ${printProblemText(result.reason)}"
        }
    }

    fun handleOpenWhatsApp() {
        if (data.isBlocked) {
            failure = data.blockedReason ?: SURAT_JALAN_VOIDED_REASON
            return
        }
        showWhatsAppSheet = true
    }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("surat-jalan-screen"),
    ) {
        val isTablet = maxWidth >= SURAT_JALAN_TABLET_BREAKPOINT
        val gutter = if (isTablet) 24.dp else 16.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Header putih tetap (56dp)
            Surface(
                color = colors.headerSidebarBilahBawah,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(start = if (isTablet) 16.dp else 6.dp, end = gutter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isTablet) 8.dp else 4.dp),
                    ) {
                        HeaderIconButton(
                            icon = KeuanganIcons.ChevronLeft,
                            description = "Kembali",
                            tint = colors.teks,
                            colors = colors,
                            onClick = onBack,
                            testTag = "surat-jalan-back-btn",
                        )
                        Text(
                            text = "Surat jalan",
                            style = keuanganTextStyle(
                                fontSize = if (isTablet) 20.sp else 17.sp,
                                lineHeight = if (isTablet) 28.sp else 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.teks,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                    }

                    // Tab Formulir | Pratinjau selalu terlihat di HP
                    if (!isTablet) {
                        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                        SuratJalanTabs(
                            activeTab = activeTab,
                            onSelectTab = { activeTab = it },
                            colors = colors,
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                }
            }

            // Isi halaman: split di tablet, tab di HP
            if (isTablet) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .imePadding()
                        .testTag("surat-jalan-tablet"),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        data.blockedReason?.let { reason ->
                            SuratJalanBlockedBanner(reason = reason, colors = colors)
                        }
                        SuratJalanFormContent(
                            draft = draft,
                            fleetOptions = fleetOptions,
                            instructionPresets = instructionPresets,
                            addressFocusRequester = addressFocusRequester,
                            onDraftChange = ::updateDraft,
                            colors = colors,
                            addressError = addressError,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(colors.garis),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Pratinjau",
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                        )
                        SuratJalanPreviewCard(
                            data = data,
                            onToggleItemCheck = { idx ->
                                val nextSet = if (idx in draft.checkedItemIndices) {
                                    draft.checkedItemIndices - idx
                                } else {
                                    draft.checkedItemIndices + idx
                                }
                                updateDraft(draft.copy(checkedItemIndices = nextSet))
                            },
                            colors = colors,
                        )
                    }
                }
            } else {
                val formScroll = rememberScrollState()
                val previewScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .imePadding()
                        .verticalScroll(if (activeTab == TAB_FORM) formScroll else previewScroll)
                        .padding(horizontal = gutter, vertical = 16.dp)
                        .testTag("surat-jalan-phone"),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    data.blockedReason?.let { reason ->
                        SuratJalanBlockedBanner(reason = reason, colors = colors)
                    }
                    if (activeTab == TAB_FORM) {
                        SuratJalanFormContent(
                            draft = draft,
                            fleetOptions = fleetOptions,
                            instructionPresets = instructionPresets,
                            addressFocusRequester = addressFocusRequester,
                            onDraftChange = ::updateDraft,
                            colors = colors,
                            addressError = addressError,
                        )
                    } else {
                        SuratJalanPreviewCard(
                            data = data,
                            onToggleItemCheck = { idx ->
                                val nextSet = if (idx in draft.checkedItemIndices) {
                                    draft.checkedItemIndices - idx
                                } else {
                                    draft.checkedItemIndices + idx
                                }
                                updateDraft(draft.copy(checkedItemIndices = nextSet))
                            },
                            colors = colors,
                        )
                    }
                }
            }

            failure?.let {
                FailureBox(
                    it,
                    colors,
                    Modifier.padding(horizontal = gutter, vertical = 8.dp),
                    testTag = "surat-jalan-failure",
                    onClose = { failure = null },
                )
            }

            // Bilah bawah: Cetak PDF utama (52), lalu baris Cetak thermal dan WhatsApp (48, sama lebar).
            SuratJalanBottomBar(
                isBlocked = data.isBlocked,
                isPrintingThermal = isPrintingThermal,
                gutter = gutter,
                onPrintPdf = ::handlePrintPdf,
                onPrintThermal = ::handlePrintThermal,
                onWhatsApp = ::handleOpenWhatsApp,
                colors = colors,
            )
        }
    }

    if (showWhatsAppSheet && !data.isBlocked) {
        val isWaTablet = LocalConfiguration.current.screenWidthDp >= 720
        val waMessage = remember(data) { buildSuratJalanWhatsAppText(data) }
        val helperText = if (draft.recipientPhone.isNotBlank()) {
            "Nomor penerima dari formulir surat jalan."
        } else {
            "Nomor penerima atau sopir."
        }
        DocumentWhatsAppSheet(
            title = "Kirim surat jalan",
            documentNumber = data.suratJalanNumber,
            documentSubtitle = data.totalMuatanText,
            headerIcon = Icons.Outlined.LocalShipping,
            messageText = waMessage,
            initialPhone = draft.recipientPhone.takeIf(String::isNotBlank),
            sourceHelperText = helperText,
            isTablet = isWaTablet,
            onOpened = { displayPhone -> notifCenter?.show(whatsAppOpenedNotif(displayPhone)) },
            onDismiss = { showWhatsAppSheet = false },
            colors = colors,
        )
    }
}

@Composable
private fun SuratJalanTabs(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    colors: DagaraColorTokens,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("surat-jalan-tabs"),
    ) {
        SuratJalanTabItem(
            label = "Formulir",
            selected = activeTab == TAB_FORM,
            onClick = { onSelectTab(TAB_FORM) },
            colors = colors,
            modifier = Modifier.weight(1f).testTag("surat-jalan-tab-form"),
        )
        SuratJalanTabItem(
            label = "Pratinjau",
            selected = activeTab == TAB_PREVIEW,
            onClick = { onSelectTab(TAB_PREVIEW) },
            colors = colors,
            modifier = Modifier.weight(1f).testTag("surat-jalan-tab-preview"),
        )
    }
}

@Composable
private fun SuratJalanTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = keuanganTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.teks else colors.teksKedua,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.hijau),
            )
        }
    }
}

@Composable
private fun SuratJalanBlockedBanner(
    reason: String,
    colors: DagaraColorTokens,
) {
    Surface(
        color = colors.latarMerah,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.merah.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth().testTag("surat-jalan-blocked-banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = colors.merah,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = reason,
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SuratJalanFormContent(
    draft: SuratJalanDraft,
    fleetOptions: List<String>,
    instructionPresets: List<String>,
    addressFocusRequester: FocusRequester,
    onDraftChange: (SuratJalanDraft) -> Unit,
    colors: DagaraColorTokens,
    addressError: String? = null,
) {
    val isSelfPickup = draft.isSelfPickup

    Column(
        modifier = Modifier.fillMaxWidth().testTag("surat-jalan-form"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Kartu 1: Penerima
        FormSectionCard(title = "Penerima", colors = colors) {
            SjTextField(
                label = "Nama penerima",
                value = draft.recipientName,
                placeholder = "Nama pelanggan atau penerima",
                onValueChange = { onDraftChange(draft.copy(recipientName = it)) },
                colors = colors,
                testTag = "sj-field-recipient",
            )
            SjTextField(
                label = "Nomor HP",
                value = draft.recipientPhone,
                placeholder = "0812-3456-7890",
                keyboardType = KeyboardType.Phone,
                onValueChange = { onDraftChange(draft.copy(recipientPhone = it)) },
                colors = colors,
                testTag = "sj-field-phone",
            )
            if (!isSelfPickup) {
                SjTextArea(
                    label = "Alamat kirim",
                    value = draft.address,
                    placeholder = "Jalan, nomor, patokan proyek",
                    onValueChange = { onDraftChange(draft.copy(address = it)) },
                    colors = colors,
                    modifier = Modifier.focusRequester(addressFocusRequester),
                    testTag = "sj-field-address",
                    errorText = addressError,
                )
            }
        }

        // Kartu 2: Armada
        FormSectionCard(title = "Armada", colors = colors) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cara kirim",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                )
                Surface(
                    color = colors.permukaan,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.garisKolom),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        fleetOptions.forEachIndexed { idx, option ->
                            val isSelected = draft.selectedFleet.equals(option, ignoreCase = true)
                            val isOptionSelfPickup = option.equals(
                                DocumentBusinessProfile.SELF_PICKUP_LABEL,
                                ignoreCase = true,
                            )
                            val safeTag = option.lowercase().replace(Regex("[^a-z0-9]+"), "-")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable(role = Role.RadioButton) {
                                        onDraftChange(draft.copy(selectedFleet = option))
                                    }
                                    .semantics { selected = isSelected }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("sj-fleet-$safeTag"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (isSelected) 6.dp else 1.5.dp,
                                            color = if (isSelected) colors.tombolHijau else colors.garisKolom,
                                            shape = CircleShape,
                                        ),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option,
                                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                                    )
                                    if (isOptionSelfPickup) {
                                        Text(
                                            text = SURAT_JALAN_SELF_PICKUP_SUBTITLE,
                                            style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Normal, colors.teksKedua),
                                        )
                                    }
                                }
                            }
                            if (idx < fleetOptions.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            }
                        }
                    }
                }
            }

            if (!isSelfPickup) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SjTextField(
                        label = "Nama sopir",
                        value = draft.driverName,
                        placeholder = "Nama sopir",
                        capitalization = KeyboardCapitalization.Words,
                        onValueChange = { onDraftChange(draft.copy(driverName = it)) },
                        colors = colors,
                        modifier = Modifier.weight(1f),
                        testTag = "sj-field-driver",
                    )
                    SjTextField(
                        label = "Nomor polisi",
                        value = draft.vehiclePlate,
                        placeholder = "B 1234 XX",
                        capitalization = KeyboardCapitalization.Characters,
                        onValueChange = { next ->
                            onDraftChange(draft.copy(vehiclePlate = next.uppercase()))
                        },
                        colors = colors,
                        modifier = Modifier.weight(1f),
                        testTag = "sj-field-plate",
                    )
                }
            }
        }

        // Kartu 3: Pengiriman
        FormSectionCard(title = "Pengiriman", colors = colors) {
            if (!isSelfPickup) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Ongkos kirim",
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                    )
                    SjCurrencyInput(
                        rawDigits = draft.deliveryFeeInput,
                        onDigitsChange = { digits ->
                            onDraftChange(draft.copy(deliveryFeeInput = digits))
                        },
                        colors = colors,
                        testTag = "sj-field-fee",
                    )
                    Text(
                        text = SURAT_JALAN_FEE_HELPER,
                        style = keuanganTextStyle(12.sp, 17.sp, FontWeight.Normal, colors.teksKedua),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SjTextArea(
                    label = if (isSelfPickup) "Catatan" else "Instruksi untuk sopir",
                    value = draft.instructions,
                    placeholder = if (isSelfPickup) {
                        "Contoh: diambil oleh kurir pelanggan"
                    } else {
                        "Contoh: barang diturunkan di depan gerbang"
                    },
                    onValueChange = { onDraftChange(draft.copy(instructions = it)) },
                    colors = colors,
                    testTag = "sj-field-instructions",
                )
                if (!isSelfPickup && instructionPresets.isNotEmpty()) {
                    InstructionPresetsFlow(
                        presets = instructionPresets,
                        currentText = draft.instructions,
                        onSelectPreset = { preset ->
                            onDraftChange(
                                draft.copy(
                                    instructions = appendInstructionLineIfAbsent(draft.instructions, preset),
                                ),
                            )
                        },
                        colors = colors,
                    )
                }
            }
        }
    }
}

@Composable
private fun InstructionPresetsFlow(
    presets: List<String>,
    currentText: String,
    onSelectPreset: (String) -> Unit,
    colors: DagaraColorTokens,
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag("sj-instruction-presets"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        presets.forEachIndexed { idx, preset ->
            val alreadyAdded = hasInstructionPreset(currentText, preset)
            Surface(
                color = if (alreadyAdded) colors.disentuh else colors.permukaan,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (alreadyAdded) colors.garis else colors.garisKolom),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !alreadyAdded, role = Role.Button) {
                        onSelectPreset(preset)
                    }
                    .testTag("sj-preset-$idx"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (alreadyAdded) Icons.Outlined.Check else Icons.Outlined.Add,
                        contentDescription = null,
                        tint = if (alreadyAdded) colors.teksContoh else colors.teks,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = preset,
                        style = keuanganTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (alreadyAdded) colors.teksContoh else colors.teks,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun FormSectionCard(
    title: String,
    colors: DagaraColorTokens,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
            modifier = Modifier.semantics { heading() },
        )
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SjTextField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    testTag: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.disentuh)
                .border(
                    width = if (focused) 1.5.dp else 1.dp,
                    color = if (focused) colors.tautan else colors.garisKolom,
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Normal, colors.teksContoh),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    capitalization = capitalization,
                ),
                cursorBrush = SolidColor(colors.fokus),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
                    .let { if (testTag != null) it.testTag(testTag) else it },
            )
        }
    }
}

@Composable
private fun SjTextArea(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    errorText: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.disentuh)
                .border(
                    width = if (focused) 1.5.dp else 1.dp,
                    color = when {
                        errorText != null -> colors.merah
                        focused -> colors.tautan
                        else -> colors.garisKolom
                    },
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Normal, colors.teksContoh),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                minLines = 3,
                textStyle = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                cursorBrush = SolidColor(colors.fokus),
                modifier = modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
                    .let { if (testTag != null) it.testTag(testTag) else it },
            )
        }
        errorText?.let { Text(it, style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah)) }
    }
}

@Composable
private fun SjCurrencyInput(
    rawDigits: String,
    onDigitsChange: (String) -> Unit,
    colors: DagaraColorTokens,
    testTag: String,
) {
    var focused by remember { mutableStateOf(false) }
    val formatted = remember(rawDigits) { formatFeeDigitsForDisplay(rawDigits) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.disentuh)
            .border(
                width = if (focused) 1.5.dp else 1.dp,
                color = if (focused) colors.tautan else colors.garisKolom,
                shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Rp",
            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (formatted.isEmpty()) {
                Text(
                    text = "0",
                    style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teksContoh),
                )
            }
            BasicTextField(
                value = formatted,
                onValueChange = { next ->
                    onDigitsChange(typeRupiah(formatted, next).text)
                },
                singleLine = true,
                textStyle = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                cursorBrush = SolidColor(colors.fokus),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
                    .testTag(testTag),
            )
        }
    }
}

/**
 * Pratinjau kartu dokumen Surat Jalan sesuai SPESIFIKASI.md poin 20.
 * Kertas tetap putih bersih dengan tinta hitam di mode terang maupun gelap agar jelas dicetak.
 */
@Composable
internal fun SuratJalanPreviewCard(
    data: SuratJalanData,
    onToggleItemCheck: (Int) -> Unit,
    colors: DagaraColorTokens,
) {
    val ink = Color(0xFF111111)
    val muted = Color(0xFF666666)
    val rule = Color(0xFFE2E6E4)

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (colors.isDark) colors.garisHeader else rule),
        modifier = Modifier.fillMaxWidth().testTag("surat-jalan-preview-doc"),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Kepala tengah
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "SURAT JALAN",
                    style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Bold, muted),
                    letterSpacing = 0.8.sp,
                )
                if (data.storeName.isNotBlank()) {
                    Text(
                        text = data.storeName,
                        style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, ink),
                        textAlign = TextAlign.Center,
                    )
                }
                data.branchLabel?.let { branch ->
                    Text(
                        text = branch,
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, muted),
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = data.suratJalanNumber,
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, muted),
                    textAlign = TextAlign.Center,
                )
            }

            HorizontalDivider(thickness = 1.dp, color = rule)

            // Meta terbit & no. faktur
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewKeyValueRow("Tanggal terbit", data.issuedAtText, ink, muted, false)
                PreviewKeyValueRow("No. faktur", data.invoiceNumber, ink, muted, false)
            }

            HorizontalDivider(thickness = 1.dp, color = rule)

            // Tujuan pengiriman
            PreviewSectionTitle("Tujuan pengiriman", ink)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewKeyValueRow("Penerima", data.displayRecipientName, ink, muted, data.isRecipientEmpty)
                PreviewKeyValueRow("Nomor HP", data.displayRecipientPhone, ink, muted, data.isRecipientPhoneEmpty)
                if (!data.isSelfPickup) {
                    PreviewKeyValueRow("Alamat kirim", data.displayAddress, ink, muted, data.isAddressEmpty)
                }
            }

            // Armada
            PreviewSectionTitle("Armada", ink)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewKeyValueRow("Cara kirim", data.fleetLabel, ink, muted, false)
                if (!data.isSelfPickup) {
                    PreviewKeyValueRow("Sopir", data.displayDriverName, ink, muted, data.isDriverEmpty)
                    PreviewKeyValueRow("Nomor polisi", data.displayVehiclePlate, ink, muted, data.isVehiclePlateEmpty)
                    data.deliveryFeeText?.let { fee ->
                        PreviewKeyValueRow("Ongkos kirim", fee, ink, muted, false)
                    }
                }
            }

            // Instruksi / catatan bila ada
            data.instructions?.let { ins ->
                PreviewSectionTitle(if (data.isSelfPickup) "Catatan" else "Instruksi untuk sopir", ink)
                Text(
                    text = ins,
                    style = keuanganTextStyle(13.sp, 19.sp, FontWeight.Normal, ink),
                )
            }

            HorizontalDivider(thickness = 1.dp, color = rule)

            // Rincian barang dengan centang saat dimuat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PreviewSectionTitle("Rincian barang", ink)
                Text(
                    text = formatCheckedLoadingLabel(data.checkedItemIndices.size, data.items.size),
                    style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Medium, muted),
                    modifier = Modifier.testTag("sj-loading-progress"),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                data.items.forEachIndexed { idx, item ->
                    val isChecked = idx in data.checkedItemIndices
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Checkbox,
                            ) { onToggleItemCheck(idx) }
                            .semantics { toggleableState = ToggleableState(isChecked) }
                            .padding(vertical = 10.dp)
                            .testTag("sj-item-check-$idx"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (isChecked) ink else Color.White)
                                .border(1.5.dp, if (isChecked) ink else Color(0xFFBDC4C0), RoundedCornerShape(5.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isChecked) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, ink),
                            )
                            item.note?.let { note ->
                                Text(
                                    text = "Cat: $note",
                                    style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Normal, muted).copy(
                                        fontStyle = FontStyle.Italic,
                                    ),
                                )
                            }
                        }
                        Text(
                            text = "${item.qtyText} ${item.unitText}",
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Bold, ink),
                            textAlign = TextAlign.End,
                        )
                    }
                    if (idx < data.items.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = rule)
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = ink)

            // Total muatan (tanpa menjumlahkan satuan yang berbeda)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = "Total muatan",
                    style = keuanganTextStyle(13.sp, 19.sp, FontWeight.Bold, ink),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = data.totalMuatanText,
                    style = keuanganTextStyle(13.sp, 19.sp, FontWeight.Bold, ink),
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f).testTag("sj-total-muatan"),
                )
            }

            HorizontalDivider(thickness = 1.dp, color = ink)

            // 3 kolom tanda tangan: Kasir, Sopir, Penerima
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SignatureSlot("Kasir", data.cashierName, ink, muted, rule, Modifier.weight(1f))
                SignatureSlot("Sopir", data.driverSignatureName, ink, muted, rule, Modifier.weight(1f))
                SignatureSlot("Penerima", data.recipientSignatureName, ink, muted, rule, Modifier.weight(1f))
            }

            Text(
                text = SURAT_JALAN_FOOTER_NOTE,
                style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Normal, muted).copy(
                    fontStyle = FontStyle.Italic,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun PreviewSectionTitle(title: String, color: Color) {
    Text(
        text = title,
        style = keuanganTextStyle(12.sp, 16.sp, FontWeight.Bold, color),
    )
}

@Composable
private fun PreviewKeyValueRow(
    label: String,
    value: String,
    ink: Color,
    muted: Color,
    isValueMuted: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Normal, muted),
            modifier = Modifier.width(104.dp),
        )
        Text(
            text = value,
            style = keuanganTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (isValueMuted) FontWeight.Normal else FontWeight.SemiBold,
                color = if (isValueMuted) muted else ink,
            ).copy(fontStyle = if (isValueMuted) FontStyle.Italic else FontStyle.Normal),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SignatureSlot(
    title: String,
    name: String,
    ink: Color,
    muted: Color,
    rule: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = keuanganTextStyle(12.sp, 16.sp, FontWeight.SemiBold, muted),
        )
        Spacer(Modifier.height(34.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .height(1.dp)
                .background(rule),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = name,
            style = keuanganTextStyle(11.sp, 15.sp, FontWeight.Medium, ink),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SuratJalanBottomBar(
    isBlocked: Boolean,
    isPrintingThermal: Boolean,
    gutter: androidx.compose.ui.unit.Dp,
    onPrintPdf: () -> Unit,
    onPrintThermal: () -> Unit,
    onWhatsApp: () -> Unit,
    colors: DagaraColorTokens,
) {
    Surface(
        color = colors.permukaan,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = gutter, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onPrintPdf,
                        enabled = !isBlocked,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.tombolHijau,
                            contentColor = colors.teksTombolHijau,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("sj-action-pdf"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Cetak PDF",
                            style = keuanganTextStyle(
                                15.sp,
                                20.sp,
                                FontWeight.SemiBold,
                                if (isBlocked) colors.teksContoh else colors.teksTombolHijau,
                            ),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onPrintThermal,
                            enabled = !isBlocked && !isPrintingThermal,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.garisHeader),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sj-action-thermal"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Print,
                                contentDescription = null,
                                tint = if (isBlocked || isPrintingThermal) colors.teksContoh else colors.teks,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isPrintingThermal) "Mencetak..." else "Cetak thermal",
                                style = keuanganTextStyle(
                                    14.sp,
                                    20.sp,
                                    FontWeight.SemiBold,
                                    if (isBlocked || isPrintingThermal) colors.teksContoh else colors.teks,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onWhatsApp,
                            enabled = !isBlocked,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.garisHeader),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sj-action-wa"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Chat,
                                contentDescription = null,
                                tint = if (isBlocked) colors.teksContoh else colors.teks,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "WhatsApp",
                                style = keuanganTextStyle(
                                    14.sp,
                                    20.sp,
                                    FontWeight.SemiBold,
                                    if (isBlocked) colors.teksContoh else colors.teks,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
