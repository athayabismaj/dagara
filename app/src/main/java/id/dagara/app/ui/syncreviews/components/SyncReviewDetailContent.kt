package id.dagara.app.ui.syncreviews.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.SyncReviewSale
import id.dagara.app.data.repository.v1.SyncReviewSaleItem
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.DetailKeyValueList
import id.dagara.app.ui.keuangan.shared.DetailSectionBlock
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.keuangan.shared.paymentMethodDisplay
import id.dagara.app.ui.keuangan.shared.parseLocalDateTime
import id.dagara.app.ui.syncreviews.STOCK_UNCHECKED_NOTE
import id.dagara.app.ui.syncreviews.SyncReviewDetailState
import id.dagara.app.ui.syncreviews.SyncReviewIssue
import id.dagara.app.ui.syncreviews.SyncReviewIssueKind
import id.dagara.app.ui.syncreviews.SyncReviewStockCheck
import id.dagara.app.ui.syncreviews.countedAfterSaleText
import id.dagara.app.ui.syncreviews.decisionResultLines
import id.dagara.app.ui.syncreviews.isPending
import id.dagara.app.ui.syncreviews.itemQuantityText
import id.dagara.app.ui.syncreviews.recordedDateNote
import id.dagara.app.ui.syncreviews.recordedDateText
import id.dagara.app.ui.syncreviews.syncReviewStatusLabel
import id.dagara.app.ui.theme.DagaraColorTokens

/** Isi tinjauan: sebab, hasil keputusan, lalu semua data yang masih terbaca supaya bisa dicatat manual. */
@Composable
internal fun SyncReviewDetailContent(
    state: SyncReviewDetailState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onAdjustStock: (productId: String, outletId: String?) -> Unit,
    onRecheckStock: () -> Unit,
) {
    val review = state.review
    val summary = review.summary
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!review.isPending) DecisionNotice(state, colors)
        state.issue?.let { SyncReviewIssueNotice(it, state, colors, onAdjustStock) }
        if (review.isPending) {
            ReviewNotice(
                title = summary.reason.label,
                message = listOfNotNull(summary.reason.note, summary.explanation).joinToString("\n").ifBlank { null },
                tone = ReviewNoticeTone.WARNING,
                colors = colors,
                testTag = "sync-review-reason",
                points = summary.problems,
            )
            if (review.customerMadeAsContractor) ContractorNotice(colors)
            SyncReviewStockNotices(state, colors, onAdjustStock, onRecheckStock)
        }
    }

    DetailSectionBlock(title = "Ringkasan", isTablet = isTablet, colors = colors, showTopDividerOnPhone = false) {
        DetailKeyValueList(rows = summaryRows(review), isTablet = isTablet, colors = colors, emphasizedIndices = setOf(0))
        recordedDateNote(summary.recordedTime)?.let {
            Text(
                it,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                modifier = Modifier.padding(horizontal = if (isTablet) 16.dp else 0.dp, vertical = 8.dp).testTag("sync-review-date-note"),
            )
        }
    }
    longTextRows(review).forEach { (label, text) ->
        DetailSectionBlock(title = label, isTablet = isTablet, colors = colors) {
            Text(
                text,
                style = keuanganTextStyle(14.sp, 20.sp, color = colors.teks),
                modifier = Modifier.padding(horizontal = if (isTablet) 16.dp else 0.dp, vertical = 8.dp),
            )
        }
    }
    summary.sale?.takeIf { it.items.isNotEmpty() }?.let { sale ->
        SaleItems(sale, state, isTablet, colors, onAdjustStock)
        PaymentRows(sale, isTablet, colors)
    }
    if (summary.priceDiffs.isNotEmpty()) {
        DetailSectionBlock(title = "Perbedaan nilai", isTablet = isTablet, colors = colors) {
            DetailKeyValueList(
                rows = summary.priceDiffs.map { it.label to "Kasir ${it.clientValue}\nServer ${it.serverValue}" },
                isTablet = isTablet,
                colors = colors,
            )
        }
    }
}

/** Teks panjang ditampilkan utuh, karena bisa jadi satu-satunya salinan untuk dicatat manual. */
private val longTextLabels = setOf("Keterangan", "Catatan")

private fun longTextRows(review: OwnerSyncReviewItem): List<Pair<String, String>> =
    review.summary.payloadSummary.filter { it.label in longTextLabels }.map { it.label to it.value }

private fun summaryRows(review: OwnerSyncReviewItem): List<Pair<String, String>> {
    val summary = review.summary
    val shown = longTextLabels + setOf("Nominal", "Total", "Waktu di HP kasir")
    return listOf(
        "Nominal" to (summary.amount?.let(::formatRupiahFull) ?: "Tidak terbaca"),
        (if (summary.sale != null) "Tanggal jual" else "Tanggal") to recordedDateText(summary.recordedTime),
        "Kasir" to review.cashierName.trim().ifEmpty { "Kasir" },
    ) + listOfNotNull(summary.sale?.customerName?.let { "Pelanggan" to it }) +
        summary.payloadSummary.filter { it.label !in shown }.map { it.label to it.value } +
        listOfNotNull(parseLocalDateTime(review.createdAt)?.let { "Diterima server" to formatDateWithYear(it.toLocalDate()) })
}

@Composable
private fun DecisionNotice(state: SyncReviewDetailState, colors: DagaraColorTokens) {
    val review = state.review
    val by = review.resolvedByName?.trim()?.takeIf(String::isNotEmpty)
    val at = parseLocalDateTime(review.resolvedAt)?.toLocalDate()?.let(::formatDateWithYear)
    val who = listOfNotNull(by?.let { "Diputuskan $it" } ?: at?.let { "Diputuskan" }, at).joinToString(" · ")
    val isAccepted = review.status.trim().uppercase() == "ACCEPTED"
    ReviewNotice(
        title = syncReviewStatusLabel(review.status),
        message = listOfNotNull(who.ifBlank { null }, review.resolutionNote?.trim()?.takeIf(String::isNotEmpty)?.let { "Catatan: $it" })
            .joinToString("\n").ifBlank { null },
        tone = if (isAccepted) ReviewNoticeTone.SUCCESS else ReviewNoticeTone.INFO,
        colors = colors,
        testTag = "sync-review-decision",
        points = state.result?.let(::decisionResultLines).orEmpty(),
    )
}

@Composable
internal fun SyncReviewIssueNotice(
    issue: SyncReviewIssue,
    state: SyncReviewDetailState,
    colors: DagaraColorTokens,
    onAdjustStock: (productId: String, outletId: String?) -> Unit,
) {
    val title = when (issue.kind) {
        SyncReviewIssueKind.UNCERTAIN -> "Belum pasti tercatat"
        SyncReviewIssueKind.NEEDS_CUSTOMER -> "Pilih pelanggan dulu"
        SyncReviewIssueKind.STOCK_SHORT -> "Stok kurang"
        SyncReviewIssueKind.NOT_ACCEPTABLE -> "Tidak bisa diterima"
        SyncReviewIssueKind.ALREADY_DECIDED -> "Sudah diputuskan"
        SyncReviewIssueKind.INVALID_NOTE, SyncReviewIssueKind.NOT_FOUND, SyncReviewIssueKind.TRY_AGAIN -> "Belum tercatat"
    }
    val tone = when (issue.kind) {
        SyncReviewIssueKind.ALREADY_DECIDED, SyncReviewIssueKind.NEEDS_CUSTOMER -> ReviewNoticeTone.INFO
        SyncReviewIssueKind.UNCERTAIN, SyncReviewIssueKind.STOCK_SHORT -> ReviewNoticeTone.WARNING
        else -> ReviewNoticeTone.DANGER
    }
    ReviewNotice(title, issue.message, tone, colors, testTag = "sync-review-issue", points = issue.points) {
        issue.shortages.forEach { row ->
            Text(
                "${row.name}: ada ${row.available}, perlu ${row.requested}",
                style = keuanganTextStyle(13.sp, 19.sp, FontWeight.Medium, colors.teks),
            )
            AdjustStockLink(row.productId, row.name, state, colors, onAdjustStock)
        }
    }
}

@Composable
internal fun SyncReviewStockNotices(
    state: SyncReviewDetailState,
    colors: DagaraColorTokens,
    onAdjustStock: (productId: String, outletId: String?) -> Unit,
    onRecheckStock: () -> Unit,
) {
    when (val check = state.stockCheck) {
        SyncReviewStockCheck.NotNeeded -> Unit
        SyncReviewStockCheck.Loading -> Text(
            "Memeriksa riwayat opname…",
            style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            modifier = Modifier.testTag("sync-review-stock-loading"),
        )
        is SyncReviewStockCheck.Done -> {
            check.counted.forEach { item ->
                val alreadyAdjusted = item.productId in state.adjustedProductIds
                ReviewNotice(
                    title = if (alreadyAdjusted) "Stok ${item.name} baru kamu sesuaikan" else "Stok bisa terpotong dua kali",
                    message = if (alreadyAdjusted) "Lanjut terima bila stoknya sudah kamu naikkan." else countedAfterSaleText(item),
                    tone = if (alreadyAdjusted) ReviewNoticeTone.INFO else ReviewNoticeTone.WARNING,
                    colors = colors,
                    testTag = "sync-review-counted-${item.productId}",
                ) {
                    if (!alreadyAdjusted) {
                        Text(
                            "Lewati bila stoknya sudah kamu naikkan.",
                            style = keuanganTextStyle(13.sp, 19.sp, color = colors.teks),
                        )
                        AdjustStockLink(item.productId, item.name, state, colors, onAdjustStock)
                    }
                }
            }
            if (check.unchecked.isNotEmpty()) {
                ReviewNotice(
                    title = "Stok belum bisa diperiksa",
                    message = STOCK_UNCHECKED_NOTE,
                    tone = ReviewNoticeTone.WARNING,
                    colors = colors,
                    testTag = "sync-review-stock-unchecked",
                    points = check.unchecked,
                ) {
                    ReviewTextLink("Periksa stok lagi", colors, "sync-review-stock-recheck", onClick = onRecheckStock)
                }
            }
        }
    }
}

@Composable
private fun AdjustStockLink(
    productId: String,
    name: String,
    state: SyncReviewDetailState,
    colors: DagaraColorTokens,
    onAdjustStock: (productId: String, outletId: String?) -> Unit,
) {
    val outletId = (state.stockCheck as? SyncReviewStockCheck.Done)?.outletId
    ReviewTextLink(
        label = "Sesuaikan stok",
        colors = colors,
        testTag = "sync-review-adjust-$productId",
        enabled = !state.isBusy,
        accessibilityLabel = "Sesuaikan stok $name",
        onClick = { onAdjustStock(productId, outletId) },
    )
}

@Composable
private fun ContractorNotice(colors: DagaraColorTokens) {
    ReviewNotice(
        title = "Pelanggan ini aslinya dibuat sebagai kontraktor",
        message = "Kasir membuatnya saat offline, dan pembeli sudah membayar harga kontraktor. Pilih Terima untuk memakai harga " +
            "yang sudah dibayar. Bila memang kontraktor, tandai juga di data pelanggannya.",
        tone = ReviewNoticeTone.INFO,
        colors = colors,
        testTag = "sync-review-contractor-note",
    )
}

@Composable
private fun SaleItems(
    sale: SyncReviewSale,
    state: SyncReviewDetailState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onAdjustStock: (productId: String, outletId: String?) -> Unit,
) {
    val offersAdjustment = state.review.isPending && state.review.summary.reason.needsStockAdjustment
    DetailSectionBlock(title = "Barang", isTablet = isTablet, colors = colors) {
        sale.items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTablet) 16.dp else 0.dp, vertical = 10.dp)
                    .testTag("sync-review-item-$index"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SaleItemRow(item, colors)
                if (offersAdjustment && item.foundOnServer) {
                    AdjustStockLink(item.productId, item.name ?: "barang ini", state, colors, onAdjustStock)
                }
            }
        }
    }
}

@Composable
private fun SaleItemRow(item: SyncReviewSaleItem, colors: DagaraColorTokens) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            item.name ?: "Barang tanpa nama",
            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
            modifier = Modifier.weight(1f),
        )
        Text(
            formatRupiahFull(item.subtotal),
            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
            textAlign = TextAlign.End,
        )
    }
    val discount = item.discountAmount.takeIf { it > 0L }?.let { "Diskon ${formatRupiahFull(it)}" }
    Text(
        listOfNotNull(itemQuantityText(item.quantity, item.unitSymbol), discount, item.note).joinToString(" · "),
        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
    )
    if (!item.foundOnServer) {
        Text("Tidak ada di daftar produk", style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah))
    }
}

@Composable
private fun PaymentRows(sale: SyncReviewSale, isTablet: Boolean, colors: DagaraColorTokens) {
    val rows = sale.payments.map { payment ->
        paymentMethodDisplay(payment.method) to
            listOfNotNull(formatRupiahFull(payment.amount), payment.reference).joinToString("\n")
    } + listOfNotNull(
        sale.changeAmount.takeIf { it > 0L }?.let { "Kembali" to formatRupiahFull(it) },
        sale.remainingAmount.takeIf { it > 0L }?.let { "Sisa tagihan" to formatRupiahFull(it) },
        "Total" to formatRupiahFull(sale.total),
    )
    DetailSectionBlock(title = "Pembayaran", isTablet = isTablet, colors = colors) {
        DetailKeyValueList(rows = rows, isTablet = isTablet, colors = colors, emphasizedIndices = setOf(rows.lastIndex))
    }
}
