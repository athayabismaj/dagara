package id.dagara.app.ui.kasir.bayar.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.keranjang.withUnbrokenRupiah
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.statussinkron.StatusSinkronIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import java.io.File
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gambar QRIS toko dari penyimpanan HP, jadi tetap terbuka saat offline. `null` selama belum terbaca. */
@Composable
internal fun rememberQrisImage(file: File?): State<Bitmap?> {
    val signature = file?.let { "${it.path}:${it.lastModified()}:${it.length()}" }
    return produceState<Bitmap?>(null, signature) {
        value = withContext(Dispatchers.IO) { file?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() } }
    }
}

/** Gambar QRIS toko dan jumlah yang harus masuk. Aplikasi tidak tahu uangnya sudah masuk atau belum; kasir yang memastikan. */
@Composable
internal fun BayarQris(
    image: Bitmap?,
    isMissing: Boolean,
    isDownloading: Boolean,
    amount: BigDecimal,
    device: String,
    enabled: Boolean,
    onDownload: () -> Unit,
    onEnlarge: () -> Unit,
    colors: DagaraColorTokens,
) {
    if (isMissing) {
        // Sekali saat terbuka; selanjutnya lewat tombol.
        LaunchedEffect(Unit) { onDownload() }
        QrisMissing(isDownloading, device, enabled, onDownload, colors)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        QrisImage(image, Modifier.size(132.dp), enabled, onEnlarge, colors)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Harus dibayar", style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua))
            Text(
                amount.toRupiahText().withUnbrokenRupiah(),
                style = berandaTextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
                modifier = Modifier.testTag("bayar-qris-jumlah"),
            )
            KasirOutlineButton("Perbesar", onEnlarge, "bayar-qris-perbesar", colors, Modifier.padding(top = 6.dp), enabled = enabled && image != null)
        }
    }
    Text(
        "Periksa dulu uangnya sudah masuk di aplikasi bank atau dompet digital toko, baru tekan Uang sudah masuk.",
        style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua),
    )
}

/** Latarnya selalu putih, juga di mode gelap, supaya terbaca kamera pembeli. */
@Composable
private fun QrisImage(image: Bitmap?, modifier: Modifier, enabled: Boolean, onClick: () -> Unit, colors: DagaraColorTokens) {
    Surface(
        onClick = onClick,
        enabled = enabled && image != null,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.garis),
        color = Color.White,
        modifier = modifier.testTag("bayar-qris-gambar"),
    ) {
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "QRIS toko, ketuk untuk memperbesar",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier.padding(8.dp),
            )
        }
    }
}

@Composable
private fun QrisMissing(isDownloading: Boolean, device: String, enabled: Boolean, onDownload: () -> Unit, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.testTag("bayar-qris-belum-terunduh"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier.size(112.dp).background(colors.disentuh, RoundedCornerShape(14.dp)).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Icon(StatusSinkronIcons.CloudOff, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(28.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Gambar belum terunduh di $device",
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
            )
            Text(
                "Sambungkan ke internet, lalu coba lagi.",
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua),
            )
            KasirOutlineButton(
                if (isDownloading) "Mengunduh…" else "Coba lagi",
                onDownload,
                "bayar-qris-unduh",
                colors,
                Modifier.padding(top = 8.dp),
                enabled = enabled && !isDownloading,
            )
        }
    }
}

/** Gambar besar untuk dipindai pembeli. */
@Composable
internal fun QrisTokoSheet(
    image: Bitmap,
    storeName: String,
    amount: BigDecimal,
    canConfirm: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    KasirSheet(
        title = "QRIS toko",
        testTag = "qris-toko",
        onDismiss = onDismiss,
        colors = colors,
        footer = { PrimarySheetButton("Uang sudah masuk", canConfirm, colors, onConfirm, "qris-toko-masuk", modifier = Modifier.weight(1f)) },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.garis),
                color = Color.White,
                modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f),
            ) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = "QRIS toko",
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.padding(16.dp).testTag("qris-toko-gambar"),
                )
            }
            Text(
                storeName,
                textAlign = TextAlign.Center,
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                "Harus dibayar",
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua),
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                amount.toRupiahText().withUnbrokenRupiah(),
                style = berandaTextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
            )
        }
    }
}
