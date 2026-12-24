package id.dagara.app.ui.produk.sesuaikan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.UnsentSales
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukTextLink
import id.dagara.app.ui.theme.DagaraColorTokens

private fun DagaraColorTokens.warning(isWarning: Boolean): Color = if (isWarning) teksPeringatan else teks

/** Kotak berwarna dengan ikon; isinya bebas. */
@Composable
private fun NoticeBox(
    isWarning: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit,
) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(if (isWarning) colors.latarKuning else colors.latarHijau)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }
        .testTag(testTag),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(
        imageVector = if (isWarning) KeuanganIcons.Alert else KeuanganIcons.Check,
        contentDescription = null,
        tint = if (isWarning) colors.teksPeringatan else colors.hijau,
        modifier = Modifier.padding(top = 1.dp).size(18.dp),
    )
    Column(modifier = Modifier.weight(1f), content = content)
}

@Composable
private fun NoticeTitle(text: String, color: Color) = Text(text, style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, color))

@Composable
private fun NoticeText(text: String, color: Color, modifier: Modifier = Modifier) =
    Text(text, style = produkTextStyle(13.sp, 18.sp, color = color, tabularNumbers = true), modifier = modifier)

@Composable
internal fun NoticeButton(
    label: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) = OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, colors.garisKolom),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(testTag),
) {
    val color = if (enabled) colors.teks else colors.teksKedua
    if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(end = 8.dp).size(20.dp))
    Text(
        text = label,
        style = produkTextStyle(14.sp, 20.sp, FontWeight.SemiBold, color),
        textAlign = TextAlign.Center,
    )
}

/**
 * Kiriman barang lain. Yang belum pasti tetap di sini sampai dipastikan, dan setiap baris menyebut nama barangnya
 * supaya tidak terbaca sebagai hasil barang yang sedang dihitung.
 */
@Composable
internal fun OtherAdjustmentsNotice(
    others: List<OtherAdjustment>,
    isOnline: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onOpen: (String) -> Unit,
    onDismiss: (String) -> Unit = {},
    /** `null` = hanya bisa dibuka di formnya. */
    onCheck: ((String) -> Unit)? = null,
) {
    if (others.isEmpty()) return
    val isWarning = others.any { it.status != OtherStatus.SAVED }
    NoticeBox(isWarning, colors, testTag) {
        others.forEachIndexed { index, other ->
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(vertical = 10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.testTag("$testTag-${other.id}"),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    NoticeTitle(other.name, colors.warning(isWarning))
                    NoticeText(otherStatusText(other), colors.warning(isWarning))
                }
                val tag = "$testTag-${other.id}-aksi"
                when (other.status) {
                    OtherStatus.SAVED -> ProdukTextLink("Tutup", true, colors, tag) { onDismiss(other.id) }
                    OtherStatus.NOT_SAVED -> ProdukTextLink("Buka", true, colors, tag) { onOpen(other.id) }
                    OtherStatus.UNCONFIRMED ->
                        if (onCheck != null) ProdukTextLink("Periksa lagi", isOnline, colors, tag) { onCheck(other.id) }
                        else ProdukTextLink("Buka", true, colors, tag) { onOpen(other.id) }
                    OtherStatus.SENDING, OtherStatus.CHECKING -> Unit
                }
            }
        }
    }
}

internal fun otherStatusText(other: OtherAdjustment): String = when (other.status) {
    OtherStatus.SENDING -> "Sedang disimpan…"
    OtherStatus.UNCONFIRMED -> "Belum pasti tersimpan"
    OtherStatus.CHECKING -> "Sedang diperiksa…"
    OtherStatus.NOT_SAVED -> "Belum tersimpan. Isiannya masih ada."
    OtherStatus.SAVED -> savedMessage(other.number)
}

/** Yang berubah sejak pengguna mulai mengisi, dan pilihan hitungannya masih berlaku atau tidak. */
@Composable
internal fun StockChangeNotice(
    change: StockChange,
    mustAnswer: Boolean,
    type: AdjustType,
    colors: DagaraColorTokens,
    onAnswer: (includesChange: Boolean) -> Unit,
) = NoticeBox(isWarning = true, colors, testTag = "sesuaikan-berubah") {
    val color = colors.teksPeringatan
    NoticeTitle(change.headline, color)
    change.lines.forEach { NoticeText(it, color, Modifier.padding(top = 2.dp)) }
    if (change.hiddenCount > 0) NoticeText("dan ${change.hiddenCount} mutasi lain", color, Modifier.padding(top = 2.dp))
    NoticeText(
        text = when {
            type == AdjustType.DAMAGE -> "Belum ada yang tersimpan. Sisa stok sudah dihitung ulang dari stok terbaru."
            mustAnswer -> "Belum ada yang tersimpan. Apakah hitunganmu sudah termasuk perubahan ini?"
            change.isAnswered -> "Selisihnya dihitung dari stok terbaru."
            else -> "Belum ada yang tersimpan. Selisihnya dihitung dari stok terbaru."
        },
        color = color,
        modifier = Modifier.padding(top = 6.dp),
    )
    if (mustAnswer) {
        NoticeButton("Hitungan saya sudah termasuk ini", true, colors, "sesuaikan-berubah-termasuk", Modifier.padding(top = 10.dp)) {
            onAnswer(true)
        }
        NoticeButton("Hitung ulang", true, colors, "sesuaikan-berubah-ulang", Modifier.padding(top = 4.dp)) { onAnswer(false) }
    }
}

/** Penjualan offline di HP ini yang belum mengurangi stok sistem. */
@Composable
internal fun UnsentSalesNotice(unsent: UnsentSales, unit: String, type: AdjustType, colors: DagaraColorTokens) =
    NoticeBox(isWarning = true, colors, testTag = "sesuaikan-belum-terkirim") {
        val color = colors.teksPeringatan
        NoticeTitle(unsentHeadline(unsent, unit), color)
        NoticeText(
            text = "Penjualan offline di HP ini belum mengurangi stok sistem. " +
                if (type == AdjustType.OPNAME || type == AdjustType.CORRECTION) {
                    "Sinkronkan dulu supaya tidak dikurangi dua kali."
                } else {
                    "Stoknya berkurang lagi setelah terkirim."
                },
            color = color,
        )
        unsentGuide(unsent)?.let { NoticeText(it, color, Modifier.padding(top = 6.dp)) }
    }
