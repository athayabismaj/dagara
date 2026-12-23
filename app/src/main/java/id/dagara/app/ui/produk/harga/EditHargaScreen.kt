package id.dagara.app.ui.produk.harga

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.detail.RiwayatHargaActions
import id.dagara.app.ui.produk.detail.RiwayatHargaProduct
import id.dagara.app.ui.produk.detail.RiwayatHargaSheet
import id.dagara.app.ui.produk.detail.RiwayatHargaUiState
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukBackHeader
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors

internal data class EditHargaActions(
    val onBack: () -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onEdit: ((PriceForm) -> PriceForm) -> Unit = {},
    val onSave: () -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onReloadLatest: () -> Unit = {},
    val onPriceHistory: () -> Unit = {},
)

@Composable
internal fun EditHargaScreen(
    state: EditHargaUiState,
    actions: EditHargaActions,
    tax: PricingSettings,
    modifier: Modifier = Modifier,
    history: RiwayatHargaUiState = RiwayatHargaUiState(),
    historyActions: RiwayatHargaActions = RiwayatHargaActions(),
    sidebar: ProdukSidebarModel? = null,
    scrollState: ScrollState = rememberScrollState(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val isScrolled by remember(scrollState) { derivedStateOf { scrollState.value > 8 } }
    var pendingLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    // Semua jalan keluar, termasuk menu samping tablet, melewati pemeriksaan yang sama.
    val leave: (() -> Unit) -> Unit = { action ->
        when {
            state.phase == SavePhase.SAVING -> Unit
            state.asksBeforeLeaving -> pendingLeave = action
            else -> action()
        }
    }
    BackHandler { leave(actions.onBack) }
    LaunchedEffect(state.notice) { if (state.notice != null) scrollState.animateScrollTo(0) }

    ProdukPageShell(
        sidebar = sidebar?.guardedBy(leave),
        colors = colors,
        modifier = modifier.testTag("edit-harga-screen"),
    ) { isTablet ->
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            ProdukBackHeader("Edit harga", isTablet, isScrolled, colors) { leave(actions.onBack) }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState).testTag("edit-harga-isi"),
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
                        state.base != null && state.form != null ->
                            EditHargaBody(state, state.base, state.form, actions, tax, isTablet, colors)
                        state.loadError != null -> EmptyStateBlock(
                            icon = ProdukIcons.PriceTag,
                            title = "Harga belum bisa dimuat",
                            message = state.loadError,
                            actionLabel = "Coba lagi",
                            onAction = actions.onRetryLoad,
                            colors = colors,
                            actionTestTag = "edit-harga-coba-lagi",
                        )
                        else -> Box(modifier = Modifier.testTag("edit-harga-kerangka")) {
                            SkeletonCard(count = 6, gutter = 0.dp, colors = colors, reduceMotion = reduceMotion)
                        }
                    }
                }
            }
            if (state.base != null && state.form != null) SaveBar(state, state.form, tax, isTablet, colors, actions)
        }
        state.base?.let { base ->
            val product = RiwayatHargaProduct(base.name, base.sku, base.unit, base.photoUrl)
            RiwayatHargaSheet(history, product, historyActions, isTablet, reduceMotion, colors)
        }
    }

    pendingLeave?.let { action ->
        AppConfirmDialog(
            spec = AppConfirmationSpec(
                title = "Buang perubahan harga?",
                target = state.base?.name?.ifBlank { null } ?: "Edit harga",
                consequence = "Harga yang Anda ubah belum disimpan dan akan hilang.",
                confirmLabel = "Buang",
            ),
            onDismiss = { pendingLeave = null },
            onConfirm = {
                pendingLeave = null
                action()
            },
        )
    }
}

private fun ProdukSidebarModel.guardedBy(leave: (() -> Unit) -> Unit) = copy(
    onSwitchTenant = onSwitchTenant?.let { action -> { leave(action) } },
    onSelectPrimaryTab = { destination -> leave { onSelectPrimaryTab(destination) } },
    onSettingsClick = { leave(onSettingsClick) },
    onProfileClick = { leave(onProfileClick) },
    onLogoutClick = { leave(onLogoutClick) },
)

@Composable
private fun EditHargaBody(
    state: EditHargaUiState,
    base: PriceBase,
    form: PriceForm,
    actions: EditHargaActions,
    tax: PricingSettings,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) {
    val check = state.check
    val content = EditHargaContent(
        base = base,
        form = form,
        check = check,
        preview = previewPrices(form, check, tax),
        serverIssue = state.serverIssue,
        costNote = state.costNote,
        enabled = state.isEditable,
        isTablet = isTablet,
        isStacked = !isTablet && LocalDensity.current.fontScale > 1.15f,
        colors = colors,
        onEdit = actions.onEdit,
    )
    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 32.dp else 28.dp)) {
        EditHargaNotices(state, colors, actions.onReloadLatest)
        EditHargaIdentity(base, colors)
        CostSection(content, historyEnabled = state.isOnline, onHistory = actions.onPriceHistory)
        SellingSection(content)
        TierSection(content)
    }
}

@Composable
private fun EditHargaNotices(state: EditHargaUiState, colors: DagaraColorTokens, onReload: () -> Unit) {
    val notice = state.notice
    when {
        notice != null -> ProdukNoticeCard(
            title = notice.title,
            message = notice.message,
            isWarning = state.phase == SavePhase.UNCONFIRMED || state.phase == SavePhase.CHECKING,
            colors = colors,
            testTag = "edit-harga-pemberitahuan",
            actionLabel = "Muat data terbaru".takeIf { notice.offersReload },
            onAction = onReload,
        )
        // Harga lama sudah melanggar aturan sebelum diubah; ditunjukkan sejak awal, bukan setelah gagal.
        state.hasLegacyErrors && state.check.hasErrors -> ProdukNoticeCard(
            title = "Ada harga lama yang perlu dibetulkan",
            message = "Betulkan bagian yang ditandai merah di bawah. Sebelum itu, perubahan harga belum bisa disimpan.",
            isWarning = true,
            colors = colors,
            testTag = "edit-harga-data-lama",
        )
    }
}

@Composable
private fun SaveBar(
    state: EditHargaUiState,
    form: PriceForm,
    tax: PricingSettings,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: EditHargaActions,
) {
    val check = state.check
    val price = previewPrices(form, check, tax).retail.effectivePrice
    val isUnconfirmed = state.phase == SavePhase.UNCONFIRMED || state.phase == SavePhase.CHECKING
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
                    text = if (state.changeCount > 0) "Harga di kasir · ${state.changeCount} perubahan" else "Harga di kasir",
                    style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    modifier = Modifier.weight(1f).padding(start = 2.dp, end = 12.dp).testTag("edit-harga-jumlah-perubahan"),
                )
                Text(
                    text = formatRupiahFull(price),
                    style = produkTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                    modifier = Modifier.testTag("edit-harga-harga-kasir"),
                )
            }
            val hint = saveHint(state, check)
            if (hint != null) {
                Text(
                    text = hint.message,
                    style = produkTextStyle(
                        13.sp, 18.sp, FontWeight.Medium, if (hint.isMissing) colors.teksKedua else colors.merah,
                    ),
                    modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp).testTag("edit-harga-petunjuk"),
                )
            }
            PrimarySheetButton(
                label = when (state.phase) {
                    SavePhase.IDLE -> "Simpan harga"
                    SavePhase.SAVING -> "Menyimpan…"
                    SavePhase.UNCONFIRMED -> "Periksa lagi"
                    SavePhase.CHECKING -> "Memeriksa…"
                },
                enabled = if (isUnconfirmed) state.phase == SavePhase.UNCONFIRMED else state.canSave,
                colors = colors,
                onClick = if (isUnconfirmed) actions.onCheckAgain else actions.onSave,
                testTag = "edit-harga-simpan",
                icon = KeuanganIcons.Check.takeIf { !isUnconfirmed },
                height = 52.dp,
                cornerRadius = 12.dp,
                isPageAction = true,
            )
        }
    }
}

/** Sebab tombol Simpan mati, supaya pengguna tidak menebak. */
private fun saveHint(state: EditHargaUiState, check: PriceFormCheck): FieldIssue? {
    val blocker = check.firstBlocker
    return when {
        state.phase != SavePhase.IDLE -> null
        !state.isOnline -> FieldIssue("Menyimpan butuh internet. Isian tetap ada.", isMissing = true)
        state.serverIssue != null -> FieldIssue("Betulkan kolom yang ditandai merah.")
        blocker != null && (state.changeCount > 0 || check.hasErrors) -> FieldIssue(blocker, isMissing = !check.hasErrors)
        else -> null
    }
}

@Preview(name = "Edit harga - HP terang", widthDp = 390, heightDp = 844)
@Composable
internal fun EditHargaPhonePreview() {
    EditHargaScreen(sampleEditHargaState(), EditHargaActions(), PricingSettings(), colors = LightDagaraColors)
}

@Preview(name = "Edit harga - tablet gelap", widthDp = 1180, heightDp = 820)
@Composable
internal fun EditHargaTabletPreview() {
    EditHargaScreen(
        state = sampleEditHargaState(),
        actions = EditHargaActions(),
        tax = PricingSettings(),
        sidebar = ProdukSidebarModel(userName = "Budi", role = "OWNER", storeName = "Toko Bangunan Jaya"),
        colors = DarkDagaraColors,
    )
}
