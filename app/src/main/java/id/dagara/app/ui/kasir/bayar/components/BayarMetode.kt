package id.dagara.app.ui.kasir.bayar.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.amountTendered
import id.dagara.app.ui.checkout.canUseQris
import id.dagara.app.ui.checkout.cashQuickAmounts
import id.dagara.app.ui.checkout.transferAccount
import id.dagara.app.ui.checkout.transferReferenceLimit
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.bayar.BayarActions
import id.dagara.app.ui.kasir.bayar.label
import id.dagara.app.ui.kasir.keranjang.components.KeranjangLink
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.produk.shared.ProdukSegmented
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal

/** Enam cara bayar dalam dua kolom. */
@Composable
internal fun BayarMethodGrid(state: CheckoutUiState, enabled: Boolean, onSelect: (PaymentMethod) -> Unit, colors: DagaraColorTokens) {
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PaymentMethod.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { method ->
                    val isUsable = method != PaymentMethod.QRIS || state.canUseQris
                    MethodButton(method, method == state.selectedPaymentMethod, isUsable, enabled && isUsable, { onSelect(method) }, colors, Modifier.weight(1f))
                }
            }
        }
        if (!state.canUseQris) {
            KasirFieldNote("Pemilik belum mengunggah QRIS. Minta pemilik mengunggah gambarnya di Pengaturan.", "bayar-qris-belum-diunggah", colors)
        }
    }
}

@Composable
private fun MethodButton(
    method: PaymentMethod,
    isSelected: Boolean,
    isUsable: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .alpha(if (isUsable) 1f else DISABLED_ALPHA)
            .clip(shape)
            .background(colors.permukaan)
            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.fokus else colors.garis, shape)
            .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("bayar-metode-${method.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(method.icon, contentDescription = null, tint = if (isSelected) colors.hijau else colors.teksKedua, modifier = Modifier.size(20.dp))
        Text(
            method.label,
            style = berandaTextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = colors.teks),
        )
    }
}

private val PaymentMethod.icon: ImageVector
    get() = when (this) {
        PaymentMethod.TUNAI -> OwnerIcons.Banknote
        PaymentMethod.TRANSFER -> OwnerIcons.BankTransfer
        PaymentMethod.QRIS -> OwnerIcons.Qris
        PaymentMethod.HUTANG -> OwnerIcons.CalendarRange
        PaymentMethod.DP -> OwnerIcons.Wallet
        PaymentMethod.CAMPUR -> KeuanganIcons.Swap
    }

/** Uang pas mengikuti total. Begitu kolomnya disentuh ia kosong, supaya jumlah lain bisa langsung diketik. */
@Composable
internal fun BayarTunai(state: CheckoutUiState, enabled: Boolean, actions: BayarActions, colors: DagaraColorTokens) {
    var isFocused by remember { mutableStateOf(false) }
    val isWaitingForTyping = isFocused && state.isExactCash
    val total = state.finalTotal
    BayarField("Uang diterima", colors) {
        RupiahField(
            value = if (isWaitingForTyping) "" else state.amountPaidInput,
            onValueChange = actions.onAmountChanged,
            label = "Uang diterima",
            testTag = "bayar-uang-diterima",
            enabled = enabled,
            colors = colors,
            modifier = Modifier.onFocusChanged { isFocused = it.isFocused },
            placeholder = if (isWaitingForTyping) total.withoutRupiah() else "0",
            isLarge = true,
        )
        val exact = BayarChoice("Uang pas", state.amountTendered().compareTo(total) == 0, "bayar-uang-pas", actions.onExactCash)
        BayarChoices(
            listOf(exact) + cashQuickAmounts(total.toLong()).mapIndexed { index, amount ->
                BayarChoice(
                    label = amount.toBigDecimal().withoutRupiah(),
                    isSelected = state.amountTendered().compareTo(amount.toBigDecimal()) == 0,
                    testTag = "bayar-nominal-$index",
                ) { actions.onAmountChanged(amount.toString()) }
            },
            enabled,
            colors,
        )
    }
}

/** Rekening toko yang menerima transfer, dan nomor transfernya bila ada. */
@Composable
internal fun BayarTransfer(state: CheckoutUiState, enabled: Boolean, actions: BayarActions, colors: DagaraColorTokens) {
    if (state.transferAccounts.isNotEmpty()) {
        val chosen = state.transferAccount
        BayarField(
            title = "Rekening tujuan",
            colors = colors,
            side = {
                chosen?.holder?.trim()?.takeIf(String::isNotEmpty)?.let { holder ->
                    Text("a.n. $holder", style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua))
                }
            },
        ) {
            BayarRadioList(
                options = state.transferAccounts.map { BayarOption(it.id, it.bankName, it.number) },
                selectedId = chosen?.id,
                onSelect = actions.onAccountChosen,
                testTag = "bayar-rekening",
                enabled = enabled,
                colors = colors,
            )
        }
    }
    BayarField("Referensi (opsional)", colors) {
        KasirTextField(
            value = state.transferReference,
            onValueChange = actions.onReferenceChanged,
            placeholder = "Misalnya nomor transfer",
            testTag = "bayar-referensi",
            colors = colors,
            label = "Referensi transfer",
            enabled = enabled,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            isFilled = true,
        )
        if (state.isTransferReferenceCut) {
            KasirFieldNote("Paling banyak ${state.transferReferenceLimit} huruf. Sisanya tidak ikut disimpan.", "bayar-referensi-terpotong", colors, isError = true)
        }
    }
}

/** Tunai dan sisanya lewat transfer atau QRIS. Kelebihan bayar hanya dari tunai. */
@Composable
internal fun BayarCampur(state: CheckoutUiState, enabled: Boolean, actions: BayarActions, colors: DagaraColorTokens, qris: @Composable () -> Unit) {
    val mixed = state.mixedPayment
    val isQris = mixed.otherMethod == PaymentMethod.QRIS
    BayarField("Tunai", colors) {
        RupiahField(mixed.cashInput, actions.onMixedCashChanged, "Jumlah tunai", "bayar-campur-tunai", enabled, colors)
    }
    BayarField(
        title = "Sisanya lewat",
        colors = colors,
        side = {
            KeranjangLink(
                label = "Isi sisanya",
                description = "Isi sisa tagihan",
                enabled = enabled && mixed.cash.signum() > 0 && mixed.cash < state.finalTotal,
                testTag = "bayar-campur-isi-sisa",
                colors = colors,
                onClick = actions.onFillMixedRest,
            )
        },
    ) {
        if (state.canUseQris) {
            ProdukSegmented(
                options = listOf(PaymentMethod.TRANSFER to "Transfer", PaymentMethod.QRIS to "QRIS"),
                selected = mixed.otherMethod,
                enabled = enabled,
                colors = colors,
                testTag = "bayar-campur-lewat",
                onSelect = actions.onMixedMethodChosen,
            )
        }
        RupiahField(mixed.otherInput, actions.onMixedOtherChanged, "Jumlah ${mixed.otherMethod.label}", "bayar-campur-lain", enabled, colors)
    }
    if (isQris) qris() else BayarTransfer(state, enabled, actions, colors)
}

/** "190.000", untuk pilihan yang sudah jelas rupiah. */
internal fun BigDecimal.withoutRupiah(): String = toRupiahText().removePrefix("Rp").trim()

internal const val DISABLED_ALPHA = 0.5f
