package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberDeep
import id.dagara.app.ui.theme.OwnerAmberMenuInk
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerPositiveGreen
import id.dagara.app.ui.theme.OwnerTabletLine
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary

private val KeuanganChevronColor = Color(0xFF3A3D3B)
internal val KeuanganHeroSoftText = Color(0xFFCFE5DB)

@Immutable
internal data class KeuanganMenuRowModel(
    val id: KeuanganActionId,
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val isAmber: Boolean = false
)

@Immutable
internal data class KeuanganMenuGroupModel(
    val title: String,
    val items: List<KeuanganMenuRowModel>
)

internal fun buildKeuanganHeaderStats(
    state: KeuanganUiState,
    onActionClick: (KeuanganActionId) -> Unit
): List<GreenHeaderStatSpec> = listOf(
    GreenHeaderStatSpec(
        label = "Kas hari ini",
        value = when {
            state.loading -> "—"
            state.balanceHidden -> "Rp ••••••"
            else -> formatKeuanganCashDelta(state.todayCashInflow)
        },
        valueColor = OwnerPositiveGreen
    ),
    GreenHeaderStatSpec(
        label = "Piutang aktif",
        value = when {
            state.loading -> "—"
            state.balanceHidden -> "Rp ••••••"
            else -> formatKeuanganHeroMetric(state.activeReceivables)
        },
        valueColor = OnBrand,
        onClick = { onActionClick(KeuanganActionId.RECEIVABLES) },
        testTag = "keuangan-stat-receivables"
    ),
    GreenHeaderStatSpec(
        label = "Hutang tempo",
        value = when {
            state.loading -> "—"
            state.balanceHidden -> "Rp ••••••"
            else -> formatKeuanganHeroMetric(state.duePayables)
        },
        valueColor = OnBrand,
        onClick = { onActionClick(KeuanganActionId.SUPPLIER_DEBTS) },
        testTag = "keuangan-stat-payables"
    )
)

internal fun buildKeuanganMenuGroups(state: KeuanganUiState): List<KeuanganMenuGroupModel> {
    val sessionSubtitle = if (state.hasActiveSession) "Sesi aktif" else "Sesi ditutup"
    val expenseSubtitle = if (state.balanceHidden) {
        "Hari ini Rp ••••••"
    } else {
        "Hari ini ${formatRupiahSpaced(state.todayExpensesTotal)}"
    }
    val receivableSubtitle = if (state.balanceHidden) {
        "${state.receivableNotesCount} nota · Rp ••••••"
    } else {
        "${state.receivableNotesCount} nota · ${formatRupiahSpaced(state.activeReceivables)}"
    }
    val payableSubtitle = if (state.balanceHidden) {
        "${state.payableNotesCount} nota · Rp ••••••"
    } else {
        "${state.payableNotesCount} nota · ${formatRupiahSpaced(state.duePayables)}"
    }

    return listOf(
        KeuanganMenuGroupModel(
            title = "Kas & pengeluaran",
            items = listOf(
                KeuanganMenuRowModel(
                    id = KeuanganActionId.DAILY_CASH,
                    title = "Kas harian",
                    subtitle = sessionSubtitle,
                    icon = OwnerIcons.ClipboardCheck
                ),
                KeuanganMenuRowModel(
                    id = KeuanganActionId.CASH_EXPENSES,
                    title = "Pengeluaran kas",
                    subtitle = expenseSubtitle,
                    icon = OwnerIcons.Banknote,
                    isAmber = true
                )
            )
        ),
        KeuanganMenuGroupModel(
            title = "Piutang & hutang",
            items = listOf(
                KeuanganMenuRowModel(
                    id = KeuanganActionId.RECEIVABLES,
                    title = "Piutang pelanggan",
                    subtitle = receivableSubtitle,
                    icon = OwnerIcons.Banknote
                ),
                KeuanganMenuRowModel(
                    id = KeuanganActionId.RECEIVABLE_PAYMENTS,
                    title = "Pembayaran piutang",
                    subtitle = null,
                    icon = OwnerIcons.CreditCard
                ),
                KeuanganMenuRowModel(
                    id = KeuanganActionId.SUPPLIER_DEBTS,
                    title = "Hutang supplier",
                    subtitle = payableSubtitle,
                    icon = OwnerIcons.Wallet,
                    isAmber = true
                )
            )
        ),
        KeuanganMenuGroupModel(
            title = "Laporan & analitik",
            items = listOf(
                KeuanganMenuRowModel(
                    id = KeuanganActionId.FINANCE_REPORTS,
                    title = "Laporan bisnis & penjualan",
                    subtitle = null,
                    icon = OwnerIcons.TrendLineUp
                )
            )
        )
    )
}

/**
 * Seksi daftar menu Keuangan adaptif:
 * - HP: judul 17sp (padding kiri 21dp), ikon polos 26dp, tinggi baris min 78dp, garis pemisah dari teks (75dp).
 * - Tablet: judul 16sp, ikon polos 22dp di kotak 40dp tanpa lingkaran latar, tinggi baris min 72dp, garis pemisah dari teks (52dp).
 */
@Composable
internal fun KeuanganMenuSection(
    group: KeuanganMenuGroupModel,
    isTablet: Boolean,
    onActionClick: (KeuanganActionId) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = group.title,
            style = ownerTextStyle(
                fontSize = if (isTablet) 16.sp else 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            modifier = Modifier
                .then(
                    if (isTablet) {
                        Modifier.padding(bottom = 4.dp)
                    } else {
                        Modifier.padding(start = 21.dp, end = 21.dp, bottom = 8.dp)
                    }
                )
                .semantics { heading() }
        )

        group.items.forEachIndexed { index, item ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (isTablet) 52.dp else 75.dp,
                            end = if (isTablet) 0.dp else 21.dp
                        )
                        .height(1.dp)
                        .background(if (isTablet) OwnerTabletLine else OwnerLine)
                )
            }
            KeuanganMenuRow(
                item = item,
                isTablet = isTablet,
                onClick = { onActionClick(item.id) }
            )
        }
    }
}

@Composable
private fun KeuanganMenuRow(
    item: KeuanganMenuRowModel,
    isTablet: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = if (item.subtitle != null) "${item.title}, ${item.subtitle}" else item.title
    val phoneTint = if (item.isAmber) OwnerAmberMenuInk else OwnerGreenInk
    val tabletIconTint = if (item.isAmber) OwnerAmberDeep else OwnerGreenInk

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (isTablet) 72.dp else 78.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(
                start = if (isTablet) 0.dp else 28.dp,
                end = if (isTablet) 0.dp else 16.dp,
                top = 14.dp,
                bottom = 14.dp
            )
            .testTag("keuangan-menu-${item.id.name}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isTablet) {
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = item.icon,
                    tint = tabletIconTint,
                    size = 22.dp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        } else {
            OwnerVectorIcon(
                imageVector = item.icon,
                tint = phoneTint,
                size = 26.dp
            )
            Spacer(modifier = Modifier.width(21.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(if (isTablet) 3.dp else 6.dp)
        ) {
            Text(
                text = item.title,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = OwnerTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.subtitle != null) {
                Text(
                    text = item.subtitle,
                    style = ownerTextStyle(
                        fontSize = if (isTablet) 13.sp else 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerTextMuted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        OwnerVectorIcon(
            imageVector = OwnerIcons.ChevronRight,
            tint = KeuanganChevronColor,
            size = if (isTablet) 20.dp else 22.dp
        )
    }
}
