package id.dagara.app.ui.produk.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.components.AppConfirmDialog
import id.dagara.app.ui.components.AppConfirmationSpec
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import id.dagara.app.ui.kategorisatuan.components.KategoriSatuanFormSheet
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.harga.EditHargaContent
import id.dagara.app.ui.produk.harga.FieldIssue
import id.dagara.app.ui.produk.harga.PriceForm
import id.dagara.app.ui.produk.harga.previewPrices
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukBackHeader
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.produk.shared.guardedBy
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors

internal data class ProdukFormActions(
    val onBack: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onEdit: ((ProdukForm) -> ProdukForm) -> Unit = {},
    val onSave: () -> Unit = {},
    val onAnswerCostQuestion: (saveAnyway: Boolean) -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onContinueRemaining: () -> Unit = {},
    val onSkipRemaining: () -> Unit = {},
    val onReloadLatest: () -> Unit = {},
    val onEditPrice: () -> Unit = {},
    val onAdjustStock: (productId: String) -> Unit = {},
    val onOpenProduct: (productId: String) -> Unit = {},
    val onGallery: () -> Unit = {},
    val onCamera: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onPick: (PickerKind) -> Unit = {},
    val onClosePicker: () -> Unit = {},
    val onAddOption: (PickerKind) -> Unit = {},
    val onReloadOptions: (KategoriSatuanTab) -> Unit = {},
    val onAddName: (String) -> Unit = {},
    val onAddSymbol: (String) -> Unit = {},
    val onSubmitAdd: () -> Unit = {},
    val onCloseAdd: () -> Unit = {},
)

/** Tambah dan Edit produk; bedanya hanya `state.isNew`. */
@Composable
internal fun ProdukFormScreen(
    state: ProdukFormUiState,
    options: ProdukFormOptionsState,
    actions: ProdukFormActions,
    tax: PricingSettings,
    modifier: Modifier = Modifier,
    sidebar: ProdukSidebarModel? = null,
    scrollState: ScrollState = rememberScrollState(),
    asksOpeningStock: Boolean = true,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val isScrolled by remember(scrollState) { derivedStateOf { scrollState.value > 8 } }
    var pendingLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    var isPhotoSheetOpen by rememberSaveable { mutableStateOf(false) }
    val title = if (state.isNew) "Tambah produk" else "Edit produk"
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    // Semua jalan keluar, termasuk menu samping tablet, melewati pemeriksaan yang sama.
    val leave: (() -> Unit) -> Unit = { action ->
        when {
            state.phase == FormPhase.SAVING -> Unit
            state.asksBeforeLeaving -> pendingLeave = action
            else -> action()
        }
    }
    BackHandler { leave(actions.onBack) }
    LaunchedEffect(state.notice) { if (state.notice != null) scrollState.animateScrollTo(0) }

    ProdukPageShell(
        sidebar = sidebar?.guardedBy(leave),
        colors = colors,
        modifier = modifier.testTag("produk-form-screen"),
    ) { isTablet ->
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            ProdukBackHeader(title, isTablet, isScrolled, colors) { leave(actions.onBack) }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState).testTag("produk-form-isi"),
                contentAlignment = Alignment.TopCenter,
            ) {
                val gutter = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP
                Box(
                    modifier = Modifier
                        .widthIn(max = ProdukDimens.lebarIsiMaks + ProdukDimens.tepiTablet * 2)
                        .fillMaxWidth()
                        .padding(
                            start = gutter,
                            end = gutter,
                            top = if (isTablet) 24.dp else 16.dp,
                            bottom = if (isTablet) 48.dp else 32.dp,
                        ),
                ) {
                    when {
                        state.form != null -> {
                            val content = ProdukFormContent(
                                state = state,
                                form = state.form,
                                actions = actions,
                                isTablet = isTablet,
                                isStacked = !isTablet && LocalDensity.current.fontScale > 1.15f,
                                reduceMotion = reduceMotion,
                                colors = colors,
                                asksOpeningStock = asksOpeningStock,
                            )
                            FormBody(content, tax) { isPhotoSheetOpen = true }
                        }
                        state.loadError != null -> EmptyStateBlock(
                            icon = ProdukIcons.PriceTag,
                            title = "Produk belum bisa dimuat",
                            message = state.loadError,
                            actionLabel = "Coba lagi",
                            onAction = actions.onRetryLoad,
                            colors = colors,
                            actionTestTag = "produk-form-coba-lagi",
                        )
                        else -> Box(modifier = Modifier.testTag("produk-form-kerangka")) {
                            SkeletonCard(count = 6, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                        }
                    }
                }
            }
            if (state.form != null) SaveBar(state, state.form, tax, isTablet, colors, actions)
        }
        FormSheets(state, options, actions, isTablet, colors, isPhotoSheetOpen) { isPhotoSheetOpen = false }
    }

    pendingLeave?.let { action ->
        AppConfirmDialog(
            spec = AppConfirmationSpec(
                title = if (state.isNew) "Buang isian produk?" else "Buang perubahan produk?",
                target = state.form?.name?.trim()?.ifEmpty { null } ?: title,
                consequence = "Isian yang belum disimpan akan hilang.",
                confirmLabel = "Buang",
            ),
            onDismiss = { pendingLeave = null },
            onConfirm = {
                pendingLeave = null
                action()
            },
        )
    }
    if (state.asksAboutCost) {
        AppConfirmDialog(
            spec = AppConfirmationSpec(
                title = "Simpan tanpa harga beli?",
                target = state.form?.name?.trim()?.ifEmpty { null } ?: title,
                consequence = "Laba dan margin produk ini belum bisa dihitung sampai harga belinya diisi. " +
                    "Harga beli bisa diisi nanti lewat Edit harga atau Barang masuk.",
                confirmLabel = "Tetap simpan",
            ),
            onDismiss = { actions.onAnswerCostQuestion(false) },
            onConfirm = { actions.onAnswerCostQuestion(true) },
            destructive = false,
        )
    }
}

@Composable
private fun FormBody(content: ProdukFormContent, tax: PricingSettings, onPhoto: () -> Unit) = with(content) {
    val prices = pricesOf(content, tax)
    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 32.dp else 28.dp)) {
        state.notice?.let { notice ->
            ProdukNoticeCard(
                title = notice.title,
                message = notice.message,
                isWarning = notice.isWarning,
                colors = colors,
                testTag = "produk-form-pemberitahuan",
                actionLabel = notice.action?.label,
                onAction = {
                    when (notice.action) {
                        NoticeAction.RELOAD -> actions.onReloadLatest()
                        NoticeAction.EDIT_PRICE -> actions.onEditPrice()
                        NoticeAction.ADJUST_STOCK -> state.savedProductId?.let(actions.onAdjustStock)
                        null -> Unit
                    }
                },
            )
        }
        PhotoSection(content, onPhoto)
        IdentitySection(content)
        UnitSection(content)
        PriceSection(content, prices)
        StockSection(content)
        if (!state.isNew) ActiveSection(content)
    }
}

/** Kartu harga memakai isian dan pemeriksaan yang sama dengan Edit harga. */
private fun pricesOf(content: ProdukFormContent, tax: PricingSettings): EditHargaContent = with(content) {
    val retailError = errorOf(FormField.RETAIL)
    val check = if (retailError != null) state.check.price.copy(retail = FieldIssue(retailError)) else state.check.price
    EditHargaContent(
        base = form.priceBase(state.base),
        form = form.price,
        check = check,
        preview = previewPrices(form.price, check, tax),
        serverIssue = state.issues.price,
        costNote = errorOf(FormField.COST) ?: state.costNote,
        enabled = enabled,
        isTablet = isTablet,
        isStacked = isStacked,
        colors = colors,
        tag = "produk-form",
        contractorError = errorOf(FormField.CONTRACTOR),
        onEdit = { change: (PriceForm) -> PriceForm -> edit { it.copy(price = change(it.price)) } },
    )
}

@Composable
private fun FormSheets(
    state: ProdukFormUiState,
    options: ProdukFormOptionsState,
    actions: ProdukFormActions,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    isPhotoSheetOpen: Boolean,
    onClosePhotoSheet: () -> Unit,
) {
    val form = state.form ?: return
    if (!state.isEditable) return
    if (isPhotoSheetOpen) {
        PhotoSheet(
            hasPhoto = form.photo.newPath != null || state.base?.photoUrl != null && !form.photo.removeOld,
            isTablet = isTablet,
            colors = colors,
            onGallery = actions.onGallery,
            onCamera = actions.onCamera,
            onRemove = actions.onRemovePhoto,
            onDismiss = onClosePhotoSheet,
        )
    }
    options.picker?.let { kind ->
        OptionPickerSheet(
            kind = kind,
            options = options.listOf(kind.tab),
            selectedId = when (kind) {
                PickerKind.CATEGORY -> form.category?.id
                PickerKind.UNIT -> form.unit?.id
                PickerKind.SECOND_UNIT -> form.secondUnit?.id
            },
            hiddenId = form.unit?.id.takeIf { kind == PickerKind.SECOND_UNIT },
            isTablet = isTablet,
            colors = colors,
            onSelect = { option ->
                actions.onEdit { it.with(kind, option) }
                actions.onClosePicker()
            },
            onAdd = { actions.onAddOption(kind) },
            onRetry = { actions.onReloadOptions(kind.tab) },
            onDismiss = actions.onClosePicker,
        )
    }
    options.addForm?.let { adding ->
        KategoriSatuanFormSheet(
            form = adding,
            isTablet = isTablet,
            colors = colors,
            focusDeleteOnOpen = false,
            onNameChange = actions.onAddName,
            onSymbolChange = actions.onAddSymbol,
            onSubmit = actions.onSubmitAdd,
            onDismiss = actions.onCloseAdd,
            onRequestDelete = {},
        )
    }
}

internal fun ProdukForm.with(kind: PickerKind, option: FormOption): ProdukForm = when (kind) {
    PickerKind.CATEGORY -> copy(category = option)
    PickerKind.UNIT -> copy(unit = option)
    PickerKind.SECOND_UNIT -> copy(secondUnit = option)
}

@Composable
private fun SaveBar(
    state: ProdukFormUiState,
    form: ProdukForm,
    tax: PricingSettings,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: ProdukFormActions,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.permukaan)
            .syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(
                    start = if (isTablet) 32.dp else 16.dp,
                    end = if (isTablet) 32.dp else 16.dp,
                    top = if (isTablet) 14.dp else 12.dp,
                    bottom = if (isTablet) 20.dp else 12.dp,
                )
                .widthIn(max = ProdukDimens.lebarIsiMaks),
        ) {
            val hint = saveHint(state)
            if (form.price.retailValue != null) {
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (!state.isNew && !state.hasChanges) "Belum ada perubahan" else "Harga di kasir",
                        style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                        modifier = Modifier.weight(1f).padding(start = 2.dp, end = 12.dp),
                    )
                    Text(
                        text = formatRupiahFull(previewPrices(form.price, state.check.price, tax).retail.effectivePrice),
                        style = produkTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                        modifier = Modifier.testTag("produk-form-harga-kasir"),
                    )
                }
            }
            if (hint != null) {
                Text(
                    text = hint.message,
                    style = produkTextStyle(
                        13.sp, 18.sp, FontWeight.Medium, if (hint.isMissing) colors.teksKedua else colors.merah,
                    ),
                    modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp).testTag("produk-form-petunjuk"),
                )
            }
            SaveButton(state, colors, actions)
            val mayLeaveRest = state.isNew && state.savedProductId != null && state.remaining.isNotEmpty() &&
                (state.phase == FormPhase.PARTIAL || state.phase == FormPhase.UNCONFIRMED)
            if (mayLeaveRest) {
                TextButton(
                    onClick = actions.onSkipRemaining,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).testTag("produk-form-lewati"),
                ) {
                    Text("Lewati sisanya", style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks))
                }
            }
        }
    }
}

@Composable
private fun SaveButton(state: ProdukFormUiState, colors: DagaraColorTokens, actions: ProdukFormActions) {
    val phase = state.phase
    PrimarySheetButton(
        label = when (phase) {
            FormPhase.EDITING -> if (state.isNew) "Simpan produk" else "Simpan perubahan"
            FormPhase.SAVING -> "Menyimpan…"
            FormPhase.UNCONFIRMED -> "Periksa lagi"
            FormPhase.CHECKING -> "Memeriksa…"
            FormPhase.PARTIAL -> if (state.remaining.isEmpty()) "Selesai" else "Lanjutkan"
        },
        enabled = when (phase) {
            FormPhase.EDITING -> state.canSave
            FormPhase.SAVING, FormPhase.CHECKING -> false
            FormPhase.UNCONFIRMED, FormPhase.PARTIAL -> true
        },
        colors = colors,
        onClick = when (phase) {
            FormPhase.UNCONFIRMED -> actions.onCheckAgain
            FormPhase.PARTIAL -> actions.onContinueRemaining
            else -> actions.onSave
        },
        testTag = "produk-form-simpan",
        icon = KeuanganIcons.Check.takeIf { phase == FormPhase.EDITING || phase == FormPhase.SAVING },
        height = 52.dp,
        cornerRadius = 12.dp,
        isPageAction = true,
    )
}

/** Sebab tombol Simpan mati, supaya pengguna tidak menebak. */
private fun saveHint(state: ProdukFormUiState): FieldIssue? {
    val check = state.check
    val blocker = check.firstBlocker
    return when {
        !state.isEditable -> null
        !state.isOnline -> FieldIssue("Menyimpan butuh internet. Isian tetap ada.", isMissing = true)
        state.needsReload -> FieldIssue("Muat data terbaru dulu, lalu simpan.", isMissing = true)
        state.isPreparingPhoto -> FieldIssue("Menyiapkan foto…", isMissing = true)
        !state.issues.isEmpty -> FieldIssue("Betulkan kolom yang ditandai merah.")
        !state.hasChanges || blocker == null -> null
        else -> FieldIssue(blocker, isMissing = !check.hasTierClash && !check.price.hasErrors)
    }
}

@Preview(name = "Tambah produk - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun TambahProdukPhonePreview() {
    ProdukFormScreen(
        ProdukFormUiState(isNew = true, form = ProdukForm()),
        ProdukFormOptionsState(),
        ProdukFormActions(),
        PricingSettings(),
        colors = LightDagaraColors,
    )
}

@Preview(name = "Edit produk - tablet gelap", widthDp = 1180, heightDp = 820)
@Composable
internal fun EditProdukTabletPreview() {
    ProdukFormScreen(
        state = sampleEditProdukState(),
        options = ProdukFormOptionsState(),
        actions = ProdukFormActions(),
        tax = PricingSettings(),
        sidebar = ProdukSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
        colors = DarkDagaraColors,
    )
}
