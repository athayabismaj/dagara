package id.dagara.app.ui.laporan.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.EmptyStateBlock
import id.dagara.app.ui.keuangan.shared.ListCard
import id.dagara.app.ui.keuangan.shared.SkeletonCard
import id.dagara.app.ui.keuangan.shared.SummaryOneRow
import id.dagara.app.ui.laporan.LaporanBadgeTone
import id.dagara.app.ui.laporan.LaporanUiState
import id.dagara.app.ui.laporan.aggregateCashierShiftRows
import id.dagara.app.ui.laporan.aggregateClosedShiftSummary
import id.dagara.app.ui.laporan.formatMinusRupiah
import id.dagara.app.ui.laporan.shiftDifferenceBadge
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlin.math.abs

@Composable
internal fun LaporanShiftTab(
    state: LaporanUiState,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onRetry: () -> Unit,
    onShowThisMonth: () -> Unit,
    onOpenKasHarian: () -> Unit,
) {
    if (state.isLoadingShift && state.cashSessionReport == null) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SummaryOneRow(
                leftLabel = "Kas dihitung",
                leftSub = "",
                rightAmount = "",
                rightSub = "",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-shift-summary",
                isLoading = true,
                reduceMotion = reduceMotion,
            )
            SkeletonCard(count = 4, gutter = gutter, colors = colors, reduceMotion = reduceMotion)
        }
        return
    }

    val error = state.shiftError
    if (error != null && state.cashSessionReport == null) {
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SummaryOneRow(
                leftLabel = "Kas dihitung",
                leftSub = state.periodCaption,
                rightAmount = formatRupiahFull(0L),
                rightSub = "Gagal dimuat",
                gutter = gutter,
                colors = colors,
                testTag = "laporan-shift-summary",
            )
            EmptyStateBlock(
                icon = KeuanganIcons.Alert,
                title = "Laporan shift gagal dimuat",
                message = error,
                actionLabel = "Coba lagi",
                onAction = onRetry,
                colors = colors,
                actionTestTag = "laporan-shift-error",
            )
        }
        return
    }

    val sessions = state.cashSessionReport?.sessions.orEmpty()
    val closed = aggregateClosedShiftSummary(sessions)
    val cashierRows = aggregateCashierShiftRows(sessions)
    val statusCaption = buildList {
        if (closed.closedCount > 0) add("${closed.closedCount} shift tutup")
        if (closed.openCount > 0) add("${closed.openCount} masih buka")
    }.joinToString(" · ").ifBlank { "Belum ada shift" }

    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SummaryOneRow(
            leftLabel = "Kas dihitung",
            leftSub = state.periodCaption,
            rightAmount = formatRupiahFull(closed.closingCash),
            rightSub = statusCaption,
            gutter = gutter,
            colors = colors,
            testTag = "laporan-shift-summary",
        )

        if (closed.closedCount == 0 && closed.openCount == 0) {
            LaporanEmptyState(
                icon = KeuanganIcons.ClipCheck,
                title = if (state.period == id.dagara.app.ui.laporan.LaporanPeriodOption.HARI_INI) {
                    "Belum ada shift hari ini"
                } else {
                    "Belum ada shift"
                },
                body = "Shift muncul di sini setelah kasir membuka shift di aplikasi kasir.",
                period = state.period,
                colors = colors,
                onShowThisMonth = onShowThisMonth,
                testTag = "laporan-shift-empty",
            )
            return@Column
        }

        if (closed.closedCount == 0) {
            LaporanFootnote(
                text = "${closed.openCount} shift masih buka. Hitungan kas muncul setelah shift ditutup.",
                gutter = gutter,
                colors = colors,
            )
            if (state.capabilities.canOpenKasHarian) {
                Box(modifier = Modifier.padding(horizontal = gutter)) {
                    ListCard(colors = colors) {
                        LaporanMoreButton(
                            text = "Buka Kas harian",
                            colors = colors,
                            showChevron = true,
                            onClick = onOpenKasHarian,
                            testTag = "laporan-shift-open-kas-harian",
                        )
                    }
                }
            }
            return@Column
        }

        Column {
            LaporanSectionHeader(title = "Hitungan kas", gutter = gutter, colors = colors)
            val diffText = when {
                closed.difference == 0L && closed.uncountedCount == closed.closedCount -> "Belum dihitung"
                closed.difference == 0L -> "Cocok"
                closed.difference < 0L -> "Kurang ${formatRupiahFull(abs(closed.difference))}"
                else -> "Lebih ${formatRupiahFull(closed.difference)}"
            }
            val diffColor = when {
                closed.difference < 0L -> colors.merah
                closed.difference > 0L -> colors.kuning
                else -> null
            }
            LaporanKeyValueCard(
                rows = listOf(
                    LaporanKvRow("Uang awal", formatRupiahFull(closed.openingCash)),
                    LaporanKvRow("Penjualan tunai", formatRupiahFull(closed.cashSales)),
                    LaporanKvRow(
                        "Cicilan piutang tunai",
                        formatRupiahFull(closed.cashInReceivable),
                        isZero = closed.cashInReceivable == 0L,
                    ),
                    LaporanKvRow("Kas masuk", formatRupiahFull(closed.manualCashIn), isZero = closed.manualCashIn == 0L),
                    LaporanKvRow(
                        "Pengeluaran",
                        formatMinusRupiah(closed.expenses),
                        isZero = closed.expenses == 0L,
                    ),
                    LaporanKvRow(
                        "Uang dikembalikan",
                        formatMinusRupiah(closed.cashOutReversal),
                        isZero = closed.cashOutReversal == 0L,
                    ),
                    LaporanKvRow("Kas seharusnya", formatRupiahFull(closed.expectedCash), isTotal = true),
                    LaporanKvRow("Kas dihitung kasir", formatRupiahFull(closed.closingCash)),
                    LaporanKvRow(
                        "Selisih",
                        diffText,
                        isZero = closed.difference == 0L,
                        valueColor = diffColor,
                    ),
                ),
                isTablet = isTablet,
                gutter = gutter,
                colors = colors,
                testTag = "laporan-shift-calc",
            )
            if (closed.uncountedCount > 0) {
                LaporanFootnote(
                    text = "Uang di ${closed.uncountedCount} shift susulan belum dihitung. Untuk sementara dianggap sama dengan kas seharusnya.",
                    gutter = gutter,
                    colors = colors,
                )
            }
            if (closed.openCount > 0) {
                LaporanFootnote(
                    text = "${closed.openCount} shift yang masih buka belum dihitung.",
                    gutter = gutter,
                    colors = colors,
                )
            }
        }

        if (cashierRows.isNotEmpty()) {
            Column {
                LaporanSectionHeader(
                    title = "Per kasir",
                    trailing = "${cashierRows.size} kasir",
                    gutter = gutter,
                    colors = colors,
                )
                Box(modifier = Modifier.padding(horizontal = gutter)) {
                    ListCard(colors = colors) {
                        cashierRows.forEachIndexed { index, row ->
                            if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                            val (statusText, statusTone) = shiftDifferenceBadge(row.difference, row.uncountedCount)
                            LaporanTwoColumnRow(
                                title = row.cashierName,
                                subtitle = "${row.sessionCount} shift · ${row.devicesLabel}",
                                amount = formatRupiahFull(row.closingCash),
                                statusText = statusText,
                                statusTone = statusTone,
                                showStatusDot = statusTone != LaporanBadgeTone.NEUTRAL,
                                isTablet = isTablet,
                                colors = colors,
                                testTag = "laporan-shift-cashier-${row.cashierId}",
                            )
                        }
                        if (state.capabilities.canOpenKasHarian) {
                            LaporanMoreButton(
                                text = "Buka Kas harian",
                                colors = colors,
                                showChevron = true,
                                onClick = onOpenKasHarian,
                                testTag = "laporan-shift-open-kas-harian",
                            )
                        }
                    }
                }
            }
        }
    }
}
