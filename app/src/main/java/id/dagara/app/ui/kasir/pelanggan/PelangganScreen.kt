package id.dagara.app.ui.kasir.pelanggan

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.Customer
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.kasir.keranjang.components.CustomerAvatar
import id.dagara.app.ui.kasir.keranjang.components.summaryText
import id.dagara.app.ui.kasir.kunci.LocalKasirTerkunci
import id.dagara.app.ui.kasir.shared.EmptyText
import id.dagara.app.ui.kasir.shared.KasirListPage
import id.dagara.app.ui.kasir.shared.KasirListRow
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.PagedState
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.formatRoundedRupiah
import java.math.BigDecimal
import java.time.LocalDate

@Composable
internal fun PelangganRoute(
    userName: String,
    role: String,
    viewModel: PelangganViewModel,
    today: () -> LocalDate,
    onBack: () -> Unit,
    onUseInCart: (Customer) -> Unit,
    onOpenReceivable: ((Customer) -> Unit)?,
    onOpenSale: (CashTransaction) -> Unit,
    onLogout: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    KasirShell(userName = userName, role = role, activeMenu = KasirMenu.PENGATURAN, onLogout = onLogout) {
        PelangganScreen(
            state = state,
            onBack = onBack,
            onQueryChanged = viewModel::onQueryChanged,
            onAdd = viewModel::openForm,
            onOpen = viewModel::openDetail,
            onRetry = viewModel::retry,
            onLoadMore = viewModel::loadMore,
        )
        TopFloatingCapsule(
            message = state.message,
            isError = false,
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
    if (state.isAdding) {
        TambahPelangganSheet(
            initialQuery = state.query,
            isSaving = state.isSaving,
            error = state.saveError,
            onSave = viewModel::save,
            onDismiss = viewModel::closeForm,
            saveLabel = "Simpan",
        )
    }
    state.detail?.let { detail ->
        PelangganDetailSheet(
            detail = detail,
            today = today(),
            actions = PelangganDetailActions(
                onUseInCart = {
                    viewModel.closeDetail()
                    onUseInCart(it)
                },
                onOpenReceivable = onOpenReceivable?.let { open ->
                    { customer ->
                        viewModel.closeDetail()
                        open(customer)
                    }
                },
                onOpenSale = {
                    viewModel.closeDetail()
                    onOpenSale(it)
                },
                onRetrySales = viewModel::loadSales,
                onDismiss = viewModel::closeDetail,
            ),
        )
    }
}

@Composable
internal fun PelangganScreen(
    state: PelangganUiState,
    onBack: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onAdd: () -> Unit,
    onOpen: (Customer) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    KasirListPage(
        title = "Pelanggan",
        testTag = "pelanggan",
        list = state.list,
        query = state.query,
        searchHint = "Cari nama atau telepon",
        empty = EmptyText(KeuanganIcons.Users, "Belum ada pelanggan", "Pelanggan yang didaftarkan toko muncul di sini."),
        keyOf = Customer::id,
        onQueryChanged = onQueryChanged,
        onBack = onBack,
        onRetry = onRetry,
        onLoadMore = onLoadMore,
        colors = colors,
        belowSearch = {
            KasirOutlineButton("Tambah pelanggan", onAdd, "pelanggan-tambah", colors, Modifier.fillMaxWidth(), icon = KeuanganIcons.Plus)
        },
    ) { customer ->
        val debt = customer.outstandingAmount?.takeIf { it.signum() > 0 }
        KasirListRow(
            title = customer.name,
            subtitle = customer.summaryText(),
            subtitleColor = if (customer.isUnsent) colors.teksPeringatan else colors.teksKedua,
            amount = debt?.let(::formatRoundedRupiah).orEmpty(),
            caption = if (debt != null) "Piutang" else "",
            testTag = "pelanggan-${customer.id}",
            colors = colors,
            onClick = { onOpen(customer) },
            leading = { CustomerAvatar(customer, colors) },
        )
    }
}

@Preview(widthDp = 390, heightDp = 760)
@Composable
private fun PelangganPreview() {
    fun customer(id: String, name: String, debt: String?, isUnsent: Boolean = false) = Customer(
        id, name, "0812-5505-1005", null, id == "2", BigDecimal.ZERO, 0, true, "", "",
        isUnsent = isUnsent, outstandingAmount = debt?.let(::BigDecimal),
    )
    DagaraTheme {
        PelangganScreen(
            state = PelangganUiState(
                list = PagedState(
                    listOf(customer("1", "Bu Ratna", null, isUnsent = true), customer("2", "CV Cipta Griya Sejahtera", "4500000"), customer("3", "Pak Budi", "0")),
                    isLoading = false,
                ),
            ),
            onBack = {}, onQueryChanged = {}, onAdd = {}, onOpen = {}, onRetry = {}, onLoadMore = {},
        )
    }
}
