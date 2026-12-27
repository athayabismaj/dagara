package id.dagara.app.ui.kasir.pelanggan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.Customer
import id.dagara.app.ui.common.LocalBusinessZone
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.keranjang.components.kindText
import id.dagara.app.ui.kasir.shared.initialsOf
import id.dagara.app.ui.kasir.shared.DetailCard
import id.dagara.app.ui.kasir.shared.DetailHeading
import id.dagara.app.ui.kasir.shared.DetailLine
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirListRow
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.keuangan.shared.KeuanganDateTile
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.dateIn
import id.dagara.app.ui.keuangan.shared.formatTimeDot
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.formatRoundedRupiah
import id.dagara.app.ui.transaksi.formatSaleMethodsLabel
import id.dagara.app.ui.transaksi.resolveSaleStatusDisplay
import java.math.BigDecimal
import java.time.LocalDate

internal class PelangganDetailActions(
    val onUseInCart: (Customer) -> Unit = {},
    /** `null` bila akun ini tidak boleh membuka Piutang. */
    val onOpenReceivable: ((Customer) -> Unit)? = null,
    val onOpenSale: (CashTransaction) -> Unit = {},
    val onRetrySales: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

@Composable
internal fun PelangganDetailSheet(
    detail: PelangganDetail,
    today: LocalDate,
    actions: PelangganDetailActions,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val customer = detail.customer
    KasirSheet(
        title = "Detail pelanggan",
        testTag = "pelanggan-detail",
        onDismiss = actions.onDismiss,
        colors = colors,
        footer = {
            PrimarySheetButton("Pakai di keranjang", enabled = true, colors, { actions.onUseInCart(customer) }, "pelanggan-pakai", modifier = Modifier.weight(1f))
        },
    ) {
        DetailHeading(customer.name, customer.kindText(), colors) {
            Text(initialsOf(customer.name), style = berandaTextStyle(16.sp, 22.sp, FontWeight.Bold, colors.hijau))
        }
        if (customer.isUnsent) KasirFieldNote("Belum terkirim. Tersimpan di HP ini dan dikirim saat tersambung.", "pelanggan-belum-terkirim", colors)
        DetailCard(
            listOf(
                { DetailLine("Telepon", customer.phone?.trim()?.ifEmpty { null } ?: EMPTY_FIELD, colors, Modifier.testTag("pelanggan-telepon")) },
                { DetailLine("Alamat", customer.address?.trim()?.ifEmpty { null } ?: EMPTY_FIELD, colors, Modifier.testTag("pelanggan-alamat")) },
                { ReceivableLine(customer, actions.onOpenReceivable, colors) },
            ),
            colors,
        )
        Text(
            "Belanja terakhir lewat kamu",
            style = berandaTextStyle(15.sp, 22.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(top = 4.dp).semantics { heading() },
        )
        LastSales(detail.sales, today, actions, colors)
    }
}

@Composable
private fun ReceivableLine(customer: Customer, onOpen: ((Customer) -> Unit)?, colors: DagaraColorTokens) {
    val amount = customer.outstandingAmount
    val hasDebt = amount != null && amount.signum() > 0
    DetailLine(
        label = "Piutang",
        value = when {
            amount == null -> "Belum diketahui"
            hasDebt -> formatRoundedRupiah(amount)
            else -> "Tidak ada"
        },
        colors = colors,
        modifier = Modifier.testTag("pelanggan-piutang"),
        onClick = if (hasDebt && onOpen != null) { { onOpen(customer) } } else null,
    )
}

@Composable
private fun LastSales(sales: BelanjaTerakhir, today: LocalDate, actions: PelangganDetailActions, colors: DagaraColorTokens) {
    when (sales) {
        BelanjaTerakhir.Loading -> SkeletonBox(
            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("pelanggan-belanja-memuat"), shape = RoundedCornerShape(12.dp),
        )
        BelanjaTerakhir.NotSentYet ->
            KasirFieldNote("Belanjanya terlihat setelah pelanggan ini terkirim.", "pelanggan-belanja-belum", colors)
        is BelanjaTerakhir.Failed -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                sales.message,
                style = berandaTextStyle(14.sp, 20.sp, color = colors.teksKedua),
                modifier = Modifier.weight(1f).testTag("pelanggan-belanja-gagal"),
            )
            KasirOutlineButton("Coba lagi", actions.onRetrySales, "pelanggan-belanja-coba", colors)
        }
        is BelanjaTerakhir.Loaded -> if (sales.sales.isEmpty()) {
            KasirFieldNote("Belum ada belanja.", "pelanggan-belanja-kosong", colors)
        } else {
            DetailCard(sales.sales.map { sale -> { SaleRow(sale, today, colors) { actions.onOpenSale(sale) } } }, colors, Modifier.testTag("pelanggan-belanja"))
        }
    }
}

@Composable
private fun SaleRow(sale: CashTransaction, today: LocalDate, colors: DagaraColorTokens, onClick: () -> Unit) {
    val zone = LocalBusinessZone.current
    val status = resolveSaleStatusDisplay(sale.status, colors)
    KasirListRow(
        title = "${formatSaleMethodsLabel(sale.paymentMethods)} · ${formatTimeDot(sale.createdAt, zone)}",
        subtitle = sale.receiptId.ifBlank { "Tanpa nomor" },
        amount = formatRoundedRupiah(sale.total),
        caption = status.label,
        captionColor = status.color,
        testTag = "pelanggan-belanja-${sale.id}",
        colors = colors,
        onClick = onClick,
        leading = { KeuanganDateTile(dateIn(zone, sale.createdAt), today, isMuted = status.isStruckThrough, colors = colors) },
    )
}

private const val EMPTY_FIELD = "Belum diisi"

@Preview(widthDp = 390, heightDp = 760)
@Composable
private fun PelangganDetailPreview() {
    val customer = Customer("1", "Bu Ratna", "0812-5505-1005", null, false, BigDecimal.ZERO, 0, true, "", "", outstandingAmount = BigDecimal("450000"))
    DagaraTheme {
        PelangganDetailSheet(PelangganDetail(customer, BelanjaTerakhir.Loaded(emptyList())), LocalDate.of(2026, 12, 27), PelangganDetailActions())
    }
}
