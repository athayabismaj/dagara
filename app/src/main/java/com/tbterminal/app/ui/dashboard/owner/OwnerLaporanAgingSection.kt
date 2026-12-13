package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.repository.v1.AgingBuckets
import com.tbterminal.app.data.repository.v1.AgingParty
import com.tbterminal.app.data.repository.v1.AgingReport
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerCardBorder
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite

internal enum class LaporanAgingKind(val label: String) {
    RECEIVABLES("Piutang pelanggan"),
    PAYABLES("Hutang supplier"),
}

@Composable
internal fun LaporanAgingSection(
    kind: LaporanAgingKind,
    report: AgingReport?,
    isLoading: Boolean,
    error: String?,
    onSelectKind: (LaporanAgingKind) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reports-v1-aging"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LaporanAgingKind.entries.forEach { item ->
                val selected = kind == item
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) BrandTint else SurfaceWhite)
                        .border(1.dp, if (selected) Brand else OwnerBorder, RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) { onSelectKind(item) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("reports-aging-kind-${item.name}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item.label,
                        style = ownerTextStyle(
                            13.sp,
                            18.sp,
                            if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            if (selected) Brand else Ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        when {
            isLoading && report == null -> LaporanLoadingSkeletons()
            error != null && report == null -> LaporanErrorCard(message = error, onRetry = onRetry)
            report == null -> LaporanEmptyCard(
                title = "Data aging belum tersedia",
                subtitle = "Muat ulang untuk melihat umur piutang atau hutang.",
            )
            else -> {
                LaporanSectionHeader(
                    title = "Ringkasan umur (${kind.label.lowercase()})",
                    trailingText = "Per ${formatLaporanShortDate(report.asOfDate)}",
                )
                AgingBucketsCard(buckets = report.totals)

                LaporanSectionHeader(
                    title = if (kind == LaporanAgingKind.RECEIVABLES) "Rincian per pelanggan" else "Rincian per supplier",
                    trailingText = "${report.parties.size} pihak",
                )
                if (report.parties.isEmpty()) {
                    LaporanEmptyCard(
                        title = "Tidak ada saldo beredar",
                        subtitle = "Tidak ada tagihan atau hutang aktif per ${formatLaporanShortDate(report.asOfDate)}.",
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceWhite)
                            .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp)),
                    ) {
                        report.parties.forEachIndexed { idx, party ->
                            if (idx > 0) V1Divider()
                            AgingPartyRow(party = party)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgingBucketsCard(buckets: AgingBuckets) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerCardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        V1MetricRow("Total dokumen aktif", "${buckets.documentCount} nota")
        V1Divider()
        V1MetricRow("Belum jatuh tempo", formatRupiahWhole(buckets.current), valueColor = OwnerGreenInk)
        V1Divider()
        V1MetricRow("Lewat 1–30 hari", formatRupiahWhole(buckets.days1To30), valueColor = OwnerAmberInk)
        V1Divider()
        V1MetricRow("Lewat 31–60 hari", formatRupiahWhole(buckets.days31To60), valueColor = OwnerAmberInk)
        V1Divider()
        V1MetricRow("Lewat 61–90 hari", formatRupiahWhole(buckets.days61To90), valueColor = FieldErrorColor)
        V1Divider()
        V1MetricRow("Lewat > 90 hari", formatRupiahWhole(buckets.over90), valueColor = FieldErrorColor)
        V1Divider()
        V1MetricRow(
            label = "Total sisa beredar",
            value = formatRupiahWhole(buckets.totalOutstanding),
            bold = true,
        )
    }
}

@Composable
private fun AgingPartyRow(party: AgingParty) {
    val b = party.buckets
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("reports-aging-party-${party.partyCode}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = party.partyName,
                    style = ownerTextStyle(14.5.sp, 19.sp, FontWeight.SemiBold, OwnerTextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${party.partyCode} · ${b.documentCount} nota",
                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, OwnerTextMuted, tabularNumbers = true),
                )
            }
            Text(
                text = formatRupiahWhole(b.totalOutstanding),
                style = ownerTextStyle(14.5.sp, 19.sp, FontWeight.Bold, OwnerTextPrimary, tabularNumbers = true),
            )
        }
        val overdueTotal = b.days1To30 + b.days31To60 + b.days61To90 + b.over90
        Text(
            text = "Belum JT ${formatRupiahWhole(b.current)} · Lewat JT ${formatRupiahWhole(overdueTotal)} (>90h: ${formatRupiahWhole(b.over90)})",
            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, if (overdueTotal > 0L) OwnerAmberInk else OwnerTextMuted, tabularNumbers = true),
        )
    }
}
