package id.dagara.app.ui.cash

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.DagaraApplication
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.printer.CashSessionSummaryFormatter
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.AppSheetFooterContainer
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.salestransactions.WhatsAppGreen
import id.dagara.app.ui.salestransactions.WhatsAppReceiptHelper
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

@Composable
fun ShiftSettlementDialog(
    session: CashSession,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val storeName = LocalStoreIdentity.current.displayStoreName()
    val scope = rememberCoroutineScope()
    var isPrinting by remember { mutableStateOf(false) }
    var dialogFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    LaunchedEffect(dialogFeedback) {
        val current = dialogFeedback
        if (current != null && !current.second) {
            kotlinx.coroutines.delay(3000L)
            if (dialogFeedback == current) dialogFeedback = null
        }
    }

    fun formatMoney(amount: BigDecimal?): String {
        val safeAmount = amount ?: BigDecimal.ZERO
        val symbols = DecimalFormatSymbols(Locale("id", "ID")).apply { groupingSeparator = '.' }
        val formatter = DecimalFormat("#,##0", symbols)
        return "Rp " + formatter.format(safeAmount)
    }

    AppSheetModal(
        title = "Rekapitulasi shift kasir",
        subtitle = storeName.takeIf { it.isNotBlank() } ?: "Slip penutupan kasir",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = 0.85f,
        footer = { isTablet ->
            AppSheetFooterContainer(isTablet = isTablet) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. Cetak Slip Shift
                    Button(
                        onClick = {
                            if (isPrinting) return@Button
                            isPrinting = true
                            scope.launch {
                                val app = context.applicationContext as? DagaraApplication
                                val printerManager = app?.appContainer?.thermalPrinterManager
                                if (printerManager == null) {
                                    dialogFeedback = "Layanan printer belum siap." to true
                                    isPrinting = false
                                    return@launch
                                }
                                val paperSize = withContext(Dispatchers.IO) { printerManager.getPaperSize() }
                                val bytes = CashSessionSummaryFormatter.buildShiftSettlementBytes(
                                    session = session,
                                    storeName = storeName,
                                    paperSize = paperSize
                                )
                                val result = printerManager.printCustomBytes(context, bytes)
                                isPrinting = false
                                when (result) {
                                    is PrinterResult.Success -> {
                                        dialogFeedback = "Slip shift berhasil dicetak." to false
                                    }
                                    is PrinterResult.Error -> {
                                        dialogFeedback = "Gagal mencetak: ${result.message}" to true
                                    }
                                }
                            }
                        },
                        enabled = !isPrinting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        if (isPrinting) {
                            CircularProgressIndicator(color = OnBrand, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Mencetak slip shift...",
                                style = ownerTextStyle(16.sp, 20.sp, FontWeight.SemiBold, OnBrand)
                            )
                        } else {
                            Icon(Icons.Outlined.Print, contentDescription = null, tint = OnBrand, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Cetak slip shift (thermal)",
                                style = ownerTextStyle(16.sp, 20.sp, FontWeight.SemiBold, OnBrand)
                            )
                        }
                    }

                    // 2. Kirim WhatsApp ke Owner
                    Button(
                        onClick = {
                            val text = CashSessionSummaryFormatter.buildShiftSettlementWhatsAppText(
                                session = session,
                                storeName = storeName
                            )
                            try {
                                val encoded = java.net.URLEncoder.encode(text, "UTF-8")
                                val uri = android.net.Uri.parse("https://api.whatsapp.com/send?text=$encoded")
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                                    flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                dialogFeedback = "WhatsApp tidak terpasang di perangkat." to true
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = OnBrand),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                    ) {
                        Icon(Icons.Outlined.Phone, contentDescription = null, tint = OnBrand, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Kirim laporan shift ke WhatsApp",
                            style = ownerTextStyle(16.sp, 20.sp, FontWeight.SemiBold, OnBrand)
                        )
                    }

                    dialogFeedback?.let { (feedbackText, isErrorFeedback) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceWhite,
                            border = BorderStroke(
                                1.dp,
                                if (isErrorFeedback) FieldErrorColor.copy(alpha = 0.4f) else OwnerBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = feedbackText,
                                    style = ownerTextStyle(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isErrorFeedback) FieldErrorColor else Brand
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                if (isErrorFeedback) {
                                    IconButton(
                                        onClick = { dialogFeedback = null },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Tutup",
                                            tint = Muted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) {
        // Slip Visual
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = SurfaceWhite,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OwnerBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (storeName.isNotBlank()) {
                    Text(
                        text = storeName.uppercase(),
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.Bold, Ink),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    text = "*** REKAPITULASI PENUTUPAN KAS ***",
                    style = ownerTextStyle(11.sp, 16.sp, FontWeight.SemiBold, Brand),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                HorizontalDivider(color = OwnerDivider, modifier = Modifier.padding(vertical = 4.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Kasir", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                    Text(
                        text = session.userName?.takeIf(String::isNotBlank) ?: "-",
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Status Sesi", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                    Text(
                        text = session.status.uppercase(),
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (session.status.equals("closed", true)) Brand else OwnerAmberInk
                        )
                    )
                }

                HorizontalDivider(color = OwnerDivider, modifier = Modifier.padding(vertical = 4.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Modal Kas Awal", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                    Text(formatMoney(session.openingCash), style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, Ink, tabularNumbers = true))
                }
                val systemCash = session.systemCash ?: session.openingCash
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Penjualan Tunai", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                    Text(
                        text = if (session.hasCashBreakdown) formatMoney(session.totalCashSales) else CashSessionSummaryFormatter.CASH_SALES_UNAVAILABLE,
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, Brand, tabularNumbers = true),
                    )
                }
                if (session.totalCashIn > BigDecimal.ZERO) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Kas Masuk", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                        Text("+ " + formatMoney(session.totalCashIn), style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, Brand, tabularNumbers = true))
                    }
                }
                if (session.totalExpenses > BigDecimal.ZERO) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pengeluaran Kas", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                        Text("- " + formatMoney(session.totalExpenses), style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, FieldErrorColor, tabularNumbers = true))
                    }
                }
                if (session.totalCashOutReversal > BigDecimal.ZERO) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Uang Dikembalikan", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                        Text("- " + formatMoney(session.totalCashOutReversal), style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, FieldErrorColor, tabularNumbers = true))
                    }
                }

                HorizontalDivider(color = OwnerDivider, modifier = Modifier.padding(vertical = 4.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Kas Diharapkan", style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink))
                    Text(formatMoney(systemCash), style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink, tabularNumbers = true))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Kas Fisik Nyata", style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink))
                    Text(formatMoney(session.closingCash ?: systemCash), style = ownerTextStyle(14.sp, 20.sp, FontWeight.Bold, Brand, tabularNumbers = true))
                }

                val difference = session.difference ?: BigDecimal.ZERO
                val diffColor = when {
                    difference.compareTo(BigDecimal.ZERO) > 0 -> Brand
                    difference.compareTo(BigDecimal.ZERO) < 0 -> FieldErrorColor
                    else -> Muted
                }
                val diffText = when {
                    difference.compareTo(BigDecimal.ZERO) > 0 -> "Lebih: +" + formatMoney(difference.abs())
                    difference.compareTo(BigDecimal.ZERO) < 0 -> "Kurang: -" + formatMoney(difference.abs())
                    else -> "Pas (Rp 0)"
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Selisih Kas", style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, diffColor))
                    Text(diffText, style = ownerTextStyle(14.sp, 20.sp, FontWeight.Bold, diffColor, tabularNumbers = true))
                }

                if (!session.notes.isNullOrBlank()) {
                    HorizontalDivider(color = OwnerDivider, modifier = Modifier.padding(vertical = 4.dp))
                    Text("Catatan: ${session.notes}", style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted))
                }
            }
        }
    }
}
