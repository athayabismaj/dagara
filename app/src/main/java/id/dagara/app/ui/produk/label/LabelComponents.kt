package id.dagara.app.ui.produk.label

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.barcode.withoutScannedCodes
import id.dagara.app.data.printer.label.LabelLayout
import id.dagara.app.data.printer.label.LabelPaper
import id.dagara.app.data.printer.label.LabelQueueItem
import id.dagara.app.data.printer.label.LabelRenderer
import id.dagara.app.data.printer.label.labelRupiah
import id.dagara.app.data.printer.label.toContent
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.sesuaikan.NoticeButton
import id.dagara.app.ui.produk.shared.ProdukSegmented
import id.dagara.app.ui.produk.shared.ProdukTextLink
import id.dagara.app.ui.theme.DagaraColorTokens

/** Label digambar oleh penggambar yang sama dengan hasil cetaknya; kertasnya tetap putih di mode gelap. */
@Composable
internal fun LabelPreview(
    item: LabelQueueItem,
    storeName: String,
    paper: LabelPaper,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val renderer = remember(context) { LabelRenderer.create(context) }
    val layout = remember(renderer, item, storeName) { renderer.layout(item.toContent(storeName)) }
    val price = item.amount?.let { ", ${labelRupiah(it)}" }.orEmpty()
    Box(
        modifier = modifier
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .border(1.dp, colors.garisHeader, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = "Pratinjau label ${item.productName}$price" }
            .testTag("label-pratinjau"),
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().aspectRatio(LabelLayout.WIDTH / LabelLayout.HEIGHT)) {
            drawIntoCanvas { renderer.draw(it.nativeCanvas, layout, paper, zoom = size.width / paper.width) }
        }
    }
}

@Composable
internal fun LabelCaption(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) = Text(
    text = text,
    style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
    modifier = modifier.padding(bottom = 8.dp),
)

@Composable
internal fun LabelContentChoice(withPrice: Boolean, enabled: Boolean, colors: DagaraColorTokens, onSelect: (Boolean) -> Unit) =
    ProdukSegmented(
        options = listOf(true to "Harga + barcode", false to "Barcode + SKU"),
        selected = withPrice,
        enabled = enabled,
        colors = colors,
        testTag = "label-isi",
        onSelect = onSelect,
    )

/** Pengatur jumlah; angkanya bisa diketik langsung. 0 = kolom kosong. */
@Composable
internal fun CountStepper(
    value: Int,
    max: Int,
    description: String,
    colors: DagaraColorTokens,
    testTag: String,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = Row(
    modifier = modifier
        .clip(RoundedCornerShape(12.dp))
        .background(colors.disentuh)
        .alpha(if (enabled) 1f else 0.6f),
    verticalAlignment = Alignment.CenterVertically,
) {
    StepButton(ProdukIcons.Minus, "Kurangi $description", enabled && value > 1, colors, "$testTag-kurang") { onChange(value - 1) }
    BasicTextField(
        value = if (value == 0) "" else value.toString(),
        onValueChange = { text -> onChange(text.filter(Char::isDigit).take(6).toIntOrNull()?.coerceAtMost(max) ?: 0) },
        enabled = enabled,
        singleLine = true,
        textStyle = produkTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks, tabularNumbers = true).copy(textAlign = TextAlign.Center),
        cursorBrush = SolidColor(colors.fokus),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = Modifier
            .widthIn(min = 44.dp, max = 72.dp)
            .heightIn(min = 48.dp)
            .withoutScannedCodes(value.toString()) { _, before -> onChange(before.toInt()) }
            .semantics { contentDescription = description }
            .testTag(testTag),
        decorationBox = { inner -> Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 48.dp)) { inner() } },
    )
    StepButton(KeuanganIcons.Plus, "Tambah $description", enabled && value < max, colors, "$testTag-tambah") { onChange(value + 1) }
}

@Composable
private fun StepButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) = Box(
    modifier = Modifier
        .size(48.dp)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }
        .alpha(if (enabled) 1f else 0.35f)
        .testTag(testTag),
    contentAlignment = Alignment.Center,
) { Icon(icon, contentDescription = null, tint = colors.teks, modifier = Modifier.size(20.dp)) }

/** Baris jumlah: tulisan di kiri, pengatur di kanan. */
@Composable
internal fun CountRow(label: String, colors: DagaraColorTokens, stepper: @Composable () -> Unit) = Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text(label, style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks), modifier = Modifier.weight(1f))
    stepper()
}

/** Area sentuh tautan lebih tinggi dari tulisannya; di ujung bawah halaman gulir butuh ruang supaya tidak terpotong. */
internal val LinkOverhang = 16.dp

/** Cara cetak thermal, diingat di perangkat ini. */
@Composable
internal fun PrintStyleNote(asImage: Boolean, enabled: Boolean, colors: DagaraColorTokens, onChange: (Boolean) -> Unit) =
    Column(modifier = Modifier.padding(bottom = LinkOverhang)) {
        Text(
            text = if (asImage) "Thermal dicetak sebagai gambar, sama seperti pratinjau. Kalau hasilnya kosong atau acak, pakai cara teks."
            else "Thermal dicetak cara teks. Hurufnya memakai huruf bawaan printer, jadi tidak persis seperti pratinjau.",
            style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            modifier = Modifier.padding(bottom = 6.dp),
        )
        ProdukTextLink(
            label = if (asImage) "Pakai cara teks" else "Pakai cara gambar",
            enabled = enabled,
            colors = colors,
            testTag = "label-cara-cetak",
        ) { onChange(!asImage) }
    }

/** Tombol PDF dan thermal; bertumpuk bila hurufnya besar. */
@Composable
internal fun PrintButtons(
    thermalLabel: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onPrint: (LabelTarget) -> Unit,
) {
    val pdf: @Composable (Modifier) -> Unit = { modifier ->
        NoticeButton("PDF A4", enabled, colors, "label-pdf", modifier, icon = ProdukIcons.Document) { onPrint(LabelTarget.PDF) }
    }
    val thermal: @Composable (Modifier) -> Unit = { modifier ->
        PrimarySheetButton(
            label = thermalLabel,
            enabled = enabled,
            colors = colors,
            onClick = { onPrint(LabelTarget.THERMAL) },
            testTag = "label-thermal",
            icon = KeuanganIcons.Printer,
            modifier = modifier,
        )
    }
    if (LocalDensity.current.fontScale > 1.15f) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            thermal(Modifier)
            pdf(Modifier)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            pdf(Modifier.weight(1f))
            thermal(Modifier.weight(1.6f))
        }
    }
}

/** Sebab label belum bisa dicetak, tepat di atas tombolnya. */
@Composable
internal fun PrintMessage(message: String, colors: DagaraColorTokens) = Text(
    text = message,
    style = produkTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.merah),
    modifier = Modifier
        .padding(bottom = 10.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }
        .testTag("label-pesan"),
)
