package id.dagara.app.ui.laporan.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.SummaryOneRow
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.segmentPillStyle
import id.dagara.app.ui.laporan.LaporanTagihanKind
import id.dagara.app.ui.laporan.LaporanUiState
import id.dagara.app.ui.laporan.activeAgingReport
import id.dagara.app.ui.laporan.agingPartyOverdueAmount
import id.dagara.app.ui.laporan.agingPartyStatusBadge
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun LaporanTagihanTab(
    state: LaporanUiState,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onSelectKind: (LaporanTagihanKind) -> Unit,
    onOpenCustomerDetail: (String) -> Unit,
    onOpenSupplierDetail: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val isPiutang = state.tagihanKind == LaporanTagihanKind.PIUTANG
    val summaryLabel = if (isPiutang) "Sisa piutang" else "Sisa hutang"
    val positionCaption = "Posisi ${formatDateWithYear(state.today)}"
    val report = activeAgingReport(state)

    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        TagihanKindSegmentBar(
            activeKind = state.tagihanKind,
            isTablet = isTablet,
            gutter = gutter,
            colors = colors,
            onSelect = onSelectKind,
        )

        if (state.isLoadingAging && report == null) {
            SummaryOneRow(
                leftLabel = summaryLabel,
                leftSub = positionCaption,
                rightAmount = "",
                rightSub = "",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-tagihan-summary",
                isLoading = true,
                leftSubIsLoading = false,
                reduceMotion = reduceMotion,
            )
            SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
            return@Column
        }

        val error = state.agingError
        if (error != null && report == null) {
            SummaryOneRow(
                leftLabel = summaryLabel,
                leftSub = positionCaption,
                rightAmount = formatRupiahFull(0L),
                rightSub = "Gagal dimuat",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-tagihan-summary",
            )
            EmptyStateBlock(
                icon = KeuanganIcons.Alert,
                title = "Laporan umur tagihan gagal dimuat",
                message = error,
                actionLabel = "Coba lagi",
                onAction = onRetry,
                colors = colors,
                actionTestTag = "laporan-tagihan-error",
            )
            return@Column
        }

        val activeParties = report?.parties.orEmpty()
            .filter { it.buckets.totalOutstanding > 0L }
            .sortedByDescending { it.buckets.totalOutstanding }
        val totals = report?.totals
        val totalOutstanding = totals?.totalOutstanding ?: 0L
        val docCount = totals?.documentCount ?: 0L
        val whoLabel = if (isPiutang) "pelanggan" else "supplier"

        SummaryOneRow(
            leftLabel = summaryLabel,
            leftSub = positionCaption,
            rightAmount = formatRupiahFull(totalOutstanding),
            rightSub = if (docCount > 0L) "$docCount nota · ${activeParties.size} $whoLabel" else "Tidak ada tagihan",
            gutter = gutter,
            colors = colors,
            testTag = "laporan-tagihan-summary",
        )

        if (activeParties.isEmpty() || totals == null) {
            EmptyStateBlock(
                icon = if (isPiutang) KeuanganIcons.Inbox else KeuanganIcons.Outbox,
                title = if (isPiutang) "Tidak ada piutang" else "Tidak ada hutang",
                message = if (isPiutang) {
                    "Semua pelanggan sudah lunas."
                } else {
                    "Semua tagihan supplier sudah dibayar."
                },
                actionLabel = null,
                onAction = null,
                colors = colors,
                actionTestTag = "laporan-tagihan-empty",
            )
            return@Column
        }

        Column {
            LaporanSectionHeader(
                title = if (isPiutang) "Umur piutang" else "Umur hutang",
                trailing = "Dari jatuh tempo",
                gutter = gutter,
                colors = colors,
            )
            LaporanKeyValueCard(
                rows = listOf(
                    LaporanKvRow("Belum jatuh tempo", formatRupiahFull(totals.current), isZero = totals.current == 0L),
                    LaporanKvRow("Lewat 1–30 hari", formatRupiahFull(totals.days1To30), isZero = totals.days1To30 == 0L),
                    LaporanKvRow("Lewat 31–60 hari", formatRupiahFull(totals.days31To60), isZero = totals.days31To60 == 0L),
                    LaporanKvRow("Lewat 61–90 hari", formatRupiahFull(totals.days61To90), isZero = totals.days61To90 == 0L),
                    LaporanKvRow("Lewat lebih dari 90 hari", formatRupiahFull(totals.over90), isZero = totals.over90 == 0L),
                    LaporanKvRow("Total", formatRupiahFull(totals.totalOutstanding), isTotal = true),
                ),
                isTablet = isTablet,
                gutter = gutter,
                colors = colors,
                testTag = "laporan-tagihan-aging-card",
            )
        }

        Column {
            LaporanSectionHeader(
                title = if (isPiutang) "Per pelanggan" else "Per supplier",
                trailing = "${activeParties.size} $whoLabel",
                gutter = gutter,
                colors = colors,
            )
            val canOpenDetail = if (isPiutang) {
                state.capabilities.canOpenReceivableDetail
            } else {
                state.capabilities.canOpenPayableDetail
            }
            Box(modifier = Modifier.padding(horizontal = gutter)) {
                ListCard(colors = colors) {
                    activeParties.forEachIndexed { index, party ->
                        if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        val overdue = agingPartyOverdueAmount(party)
                        val subtitle = if (overdue > 0L) {
                            "${party.buckets.documentCount} nota · lewat tempo ${formatRupiahFull(overdue)}"
                        } else {
                            "${party.buckets.documentCount} nota"
                        }
                        val (statusText, statusTone) = agingPartyStatusBadge(party)
                        LaporanTwoColumnRow(
                            title = party.partyName,
                            subtitle = subtitle,
                            amount = formatRupiahFull(party.buckets.totalOutstanding),
                            statusText = statusText,
                            statusTone = statusTone,
                            showStatusDot = statusTone != id.dagara.app.ui.laporan.LaporanBadgeTone.NEUTRAL,
                            showChevron = canOpenDetail,
                            subtitleMaxLines = 2,
                            isTablet = isTablet,
                            colors = colors,
                            onClick = if (canOpenDetail) {
                                {
                                    if (isPiutang) onOpenCustomerDetail(party.partyId)
                                    else onOpenSupplierDetail(party.partyId)
                                }
                            } else null,
                            testTag = "laporan-tagihan-party-${party.partyId}",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagihanKindSegmentBar(
    activeKind: LaporanTagihanKind,
    isTablet: Boolean,
    gutter: Dp,
    colors: DagaraColorTokens,
    onSelect: (LaporanTagihanKind) -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = gutter)) {
        Row(
            modifier = Modifier
                .let { if (isTablet) it.widthIn(max = 440.dp) else it }
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.disentuh)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            LaporanTagihanKind.entries.forEach { kind ->
                val isSelected = activeKind == kind
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .segmentPillStyle(active = isSelected, colors = colors)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelect(kind) },
                        )
                        .semantics {
                            role = Role.RadioButton
                            selected = isSelected
                        }
                        .testTag("laporan-tagihan-seg-${kind.key}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = kind.label,
                        style = keuanganTextStyle(
                            14.sp,
                            20.sp,
                            FontWeight.SemiBold,
                            if (isSelected) colors.teks else colors.teksKedua,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
