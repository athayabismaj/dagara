package id.dagara.app.ui.kasir.jual

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.ui.kasir.berhasil.problemText
import id.dagara.app.ui.kasir.berhasil.PrintStatus
import id.dagara.app.ui.kasir.berhasil.SalePrintNotice
import id.dagara.app.ui.kasir.berhasil.UnprintedReceiptsHandle
import id.dagara.app.ui.kasir.berhasil.LocalUnprintedReceipts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.barcode.hardwareBarcodeScanner
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.Product
import id.dagara.app.ui.checkout.cleanBarcode
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.checkout.components.UncertainOrders
import id.dagara.app.ui.checkout.components.UncertainOrdersReminder
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.components.RefreshableContent
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.kasir.shared.CheckoutFailureBoxes
import id.dagara.app.ui.kasir.shared.LastScanLine
import id.dagara.app.ui.kasir.keranjang.KeranjangPane
import id.dagara.app.ui.kasir.keranjang.components.QuantityTypingGuard
import id.dagara.app.ui.kasir.kunci.LocalKasirTerkunci
import id.dagara.app.ui.kasir.shell.LocalKasirHasRail
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/** Panel keranjang tampil di semua tablet; di tablet kecil dibuat lebih sempit supaya daftar produknya tetap muat. */
internal fun cartPaneWidth(contentWidth: Dp, screenWidth: Dp): Dp = when {
    screenWidth >= OwnerBerandaDimens.tabletLandscapeBreakpoint -> 380.dp
    contentWidth >= OwnerBerandaDimens.hpBreakpoint -> 340.dp
    else -> 300.dp
}

/** Tanda di layar Kasir yang tidak berasal dari state transaksi. */
@androidx.compose.runtime.Immutable
internal data class KasirJualSignals(
    val hasMenuMark: Boolean = false,
    val isPrinterMissing: Boolean = false,
    val isPrinterFailing: Boolean = false,
    val otherUsersUnsentCount: Int = 0,
    /** Shift ini masih berjalan setelah jam tutup toko. */
    val isPastClosing: Boolean = false,
)

/** Layar Kasir: daftar produk, dan keranjang di bilah bawah (HP) atau panel samping (tablet). */
@Composable
internal fun KasirJualScreen(
    state: CheckoutUiState,
    signals: KasirJualSignals,
    isSearchOpen: Boolean,
    actions: KasirJualActions,
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    var isFilterOpen by rememberSaveable { mutableStateOf(false) }
    val badges = remember(state.cartItems) { cartBadges(state.cartItems) }
    val payBar = state.payBar()
    val taps = remember { TapGuard() }
    val typingGuard = remember { QuantityTypingGuard() }
    val guarded = actions.copy(
        onCartClick = { taps.run(actions.onCartClick) },
        onPayClick = { taps.run(actions.onPayClick) },
        onRecheckClick = { taps.run(actions.onRecheckClick) },
        cart = actions.cart.copy(onPay = { taps.run(actions.onPayClick) }, onRecheck = { taps.run(actions.onRecheckClick) }),
        onOpenShift = { taps.run(actions.onOpenShift) },
        onCloseShift = { taps.run(actions.onCloseShift) },
    )
    val scan: (String) -> Unit = { code -> if (state.hasActiveCashSession) actions.onScan(code) else actions.onShiftRequired() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .hardwareBarcodeScanner(
                enabled = !LocalKasirTerkunci.current,
                onScannedInField = { code ->
                    // Kolom cari berisi kode ini saja, bukan sambungan dari teks sebelumnya.
                    if (!typingGuard.undo(code)) actions.onSearchChanged(cleanBarcode(code))
                    scan(code)
                },
                onBarcodeScanned = scan,
            ),
    ) {
        val isPhone = maxWidth < OwnerBerandaDimens.hpBreakpoint && !LocalKasirHasRail.current
        val hasCartPane = !isPhone
        val paneWidth = cartPaneWidth(maxWidth, LocalConfiguration.current.screenWidthDp.dp)
        val header = KasirHeaderInfo(
            hasMenuButton = isPhone,
            hasMenuMark = signals.hasMenuMark,
            isPrinterMissing = signals.isPrinterMissing,
            isPrinterFailing = signals.isPrinterFailing,
            heldCartsCount = state.heldCarts.size,
            canHoldCart = state.hasActiveCashSession && state.cartItems.isNotEmpty(),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val gutter = if (isPhone) 16.dp else 20.dp
                Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER)) {
                    if (isPhone) {
                        KasirPhoneHeader(
                            info = header,
                            searchQuery = state.searchQuery,
                            isSearchOpen = isSearchOpen || state.searchQuery.isNotEmpty(),
                            catalog = state.catalog,
                            actions = actions,
                            onFilterClick = { isFilterOpen = true },
                            colors = colors,
                        )
                    } else {
                        KasirTabletHeader(
                            info = header,
                            searchQuery = state.searchQuery,
                            catalog = state.catalog,
                            actions = actions,
                            onFilterClick = { isFilterOpen = true },
                            colors = colors,
                            modifier = Modifier.padding(start = gutter, end = if (hasCartPane) 12.dp else gutter),
                        )
                    }
                }
                KasirCatalog(
                    state = state,
                    signals = signals,
                    badges = badges,
                    isPhone = isPhone,
                    contentPadding = PaddingValues(start = gutter, end = gutter, top = if (isPhone) 12.dp else 4.dp, bottom = 16.dp),
                    actions = guarded,
                    now = now,
                    zone = zone,
                    colors = colors,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                if (!hasCartPane) {
                    LastScanLine(state, colors)
                    CheckoutFailureBoxes(state, guarded.cart, colors)
                    KasirPhonePayBar(payBar, guarded, colors, Modifier.syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR))
                }
            }
            if (hasCartPane) {
                Box(Modifier.fillMaxHeight().width(1.dp).background(colors.garisHeader))
                KeranjangPane(
                    state = state,
                    bar = payBar,
                    actions = guarded.cart,
                    guard = typingGuard,
                    colors = colors,
                    modifier = Modifier
                        .width(paneWidth)
                        .fillMaxHeight()
                        .syncButtonObstacle(SyncObstacleKind.CONTENT_END),
                )
            }
        }
        if (isFilterOpen) {
            KasirFilterSheet(
                catalog = state.catalog,
                isTablet = !isPhone,
                onApply = actions.onFilterApplied,
                onDismiss = { isFilterOpen = false },
                colors = colors,
            )
        }
        if (state.isCameraScannerOpen) {
            KasirScanSheet(
                lastScan = state.lastScan,
                badges = badges,
                isTablet = !isPhone,
                onScan = scan,
                onDismiss = actions.onCloseScanner,
                colors = colors,
            )
        }
    }
}

@Composable
private fun KasirCatalog(
    state: CheckoutUiState,
    signals: KasirJualSignals,
    badges: Map<String, CartBadge>,
    isPhone: Boolean,
    contentPadding: PaddingValues,
    actions: KasirJualActions,
    now: Instant,
    zone: ZoneId,
    colors: DagaraColorTokens,
    modifier: Modifier,
) {
    val gridState = rememberLazyGridState()
    val isBusy = state.catalog.isRefreshing || state.isProductLoading
    // Penanda berputar hanya untuk tarikan kasir, bukan untuk penyegaran otomatis.
    var isPulled by remember { mutableStateOf(false) }
    LaunchedEffect(isBusy) { if (!isBusy) isPulled = false }
    val uncertainParked = state.heldCarts.count { it.id in state.uncertainOrderIds }
    val shiftDate = state.unclosedShiftDate(now, zone)
    val unprinted = LocalUnprintedReceipts.current
    val unprintedNotices = unprinted?.receipts?.items?.collectAsStateWithLifecycle()?.value.orEmpty()
    val freshness = state.catalog.freshnessText(state.isOfflineMode, now, zone)

    val notices: List<Pair<String, @Composable () -> Unit>> = buildList {
        unprintedNotices.forEach { notice ->
            add("struk-${notice.sale.orderId}" to { UnprintedReceiptCard(notice, unprinted!!, colors) })
        }
        if (uncertainParked > 0) {
            add("belum-pasti" to {
                CompositionLocalProvider(LocalUncertainOrders provides UncertainOrders(uncertainParked, onCheck = actions.onOpenHeldCarts)) {
                    UncertainOrdersReminder(onLeave = {})
                }
            })
        }
        if (shiftDate != null) {
            add("shift" to {
                KasirNoticeCard(
                    title = "Shift $shiftDate belum ditutup",
                    message = "Penjualan hari ini masih masuk ke shift itu.",
                    actionLabel = "Tutup shift",
                    onAction = actions.onCloseShift,
                    testTag = "kasir-shift-reminder",
                    colors = colors,
                )
            })
        }
        if (signals.otherUsersUnsentCount > 0) {
            add("kasir-lain" to {
                KasirNoticeCard(
                    title = "Data kasir lain belum terkirim",
                    message = "${signals.otherUsersUnsentCount} data dari kasir lain masih tersimpan di perangkat ini.",
                    actionLabel = "Lihat",
                    onAction = actions.onOtherUsersUnsentClick,
                    testTag = "kasir-other-users",
                    colors = colors,
                )
            })
        }
        // Pengingat shift yang belum ditutup di atas sudah menyuruh hal yang sama.
        if (signals.isPastClosing && state.hasActiveCashSession && shiftDate == null) add("lewat-jam-tutup" to { KasirPastClosing(colors) })
        if (freshness != null) add("umur-data" to { KasirFreshness(freshness, colors) })
    }

    RefreshableContent(
        isRefreshing = isPulled && isBusy,
        onRefresh = {
            isPulled = true
            actions.onRefresh()
        },
        modifier = modifier,
    ) {
        when {
            state.products.isNotEmpty() -> KasirProductGrid(
                state = state,
                badges = badges,
                isPhone = isPhone,
                gridState = gridState,
                contentPadding = contentPadding,
                onProductClick = { product -> if (state.hasActiveCashSession) actions.onProductClick(product) else actions.onShiftRequired() },
                onLoadMore = actions.onLoadMore,
                colors = colors,
            ) { noticeItems(notices) }

            state.isProductLoading -> KasirProductSkeleton(isPhone, contentPadding, colors)

            else -> EmptyCatalog(state, actions, colors, notices)
        }
    }
}

private fun LazyGridScope.noticeItems(notices: List<Pair<String, @Composable () -> Unit>>) {
    notices.forEach { (key, content) ->
        item(key = "info-$key", span = { GridItemSpan(maxLineSpan) }, contentType = "info") { content() }
    }
}

@Composable
private fun EmptyCatalog(
    state: CheckoutUiState,
    actions: KasirJualActions,
    colors: DagaraColorTokens,
    notices: List<Pair<String, @Composable () -> Unit>>,
) {
    val catalog = state.catalog
    val error = (state.productError as? UiText.DynamicString)?.value
    when {
        error != null -> KasirEmptyState("Produk gagal dimuat", error, colors, "kasir-products-error", "Coba lagi", actions.onRefresh) {
            notices.forEach { it.second() }
        }

        state.searchQuery.isNotBlank() -> KasirEmptyState(
            title = "Tidak ada yang cocok",
            message = "Tidak ada produk dengan nama atau SKU \"${state.searchQuery.trim()}\"" +
                if (catalog.onlyInStock) " yang stoknya tersedia." else ".",
            colors = colors,
            testTag = "kasir-products-no-match",
            actionLabel = "Hapus kata cari",
            onAction = { actions.onSearchOpenChange(false) },
        ) { notices.forEach { it.second() } }

        catalog.categoryId != null || catalog.onlyInStock -> KasirEmptyState(
            title = "Tidak ada yang cocok",
            message = "Tidak ada produk untuk kategori dan filter ini.",
            colors = colors,
            testTag = "kasir-products-no-match",
            actionLabel = "Tampilkan semua produk",
            onAction = {
                actions.onCategorySelected(null)
                actions.onFilterApplied(false, catalog.sort)
            },
        ) { notices.forEach { it.second() } }

        else -> KasirEmptyState(
            title = "Belum ada produk",
            message = "Produk yang ditambahkan pemilik akan tampil di sini. Tarik ke bawah untuk memuat ulang.",
            colors = colors,
            testTag = "kasir-products-empty",
        ) { notices.forEach { it.second() } }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun KasirJualScreenPreview() {
    DagaraTheme {
        KasirJualScreen(
            state = CheckoutUiState(
                products = listOf(
                    Product("1", "Semen Tiga Roda 50kg", BigDecimal("64000"), unitName = "sak", stockQty = BigDecimal("40")),
                    Product("2", "Batu Belah Pondasi", BigDecimal("295000"), unitName = "m³", stockQty = BigDecimal.ZERO),
                ),
                hasActiveCashSession = true,
            ),
            signals = KasirJualSignals(isPrinterMissing = true),
            isSearchOpen = false,
            actions = KasirJualActions(),
        )
    }
}

@Composable
private fun UnprintedReceiptCard(notice: SalePrintNotice, handle: UnprintedReceiptsHandle, colors: DagaraColorTokens) {
    val problem = notice.print.problemText() ?: return
    // Tanpa printer, mencoba lagi pasti gagal; jalan keluarnya ada di Pengaturan.
    val canPrintAgain = notice.print.status != PrintStatus.NotConfigured
    val isFailed = notice.print.status is PrintStatus.Failed
    val number = notice.sale.receiptNumber
    KasirNoticeCard(
        title = if (isFailed) "Struk $number gagal dicetak" else "Struk $number belum dicetak",
        message = if (canPrintAgain) problem.message else "Printer belum diatur. ${problem.message}",
        actionLabel = when {
            !canPrintAgain -> null
            isFailed -> "Cetak ulang"
            else -> "Cetak struk"
        },
        onAction = {
            handle.receipts.remove(notice.sale.orderId)
            handle.printAgain(notice)
        },
        testTag = "kasir-struk-belum-dicetak",
        colors = colors,
        onClose = { handle.receipts.remove(notice.sale.orderId) },
    )
}
