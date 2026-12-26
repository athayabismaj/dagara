package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirQuickPicks
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirSummaryCard
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

private val QuickNames = listOf("Pesanan pelanggan", "Tunggu pembayaran", "Ambil barang", "Proyek baru")
private const val HOLD_NOTE_LIMIT = 40

/** Beri nama keranjang ini, lalu simpan supaya pembeli berikutnya bisa dilayani. */
@Composable
internal fun TahanTransaksiSheet(state: CheckoutUiState, onHold: (String) -> Unit, onDismiss: () -> Unit, colors: DagaraColorTokens = rememberDagaraColors()) {
    var name by rememberSaveable { mutableStateOf(state.selectedCustomer?.name.orEmpty().limitChars(HOLD_NOTE_LIMIT)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (name.isEmpty()) runCatching { focus.requestFocus() } }
    fun hold() {
        if (name.isNotBlank()) onHold(name.trim())
    }
    KasirSheet(
        title = "Tahan transaksi",
        testTag = "tahan",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            PrimarySheetButton("Tahan transaksi", name.isNotBlank(), colors, ::hold, "tahan-simpan", modifier = Modifier.weight(1f))
        },
    ) {
        CartSummaryCard(state, colors)
        KasirTextField(
            value = name,
            onValueChange = { name = it.limitChars(HOLD_NOTE_LIMIT) },
            placeholder = "Nama pelanggan atau catatan",
            testTag = "tahan-nama",
            colors = colors,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { hold() }),
            modifier = Modifier.focusRequester(focus),
        )
        KasirQuickPicks(
            labels = QuickNames,
            testTag = "tahan-cepat",
            colors = colors,
            onPick = { name = QuickNames[it] },
            selectedIndex = QuickNames.indexOf(name).takeIf { it >= 0 },
        )
        if (state.hasAmbiguousCheckout) {
            KasirFieldNote("Pesanan ini belum pasti tersimpan, jadi tetap terkunci sampai diperiksa lagi.", "tahan-belum-pasti", colors)
        }
    }
}

/** Banyak barang, nama-namanya dalam satu baris, dan totalnya. */
@Composable
internal fun CartSummaryCard(state: CheckoutUiState, colors: DagaraColorTokens) = KasirSummaryCard(
    title = "${state.cartItems.productKindCount()} barang",
    subtitle = state.cartItems.map { it.productName }.distinct().joinToString(", "),
    amount = state.finalTotal.toRupiahText(),
    colors = colors,
)
