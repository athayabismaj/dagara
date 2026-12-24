package id.dagara.app.ui.transaksi.barangmasuk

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
import androidx.compose.ui.input.key.onPreviewKeyEvent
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
import id.dagara.app.ui.dashboard.owner.OwnerSidebarActiveItem
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.harga.FieldIssue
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
import java.time.LocalDate

internal data class BarangMasukActions(
    val onBack: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onRetryOutlets: () -> Unit = {},
    val onEdit: ((BarangMasukForm) -> BarangMasukForm) -> Unit = {},
    val onEditItem: (id: Int, (ItemInput) -> ItemInput) -> Unit = { _, _ -> },
    val onRemoveItem: (id: Int) -> Unit = {},
    val onSave: () -> Unit = {},
    val onAnswerUnchanged: (saveAnyway: Boolean) -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onOpenHistory: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val picker: PurchasePickerActions = PurchasePickerActions(),
)

/** Catat barang masuk: kartu tiap barang, nota, lalu pembayaran. */
@Composable
internal fun BarangMasukScreen(
    state: BarangMasukUiState,
    picker: PurchasePickerState,
    actions: BarangMasukActions,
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
    val scanner = rememberScanner(state.isEditable, actions.picker.onSubmit)
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    // Semua jalan keluar, termasuk menu samping tablet, melewati pemeriksaan yang sama.
    val leave: (() -> Unit) -> Unit = { action ->
        when {
            state.isBusy -> Unit
            state.hasUnsavedInput -> pendingLeave = action
            else -> action()
        }
    }
    BackHandler { leave(actions.onBack) }
    LaunchedEffect(state.notice) { if (state.notice != null) scrollState.animateScrollTo(0) }

    // Akar layar memegang fokus supaya alat pemindai langsung terbaca selama tidak ada kolom yang diketik.
    val focusRoot: () -> Unit = { runCatching { rootFocus.requestFocus() } }
    OnScreenResumed(focusRoot)

    ProdukPageShell(
        sidebar = sidebar?.guardedBy(leave)?.copy(activeItem = OwnerSidebarActiveItem.TRANSAKSI),
        colors = colors,
        modifier = modifier
            .onPreviewKeyEvent { event ->
                // Kolom yang sedang diketik menangani tombolnya sendiri. Enter lain ditelan supaya fokus tidak pindah ke tombol.
                if (scanner.isFieldFocused) false else scanner.onRootKeyEvent(event) || event.isEnter
            }
            .onFocusChanged { scanner.onFieldFocusChanged(!it.isFocused) }
            .focusRequester(rootFocus)
            .focusTarget()
            .testTag("barang-masuk-screen"),
    ) { isTablet ->
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            ProdukBackHeader("Barang masuk", isTablet, isScrolled, colors) { leave(actions.onBack) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) { detectTapGestures { focusRoot() } }
                    .verticalScroll(scrollState)
                    .testTag("barang-masuk-isi"),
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
                        state.form != null -> FormBody(
                            BarangMasukContent(
                                state = state,
                                form = state.form,
                                actions = actions,
                                isTablet = isTablet,
                                isStacked = !isTablet && LocalDensity.current.fontScale > 1.15f,
                                colors = colors,
                                onEnter = focusRoot,
                            ),
                        )
                        state.loadError != null -> EmptyStateBlock(
                            icon = KeuanganIcons.Box,
                            title = "Form belum bisa dibuka",
                            message = state.loadError,
                            actionLabel = "Coba lagi",
                            onAction = actions.onRetryLoad,
                            colors = colors,
                            actionTestTag = "barang-masuk-coba-lagi",
                        )
                        else -> Box(modifier = Modifier.testTag("barang-masuk-kerangka")) {
                            SkeletonCard(count = 6, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                        }
                    }
                }
            }
            if (state.form != null) SaveBar(state, state.form, isTablet, colors, actions)
        }
        if (picker.open != null && state.isEditable) {
            PurchasePickerSheet(
                state = picker,
                addedProductIds = state.form?.items.orEmpty().map { it.product.id }.toSet(),
                actions = actions.picker,
                isTablet = isTablet,
                colors = colors,
            )
        }
        ProdukToast(
            toast = state.message?.let { ProfileToastState(it.hashCode().toLong(), it) },
            isTablet = isTablet,
            reduceMotion = reduceMotion,
            colors = colors,
            testTag = "barang-masuk-pesan",
            onConsume = actions.onMessageShown,
        )
    }

    pendingLeave?.let { action ->
        AppConfirmDialog(
            spec = AppConfirmationSpec(
                title = "Buang isian barang masuk?",
                target = state.form?.supplier?.name ?: "Barang masuk",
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
    if (state.asksUnchanged && state.source != null) {
        AppConfirmDialog(
            spec = AppConfirmationSpec(
                title = "Isinya masih sama dengan nota lama",
                target = state.source.purchaseNumber.ifBlank { state.source.supplierName.ifBlank { "Nota lama" } },
                consequence = "Belum ada jumlah, harga, atau pembayaran yang diubah. Pastikan isinya memang sudah benar.",
                confirmLabel = "Tetap simpan",
            ),
            onDismiss = { actions.onAnswerUnchanged(false) },
            onConfirm = { actions.onAnswerUnchanged(true) },
            destructive = false,
        )
    }
}

/** Ketikan alat pemindai di luar kolom isian dibaca sebagai kode produk; Enter tidak pernah menyimpan. */
@Composable
private fun rememberScanner(isEnabled: Boolean, onCode: (String) -> Unit): ProdukSearchState {
    val enabled by rememberUpdatedState(isEnabled)
    val submit by rememberUpdatedState(onCode)
    return remember {
        ProdukSearchState().apply {
            onSubmit = { code -> if (enabled && code.isNotBlank()) submit(code) }
        }
    }
}

/** Yang dibutuhkan setiap bagian form. */
internal class BarangMasukContent(
    val state: BarangMasukUiState,
    val form: BarangMasukForm,
    val actions: BarangMasukActions,
    val isTablet: Boolean,
    val isStacked: Boolean,
    val colors: DagaraColorTokens,
    /** Enter dari alat pemindai di dalam kolom isian: kolom dilepas, tidak ada tombol yang ikut tertekan. */
    val onEnter: () -> Unit,
) {
    val enabled: Boolean get() = state.isEditable

    fun edit(change: (BarangMasukForm) -> BarangMasukForm) = actions.onEdit(change)
}

/** Kolom yang belum diisi cukup disebut di bilah bawah; yang salah ditandai merah. */
internal val FieldIssue?.shown: String? get() = this?.takeIf { !it.isMissing }?.message

@Composable
private fun FormBody(content: BarangMasukContent) = with(content) {
    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 32.dp else 28.dp)) {
        state.notice?.let { notice ->
            ProdukNoticeCard(
                title = notice.title,
                message = notice.message,
                isWarning = notice.isWarning,
                colors = colors,
                testTag = "barang-masuk-pemberitahuan",
                actionLabel = "Lihat riwayat".takeIf { notice.opensHistory },
                onAction = actions.onOpenHistory,
            )
        }
        state.source?.let { source ->
            ProdukNoticeCard(
                title = "Periksa jumlah dan harganya",
                message = "Isian ini disalin dari ${source.purchaseNumber.ifBlank { "nota lama" }}. Betulkan yang salah sebelum menyimpan." +
                    if (source.mode == RecordMode.CORRECT) " Setelah tersimpan, kamu kembali ke nota itu untuk membatalkannya." else "",
                isWarning = true,
                colors = colors,
                testTag = "barang-masuk-dari-nota-lama",
            )
        }
        ItemsSection(content)
        NoteSection(content)
        PaymentSection(content)
    }
}

@Composable
private fun SaveBar(
    state: BarangMasukUiState,
    form: BarangMasukForm,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: BarangMasukActions,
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
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Total pembelian",
                    style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    modifier = Modifier.weight(1f).padding(start = 2.dp, end = 12.dp),
                )
                Text(
                    text = formatRupiahFull(form.payment().total),
                    style = produkTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                    modifier = Modifier.testTag("barang-masuk-total"),
                )
            }
            saveHint(state)?.let { hint ->
                Text(
                    text = hint.message,
                    style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, if (hint.isMissing) colors.teksKedua else colors.merah),
                    modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp).testTag("barang-masuk-petunjuk"),
                )
            }
            val phase = state.phase
            PrimarySheetButton(
                label = when (phase) {
                    SavePhase.EDITING -> "Simpan barang masuk"
                    SavePhase.SAVING -> "Menyimpan…"
                    SavePhase.UNCONFIRMED -> "Periksa lagi"
                    SavePhase.CHECKING -> "Memeriksa…"
                },
                enabled = if (phase == SavePhase.UNCONFIRMED) state.isOnline else state.canSave && state.isOnline,
                colors = colors,
                onClick = if (phase == SavePhase.UNCONFIRMED) actions.onCheckAgain else actions.onSave,
                testTag = "barang-masuk-simpan",
                icon = KeuanganIcons.Check.takeIf { phase == SavePhase.EDITING || phase == SavePhase.SAVING },
                height = 52.dp,
                cornerRadius = 12.dp,
                isPageAction = true,
            )
        }
    }
}

/** Sebab tombol Simpan mati, supaya pengguna tidak menebak. */
private fun saveHint(state: BarangMasukUiState): FieldIssue? = when {
    state.isBusy || state.saved != null -> null
    !state.isOnline && state.phase == SavePhase.UNCONFIRMED ->
        FieldIssue("Sambungkan internet untuk memeriksa nota ini.", isMissing = true)
    !state.isOnline -> FieldIssue("Menyimpan butuh internet. Isian tetap ada.", isMissing = true)
    !state.isEditable -> null
    else -> state.check.firstIssue
}

@Preview(name = "Barang masuk - HP terang", widthDp = 390, heightDp = 1500)
@Composable
internal fun BarangMasukPhonePreview() =
    BarangMasukScreen(sampleBarangMasukState(), PurchasePickerState(), BarangMasukActions(), colors = LightDagaraColors)

@Preview(name = "Barang masuk - tablet gelap", widthDp = 1180, heightDp = 1100)
@Composable
internal fun BarangMasukTabletPreview() = BarangMasukScreen(
    state = sampleBarangMasukState(),
    picker = PurchasePickerState(),
    actions = BarangMasukActions(),
    sidebar = ProdukSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
    colors = DarkDagaraColors,
)

private fun sampleBarangMasukState(): BarangMasukUiState {
    val asbes = FormProduct(
        id = "p-1", name = "Asbes Gelombang Kecil 180x105", sku = "ATP-005", category = "Atap & Seng",
        baseUnit = "lembar", stock = "9", averageCost = 46_000, sellingPrice = 55_000,
    )
    val form = BarangMasukForm(
        date = "2026-12-24",
        items = listOf(ItemInput(1, asbes, quantity = "10", price = "46500")),
        supplier = FormSupplier("s-1", "CV Baja Mandiri Perkasa", termDays = 14),
        method = PayMethod.TEMPO,
    )
    return BarangMasukUiState(today = LocalDate.of(2026, 12, 24), form = form, initial = form, isLoading = false)
}
