package id.dagara.app.ui.checkout.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import kotlinx.coroutines.delay

private val QrisRed = Color(0xFFED1C24)

/**
 * Dialog pembayaran QRIS interaktif yang menghadap ke pelanggan / kasir
 * dengan visual standar nasional QRIS, hitung mundur kedaluwarsa, dan konfirmasi instan.
 */
@Composable
fun QrisPaymentDialog(
    amount: BigDecimal,
    storeName: String = LocalStoreIdentity.current.displayStoreName(),
    invoiceNo: String? = null,
    onConfirmPayment: () -> Unit,
    onDismissRequest: () -> Unit
) {
    // Generate QRIS Bitmap
    val qrBitmap = remember(amount, storeName, invoiceNo) {
        val payload = QrisGenerator.buildQrisPayload(
            storeName = storeName,
            amount = amount,
            invoiceNo = invoiceNo
        )
        QrisGenerator.generateQrBitmap(payload, sizePx = 600)
    }

    // Countdown Timer (5 menit = 300 detik)
    var remainingSeconds by remember { mutableIntStateOf(300) }
    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
        }
    }

    val minutes = remainingSeconds / 60
    val seconds = remainingSeconds % 60
    val formattedTimer = "%02d:%02d".format(minutes, seconds)

    // Animasi Pulse Indikator Menunggu
    val infiniteTransition = rememberInfiniteTransition(label = "QrisPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseAlpha"
    )

    val qrisSubtitle = if (storeName.isNotBlank()) {
        "$storeName · NMID: ID1020038829101"
    } else {
        "NMID: ID1020038829101"
    }

    AppSheetModal(
        title = "Pembayaran QRIS",
        subtitle = qrisSubtitle,
        onDismiss = onDismissRequest,
        dismissOnClickOutside = false,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Konfirmasi pembayaran",
                onPrimaryClick = onConfirmPayment,
                secondaryText = "Batal",
                onSecondaryClick = onDismissRequest,
                secondaryWeight = 1f,
                primaryWeight = 2f
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Identitas Brand QRIS Standar Nasional
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "QRIS",
                    color = QrisRed,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = ChipBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "STANDAR NASIONAL",
                        style = ownerTextStyle(
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = OwnerDivider
            )

            // Total Tagihan Pembayaran
            Text(
                text = "Total pembayaran",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = Muted
                )
            )
            Text(
                text = amount.toRupiahText(),
                style = ownerTextStyle(
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                ),
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
            )

            // Kotak QR Code
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OwnerBorder),
                color = SurfaceWhite,
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                Box(
                    modifier = Modifier.padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "QRIS Code",
                        modifier = Modifier.size(220.dp)
                    )
                }
            }

            // Timer & Status Menunggu
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .alpha(pulseAlpha)
                        .background(Brand, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Menunggu scan dari pembeli...",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Timer,
                    contentDescription = null,
                    tint = if (remainingSeconds < 60) FieldErrorColor else Muted,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Berlaku hingga $formattedTimer",
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = if (remainingSeconds < 60) FontWeight.Bold else FontWeight.Normal,
                        color = if (remainingSeconds < 60) FieldErrorColor else Muted
                    )
                )
            }

            // Panduan Singkat E-Wallet & Mobile Banking
            Surface(
                color = ChipBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OwnerBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Buka BCA, Mandiri, BRI, BNI, GoPay, OVO, DANA, atau ShopeePay untuk memindai.",
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}
