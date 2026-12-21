package id.dagara.app.ui.kasharian.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.kasharian.ShiftStatusTone
import id.dagara.app.ui.kasharian.differenceAmount
import id.dagara.app.ui.kasharian.displayCashAmount
import id.dagara.app.ui.kasharian.expectedCashAmount
import id.dagara.app.ui.kasharian.formatDayHeading
import id.dagara.app.ui.kasharian.formatDurationId
import id.dagara.app.ui.kasharian.formatRelativeDateTime
import id.dagara.app.ui.kasharian.formatTimeDot
import id.dagara.app.ui.kasharian.isOpenShift
import id.dagara.app.ui.kasharian.nameInitials
import id.dagara.app.ui.kasharian.parseLocalDateTime
import id.dagara.app.ui.kasharian.shiftShortNumber
import id.dagara.app.ui.kasharian.shiftStatusBadge
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal
import java.time.LocalDate

@Composable
internal fun ShiftDetailSheet(
    session: CashSession,
    today: LocalDate,
    isTablet: Boolean,
    isPrinting: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onOpenExpensesForShift: (CashSession) -> Unit,
    onPrintReport: (CashSession) -> Unit,
    onRequestForceClose: (CashSession) -> Unit,
) {
    val isOpen = session.isOpenShift()
    val expected = session.expectedCashAmount()
    val counted = session.displayCashAmount()
    val diff = session.differenceAmount()
    val shiftNo = shiftShortNumber(session)
    val openDate = parseLocalDateTime(session.openedAt)?.toLocalDate() ?: today
    val (statusText, showDot, tone) = shiftStatusBadge(session)
    val statusColor = when (tone) {
        ShiftStatusTone.OK -> colors.hijau
        ShiftStatusTone.NEUTRAL -> colors.teksKedua
        ShiftStatusTone.RED -> colors.merah
        ShiftStatusTone.AMBER -> colors.kuning
    }

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "detail-shift-sheet",
    ) {
        // Header lembar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Detail shift",
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SheetIconButton(
                icon = KeuanganIcons.Close,
                description = "Tutup",
                tint = colors.teks,
                colors = colors,
                onClick = onDismiss,
                testTag = "detail-shift-close",
            )
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp)
                .testTag("detail-shift-scroll"),
        ) {
            // (1) Kepala inisial 44 tanpa pil
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.disentuh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = nameInitials(session.userName),
                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Bold, colors.teks),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.userName ?: "Kasir",
                        style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Shift $shiftNo · ${formatDayHeading(openDate, today)}",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                }
            }

            // (2) Kotak angka utama
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (colors.isDark) colors.disentuh else colors.latar)
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isOpen) "Kas di laci saat ini" else "Kas dihitung kasir",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showDot) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                        }
                        Text(
                            text = statusText,
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, statusColor),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatRupiahFull(if (isOpen) expected else counted),
                    style = keuanganTextStyle(
                        28.sp,
                        36.sp,
                        FontWeight.Bold,
                        colors.teks,
                        letterSpacing = (-0.01).em,
                        tabularNumbers = true,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isOpen) {
                        "Masih buka sejak ${formatTimeDot(session.openedAt)}, berjalan ${formatDurationId(session.openedAt, null)}"
                    } else {
                        "Seharusnya ${formatRupiahFull(expected)}"
                    },
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }

            // (3) Hitungan kas
            DetailSectionBlock(title = "Hitungan kas", isTablet = isTablet, colors = colors) {
                CalcRow("", "Uang awal", formatRupiahFull(session.openingCash.toLong()), isTablet = isTablet, colors = colors)
                CalcRow("+", "Penjualan tunai", formatRupiahFull(session.totalCashSales.toLong()), isTablet = isTablet, colors = colors)
                CalcRow("+", "Cicilan piutang tunai", formatRupiahFull(session.totalCashIn.toLong()), isTablet = isTablet, colors = colors)
                if (session.totalCashOutReversal > BigDecimal.ZERO) {
                    CalcRow("−", "Uang keluar batal/refund", formatRupiahFull(session.totalCashOutReversal.toLong()), isTablet = isTablet, colors = colors)
                }
                CalcRow(
                    sign = "−",
                    label = "Pengeluaran",
                    value = formatRupiahFull(session.totalExpenses.toLong()),
                    isTablet = isTablet,
                    colors = colors,
                    onClick = if (session.totalExpenses > BigDecimal.ZERO) {
                        { onOpenExpensesForShift(session) }
                    } else null,
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.garisHeader,
                    modifier = Modifier.padding(horizontal = if (isTablet) 16.dp else 0.dp, vertical = 4.dp),
                )
                CalcRow(
                    sign = "=",
                    label = if (isOpen) "Kas saat ini" else "Kas seharusnya",
                    value = formatRupiahFull(expected),
                    isTablet = isTablet,
                    colors = colors,
                    isTotal = true,
                )
                if (!isOpen) {
                    CalcRow("", "Kas dihitung kasir", formatRupiahFull(counted), isTablet = isTablet, colors = colors)
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = colors.garis,
                        modifier = Modifier.padding(start = if (isTablet) 16.dp else 0.dp, end = if (isTablet) 16.dp else 0.dp, top = 4.dp),
                    )
                    val diffColor = when {
                        diff < 0L -> colors.merah
                        diff > 0L -> colors.kuning
                        else -> colors.teks
                    }
                    val diffText = when {
                        diff == 0L -> "Rp 0"
                        diff < 0L -> "−${formatRupiahFull(-diff)}"
                        else -> "+${formatRupiahFull(diff)}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (isTablet) 16.dp else 0.dp,
                                vertical = 11.dp,
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Selisih", style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
                        Text(
                            diffText,
                            style = keuanganTextStyle(15.sp, 22.sp, FontWeight.Bold, diffColor, tabularNumbers = true),
                        )
                    }
                }
            }

            if (isOpen) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.disentuh)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = KeuanganIcons.Info,
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.padding(top = 1.dp).size(20.dp),
                    )
                    Text(
                        text = "Kasir menutup shift dan menghitung kas dari aplikasi kasir.",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                }
            }

            // (4) Penjualan — semua field BERSIH dari server; sembunyikan baris bila null.
            // Hitungan kas di atas tetap memakai totalCashSales dan totalCashOutReversal.
            val hasSalesRows = session.transactionCount != null ||
                session.totalSales != null ||
                session.netCashSales != null ||
                session.totalNonCashSales != null
            if (hasSalesRows) {
                DetailSectionBlock(title = "Penjualan", isTablet = isTablet, colors = colors) {
                    val hPad = if (isTablet) 16.dp else 0.dp
                    var needDivider = false
                    session.transactionCount?.let { count ->
                        val voided = session.voidedCount ?: 0L
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = hPad, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Transaksi",
                                style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = buildAnnotatedString {
                                    append("$count transaksi")
                                    if (voided > 0L) {
                                        withStyle(SpanStyle(color = colors.teksKedua, fontWeight = FontWeight.Normal)) {
                                            append(" · $voided dibatalkan")
                                        }
                                    }
                                },
                                style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks, tabularNumbers = true),
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        needDivider = true
                    }
                    val amountRows = buildList {
                        session.totalSales?.let { add("Total penjualan" to formatRupiahFull(it.toLong())) }
                        session.netCashSales?.let { add("Tunai" to formatRupiahFull(it.toLong())) }
                        session.totalNonCashSales?.let { add("Non-tunai" to formatRupiahFull(it.toLong())) }
                    }
                    if (needDivider && amountRows.isNotEmpty()) {
                        HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(horizontal = hPad))
                    }
                    if (amountRows.isNotEmpty()) {
                        DetailKeyValueList(rows = amountRows, isTablet = isTablet, colors = colors)
                    }
                }
            }

            // (5) Info shift
            DetailSectionBlock(title = "Info shift", isTablet = isTablet, colors = colors) {
                val code = session.sessionNumber?.takeIf(String::isNotBlank) ?: session.id
                val rows = listOf(
                    "Buka" to formatRelativeDateTime(session.openedAt, today),
                    "Tutup" to if (isOpen) "Masih buka" else formatRelativeDateTime(session.closedAt, today),
                    "Lama shift" to if (isOpen) {
                        "${formatDurationId(session.openedAt, null)} (berjalan)"
                    } else {
                        formatDurationId(session.openedAt, session.closedAt)
                    },
                    "Kode shift" to code,
                )
                DetailKeyValueList(rows = rows, isTablet = isTablet, colors = colors)
            }

            // Tutup paksa shift: tombol garis merah gaya sama dengan "Batalkan pembayaran" di desain
            if (isOpen) {
                Spacer(modifier = Modifier.height(16.dp))
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (pressed) colors.latarMerah else colors.permukaan)
                        .border(1.dp, colors.garis, RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = { onRequestForceClose(session) },
                        )
                        .padding(horizontal = 16.dp)
                        .testTag("detail-shift-force-close-btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = KeuanganIcons.Lock,
                        contentDescription = null,
                        tint = colors.merah,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Tutup paksa shift",
                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.merah),
                    )
                }
            }
        }

        if (!isOpen) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
            ) {
                PrimarySheetButton(
                    label = if (isPrinting) "Mencetak..." else "Cetak laporan shift",
                    enabled = !isPrinting,
                    colors = colors,
                    icon = KeuanganIcons.Printer,
                    onClick = { onPrintReport(session) },
                    testTag = "detail-shift-print-btn",
                )
            }
        }
    }
}

@Composable
internal fun ExpenseDetailSheet(
    expense: CashExpense,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onOpenShift: (String) -> Unit,
) {
    val category = expense.category?.takeIf(String::isNotBlank) ?: "Pengeluaran"
    val shiftLabel = remember(expense.sessionNumber, expense.userName) {
        val parts = expense.sessionNumber.orEmpty().split('-')
        val no = if (parts.size >= 3) parts[2] else ""
        buildString {
            append(if (no.isNotBlank()) "Shift $no" else "Lihat shift")
            if (!expense.userName.isNullOrBlank()) append(" · ${expense.userName}")
        }
    }
    val icon = when (category.lowercase()) {
        "perlengkapan" -> KeuanganIcons.Box
        "konsumsi" -> KeuanganIcons.Cup
        "transport" -> KeuanganIcons.Truck
        else -> KeuanganIcons.Wallet
    }
    val shiftShort = expense.sessionNumber.orEmpty().split('-').getOrNull(2).orEmpty()

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "detail-pengeluaran-sheet",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Detail pengeluaran",
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SheetIconButton(
                icon = KeuanganIcons.Close,
                description = "Tutup",
                tint = colors.teks,
                colors = colors,
                onClick = onDismiss,
                testTag = "detail-pengeluaran-close",
            )
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.disentuh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = expense.description,
                        style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$category · ${formatRelativeDateTime(expense.createdAt, today)}",
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (colors.isDark) colors.disentuh else colors.latar)
                    .padding(16.dp),
            ) {
                Text("Jumlah", style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua))
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatRupiahFull(expense.amount.toLong()),
                    style = keuanganTextStyle(28.sp, 36.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (shiftShort.isNotBlank()) "Dibayar tunai dari kas laci shift $shiftShort"
                    else "Dibayar tunai dari kas laci",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }

            DetailSectionBlock(title = "Rincian", isTablet = isTablet, colors = colors) {
                val hPad = if (isTablet) 16.dp else 0.dp
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Dicatat oleh", style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua))
                    Text(
                        expense.userName ?: "-",
                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(horizontal = hPad))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Shift", style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenShift(expense.sessionId) }
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                            .testTag("detail-pengeluaran-shift-link"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            shiftLabel,
                            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan),
                        )
                        Icon(
                            imageVector = KeuanganIcons.ChevronRight,
                            contentDescription = null,
                            tint = colors.tautan,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(horizontal = hPad))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Foto struk", style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua))
                    Text(
                        "Tidak ada foto",
                        style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Normal, colors.teksKedua),
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(horizontal = hPad))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = hPad, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Kode", style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua))
                    Text(
                        text = expense.expenseNumber?.takeIf(String::isNotBlank) ?: expense.id,
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teks)
                            .copy(fontFamily = FontFamily.Monospace),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ForceCloseShiftDialog(
    session: CashSession,
    isClosing: Boolean,
    errorMessage: String?,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal, String?) -> Unit,
) {
    val expected = session.expectedCashAmount()
    var cashDigits by remember(session.id) { mutableStateOf(expected.toString()) }
    var note by remember(session.id) { mutableStateOf("") }
    val parsedAmount = cashDigits.toLongOrNull()
    val canSubmit = parsedAmount != null && parsedAmount >= 0L && !isClosing

    Dialog(onDismissRequest = { if (!isClosing) onDismiss() }) {
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .testTag("force-close-dialog"),
        ) {
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)) {
                Text(
                    text = "Tutup paksa shift?",
                    style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Shift ${session.userName ?: "kasir"} akan ditutup pemilik. Kas seharusnya ${formatRupiahFull(expected)}.",
                    style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
                )
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Kas dihitung (Rp)",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
                )
                Spacer(modifier = Modifier.height(6.dp))
                SingleFocusField(
                    value = cashDigits,
                    onValueChange = { next -> cashDigits = next.filter { it.isDigit() } },
                    placeholder = "0",
                    keyboardType = KeyboardType.Number,
                    colors = colors,
                    testTag = "force-close-cash-input",
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Catatan (opsional)",
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
                )
                Spacer(modifier = Modifier.height(6.dp))
                SingleFocusField(
                    value = note,
                    onValueChange = { if (it.length <= 120) note = it },
                    placeholder = "Misalnya kasir lupa tutup shift",
                    keyboardType = KeyboardType.Text,
                    colors = colors,
                    testTag = "force-close-note-input",
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = errorMessage,
                        style = keuanganTextStyle(13.sp, 18.sp, color = colors.merah),
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isClosing, onClick = onDismiss)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Kembali", style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks))
                    }
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (canSubmit) colors.merah else colors.garis)
                            .clickable(enabled = canSubmit) {
                                parsedAmount?.let { onConfirm(BigDecimal.valueOf(it), note) }
                            }
                            .padding(horizontal = 16.dp)
                            .testTag("force-close-confirm-btn"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isClosing) "Menutup..." else "Tutup paksa",
                            style = keuanganTextStyle(
                                14.sp,
                                20.sp,
                                FontWeight.SemiBold,
                                color = if (canSubmit) {
                                    if (colors.isDark) colors.latar else colors.teksTombolHijau
                                } else colors.teksKedua,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleFocusField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    colors: DagaraColorTokens,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.disentuh)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) colors.fokus else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            interactionSource = interactionSource,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            textStyle = keuanganTextStyle(16.sp, 24.sp, FontWeight.Medium, colors.teks),
            cursorBrush = SolidColor(colors.fokus),
            modifier = Modifier.fillMaxWidth().testTag(testTag),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(placeholder, style = keuanganTextStyle(16.sp, 24.sp, color = colors.teksContoh))
                }
                inner()
            },
        )
    }
}

@Composable
private fun DetailSectionBlock(
    title: String,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        if (!isTablet) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Spacer(modifier = Modifier.height(14.dp))
        }
        Text(
            text = title,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (isTablet) {
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.garis),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
            }
        } else {
            Column(content = content)
        }
    }
}

@Composable
private fun CalcRow(
    sign: String,
    label: String,
    value: String,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    isTotal: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .then(
                if (onClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)
                else Modifier
            )
            .padding(horizontal = if (isTablet) 16.dp else 0.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = sign,
            style = keuanganTextStyle(
                14.sp,
                20.sp,
                if (isTotal) FontWeight.Bold else FontWeight.SemiBold,
                if (isTotal) colors.teks else colors.teksKedua,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(18.dp),
        )
        Text(
            text = label,
            style = keuanganTextStyle(
                if (isTotal) 15.sp else 14.sp,
                if (isTotal) 22.sp else 20.sp,
                if (isTotal) FontWeight.Bold else FontWeight.Normal,
                if (isTotal) colors.teks else colors.teksKedua,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = keuanganTextStyle(
                if (isTotal) 15.sp else 14.sp,
                if (isTotal) 22.sp else 20.sp,
                if (isTotal) FontWeight.Bold else FontWeight.SemiBold,
                colors.teks,
                tabularNumbers = true,
            ),
        )
        if (onClick != null) {
            Icon(
                imageVector = KeuanganIcons.ChevronRight,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun DetailKeyValueList(
    rows: List<Pair<String, String>>,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) {
    val hPad = if (isTablet) 16.dp else 0.dp
    rows.forEachIndexed { index, (label, value) ->
        if (index > 0) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(horizontal = hPad))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = hPad, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = value,
                style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teks, tabularNumbers = true),
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
