package id.dagara.app.ui.kasir.keranjang.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.needsApproval
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.keranjang.KeranjangActions
import id.dagara.app.ui.kasir.keranjang.KeranjangAlert
import id.dagara.app.ui.kasir.keranjang.KeranjangRow
import id.dagara.app.ui.kasir.keranjang.withUnbrokenRupiah
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens

/** Kartu satu barang: harga, satuan, jumlah, diskon, catatan, dan semua yang perlu dilihat kasir. */
@Composable
internal fun KeranjangItemCard(
    row: KeranjangRow,
    enabled: Boolean,
    guard: QuantityTypingGuard,
    actions: KeranjangActions,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    var typingMessage by remember(row.cartItemId) { mutableStateOf<QuantityNote?>(null) }
    val id = row.cartItemId
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, if (row.alerts.any { it.isBlocking }) colors.merah else colors.garis),
        modifier = modifier.fillMaxWidth().testTag("keranjang-barang-$id"),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(end = 4.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(row.name, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
                    Text(
                        row.price,
                        style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true),
                        modifier = Modifier.testTag("keranjang-harga-$id"),
                    )
                }
                Text(
                    row.total,
                    textAlign = TextAlign.End,
                    style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
                    modifier = Modifier.testTag("keranjang-total-$id"),
                )
            }
            KeranjangAlerts(row.alerts, "keranjang-tanda-$id", colors, Modifier.padding(top = 4.dp, end = 4.dp))
            row.discount?.let {
                DetailText(it.text, if (it.needsApproval) colors.teksPeringatan else colors.hijau, "keranjang-diskon-$id")
            }
            row.note?.let { DetailText("Catatan: $it", colors.teksKedua, "keranjang-catatan-$id") }
            row.units?.let { units ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    UnitChoice(row, units, enabled, { actions.onChangeUnit(id, it) }, colors)
                    Text(
                        row.conversion.orEmpty(),
                        textAlign = TextAlign.End,
                        style = berandaTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.teks,
                            tabularNumbers = true,
                        ),
                        modifier = Modifier.weight(1f).testTag("keranjang-konversi-$id"),
                    )
                }
            }
            typingMessage?.let {
                Text(
                    it.text,
                    style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = if (it.isMeaning) colors.teks else colors.merah),
                    modifier = Modifier
                        .padding(top = 4.dp, end = 4.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("keranjang-pesan-jumlah-$id"),
                )
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                LinkText(
                    label = "Diskon & catatan",
                    description = "Diskon dan catatan ${row.name}",
                    enabled = enabled,
                    testTag = "keranjang-diskon-catatan-$id",
                    colors = colors,
                    onClick = { actions.onOpenDiscount(DiscountTarget.Item(id)) },
                )
                KeranjangStepper(
                    row = row,
                    enabled = enabled,
                    guard = guard,
                    onStep = { actions.onStepQuantity(id, it) },
                    onType = { actions.onTypeQuantity(id, it) },
                    onTyped = { actions.onQuantityTyped(id) },
                    onMessage = { typingMessage = it },
                    colors = colors,
                )
            }
        }
    }
}

/** Tanda harga dan stok. Dipakai juga di Transaksi diparkir dan keranjang yang hanya dibaca. */
@Composable
internal fun KeranjangAlerts(alerts: List<KeranjangAlert>, testTag: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    if (alerts.isEmpty()) return
    Column(modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag(testTag)) {
        alerts.forEach { alert ->
            val color = if (alert.isBlocking) colors.merah else colors.teksPeringatan
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(KeuanganIcons.Alert, contentDescription = null, tint = color, modifier = Modifier.padding(top = 2.dp).size(14.dp))
                Text(
                    alert.text.withUnbrokenRupiah(),
                    style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = color, tabularNumbers = true),
                )
            }
        }
    }
}

@Composable
private fun DetailText(text: String, color: Color, testTag: String) {
    Text(
        text,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = color, tabularNumbers = true),
        modifier = Modifier.padding(top = 4.dp, end = 4.dp).testTag(testTag),
    )
}

@Composable
private fun UnitChoice(
    row: KeranjangRow,
    units: Pair<String, String>,
    enabled: Boolean,
    onChange: (toSecondary: Boolean) -> Unit,
    colors: DagaraColorTokens,
) {
    // Bingkainya setinggi 40, area sentuh tiap pilihan tetap 48.
    Box(contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.matchParentSize().padding(vertical = 4.dp).border(1.dp, colors.garisKolom, RoundedCornerShape(10.dp)))
        Row(modifier = Modifier.padding(horizontal = 2.dp)) {
            listOf(units.first to false, units.second to true).forEach { (label, isSecondary) ->
                val isSelected = row.isSecondaryUnit == isSecondary
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 48.dp)
                        .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onChange(isSecondary) }
                        .semantics { contentDescription = "$label, satuan ${row.name}" }
                        .testTag("keranjang-satuan-${if (isSecondary) "kedua" else "dasar"}-${row.cartItemId}")
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .widthIn(max = 88.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) colors.tombolHijau else Color.Transparent)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = berandaTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) colors.teksTombolHijau else colors.teksKedua,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** Tulisan bergaris bawah yang mengisi sisa baris. */
@Composable
private fun RowScope.LinkText(
    label: String,
    description: String,
    enabled: Boolean,
    testTag: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    Box(modifier = Modifier.weight(1f)) {
        KeranjangLink(label, description, enabled, testTag, colors, onClick)
    }
}

@Composable
internal fun KeranjangLink(
    label: String,
    description: String,
    enabled: Boolean,
    testTag: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = colors.teks,
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            label,
            style = berandaTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) color else colors.teksKedua,
                tabularNumbers = true,
            ).copy(textDecoration = if (enabled) TextDecoration.Underline else null),
        )
    }
}
