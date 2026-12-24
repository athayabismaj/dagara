package id.dagara.app.ui.produk.sesuaikan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.AppConfirmDialog
import id.dagara.app.ui.components.AppConfirmationSpec
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.harga.FieldIssue
import id.dagara.app.ui.produk.mutasi.signedQtyUnit
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.OnScreenResumed
import id.dagara.app.ui.produk.shared.ProdukBackHeader
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.shared.ProdukSearchState
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.produk.shared.ProdukToast
import id.dagara.app.ui.produk.shared.guardedBy
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.barangmasuk.isEnter

internal data class SesuaikanStokActions(
    val onBack: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onSelectOutlet: (String) -> Unit = {},
    val onEdit: ((AdjustForm) -> AdjustForm) -> Unit = {},
    /** [formBefore] = isian sebelum huruf pindaiannya masuk ke kolom yang sedang aktif. */
    val onScan: (code: String, formBefore: AdjustForm?) -> Unit = { _, _ -> },
    val onAnswerSwitch: (discard: Boolean) -> Unit = {},
    val onAnswerChange: (includesChange: Boolean) -> Unit = {},
    val onSyncFirst: () -> Unit = {},
    val onSave: (continuesNext: Boolean) -> Unit = {},
    val onAnswerUnsent: (saveAnyway: Boolean) -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onResend: () -> Unit = {},
    val onEditAgain: () -> Unit = {},
    val onCountAnother: () -> Unit = {},
    val onCheckOther: (String) -> Unit = {},
    val onOpenOther: (String) -> Unit = {},
    val onDismissOther: (String) -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val picker: StockPickerActions = StockPickerActions(),
)

/** Sesuaikan stok: produk, jenis, jumlah dengan hasilnya, lalu alasan. */
@Composable
internal fun SesuaikanStokScreen(
    state: SesuaikanStokUiState,
    picker: StockPickerState,
    actions: SesuaikanStokActions,
    modifier: Modifier = Modifier,
    sidebar: ProdukSidebarModel? = null,
    scrollState: ScrollState = rememberScrollState(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val isScrolled by remember(scrollState) { derivedStateOf { scrollState.value > 8 } }
    var pendingLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val rootFocus = remember { FocusRequester() }
    val keys = rememberScanKeys(state.form, actions.onScan)
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    // Semua jalan keluar, termasuk menu samping tablet, melewati pemeriksaan yang sama.
    val leave: (() -> Unit) -> Unit = { action ->
        when {
            state.isBusy || state.isSyncing -> Unit
            state.hasUnsavedInput -> pendingLeave = action
            else -> action()
        }
    }
    BackHandler { leave(actions.onBack) }
    // Barang lain terbuka atau ada pemberitahuan baru: mulai dari atas.
    LaunchedEffect(state.notice, state.change, state.target) { scrollState.animateScrollTo(0) }

    // Akar layar memegang fokus supaya alat pemindai terbaca selama tidak ada kolom yang diketik.
    val focusRoot: () -> Unit = { runCatching { rootFocus.requestFocus() } }
    OnScreenResumed { if (!keys.scanner.isFieldFocused || state.stock == null) focusRoot() }
    LaunchedEffect(state.stock == null) { if (state.stock == null) focusRoot() }

    ProdukPageShell(
        sidebar = sidebar?.guardedBy(leave),
        colors = colors,
        modifier = modifier
            .onPreviewKeyEvent { keys.onKeyEvent(it, focusRoot) }
            .onFocusChanged { keys.scanner.onFieldFocusChanged(!it.isFocused) }
            .focusRequester(rootFocus)
            .focusTarget()
            .testTag("sesuaikan-screen"),
    ) { isTablet ->
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            ProdukBackHeader("Sesuaikan stok", isTablet, isScrolled, colors) { leave(actions.onBack) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) { detectTapGestures { focusRoot() } }
                    .verticalScroll(scrollState)
                    .testTag("sesuaikan-isi"),
                contentAlignment = Alignment.TopCenter,
            ) {
                val gutter = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP
                Column(
                    modifier = Modifier
                        .widthIn(max = ProdukDimens.lebarIsiMaks + ProdukDimens.tepiTablet * 2)
                        .fillMaxWidth()
                        .padding(
                            start = gutter,
                            end = gutter,
                            top = if (isTablet) 24.dp else 16.dp,
                            bottom = if (isTablet) 48.dp else 32.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (isTablet) 32.dp else 28.dp),
                ) {
                    OtherAdjustmentsNotice(
                        others = state.others,
                        isOnline = state.isOnline,
                        colors = colors,
                        testTag = "sesuaikan-lain",
                        onOpen = actions.onOpenOther,
                        onDismiss = actions.onDismissOther,
                        onCheck = actions.onCheckOther,
                    )
                    PageBody(state, actions, isTablet, reduceMotion, colors) { keys.isInNotes = it }
                }
            }
            if (state.stock != null) SaveBar(state, state.stock, isTablet, colors, actions)
        }
        if (picker.isOpen) StockPickerSheet(picker, state.stock?.productId, actions.picker, isTablet, colors)
        ProdukToast(
            toast = state.message?.let { ProfileToastState(it.hashCode().toLong(), it) },
            isTablet = isTablet,
            reduceMotion = reduceMotion,
            colors = colors,
            testTag = "sesuaikan-pesan",
            onConsume = actions.onMessageShown,
        )
    }

    pendingLeave?.let { action ->
        DiscardDialog(state, "Isian yang belum disimpan akan hilang.", onDismiss = { pendingLeave = null }) {
            pendingLeave = null
            action()
        }
    }
    if (state.pendingTarget != null) {
        DiscardDialog(
            state,
            "Kamu membuka barang lain. Isian barang ini belum disimpan dan akan hilang.",
            onDismiss = { actions.onAnswerSwitch(false) },
        ) { actions.onAnswerSwitch(true) }
    }
    if (state.asksUnsent && state.stock != null && state.result != null) {
        AppConfirmDialog(
            spec = AppConfirmationSpec(
                title = "Simpan tanpa sinkron?",
                target = state.stock.name,
                consequence = unsentConsequence(state.stock, state.result!!, state.unsent),
                confirmLabel = "Tetap simpan",
            ),
            onDismiss = { actions.onAnswerUnsent(false) },
            onConfirm = { actions.onAnswerUnsent(true) },
        )
    }
}

@Composable
private fun DiscardDialog(state: SesuaikanStokUiState, consequence: String, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    AppConfirmDialog(
        spec = AppConfirmationSpec(
            title = "Buang isian penyesuaian?",
            target = state.stock?.name ?: "Sesuaikan stok",
            consequence = consequence,
            confirmLabel = "Buang",
        ),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )

/** Ketikan alat pemindai membuka barang; Enter tidak pernah menyimpan atau menekan tombol. */
private class ScanKeys(private val form: () -> AdjustForm, private val onScan: (String, AdjustForm?) -> Unit) {
    val scanner = ProdukSearchState().apply { onSubmit = { code -> if (code.isNotBlank()) onScan(code, null) } }
    private val fieldScan = FieldScanDetector()

    /** Di catatan, Enter dari papan ketik tetap membuat baris baru. */
    var isInNotes = false

    fun onKeyEvent(event: KeyEvent, releaseField: () -> Unit): Boolean {
        if (!scanner.isFieldFocused) return scanner.onRootKeyEvent(event) || event.isEnter
        val at = event.nativeKeyEvent.eventTime
        if (event.isEnter) {
            if (event.type == KeyEventType.KeyDown) {
                val scan = fieldScan.onEnter(at)
                if (scan == null && isInNotes) return false
                releaseField()
                if (scan != null) onScan(scan.code, scan.formBefore)
            }
            return !isInNotes
        }
        val codePoint = event.utf16CodePoint
        if (event.type == KeyEventType.KeyDown && codePoint != 0 && !Character.isISOControl(codePoint)) {
            fieldScan.onCharacter(codePoint, at, form())
        }
        return false
    }
}

@Composable
private fun rememberScanKeys(form: AdjustForm, onScan: (String, AdjustForm?) -> Unit): ScanKeys {
    val current by rememberUpdatedState(form)
    val scan by rememberUpdatedState(onScan)
    return remember { ScanKeys({ current }) { code, before -> scan(code, before) } }
}

@Composable
private fun PageBody(
    state: SesuaikanStokUiState,
    actions: SesuaikanStokActions,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onNotesFocus: (Boolean) -> Unit,
) {
    when {
        state.stock != null -> FormBody(
            SesuaikanStokContent(
                state = state,
                stock = state.stock,
                actions = actions,
                isTablet = isTablet,
                isNarrow = !isTablet && LocalDensity.current.fontScale > 1.15f,
                colors = colors,
                onNotesFocus = onNotesFocus,
            ),
        )
        state.loadError != null -> {
            EmptyStateBlock(
                icon = ProdukIcons.Package,
                title = "Stok belum bisa dimuat",
                message = state.loadError,
                actionLabel = "Coba lagi",
                onAction = actions.onRetryLoad,
                colors = colors,
                actionTestTag = "sesuaikan-coba-lagi",
            )
            ProductSection(state, actions, isTablet, colors)
        }
        state.isLoading -> Box(modifier = Modifier.testTag("sesuaikan-kerangka")) {
            SkeletonCard(count = 6, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
        }
        else -> ProductSection(state, actions, isTablet, colors)
    }
}

@Composable
private fun FormBody(content: SesuaikanStokContent) = with(content) {
    state.notice?.let { notice ->
        ProdukNoticeCard(
            title = notice.title,
            message = notice.message,
            isWarning = notice.isWarning,
            colors = colors,
            testTag = "sesuaikan-pemberitahuan",
            actionLabel = "Pakai Opname".takeIf { notice.offersOpname && enabled },
            onAction = { edit { it.copy(type = AdjustType.OPNAME) } },
        )
    }
    state.change?.let { StockChangeNotice(it, state.mustAnswerChange, form.type, colors, actions.onAnswerChange) }
    ProductHead(content)
    if (!state.unsent.isEmpty && enabled) UnsentSalesNotice(state.unsent, stock.unit, form.type, colors)
    ProductSection(state, actions, isTablet, colors)
    TypeSection(content)
    QuantitySection(content)
    CostSection(content)
    NotesSection(content)
}

@Composable
private fun SaveBar(
    state: SesuaikanStokUiState,
    stock: StockBasis,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: SesuaikanStokActions,
) = Column(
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
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (state.form.type == AdjustType.DAMAGE) "Stok berkurang" else "Selisih",
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                modifier = Modifier.weight(1f).padding(start = 2.dp, end = 12.dp),
            )
            Text(
                text = state.result?.takeIf { state.check.quantity == null }?.let { signedQtyUnit(it.difference, stock.unit) } ?: "—",
                style = produkTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                modifier = Modifier.testTag("sesuaikan-total"),
            )
        }
        saveHint(state)?.let { hint ->
            Text(
                text = hint.message,
                style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, if (hint.isMissing) colors.teksKedua else colors.merah),
                modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp).testTag("sesuaikan-petunjuk"),
            )
        }
        SaveButtons(state, isTablet, colors, actions)
    }
}

@Composable
private fun SaveButtons(state: SesuaikanStokUiState, isTablet: Boolean, colors: DagaraColorTokens, actions: SesuaikanStokActions) {
    val primary = primaryAction(state, actions)
    val secondary = secondaryAction(state, actions)
    val button: @Composable (Modifier) -> Unit = { modifier ->
        PrimarySheetButton(
            label = primary.label,
            enabled = primary.enabled,
            colors = colors,
            onClick = primary.onClick,
            testTag = "sesuaikan-simpan",
            icon = KeuanganIcons.Check.takeIf { primary.isSave },
            height = 52.dp,
            cornerRadius = 12.dp,
            modifier = modifier,
            isPageAction = true,
        )
    }
    val other: @Composable (Modifier) -> Unit = { modifier ->
        if (secondary != null) {
            NoticeButton(secondary.label, secondary.enabled, colors, "sesuaikan-simpan-kedua", modifier, onClick = secondary.onClick)
        }
    }
    if (isTablet && secondary != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            other(Modifier.weight(1f))
            button(Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            button(Modifier)
            other(Modifier)
        }
    }
}

private class BarAction(val label: String, val enabled: Boolean, val isSave: Boolean = false, val onClick: () -> Unit)

private fun primaryAction(state: SesuaikanStokUiState, actions: SesuaikanStokActions): BarAction = when (state.phase) {
    AdjustPhase.EDITING -> when {
        state.mustSyncFirst -> BarAction(
            label = if (state.isSyncing) "Menyinkronkan…" else "Sinkronkan dulu",
            enabled = state.isOnline && state.isEditable && !state.isSyncing,
            onClick = actions.onSyncFirst,
        )
        else -> BarAction("Simpan penyesuaian", state.canSave && state.isOnline, isSave = true) { actions.onSave(false) }
    }
    AdjustPhase.SAVING -> BarAction("Menyimpan…", enabled = false, isSave = true) {}
    AdjustPhase.UNCONFIRMED -> BarAction("Periksa lagi", state.isOnline, onClick = actions.onCheckAgain)
    AdjustPhase.CHECKING -> BarAction("Memeriksa…", enabled = false) {}
    AdjustPhase.NOT_RECORDED -> BarAction("Kirim lagi", state.isOnline, onClick = actions.onResend)
}

private fun secondaryAction(state: SesuaikanStokUiState, actions: SesuaikanStokActions): BarAction? = when (state.phase) {
    AdjustPhase.EDITING -> when {
        state.mustSyncFirst -> BarAction("Simpan tanpa sinkron", state.canSave && state.isOnline) { actions.onSave(false) }
        state.offersNext -> BarAction("Simpan dan hitung berikutnya", state.canSave && state.isOnline) { actions.onSave(true) }
        else -> null
    }
    AdjustPhase.UNCONFIRMED -> BarAction("Hitung barang lain", enabled = true, onClick = actions.onCountAnother)
    AdjustPhase.NOT_RECORDED -> BarAction("Ubah isian", enabled = true, onClick = actions.onEditAgain)
    AdjustPhase.SAVING, AdjustPhase.CHECKING -> null
}

/** Sebab tombol Simpan mati, supaya pengguna tidak menebak. */
internal fun saveHint(state: SesuaikanStokUiState): FieldIssue? = when {
    state.isBusy || state.saved != null || state.isSyncing -> null
    !state.isOnline && !state.isEditable -> FieldIssue("Sambungkan internet untuk memastikannya.", isMissing = true)
    !state.isOnline -> FieldIssue("Menyimpan butuh internet. Isian tetap ada.", isMissing = true)
    !state.isEditable -> null
    state.mustAnswerChange -> FieldIssue("Stok berubah. Jawab dulu pertanyaan di atas.", isMissing = true)
    else -> state.check.firstIssue
}

@Preview(name = "Sesuaikan stok - HP terang", widthDp = 390, heightDp = 1500)
@Composable
internal fun SesuaikanStokPhonePreview() =
    SesuaikanStokScreen(sampleSesuaikanState(), StockPickerState(), SesuaikanStokActions(), colors = LightDagaraColors)

@Preview(name = "Sesuaikan stok, stok berubah - HP gelap", widthDp = 390, heightDp = 1500)
@Composable
internal fun SesuaikanStokChangedPreview() =
    SesuaikanStokScreen(sampleSesuaikanChangedState(), StockPickerState(), SesuaikanStokActions(), colors = DarkDagaraColors)

@Preview(name = "Sesuaikan stok, rusak - tablet terang", widthDp = 1180, heightDp = 1200)
@Composable
internal fun SesuaikanStokTabletPreview() = SesuaikanStokScreen(
    state = sampleSesuaikanDamageState(),
    picker = StockPickerState(),
    actions = SesuaikanStokActions(),
    sidebar = ProdukSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
    colors = LightDagaraColors,
)
