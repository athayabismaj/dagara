package id.dagara.app.ui.receivables

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import id.dagara.app.ui.components.AppSheetFooterContainer
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import id.dagara.app.ui.theme.KawanSans
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.R
import id.dagara.app.data.model.Receivable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class QuickBillFormatMode(val label: String) {
    Summary("Rangkuman Rapi"),
    Detailed("Rincian Nota")
}

internal data class QuickBillCustomerItem(
    val id: String,
    val name: String,
    val phone: String?,
    val totalRemaining: BigDecimal,
    val unpaidInvoices: List<Receivable>,
    val overdueCount: Int,
    val nearestDue: String?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickBillBottomSheet(
    uiState: ReceivableUiState,
    initialCustomerId: String? = null,
    onDismiss: () -> Unit
) {
    val today = remember { LocalDate.now() }

    val customersWithDebt = remember(uiState.receivables, uiState.customers) {
        val unpaidGroup = uiState.receivables
            .filter { it.remainingAmount > BigDecimal.ZERO }
            .groupBy { it.customerId }

        unpaidGroup.map { (custId, list) ->
            val totalRemaining = list.sumOf { it.remainingAmount }
            val customerObj = uiState.customers.firstOrNull { it.id == custId }
            val name = (customerObj?.name ?: list.firstOrNull()?.customerName ?: "Pelanggan").toTitleCase()
            val phone = customerObj?.phone
            val nearestDue = list.mapNotNull {
                runCatching { LocalDate.parse(it.dueDate.take(10)) }.getOrNull()
            }.minOrNull()?.toString()

            val overdueCount = list.count {
                val d = runCatching { LocalDate.parse(it.dueDate.take(10)) }.getOrNull()
                d != null && d.isBefore(today)
            }

            QuickBillCustomerItem(
                id = custId,
                name = name,
                phone = phone,
                totalRemaining = totalRemaining,
                unpaidInvoices = list,
                overdueCount = overdueCount,
                nearestDue = nearestDue
            )
        }.sortedByDescending { it.totalRemaining }
    }

    QuickBillBottomSheetContent(
        customersWithDebt = customersWithDebt,
        initialCustomerId = initialCustomerId,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickBillCustomerBottomSheet(
    customerId: String,
    customerName: String,
    customerPhone: String? = null,
    receivables: List<Receivable>,
    onDismiss: () -> Unit
) {
    val today = remember { LocalDate.now() }
    val unpaidList = remember(receivables) {
        receivables.filter { it.remainingAmount > BigDecimal.ZERO }
    }
    val nearestDue = remember(unpaidList) {
        unpaidList.mapNotNull {
            runCatching { LocalDate.parse(it.dueDate.take(10)) }.getOrNull()
        }.minOrNull()?.toString()
    }
    val overdueCount = remember(unpaidList) {
        unpaidList.count {
            val d = runCatching { LocalDate.parse(it.dueDate.take(10)) }.getOrNull()
            d != null && d.isBefore(today)
        }
    }
    val customerItem = remember(customerId, customerName, customerPhone, unpaidList, nearestDue, overdueCount) {
        QuickBillCustomerItem(
            id = customerId,
            name = customerName.toTitleCase(),
            phone = customerPhone,
            totalRemaining = unpaidList.sumOf { it.remainingAmount },
            unpaidInvoices = unpaidList,
            overdueCount = overdueCount,
            nearestDue = nearestDue
        )
    }

    QuickBillBottomSheetContent(
        customersWithDebt = listOf(customerItem),
        initialCustomerId = customerId,
        onDismiss = onDismiss
    )
}

@Composable
private fun QuickBillBottomSheetContent(
    customersWithDebt: List<QuickBillCustomerItem>,
    initialCustomerId: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val storeName = LocalStoreIdentity.current.displayStoreName()

    var selectedCustomerId by remember(initialCustomerId, customersWithDebt) {
        mutableStateOf(initialCustomerId ?: customersWithDebt.firstOrNull()?.id)
    }

    val selectedCustomer = customersWithDebt.firstOrNull { it.id == selectedCustomerId }
        ?: customersWithDebt.firstOrNull()

    // Default mode format
    var formatMode by remember(selectedCustomer?.id) {
        val defaultMode = if ((selectedCustomer?.unpaidInvoices?.size ?: 0) > 3) {
            QuickBillFormatMode.Summary
        } else {
            QuickBillFormatMode.Detailed
        }
        mutableStateOf(defaultMode)
    }

    // State teks pesan yang dapat diedit bebas oleh kasir
    var editedMessageText by remember(selectedCustomer?.id, formatMode, storeName) {
        val initialText = if (selectedCustomer != null) {
            buildWhatsAppReminderText(
                customerName = selectedCustomer.name,
                totalRemainingText = selectedCustomer.totalRemaining.currencyText(),
                unpaidInvoices = selectedCustomer.unpaidInvoices,
                overdueCount = selectedCustomer.overdueCount,
                nearestDueDate = selectedCustomer.nearestDue,
                mode = formatMode,
                storeName = storeName
            )
        } else ""
        mutableStateOf(initialText)
    }

    var sheetFeedback by remember { mutableStateOf<String?>(null) }

    AppSheetModal(
        title = "Tagih via WhatsApp",
        subtitle = "Kirim rincian tagihan langsung ke nomor pelanggan",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = 0.85f,
        scrollable = false,
        footer = if (customersWithDebt.isNotEmpty() && selectedCustomer != null) {
            { isTablet ->
                AppSheetFooterContainer(isTablet = isTablet) {
                    Button(
                        onClick = {
                            shareReminderViaWhatsApp(
                                context = context,
                                message = editedMessageText,
                                phoneNumber = selectedCustomer.phone
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Brand,
                            contentColor = OnBrand
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_whatsapp),
                                contentDescription = null,
                                tint = OnBrand,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Kirim ke WhatsApp",
                                style = ownerTextStyle(16.sp, 20.sp, FontWeight.SemiBold, OnBrand)
                            )
                        }
                    }
                }
            }
        } else {
            null
        }
    ) { isTablet ->
        val horizontalPad = if (isTablet) 24.dp else 20.dp

        TopFloatingCapsule(
            message = sheetFeedback,
            onDismiss = { sheetFeedback = null },
            preferLocalRender = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 4.dp)
                .zIndex(99f),
        )

        HorizontalDivider(color = OwnerDivider)

        if (customersWithDebt.isEmpty()) {
            Surface(
                color = ChipBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OwnerBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad, vertical = 20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(BrandTint, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Check,
                            contentDescription = null,
                            tint = Brand,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = "Semua Piutang Lunas",
                        style = ownerTextStyle(16.sp, 22.sp, FontWeight.Bold, Ink)
                    )
                    Text(
                        text = "Tidak ada tagihan piutang aktif yang perlu ditagih saat ini.",
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted)
                    )
                }
            }
        } else if (selectedCustomer != null) {
            // Scrollable Content
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPad, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Selection chip if > 1 customer
                if (customersWithDebt.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        customersWithDebt.forEach { item ->
                            val isSelected = item.id == selectedCustomerId
                            Surface(
                                onClick = { selectedCustomerId = item.id },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Brand else ChipBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) Brand else OwnerBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = ownerTextStyle(
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isSelected) OnBrand else Ink
                                        )
                                    )
                                    Text(
                                        text = item.totalRemaining.currencyText(),
                                        style = ownerTextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = if (isSelected) BrandTint else Muted
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Section Customer Card
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pelanggan terpilih",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink)
                    )

                    Surface(
                        color = SurfaceWhite,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OwnerBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            // Top Row: Avatar + Name + Phone and Total Piutang
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(BrandTint, CircleShape)
                                            .border(
                                                BorderStroke(1.dp, Brand.copy(alpha = 0.25f)),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = getInitials(selectedCustomer.name),
                                            style = ownerTextStyle(13.sp, 16.sp, FontWeight.Bold, Brand)
                                        )
                                    }

                                    Column {
                                        Text(
                                            text = selectedCustomer.name,
                                            style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = selectedCustomer.phone ?: "No. WhatsApp belum diisi",
                                            style = ownerTextStyle(12.sp, 16.sp, FontWeight.Normal, Muted)
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Total Piutang",
                                        style = ownerTextStyle(11.sp, 15.sp, FontWeight.Medium, Muted)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = selectedCustomer.totalRemaining.currencyText(),
                                        style = ownerTextStyle(16.sp, 20.sp, FontWeight.Bold, Brand, tabularNumbers = true)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = OwnerDivider)
                            Spacer(modifier = Modifier.height(10.dp))

                            // Bottom Row: Unpaid Invoices count + Due Date
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                                        contentDescription = null,
                                        tint = Muted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "${selectedCustomer.unpaidInvoices.size} Nota Belum Lunas",
                                        style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, Ink)
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Jatuh Tempo:",
                                        style = ownerTextStyle(11.sp, 15.sp, FontWeight.Normal, Muted)
                                    )
                                    val formattedDue = formatDateIndo(selectedCustomer.nearestDue)
                                    val isOverdue = selectedCustomer.overdueCount > 0
                                    Text(
                                        text = formattedDue,
                                        style = ownerTextStyle(
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isOverdue) FieldErrorColor else Ink
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Section Format Pesan
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Format pesan",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink)
                    )

                    Box(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            color = OwnerDivider,
                            thickness = 1.dp,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        Row(modifier = Modifier.fillMaxWidth()) {
                            QuickBillFormatMode.entries.forEach { mode ->
                                val isSelected = formatMode == mode
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            if (formatMode != mode) {
                                                formatMode = mode
                                                editedMessageText = buildWhatsAppReminderText(
                                                    customerName = selectedCustomer.name,
                                                    totalRemainingText = selectedCustomer.totalRemaining.currencyText(),
                                                    unpaidInvoices = selectedCustomer.unpaidInvoices,
                                                    overdueCount = selectedCustomer.overdueCount,
                                                    nearestDueDate = selectedCustomer.nearestDue,
                                                    mode = mode,
                                                    storeName = storeName
                                                )
                                            }
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = ownerTextStyle(
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isSelected) Brand else Muted
                                        ),
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(2.dp)
                                            .background(if (isSelected) Brand else Color.Transparent)
                                    )
                                }
                            }
                        }
                    }
                }

                // Section Pratinjau Pesan
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Pratinjau pesan",
                            style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            // Tombol Reset
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        editedMessageText = buildWhatsAppReminderText(
                                            customerName = selectedCustomer.name,
                                            totalRemainingText = selectedCustomer.totalRemaining.currencyText(),
                                            unpaidInvoices = selectedCustomer.unpaidInvoices,
                                            overdueCount = selectedCustomer.overdueCount,
                                            nearestDueDate = selectedCustomer.nearestDue,
                                            mode = formatMode,
                                            storeName = storeName
                                        )
                                        sheetFeedback = "Format pesan dipulihkan"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Pulihkan format awal",
                                    tint = Muted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            // Tombol Copy
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        copyTextToClipboard(context, "Pesan Tagihan", editedMessageText)
                                        sheetFeedback = "Teks pesan disalin"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Salin teks",
                                    tint = Muted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Message Text Box
                    Surface(
                        color = SurfaceWhite,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OwnerBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        BasicTextField(
                            value = editedMessageText,
                            onValueChange = { editedMessageText = it },
                            textStyle = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Ink),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                                .heightIn(min = 160.dp, max = 280.dp),
                            cursorBrush = SolidColor(Brand)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Format teks pengingat WhatsApp sesuai format mockup resmi:
 * - Summary: Rangkuman ringkas dan ramah.
 * - Detailed: Rincian nota terstruktur dengan nomor nota, tanggal, jatuh tempo, dan nominal.
 */
private fun buildWhatsAppReminderText(
    customerName: String,
    totalRemainingText: String,
    unpaidInvoices: List<Receivable>,
    overdueCount: Int,
    nearestDueDate: String?,
    mode: QuickBillFormatMode,
    storeName: String = ""
): String {
    val formattedNearestDue = formatDateIndo(nearestDueDate)
    val cleanStoreName = storeName.trim()

    return when (mode) {
        QuickBillFormatMode.Summary -> {
            buildString {
                appendLine("Halo Bapak/Ibu $customerName,")
                appendLine()
                val introStoreSuffix = if (cleanStoreName.isNotBlank()) " di $cleanStoreName" else ""
                appendLine("Kami menginformasikan rekap tagihan piutang Anda$introStoreSuffix:")
                appendLine()
                appendLine("• Total Sisa Tagihan: $totalRemainingText")
                appendLine("• Jumlah Nota: ${unpaidInvoices.size} Nota Belum Lunas")
                appendLine("• Jatuh Tempo Terdekat: $formattedNearestDue")
                appendLine()
                appendLine("Pembayaran dapat dilakukan langsung di kasir toko atau transfer rekening.")
                appendLine()
                if (cleanStoreName.isNotBlank()) {
                    appendLine("Terima kasih atas kerja sama dan kepercayaannya.")
                    append(cleanStoreName)
                } else {
                    append("Terima kasih atas kerja sama dan kepercayaannya.")
                }
            }
        }
        QuickBillFormatMode.Detailed -> {
            val sortedInvoices = unpaidInvoices.sortedBy { it.dueDate }
            buildString {
                appendLine("*PENGINGAT TAGIHAN PIUTANG*")
                if (cleanStoreName.isNotBlank()) {
                    appendLine("*$cleanStoreName*")
                }
                appendLine("───────────────────────────────")
                appendLine()
                appendLine("Yth. *Bapak/Ibu $customerName*,")
                appendLine()
                appendLine("Semoga Bapak/Ibu senantiasa dalam keadaan sehat dan lancar rezeki.")
                appendLine()
                appendLine("Kami menginformasikan rincian nota piutang yang tercatat di toko kami:")
                appendLine()
                appendLine("📋 *RINCIAN NOTA:*")
                if (sortedInvoices.size <= 1) {
                    val inv = sortedInvoices.firstOrNull()
                    val ref = inv?.legacyInvoiceNumber?.takeIf(String::isNotBlank)
                        ?: inv?.transactionId?.takeIf(String::isNotBlank)?.let {
                            if (it.length > 12) "INV-${it.take(8).uppercase()}" else it
                        }
                        ?: "INV-${inv?.id?.take(8)?.uppercase() ?: "0000"}"
                    val invNo = if (ref.startsWith("#")) ref else "#$ref"
                    val date = formatDateIndo(inv?.debtDate?.ifBlank { inv.createdAt })
                    val due = formatDateIndo(inv?.dueDate)
                    val amount = inv?.remainingAmount?.currencyText() ?: totalRemainingText

                    appendLine("• No. Nota : *$invNo*")
                    appendLine("• Tanggal  : $date")
                    appendLine("• Jth. Tempo: *$due*")
                    appendLine("• Nominal  : *$amount*")
                } else {
                    sortedInvoices.forEachIndexed { idx, inv ->
                        val ref = inv.legacyInvoiceNumber?.takeIf(String::isNotBlank)
                            ?: inv.transactionId?.takeIf(String::isNotBlank)?.let {
                                if (it.length > 12) "INV-${it.take(8).uppercase()}" else it
                            }
                            ?: "INV-${inv.id.take(8).uppercase()}"
                        val invNo = if (ref.startsWith("#")) ref else "#$ref"
                        val date = formatDateIndo(inv.debtDate.ifBlank { inv.createdAt })
                        val due = formatDateIndo(inv.dueDate)
                        val amount = inv.remainingAmount.currencyText()

                        appendLine("${idx + 1}. No. Nota : *$invNo*")
                        appendLine("   • Tanggal  : $date")
                        appendLine("   • Jth. Tempo: *$due*")
                        appendLine("   • Nominal  : *$amount*")
                        if (idx < sortedInvoices.lastIndex) appendLine()
                    }
                }
                appendLine()
                appendLine("💰 *TOTAL TAGIHAN : $totalRemainingText*")
                appendLine()
                appendLine("💳 *Metode Pembayaran:*")
                val storePhrase = if (cleanStoreName.isNotBlank()) "*$cleanStoreName*" else "kami"
                appendLine("1. Langsung di kasir toko $storePhrase")
                appendLine("2. Transfer via Bank/QRIS (hubungi kami untuk rekening tujuan)")
                appendLine()
                appendLine("_Apabila telah melakukan pembayaran, mohon konfirmasi bukti transfer atau abaikan pesan ini._")
                appendLine()
                appendLine("Terima kasih atas kepercayaan dan kerja samanya.")
                appendLine()
                appendLine("Salam hangat,")
                append(if (cleanStoreName.isNotBlank()) "*Kasir $cleanStoreName*" else "*Kasir Toko*")
            }
        }
    }
}

private fun String.toTitleCase(): String {
    return split(" ").joinToString(" ") { word ->
        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }
}

private fun getInitials(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "PL"
    val parts = trimmed.split("\\s+".toRegex()).filter { it.isNotEmpty() }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        parts.isNotEmpty() -> parts[0].take(2).uppercase()
        else -> "PL"
    }
}

private fun formatDateIndo(dateStr: String?): String {
    if (dateStr.isNullOrBlank()) return "-"
    return runCatching {
        val parsed = LocalDate.parse(dateStr.take(10))
        val formatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID"))
        parsed.format(formatter)
    }.getOrDefault(dateStr.take(10))
}

internal fun shareReminderViaWhatsApp(
    context: Context,
    message: String,
    phoneNumber: String?
) {
    val cleanPhone = phoneNumber?.filter { it.isDigit() }?.let { raw ->
        when {
            raw.startsWith("0") -> "62" + raw.drop(1)
            raw.startsWith("62") -> raw
            raw.startsWith("8") -> "62$raw"
            else -> raw
        }
    }

    // 1. Jika no. HP terdaftar, buka chat WhatsApp nomor tersebut dengan pesan yang sudah terisi
    if (!cleanPhone.isNullOrBlank() && cleanPhone.length >= 8) {
        try {
            val encodedMsg = java.net.URLEncoder.encode(message, "UTF-8")
            val directUri = Uri.parse("https://api.whatsapp.com/send?phone=$cleanPhone&text=$encodedMsg")
            val directIntent = Intent(Intent.ACTION_VIEW, directUri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(directIntent)
            return
        } catch (_: Exception) {
            // Fall back to native ACTION_SEND jika web intent gagal
        }
    }

    // 2. Fitur Share Bawaan Android (Intent.ACTION_SEND)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Pengingat Tagihan Piutang")
        putExtra(Intent.EXTRA_TEXT, message)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

    try {
        val waIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage("com.whatsapp")
            putExtra(Intent.EXTRA_TEXT, message)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(waIntent)
    } catch (_: Exception) {
        val chooser = Intent.createChooser(sendIntent, "Bagikan Pengingat Tagihan via WhatsApp").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(chooser)
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    val clip = android.content.ClipData.newPlainText(label, text)
    clipboard?.setPrimaryClip(clip)
}
