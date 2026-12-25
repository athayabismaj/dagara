package id.dagara.app.ui.checkout.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val QRIS_CHECK_MONEY_REMINDER = "Cek uang sudah masuk di aplikasi bank sebelum menandai lunas."

private sealed interface QrisImage {
    data object Loading : QrisImage
    data object Missing : QrisImage
    data class Ready(val bitmap: Bitmap) : QrisImage
}

/**
 * Gambar QRIS milik toko dari penyimpanan HP, jadi tetap terbuka saat offline. Aplikasi tidak bisa tahu apakah uangnya
 * sudah masuk; kasir yang memastikan sebelum menandai lunas.
 */
@Composable
internal fun QrisPaymentDialog(
    amount: BigDecimal,
    storeName: String,
    imageFile: File?,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onConfirmPayment: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val signature = imageFile?.let { "${it.path}:${it.lastModified()}:${it.length()}" }
    val image by produceState<QrisImage>(QrisImage.Loading, signature) {
        value = withContext(Dispatchers.IO) { imageFile?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() } }
            ?.let(QrisImage::Ready) ?: QrisImage.Missing
    }
    // Sekali saat dibuka; selanjutnya lewat tombol.
    LaunchedEffect(Unit) { if (imageFile == null) onDownload() }
    var isEnlarged by remember { mutableStateOf(false) }

    AppSheetModal(
        title = "Pembayaran QRIS",
        subtitle = storeName.ifBlank { null },
        onDismiss = onDismissRequest,
        dismissOnClickOutside = false,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Uang sudah masuk",
                onPrimaryClick = onConfirmPayment,
                secondaryText = "Batal",
                onSecondaryClick = onDismissRequest,
                primaryEnabled = image is QrisImage.Ready,
                primaryTestTag = "qris-paid-button",
            )
        }
    ) {
        QrisPaymentContent(amount, image, isDownloading, onDownload, onEnlarge = { isEnlarged = true })
    }

    val ready = image as? QrisImage.Ready
    if (isEnlarged && ready != null) EnlargedQris(ready.bitmap, amount) { isEnlarged = false }
}

@Composable
private fun QrisPaymentContent(
    amount: BigDecimal,
    image: QrisImage,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onEnlarge: () -> Unit,
) {
    val colors = LocalDagaraColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Minta pembeli mengisi jumlah ini",
                style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua),
            )
            Text(
                text = amount.toRupiahText(),
                style = ownerTextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = colors.teks),
            )
        }
        when (image) {
            is QrisImage.Ready -> QrisImageCard(image.bitmap, onEnlarge)
            QrisImage.Loading -> Unit
            QrisImage.Missing -> QrisImageMissing(isDownloading, onDownload)
        }
        Text(
            text = QRIS_CHECK_MONEY_REMINDER,
            style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksPeringatan),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.latarKuning)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun QrisImageCard(bitmap: Bitmap, onEnlarge: () -> Unit) {
    val colors = LocalDagaraColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Latar QR selalu putih, juga di mode gelap, supaya terbaca kamera pembeli.
        Surface(
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, colors.garis),
            color = Color.White,
            modifier = Modifier.testTag("qris-image").clickable(onClickLabel = "Perbesar QRIS", onClick = onEnlarge),
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "QRIS toko",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier.padding(14.dp).size(220.dp),
            )
        }
        TextButton(onClick = onEnlarge, modifier = Modifier.heightIn(min = 48.dp).testTag("qris-enlarge")) {
            Text("Perbesar", style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
        }
    }
}

@Composable
private fun QrisImageMissing(isDownloading: Boolean, onDownload: () -> Unit) {
    val colors = LocalDagaraColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, colors.garis),
        color = colors.permukaan,
        modifier = Modifier.fillMaxWidth().testTag("qris-image-missing"),
    ) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Gambar QRIS belum terunduh di HP ini",
                style = ownerTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Sambungkan internet, lalu coba lagi. Setelah terunduh, gambarnya tetap terbuka saat offline.",
                style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua),
                textAlign = TextAlign.Center,
            )
            TextButton(
                onClick = onDownload,
                enabled = !isDownloading,
                modifier = Modifier.heightIn(min = 48.dp).testTag("qris-retry"),
            ) {
                Text(
                    text = if (isDownloading) "Mengunduh…" else "Coba lagi",
                    style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                )
            }
        }
    }
}

@Composable
private fun EnlargedQris(bitmap: Bitmap, amount: BigDecimal, onClose: () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .clickable(onClickLabel = "Tutup", onClick = onClose)
                .safeDrawingPadding()
                .padding(16.dp)
                .testTag("qris-enlarged"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "QRIS toko diperbesar",
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            Text(
                text = amount.toRupiahText(),
                style = ownerTextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = Color.Black),
            )
            TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp).testTag("qris-enlarged-close")) {
                Text("Tutup", style = ownerTextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Color.Black))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun QrisImageMissingPreview() {
    DagaraTheme { QrisPaymentContent(BigDecimal("150000"), QrisImage.Missing, isDownloading = false, onDownload = {}, onEnlarge = {}) }
}
