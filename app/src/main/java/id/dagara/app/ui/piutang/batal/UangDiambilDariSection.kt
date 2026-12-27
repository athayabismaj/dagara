package id.dagara.app.ui.piutang.batal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.payments.UncertainInstallmentCancellation
import id.dagara.app.ui.kasir.bayar.components.BayarOption
import id.dagara.app.ui.kasir.bayar.components.BayarRadioList
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.produk.shared.ProdukNoticeCard
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

private const val OUTSIDE_ID = "bukan-dari-laci"

/** Pilihan laci saat pembayaran piutang tunai dibatalkan. */
@Composable
internal fun UangDiambilDariSection(
    state: CashSourceState,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onChoose: (CashSource) -> Unit,
    onReload: () -> Unit,
) {
    val hint = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Uang diambil dari", style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks))
        if (state.isLoading) {
            Text("Memuat shift yang terbuka…", style = hint, modifier = Modifier.testTag("piutang-batal-memuat"))
            return@Column
        }
        if (state.loadError != null) {
            Text(state.loadError, style = hint.copy(color = colors.merah), modifier = Modifier.testTag("piutang-batal-gagal"))
            TextButton(onClick = onReload, enabled = enabled, modifier = Modifier.testTag("piutang-batal-coba-lagi")) {
                Text("Coba lagi", style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan))
            }
            return@Column
        }
        state.guidance?.let { Text(it, style = hint, modifier = Modifier.testTag("piutang-batal-petunjuk")) }
        BayarRadioList(
            options = state.drawers.map { it.toOption(state) } + listOfNotNull(BayarOption(OUTSIDE_ID, OUTSIDE_DRAWER_LABEL).takeIf { state.canBeOutside }),
            selectedId = when (val selected = state.selected) {
                is CashSource.Drawer -> selected.sessionId
                CashSource.Outside -> OUTSIDE_ID
                null -> null
            },
            onSelect = { id -> onChoose(if (id == OUTSIDE_ID) CashSource.Outside else CashSource.Drawer(id)) },
            testTag = "piutang-batal-laci",
            enabled = enabled,
            colors = colors,
        )
        if (state.selected == CashSource.Outside) {
            Text(
                "Uangnya dicatat di luar laci. Kas shift mana pun tidak berkurang. Bila uangnya diambil dari laci, pilih shiftnya.",
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksPeringatan),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("piutang-batal-peringatan"),
            )
        }
    }
}

private val CashSourceState.guidance: String?
    get() {
        val received = receiver
        return when {
            received != null && received.shortfall(amount) > 0 -> "Uang di laci ${received.cashierName} kurang. Pilih shift lain, atau tunggu sampai uangnya cukup."
            received != null -> null
            wasOutside -> "Uang ini dulu diterima di luar laci."
            drawers.isEmpty() -> "Tidak ada shift yang terbuka."
            else -> "Shift yang menerima uang ini sudah ditutup. Pilih dari mana uangnya diambil."
        }
    }

private fun OpenDrawer.toOption(state: CashSourceState): BayarOption {
    val shortfall = shortfall(state.amount)
    val money = "Di laci ${formatRupiahFull(available)}" + if (shortfall > 0) ", kurang ${formatRupiahFull(shortfall)}" else ""
    return BayarOption(
        id = sessionId,
        title = cashierName,
        subtitle = listOf(place, money).filter(String::isNotBlank).joinToString("\n"),
        isAvailable = shortfall == 0L,
    )
}

/** Isi kiriman yang belum pasti: hanya bisa diperiksa, tidak bisa diubah. */
@Composable
internal fun PembatalanBelumPasti(sent: UncertainInstallmentCancellation, colors: DagaraColorTokens) {
    ProdukNoticeCard(
        title = "Belum pasti dibatalkan",
        message = listOfNotNull(
            "Internet terputus saat pembatalan dikirim. Ketuk Periksa lagi untuk memastikannya.",
            sent.sourceText?.let { "Uang diambil dari: ${it.replaceFirstChar(Char::lowercase)}." },
        ).joinToString(" "),
        isWarning = true,
        colors = colors,
        testTag = "piutang-batal-belum-pasti",
    )
}

/** Jalan kembali ke pembatalan yang belum pasti, juga setelah aplikasi ditutup. */
internal fun LazyListScope.uncertainCancellationNotices(
    notices: List<UncertainInstallmentCancellation>,
    gutter: Dp,
    colors: DagaraColorTokens,
    onOpen: (paymentId: String) -> Unit,
) {
    notices.forEach { notice ->
        val cancellation = notice.cancellation
        item(key = "batal-belum-pasti-${cancellation.paymentId}") {
            ProdukNoticeCard(
                title = "Pembatalan belum pasti tersimpan",
                message = "${cancellation.customerName} · ${formatRupiahFull(cancellation.amount)}. Periksa dulu sebelum mencatat yang lain.",
                isWarning = true,
                colors = colors,
                testTag = "piutang-batal-belum-pasti-${cancellation.paymentId}",
                modifier = Modifier.padding(start = gutter, end = gutter, bottom = 16.dp),
                actionLabel = "Buka pembatalan",
                onAction = { onOpen(cancellation.paymentId) },
            )
        }
    }
}

@Preview(widthDp = 340)
@Composable
private fun UangDiambilDariSectionPreview() = DagaraTheme {
    UangDiambilDariSection(
        state = CashSourceState(
            amount = 200_000,
            receivedInSessionId = "tutup",
            isLoading = false,
            drawers = listOf(OpenDrawer("s-1", "Sari", "Toko Pusat · KSR-01", 300_000), OpenDrawer("s-2", "Andi", "Cabang Timur · KSR-02", 50_000)),
        ),
        enabled = true, colors = rememberDagaraColors(), onChoose = {}, onReload = {},
    )
}
