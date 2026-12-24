package id.dagara.app.ui.transaksi.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.KeuanganToast
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.formatRelativeDateTime
import id.dagara.app.ui.keuangan.shared.parseLocalDate
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.PURCHASE_VOIDED_STATUS
import id.dagara.app.ui.transaksi.detail.components.DetailEntityHeader
import id.dagara.app.ui.transaksi.detail.components.DetailKeyValueCard
import id.dagara.app.ui.transaksi.detail.components.DetailSectionTitle
import id.dagara.app.ui.transaksi.detail.components.DetailTotalHeroCard
import id.dagara.app.ui.transaksi.formatPaymentMethodId
import id.dagara.app.ui.transaksi.formatQtyClean
import id.dagara.app.ui.transaksi.formatRoundedRupiah
import id.dagara.app.ui.transaksi.resolvePurchaseStatusDisplay
import java.math.BigDecimal

@Composable
internal fun DetailNotaPembelianScreen(
    state: DetailNotaPembelianUiState,
    canManagePayables: Boolean,
    toastMessage: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onCopyInvoice: (String) -> Unit,
    onSupplierClick: (supplierId: String, isUnpaid: Boolean) -> Unit,
    onPayDebtClick: (supplierId: String, payableId: String?) -> Unit,
    modifier: Modifier = Modifier,
    canVoid: Boolean = false,
    void: VoidPurchaseUiState = VoidPurchaseUiState(),
    voidActions: VoidPurchaseActions = VoidPurchaseActions(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val scrollState = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scrollState.value > 8 } }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    val purchase = state.purchase
    val isUnpaid = state.isUnpaid
    val showPayDebtBar = purchase != null && isUnpaid && canManagePayables
    val showRecordAgainBar = canVoid && state.isVoided && void.isJustVoided

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("detail-nota-screen"),
    ) {
        val isTablet = maxWidth >= 600.dp
        val gutter = if (isTablet) 32.dp else 16.dp

        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                color = colors.headerSidebarBilahBawah,
                shadowElevation = if (isScrolled) 4.dp else 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                            .padding(start = if (isTablet) 22.dp else 6.dp, end = if (isTablet) 32.dp else 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isTablet) 8.dp else 4.dp),
                    ) {
                        HeaderIconButton(
                            icon = KeuanganIcons.ChevronLeft,
                            description = "Kembali",
                            tint = colors.teks,
                            colors = colors,
                            onClick = onBack,
                            testTag = "detail-nota-back-btn",
                        )
                        Text(
                            text = "Detail nota pembelian",
                            style = keuanganTextStyle(
                                fontSize = if (isTablet) 20.sp else 17.sp,
                                lineHeight = if (isTablet) 28.sp else 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.teks,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when {
                    state.isLoading && purchase == null -> Column(
                        modifier = Modifier.widthIn(max = 944.dp).fillMaxSize().padding(top = 16.dp),
                    ) {
                        SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
                    }
                    purchase == null -> EmptyStateBlock(
                        icon = Icons.Outlined.LocalShipping,
                        title = "Detail nota gagal dimuat",
                        message = state.errorMessage ?: "Periksa koneksi lalu coba lagi.",
                        actionLabel = "Coba lagi",
                        onAction = onRetry,
                        colors = colors,
                        actionTestTag = "detail-nota-retry-btn",
                    )
                    else -> {
                        val status = resolvePurchaseStatusDisplay(
                            status = if (state.isVoided) PURCHASE_VOIDED_STATUS else state.status,
                            remainingAmount = state.remainingAmount,
                            dueDate = state.dueDate,
                            today = state.today,
                            colors = colors,
                        )
                        val notaNumber = purchase.invoiceNo?.ifBlank { null }
                            ?: purchase.purchaseNumber.ifBlank { purchase.id }
                        val paidAmount = purchase.total.subtract(state.remainingAmount).coerceAtLeast(BigDecimal.ZERO)
                        val dueLocalDate = parseLocalDate(state.dueDate)
                        val isOverdue = isUnpaid && dueLocalDate != null && dueLocalDate.isBefore(state.today)
                        val heroFooter = when {
                            state.isVoided -> "Tidak dihitung di total pembelian"
                            isUnpaid -> "Dibayar ${formatRoundedRupiah(paidAmount)} · sisa ${formatRoundedRupiah(state.remainingAmount)}"
                            else -> "Dibayar ${formatPaymentMethodId(purchase.paymentMethod).lowercase()} ${formatRoundedRupiah(paidAmount)}"
                        }
                        val dueFooter = if (isUnpaid && dueLocalDate != null) {
                            "Jatuh tempo ${formatDateWithYear(dueLocalDate)}"
                        } else null

                        Column(
                            modifier = Modifier
                                .widthIn(max = 944.dp)
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(horizontal = gutter, vertical = if (isTablet) 24.dp else 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            DetailEntityHeader(
                                name = purchase.supplierName.ifBlank { "Supplier" },
                                numberLabel = notaNumber,
                                useReceiptIcon = false,
                                colors = colors,
                                onCopyNumber = { onCopyInvoice(notaNumber) },
                                testTag = "detail-nota-copy-number",
                            )

                            if (canVoid && !state.isVoided) {
                                DetailNotaVoidNotices(void = void, actions = voidActions, colors = colors)
                            }

                            DetailTotalHeroCard(
                                label = "Total pembelian",
                                amountText = formatRoundedRupiah(purchase.total),
                                status = status,
                                footerText = heroFooter,
                                secondaryFooterText = dueFooter,
                                secondaryFooterColor = if (isOverdue) colors.merah else colors.teksKedua,
                                colors = colors,
                                testTag = "detail-nota-hero",
                            )

                            purchase.void?.let { DetailNotaVoidInfo(void = it, today = state.today, colors = colors) }
                            if (state.isVoided) {
                                DetailNotaVoidResult(
                                    purchase = purchase,
                                    stockAfter = void.stockAfter,
                                    canAdjustStock = canVoid,
                                    onAdjustStock = voidActions.onAdjustStock,
                                    colors = colors,
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DetailSectionTitle(
                                    title = "Barang",
                                    trailing = "${purchase.items.size} macam",
                                    colors = colors,
                                )
                                ListCard(colors = colors) {
                                    purchase.items.forEachIndexed { idx, item ->
                                        if (idx > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = item.productName.ifBlank { "Produk" },
                                                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val unitPart = item.unitSymbol.takeIf(String::isNotBlank)?.let { " $it" }.orEmpty()
                                                Text(
                                                    text = "${formatQtyClean(item.quantity)}$unitPart × ${formatRoundedRupiah(item.priceAtTransaction)}",
                                                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                                                )
                                            }
                                            Text(
                                                text = formatRoundedRupiah(item.subtotal),
                                                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DetailSectionTitle(title = "Info nota", colors = colors)
                                val infoRows = buildList {
                                    add("Supplier" to purchase.supplierName.ifBlank { "Supplier" })
                                    add("Tanggal diterima" to formatRelativeDateTime(purchase.receivedAt.ifBlank { purchase.createdAt }, state.today))
                                    add("Metode" to if (isUnpaid && purchase.paymentMethod.isNullOrBlank()) "Tempo" else formatPaymentMethodId(purchase.paymentMethod))
                                    add("No. nota" to notaNumber)
                                    if (purchase.purchaseNumber.isNotBlank() && purchase.purchaseNumber != notaNumber) {
                                        add("No. pembelian" to purchase.purchaseNumber)
                                    }
                                    purchase.notes?.trim()?.takeIf(String::isNotBlank)?.let {
                                        add("Catatan" to it)
                                    }
                                }
                                DetailKeyValueCard(
                                    rows = infoRows,
                                    clickableLabel = "Supplier",
                                    onClickableRowClick = { onSupplierClick(purchase.supplierId, isUnpaid) },
                                    colors = colors,
                                )
                            }

                            if (canVoid && !showRecordAgainBar) {
                                DetailNotaCorrection(
                                    isVoided = state.isVoided,
                                    onVoid = voidActions.onOpen,
                                    onRecordAgain = voidActions.onRecordAgain,
                                    colors = colors,
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }

            if (showPayDebtBar) {
                DetailNotaBottomBar(
                    label = "Bayar hutang",
                    icon = Icons.Outlined.Wallet,
                    gutter = gutter,
                    colors = colors,
                    testTag = "detail-nota-pay-debt-btn",
                    onClick = { onPayDebtClick(purchase.supplierId, state.payableId) },
                )
            } else if (showRecordAgainBar) {
                DetailNotaBottomBar(
                    label = "Catat ulang",
                    icon = Icons.Outlined.EditNote,
                    gutter = gutter,
                    colors = colors,
                    testTag = "detail-nota-record-again-btn",
                    onClick = voidActions.onRecordAgain,
                )
            }
        }

        if (void.isOpen && purchase != null && !state.isVoided) {
            VoidPurchaseDialog(
                purchase = purchase,
                remainingDebt = state.remainingAmount,
                state = void,
                actions = voidActions,
                colors = colors,
            )
        }

        if (!toastMessage.isNullOrBlank()) {
            KeuanganToast(
                message = toastMessage,
                isTablet = isTablet,
                colors = colors,
                testTag = "detail-nota-toast",
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}
