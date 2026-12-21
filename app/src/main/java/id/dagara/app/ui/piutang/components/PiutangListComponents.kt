package id.dagara.app.ui.piutang.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.KeuanganSpeedDialFab
import id.dagara.app.ui.keuangan.shared.KeuanganSpeedDialOption
import id.dagara.app.ui.keuangan.shared.KeuanganTabletHeaderActions
import id.dagara.app.ui.keuangan.shared.KeuanganTabletMoreItem
import id.dagara.app.ui.keuangan.shared.TagihanPartyRow
import id.dagara.app.ui.keuangan.shared.TagihanPaymentRow
import id.dagara.app.ui.keuangan.shared.TagihanSummaryRow
import id.dagara.app.ui.piutang.toPartyRowModel
import id.dagara.app.ui.piutang.toPaymentRowModel
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun PiutangTagihanSummaryRow(
    count: Int,
    totalRemaining: Long,
    sortLabel: String,
    gutter: Dp,
    colors: DagaraColorTokens,
    onToggleSort: () -> Unit,
) {
    TagihanSummaryRow(
        count = count,
        partyUnit = "pelanggan",
        totalRemaining = totalRemaining,
        sortLabel = sortLabel,
        gutter = gutter,
        colors = colors,
        summaryTestTag = "piutang-tagihan-summary",
        sortTestTag = "piutang-sort-toggle",
        onToggleSort = onToggleSort,
    )
}

@Composable
internal fun PiutangCustomerRow(
    summary: CustomerReceivableSummary,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    TagihanPartyRow(
        model = summary.toPartyRowModel(today),
        isTablet = isTablet,
        colors = colors,
        testTag = "piutang-customer-row-${summary.customerId}",
        onClick = onClick,
    )
}

@Composable
internal fun PiutangPaymentRow(
    payment: ReceivablePaymentHistory,
    today: LocalDate,
    isTablet: Boolean,
    showCustomerName: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    TagihanPaymentRow(
        model = payment.toPaymentRowModel(),
        today = today,
        isTablet = isTablet,
        showPartyName = showCustomerName,
        colors = colors,
        testTag = "piutang-payment-row-${payment.id}",
        onClick = onClick,
    )
}

@Composable
internal fun PiutangTabletHeaderActions(
    canManage: Boolean,
    moreMenuExpanded: Boolean,
    colors: DagaraColorTokens,
    onQuickBillClick: () -> Unit,
    onToggleMoreMenu: () -> Unit,
    onDismissMoreMenu: () -> Unit,
    onAdjustmentClick: () -> Unit,
    onOpeningBalanceClick: () -> Unit,
) {
    val moreItems = if (canManage) {
        listOf(
            KeuanganTabletMoreItem(
                label = "Penyesuaian",
                icon = KeuanganIcons.Sliders,
                testTag = "piutang-menu-adjustment",
                onClick = onAdjustmentClick,
            ),
            KeuanganTabletMoreItem(
                label = "Saldo awal",
                icon = KeuanganIcons.Flag,
                testTag = "piutang-menu-opening-balance",
                onClick = onOpeningBalanceClick,
            ),
        )
    } else {
        emptyList()
    }
    KeuanganTabletHeaderActions(
        primaryLabel = "Tagih cepat",
        primaryIcon = KeuanganIcons.Bill,
        primaryTestTag = "piutang-header-quick-bill",
        moreItems = moreItems,
        moreMenuExpanded = moreMenuExpanded,
        moreButtonTestTag = "piutang-header-more",
        colors = colors,
        onPrimaryClick = onQuickBillClick,
        onToggleMoreMenu = onToggleMoreMenu,
        onDismissMoreMenu = onDismissMoreMenu,
    )
}

@Composable
internal fun PiutangSpeedDialFab(
    canManage: Boolean,
    expanded: Boolean,
    bottomPadding: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onToggle: () -> Unit,
    onQuickBill: () -> Unit,
    onAdjustment: () -> Unit,
    onOpeningBalance: () -> Unit,
) {
    val options = if (canManage) {
        listOf(
            KeuanganSpeedDialOption(
                label = "Saldo awal",
                icon = KeuanganIcons.Flag,
                testTag = "piutang-fab-opening-balance",
                onClick = onOpeningBalance,
            ),
            KeuanganSpeedDialOption(
                label = "Penyesuaian",
                icon = KeuanganIcons.Sliders,
                testTag = "piutang-fab-adjustment",
                onClick = onAdjustment,
            ),
            KeuanganSpeedDialOption(
                label = "Tagih cepat",
                icon = KeuanganIcons.Bill,
                testTag = "piutang-fab-quick-bill",
                onClick = onQuickBill,
            ),
        )
    } else {
        emptyList()
    }
    KeuanganSpeedDialFab(
        options = options,
        singleActionIcon = KeuanganIcons.Bill,
        fabContentDescription = if (canManage) {
            "Tambah: tagih cepat, penyesuaian, saldo awal"
        } else {
            "Tagih cepat lewat WhatsApp"
        },
        expanded = expanded,
        bottomPadding = bottomPadding,
        reduceMotion = reduceMotion,
        colors = colors,
        fabTestTag = "piutang-fab",
        scrimTestTag = "piutang-fab-scrim",
        onToggle = onToggle,
        onSingleAction = onQuickBill,
    )
}
