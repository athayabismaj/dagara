package id.dagara.app.ui.kasir.penawaran

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.model.QuotationDetail
import id.dagara.app.data.model.QuotationStatus
import id.dagara.app.data.model.QuotationSummary
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.kasir.kunci.LocalKasirTerkunci
import id.dagara.app.ui.kasir.shared.EmptyText
import id.dagara.app.ui.kasir.shared.KasirListPage
import id.dagara.app.ui.kasir.shared.KasirListRow
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.ListFilterButton
import id.dagara.app.ui.kasir.shared.PagedState
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.quotations.formatQuotationDate
import id.dagara.app.ui.quotations.formatQuotationMoney
import id.dagara.app.ui.quotations.printQuotationPdf
import id.dagara.app.ui.quotations.shareQuotationText
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal
import java.time.LocalDate

@Composable
internal fun PenawaranRoute(
    userName: String,
    role: String,
    viewModel: PenawaranViewModel,
    today: () -> LocalDate,
    onBack: () -> Unit,
    onLoadToCart: (QuotationDetail) -> Unit,
    onLogout: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val storeName = LocalStoreIdentity.current.displayStoreName()
    var isFilterOpen by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    KasirShell(userName = userName, role = role, activeMenu = KasirMenu.PENGATURAN, onLogout = onLogout) {
        PenawaranScreen(
            state = state,
            onBack = onBack,
            onQueryChanged = viewModel::onQueryChanged,
            onOpenFilter = { isFilterOpen = true },
            onResetFilter = { viewModel.applyFilter(PenawaranFilter()) },
            onOpen = viewModel::openDetail,
            onRetry = viewModel::retry,
            onLoadMore = viewModel::loadMore,
        )
        TopFloatingCapsule(
            message = state.message?.text,
            isError = state.message?.isError == true,
            onDismiss = viewModel::clearMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .zIndex(99f),
        )
    }
    // Pop up berada di jendela sendiri, jadi akan tetap tampil di atas kunci layar.
    if (LocalKasirTerkunci.current) return
    if (isFilterOpen) {
        PenawaranFilterSheet(
            applied = state.filter,
            today = today(),
            onApply = {
                isFilterOpen = false
                viewModel.applyFilter(it)
            },
            onDismiss = { isFilterOpen = false },
        )
    }
    state.detail?.let { detail ->
        PenawaranDetailSheet(
            detail = detail,
            actions = PenawaranDetailActions(
                onRetry = viewModel::retryDetail,
                onShare = { quotation ->
                    try {
                        shareQuotationText(context, quotation, storeName)
                        viewModel.onShared()
                    } catch (_: ActivityNotFoundException) {
                        viewModel.say("Tidak ada aplikasi untuk membagikan penawaran.", isError = true)
                    }
                },
                onPrint = { printQuotationPdf(context, it, storeName) },
                onLoadToCart = {
                    viewModel.closeDetail()
                    onLoadToCart(it)
                },
                onAskCancel = viewModel::askCancel,
                onCancel = viewModel::cancel,
                onDismiss = viewModel::closeDetail,
            ),
        )
    }
}

@Composable
internal fun PenawaranScreen(
    state: PenawaranUiState,
    onBack: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onOpenFilter: () -> Unit,
    onResetFilter: () -> Unit,
    onOpen: (id: String) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val isFiltered = state.filter.copy(sort = PenawaranSort.NEWEST) != PenawaranFilter()
    KasirListPage(
        title = "Penawaran (RAB)",
        testTag = "penawaran",
        list = state.list,
        query = state.query,
        searchHint = "Cari nama atau nomor",
        empty = if (isFiltered) {
            EmptyText(OwnerIcons.SearchNotFound, "Tidak ditemukan", "Tidak ada penawaran yang cocok dengan filter ini.")
        } else {
            EmptyText(
                OwnerIcons.DocumentReport,
                "Belum ada penawaran",
                "Di Keranjang, buka ikon kotak empat di kanan atas, lalu pilih Simpan sebagai penawaran.",
            )
        },
        keyOf = QuotationSummary::id,
        onQueryChanged = onQueryChanged,
        onBack = onBack,
        onRetry = onRetry,
        onLoadMore = onLoadMore,
        colors = colors,
        searchAction = { ListFilterButton(state.filter != PenawaranFilter(), onOpenFilter, "penawaran-buka-filter", colors) },
        emptyAction = if (isFiltered) {
            { KasirOutlineButton("Hapus filter", onResetFilter, "penawaran-hapus-filter", colors) }
        } else {
            null
        },
    ) { row ->
        val status = row.effectiveStatus
        KasirListRow(
            title = row.customerName?.trim()?.ifEmpty { null } ?: "Pelanggan umum",
            subtitle = "${formatQuotationDate(row.createdAt)} · ${row.quotationNumber}",
            amount = formatQuotationMoney(row.total),
            caption = status.label,
            captionColor = status.color(colors),
            testTag = "penawaran-${row.id}",
            colors = colors,
            onClick = { onOpen(row.id) },
        )
    }
}

@Preview(widthDp = 390, heightDp = 760)
@Composable
private fun PenawaranPreview() {
    fun row(id: String, name: String?, status: QuotationStatus, isExpired: Boolean = false) = QuotationSummary(
        id = id, quotationNumber = "RAB-$id", userId = "", customerName = name, status = status, total = BigDecimal("1250000"),
        itemCount = 0, createdAt = "2026-12-20T09:00:00+07:00", isExpired = isExpired,
    )
    DagaraTheme {
        PenawaranScreen(
            state = PenawaranUiState(
                list = PagedState(
                    listOf(row("001", "CV Karya Bangunan", QuotationStatus.SENT), row("002", null, QuotationStatus.DRAFT, isExpired = true)),
                    isLoading = false,
                ),
            ),
            onBack = {}, onQueryChanged = {}, onOpenFilter = {}, onResetFilter = {}, onOpen = {}, onRetry = {}, onLoadMore = {},
        )
    }
}
