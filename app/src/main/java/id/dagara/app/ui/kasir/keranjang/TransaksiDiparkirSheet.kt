package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.HeldCart
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerConfirmActionDialog
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirHeaderIcon
import id.dagara.app.ui.kasir.jual.shortTimeText
import id.dagara.app.ui.kasir.keranjang.components.KeranjangAlerts
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/** Daftar transaksi yang sedang ditahan. Yang belum pasti terkunci: hanya bisa diperiksa. */
@Composable
internal fun TransaksiDiparkirSheet(
    heldCarts: List<HeldCart>,
    uncertainOrderIds: Set<String>,
    checkingOrderId: String?,
    onResume: (String) -> Unit,
    onDelete: (String) -> Unit,
    onRecheck: (String) -> Unit,
    onDismiss: () -> Unit,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    KasirSheet(title = "Transaksi diparkir", testTag = "diparkir", onDismiss = onDismiss, colors = colors) {
        if (heldCarts.isEmpty()) {
            Text(
                "Belum ada transaksi yang ditahan.",
                textAlign = TextAlign.Center,
                style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua),
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp).testTag("diparkir-kosong"),
            )
            return@KasirSheet
        }
        Surface(shape = RoundedCornerShape(12.dp), color = colors.permukaan, border = BorderStroke(1.dp, colors.garis), modifier = Modifier.fillMaxWidth()) {
            Column {
                heldCarts.forEachIndexed { index, held ->
                    if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                    ParkedRow(
                        held = held,
                        time = Instant.ofEpochMilli(held.createdAt).shortTimeText(now, zone),
                        isUncertain = held.id in uncertainOrderIds,
                        isChecking = held.id == checkingOrderId,
                        onResume = { onResume(held.id) },
                        onDelete = { deletingId = held.id },
                        onRecheck = { onRecheck(held.id) },
                        colors = colors,
                    )
                }
            }
        }
        if (heldCarts.any { it.id in uncertainOrderIds }) {
            KasirFieldNote(
                "Yang belum pasti jangan dijual ulang. Sambungkan internet, lalu tekan Periksa lagi. Kiriman yang sama tidak tercatat dua kali.",
                "diparkir-belum-pasti",
                colors,
            )
        }
    }
    heldCarts.firstOrNull { it.id == deletingId }?.let { held ->
        OwnerConfirmActionDialog(
            title = "Hapus transaksi ini?",
            message = "\"${held.note}\" berisi ${held.items.productKindCount()} barang, ${held.finalTotal.toRupiahText()}. Yang sudah dihapus tidak bisa dimuat lagi.",
            confirmLabel = "Hapus",
            isDanger = true,
            colors = colors,
            onDismiss = { deletingId = null },
            onConfirm = {
                deletingId = null
                onDelete(held.id)
            },
        )
    }
}

@Composable
private fun ParkedRow(
    held: HeldCart,
    time: String,
    isUncertain: Boolean,
    isChecking: Boolean,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onRecheck: () -> Unit,
    colors: DagaraColorTokens,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp).testTag("diparkir-${held.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    held.note,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (held.quotationId != null) RabTag(colors)
            }
            val detail = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua, tabularNumbers = true)
            Text("$time · ${held.items.productKindCount()} barang · ${held.finalTotal.toRupiahText()}".withUnbrokenRupiah(), style = detail)
            val more = listOfNotNull(held.customer?.name?.takeIf { it !in held.note }, "Dikirim".takeIf { held.isDeliveryEnabled })
            if (more.isNotEmpty()) Text(more.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis, style = detail)
            if (isUncertain) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(KeuanganIcons.Lock, contentDescription = null, tint = colors.teksPeringatan, modifier = Modifier.size(14.dp))
                    Text("Pembayaran belum pasti", style = detail.copy(color = colors.teksPeringatan, fontWeight = FontWeight.SemiBold))
                }
            } else {
                KeranjangAlerts(held.priceAlerts(), "diparkir-tanda-${held.id}", colors)
            }
        }
        if (!isUncertain) {
            KasirHeaderIcon(OwnerIcons.Trash, "Hapus ${held.note}", colors.teksKedua, "diparkir-hapus-${held.id}", onDelete)
        }
        TextButton(
            onClick = if (isUncertain) onRecheck else onResume,
            enabled = !isChecking,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.tautan, disabledContentColor = colors.teksKedua),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { contentDescription = if (isUncertain) "Periksa lagi ${held.note}" else "Muat ${held.note}" }
                .testTag(if (isUncertain) "diparkir-periksa-${held.id}" else "diparkir-muat-${held.id}"),
        ) {
            Text(
                when {
                    isChecking -> "Memeriksa…"
                    isUncertain -> "Periksa lagi"
                    else -> "Muat"
                },
                style = berandaTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isChecking) colors.teksKedua else colors.tautan,
                ),
            )
        }
    }
}

@Composable
private fun RabTag(colors: DagaraColorTokens) {
    Box(modifier = Modifier.border(1.dp, colors.garisKolom, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp)) {
        Text("RAB", style = berandaTextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.teksKedua))
    }
}

/** Barang yang harganya berubah selama diparkir; totalnya sudah memakai harga baru. */
internal fun HeldCart.priceAlerts(): List<KeranjangAlert> {
    val changed = items.mapNotNull { item -> item.priceChangeText()?.let { "${item.productName}: ${it.replaceFirstChar(Char::lowercase)}" } }
    val shown = changed.take(MAX_SHOWN_CHANGES).map { KeranjangAlert(it) }
    val rest = changed.size - MAX_SHOWN_CHANGES
    return if (rest > 0) shown + KeranjangAlert("Harga $rest barang lain juga berubah") else shown
}

private const val MAX_SHOWN_CHANGES = 2

@Preview(widthDp = 390, heightDp = 600)
@Composable
private fun TransaksiDiparkirPreview() {
    val item = CartItem("1", "Semen Tiga Roda 50kg", BigDecimal("64500"), BigDecimal.ONE, unitName = "sak")
    DagaraTheme {
        TransaksiDiparkirSheet(
            heldCarts = listOf(
                HeldCart(id = "a", note = "Pak Bambang", items = listOf(item), subtotal = BigDecimal("64500"), finalTotal = BigDecimal("64500")),
                HeldCart(id = "b", note = "Bu Ratna", items = listOf(item), subtotal = BigDecimal("64500"), finalTotal = BigDecimal("64500")),
            ),
            uncertainOrderIds = setOf("b"),
            checkingOrderId = null,
            onResume = {},
            onDelete = {},
            onRecheck = {},
            onDismiss = {},
        )
    }
}
