package id.dagara.app.ui.cashier.session.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.isEstimate
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import id.dagara.app.ui.components.AppModalPrimaryButton
import id.dagara.app.ui.components.AppModalSecondaryButton
import id.dagara.app.ui.dashboard.owner.FilterModalScrimColor
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerPositiveGreen
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

@Composable
fun CashSessionErrorOverlay(
    message: String,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .padding(24.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
            border = BorderStroke(1.dp, OwnerBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Terjadi Kesalahan",
                    style = ownerTextStyle(17.sp, 22.sp, FontWeight.Bold, FieldErrorColor)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = message,
                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Brand,
                        contentColor = SurfaceWhite
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text(
                        text = "Tutup",
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, SurfaceWhite)
                    )
                }
            }
        }
    }
}

private fun formatRupiah(amount: BigDecimal?): String {
    val value = amount ?: BigDecimal.ZERO
    val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
    return "Rp ${formatter.format(value)}"
}

@Composable
fun SuccessModalOverlay(
    session: CashSession? = null,
    isPrinting: Boolean = false,
    onDismiss: () -> Unit,
    onPrint: () -> Unit,
    onShareWhatsApp: () -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FilterModalScrimColor)
                .clickable(enabled = false) {},
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                border = BorderStroke(1.dp, OwnerBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    // Header: Owner minimalist style
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(BrandTint)
                                    .border(BorderStroke(1.dp, OwnerBorder), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    OwnerIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = Brand,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Tutup Shift Berhasil",
                                    style = ownerTextStyle(20.sp, 26.sp, FontWeight.SemiBold, Ink)
                                )
                                Text(
                                    text = "Sesi kasir telah dibukukan ke dalam sistem",
                                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted)
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                OwnerIcons.CloseX,
                                contentDescription = "Tutup",
                                tint = Muted,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Ringkasan Rekap Shift
                    if (session != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(OwnerPageBg)
                                .border(BorderStroke(1.dp, OwnerBorder), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Kasir", style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted))
                                Text(
                                    session.userName?.takeIf(String::isNotBlank) ?: "-",
                                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.SemiBold, Ink)
                                )
                            }

                            HorizontalDivider(color = OwnerDivider, thickness = 1.dp)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Uang Fisik Kasir", style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted))
                                Text(
                                    formatRupiah(session.closingCash),
                                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.Bold, Ink, tabularNumbers = true)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(if (session.isEstimate) "Perkiraan kas seharusnya" else "Total Kas Sistem", style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted))
                                Text(
                                    formatRupiah(session.systemCash ?: session.openingCash),
                                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.SemiBold, Ink, tabularNumbers = true)
                                )
                            }

                            val diff = session.difference ?: BigDecimal.ZERO
                            val (diffText, diffColor) = when {
                                session.isEstimate -> CashSessionSummaryFormatter.DIFFERENCE_UNCERTAIN to Muted
                                diff.compareTo(BigDecimal.ZERO) == 0 -> "Pas (Rp 0)" to OwnerPositiveGreen
                                diff > BigDecimal.ZERO -> "Lebih (+${formatRupiah(diff)})" to OwnerPositiveGreen
                                else -> "Kurang (-${formatRupiah(diff.abs())})" to FieldErrorColor
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Status Selisih", style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted))
                                Text(
                                    diffText,
                                    style = ownerTextStyle(12.sp, 16.sp, FontWeight.Bold, diffColor, tabularNumbers = true)
                                )
                            }
                            session.estimate?.let { estimate ->
                                Text(
                                    estimate.note(),
                                    style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, Muted)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action Buttons
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onPrint,
                                enabled = !isPrinting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Brand,
                                    contentColor = SurfaceWhite
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                            ) {
                                if (isPrinting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = SurfaceWhite,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Mencetak...", style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, SurfaceWhite))
                                } else {
                                    Icon(
                                        OwnerIcons.Printer,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cetak slip", style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, SurfaceWhite))
                                }
                            }

                            OutlinedButton(
                                onClick = onShareWhatsApp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, OwnerBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand)
                            ) {
                                Icon(
                                    Icons.Outlined.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Brand
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Kirim WA", style = ownerTextStyle(14.sp, 18.sp, FontWeight.SemiBold, Brand))
                            }
                        }

                        AppModalSecondaryButton(
                            text = "Selesai & tutup",
                            onClick = onDismiss,
                            height = 48.dp,
                            cornerRadius = 14.dp,
                            fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
