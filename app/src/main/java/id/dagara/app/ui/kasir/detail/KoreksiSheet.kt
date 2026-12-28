package id.dagara.app.ui.kasir.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.transactions.ReturnedMoney
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.scrolledIntoView
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirNoticeCard
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikUiState
import id.dagara.app.ui.kasir.shared.ApprovalNotice
import id.dagara.app.ui.kasir.shared.KasirDangerButton
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirQuickPicks
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirSummaryCard
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.kasir.shared.OwnerPin
import id.dagara.app.ui.kasir.shift.components.ShiftCard
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import id.dagara.app.ui.transaksi.detail.CHECK_NOTE_MESSAGE
import id.dagara.app.ui.transaksi.detail.CHECK_NOTE_TITLE
import id.dagara.app.ui.transaksi.detail.ReversalForm
import id.dagara.app.ui.transaksi.detail.ReversalUiState
import id.dagara.app.ui.transaksi.detail.components.DrawerShortageNotice
import id.dagara.app.ui.transaksi.detail.goodsLabel
import id.dagara.app.ui.transaksi.detail.title
import id.dagara.app.ui.transaksi.formatPaymentMethodId
import java.math.BigDecimal

@Immutable
internal data class KoreksiNote(val title: String, val subtitle: String, val total: BigDecimal, val effect: KoreksiAkibat)

internal class KoreksiSheetActions(
    val onReasonChanged: (String) -> Unit = {},
    val onDispositionChanged: (RefundDisposition) -> Unit = {},
    val onCashReady: (Boolean) -> Unit = {},
    val onSelectOwner: (String) -> Unit = {},
    val onPinChanged: (String) -> Unit = {},
    val onRetryOwners: () -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onOpenNote: () -> Unit = {},
)

/** Batalkan atau refund satu nota. Semua akibatnya tampil sebelum tombol merah ditekan. */
@Composable
internal fun KoreksiSheet(
    note: KoreksiNote,
    form: ReversalForm,
    reversal: ReversalUiState,
    owner: PersetujuanPemilikUiState,
    isOffline: Boolean,
    actions: KoreksiSheetActions,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val type = form.type
    val isBusy = reversal.isSending || reversal.isAwaitingApproval
    val hasNoOwner = owner.owners?.isEmpty() == true
    val needsOwner = !reversal.isApproved && (owner.isUnreachable || hasNoOwner)
    KasirSheet(
        title = type.title,
        testTag = "koreksi-lembar",
        onDismiss = { if (!isBusy) actions.onDismiss() },
        colors = colors,
        footer = when {
            isOffline || (hasNoOwner && reversal.uncertain == null) -> null
            reversal.uncertain != null -> {
                {
                    PrimarySheetButton(
                        if (isBusy) "Memeriksa…" else "Periksa lagi", enabled = !isBusy, colors, actions.onSubmit, "koreksi-periksa", modifier = Modifier.weight(1f),
                    )
                }
            }
            needsOwner -> {
                { PrimarySheetButton("Coba lagi", enabled = true, colors, actions.onRetryOwners, "koreksi-coba-pemilik", modifier = Modifier.weight(1f)) }
            }
            else -> {
                {
                    KasirDangerButton(
                        label = when {
                            reversal.isAwaitingApproval -> "Memeriksa PIN…"
                            reversal.isSending -> "Menyimpan…"
                            else -> type.title
                        },
                        onClick = actions.onSubmit,
                        testTag = "koreksi-simpan",
                        colors = colors,
                        enabled = !isBusy && form.isFilled && (reversal.isApproved || owner.canSubmit) && (reversal.drawerShortage == null || form.isCashReady),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
    ) {
        KasirSummaryCard(note.title, note.subtitle, note.total.toRupiahText(), colors)
        when {
            isOffline -> ApprovalNotice(
                "Butuh internet",
                if (reversal.uncertain != null) "Sambungkan internet, lalu periksa lagi. Jangan kembalikan uangnya dulu."
                else "${type.noun} perlu persetujuan pemilik dan harus online. Transaksi ini belum berubah, dan isianmu tetap tersimpan di sini.",
                colors,
            )
            reversal.uncertain != null -> ApprovalNotice(
                "${type.noun} ini belum pasti tersimpan",
                "Jawabannya terputus setelah dikirim. Periksa lagi sebelum mengembalikan uang; transaksinya tidak akan ${type.verb} dua kali.",
                colors,
            )
            else -> KoreksiFields(note, form, reversal, owner, isBusy, actions, colors)
        }
        if (reversal.needsNoteCheck && !isBusy) {
            KasirNoticeCard(CHECK_NOTE_TITLE, CHECK_NOTE_MESSAGE, "Lihat nota", actions.onOpenNote, "koreksi-periksa-nota", colors, Modifier.scrolledIntoView())
        }
        reversal.error?.let { KasirFieldNote(it, "koreksi-galat", colors, isError = true, scrollsIntoView = true) }
    }
}

@Composable
private fun KoreksiFields(
    note: KoreksiNote,
    form: ReversalForm,
    reversal: ReversalUiState,
    owner: PersetujuanPemilikUiState,
    isBusy: Boolean,
    actions: KoreksiSheetActions,
    colors: DagaraColorTokens,
) {
    val picks = if (form.type == ReversalType.VOID) VOID_REASONS else REFUND_REASONS
    FieldTitle(if (form.type == ReversalType.VOID) "Alasan pembatalan" else "Alasan refund", colors)
    KasirQuickPicks(picks, "koreksi-alasan-cepat", colors, onPick = { if (!isBusy) actions.onReasonChanged(picks[it]) }, selectedIndex = picks.indexOf(form.reason).takeIf { it >= 0 })
    KasirTextField(
        value = form.reason,
        onValueChange = actions.onReasonChanged,
        placeholder = "Atau tulis alasannya",
        testTag = "koreksi-alasan",
        colors = colors,
        enabled = !isBusy,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
    )
    if (form.reason.isNotBlank() && !form.isFilled) KasirFieldNote("Paling sedikit 5 huruf.", "koreksi-alasan-pendek", colors)
    if (form.type == ReversalType.REFUND) {
        FieldTitle("Barangnya", colors)
        KasirQuickPicks(
            DISPOSITIONS.map { it.goodsLabel }, "koreksi-barang", colors, onPick = { if (!isBusy) actions.onDispositionChanged(DISPOSITIONS[it]) },
            selectedIndex = DISPOSITIONS.indexOf(form.disposition),
        )
    }
    FieldTitle("Yang berubah", colors)
    EffectCard(note.effect, form, colors)
    reversal.drawerShortage?.let { DrawerShortageNotice(it, form.isCashReady, enabled = !isBusy, onConfirm = actions.onCashReady, colors = colors) }
    when {
        reversal.isApproved -> KasirFieldNote("Pemilik sudah menyetujui. Tidak perlu PIN lagi.", "koreksi-disetujui", colors)
        owner.isUnreachable -> ApprovalNotice("Butuh internet", "Daftar pemilik belum bisa dimuat. Transaksi ini belum berubah.", colors)
        owner.owners?.isEmpty() == true -> ApprovalNotice("Belum ada pemilik aktif", "Tidak ada yang bisa menyetujui ${form.type.noun.lowercase()} ini.", colors)
        else -> {
            KasirFieldNote("Perlu persetujuan pemilik.", "koreksi-persetujuan", colors)
            OwnerPin(owner, actions.onSelectOwner, actions.onPinChanged, colors, enabled = !isBusy)
        }
    }
}

/** Uang per cara bayar, barang dalam satuannya, dan piutang. */
@Composable
private fun EffectCard(effect: KoreksiAkibat, form: ReversalForm, colors: DagaraColorTokens) = ShiftCard(colors, Modifier.testTag("koreksi-akibat")) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (effect.money.isEmpty()) EffectNote("Tidak ada uang yang dikembalikan.", colors) else {
            EffectNote("Kembalikan ke pembeli:", colors)
            MoneyRows(effect.money, colors)
        }
        if (effect.removedReceivable.signum() > 0) EffectRow("Piutang dihapus", effect.removedReceivable.toRupiahText(), colors)
        if (form.type == ReversalType.REFUND && form.disposition != RefundDisposition.RETURN_TO_STOCK) {
            EffectNote(if (form.disposition == RefundDisposition.DAMAGED) "Barangnya rusak, jadi stok tidak bertambah." else "Barangnya tidak kembali, jadi stok tidak bertambah.", colors)
        } else if (effect.stock.isNotEmpty()) {
            EffectNote("Kembali ke stok:", colors)
            effect.stock.take(MAX_STOCK_ROWS).forEach { EffectRow(it.name, it.quantity, colors) }
            (effect.stock.size - MAX_STOCK_ROWS).takeIf { it > 0 }?.let { EffectNote("dan $it barang lain.", colors) }
        }
        EffectNote(if (form.type == ReversalType.REFUND) "Refund selalu untuk seluruh nota." else "Pembatalan selalu untuk seluruh nota.", colors)
    }
}

/** Satu baris per cara bayar, dengan apa yang harus dilakukan kasir. */
@Composable
internal fun MoneyRows(money: List<ReturnedMoney>, colors: DagaraColorTokens, showTotal: Boolean = true) {
    money.forEach { returned ->
        EffectRow(formatPaymentMethodId(returned.method), returned.amount.toRupiahText(), colors)
        EffectNote(if (returned.isCash) "Diambil dari laci." else "Kirim sendiri ke pembeli. Aplikasi tidak mengirim uangnya.", colors)
    }
    if (showTotal && money.size > 1) EffectRow("Semuanya", money.sumOf { it.amount }.toRupiahText(), colors)
}

@Composable
private fun EffectRow(label: String, value: String, colors: DagaraColorTokens) = Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teks, tabularNumbers = true)
    Text(label, style = style, modifier = Modifier.weight(1f))
    Text(value, textAlign = TextAlign.End, style = style.copy(fontWeight = FontWeight.SemiBold))
}

@Composable
private fun EffectNote(text: String, colors: DagaraColorTokens) =
    Text(text, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true))

@Composable
private fun FieldTitle(text: String, colors: DagaraColorTokens) =
    Text(text, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua))

private const val MAX_STOCK_ROWS = 4
private val VOID_REASONS = listOf("Salah barang", "Salah jumlah", "Salah metode bayar", "Pembeli batal")
private val REFUND_REASONS = listOf("Barang rusak", "Barang tidak sesuai", "Barang kelebihan")
private val DISPOSITIONS = listOf(RefundDisposition.RETURN_TO_STOCK, RefundDisposition.DAMAGED, RefundDisposition.NOT_RETURNED)

@Preview(widthDp = 390, heightDp = 900)
@Composable
private fun KoreksiSheetPreview() = DagaraTheme {
    KoreksiSheet(
        note = KoreksiNote(
            "Pelanggan umum", "TRX-27122026-01-004 · 2 barang", BigDecimal(100_000),
            KoreksiAkibat(listOf(ReturnedMoney("CASH", BigDecimal(60_000)), ReturnedMoney("TRANSFER", BigDecimal(40_000))), listOf(StockReturn("Paku 5 cm", "2,5 kg")), BigDecimal.ZERO),
        ),
        form = ReversalForm(ReversalType.REFUND, reason = "Barang rusak"),
        reversal = ReversalUiState(),
        owner = PersetujuanPemilikUiState(owners = listOf(ApproverOption("1", "Hendra Wijaya")), ownerId = "1"),
        isOffline = false,
        actions = KoreksiSheetActions(),
    )
}
