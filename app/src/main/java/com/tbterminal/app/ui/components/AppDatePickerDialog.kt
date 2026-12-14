package com.tbterminal.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tbterminal.app.ui.dashboard.owner.FilterModalScrimColor
import com.tbterminal.app.ui.dashboard.owner.ownerTextStyle
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerGreenInk
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val INDONESIAN_MONTHS = listOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni",
    "Juli", "Agustus", "September", "Oktober", "November", "Desember"
)

private val PreviewDateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID"))

/**
 * Modern Indonesian Calendar Date Picker Dialog
 * Supports selection modes: "Hari" (single day), "Minggu" (full week Mon-Sun),
 * and "Bulan" (full month 1st to last day).
 */
@Composable
fun AppDatePickerDialog(
    initialDate: String? = null,
    title: String? = null,
    subtitle: String? = null,
    initialMode: String = "Hari",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit = {},
    onConfirmRange: ((startDate: String, endDate: String, mode: String) -> Unit)? = null
) {
    val parsedInitialDate = remember(initialDate) {
        initialDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
    }
    var currentMode by remember {
        mutableStateOf(
            when (initialMode.lowercase()) {
                "bulan", "bulan ini" -> "Bulan"
                "minggu", "minggu ini" -> "Minggu"
                else -> "Hari"
            }
        )
    }
    var selectedDate by remember { mutableStateOf(parsedInitialDate) }
    var displayedYearMonth by remember { mutableStateOf(YearMonth.from(parsedInitialDate)) }
    var isSelectingMonthYear by remember { mutableStateOf(false) }

    val today = remember { LocalDate.now() }

    val resolvedTitle = title ?: when (currentMode) {
        "Bulan" -> "Pilih Bulan"
        "Minggu" -> "Pilih Minggu"
        else -> "Pilih Tanggal"
    }
    val resolvedSubtitle = subtitle ?: when (currentMode) {
        "Bulan" -> "Pilih tanggal/bulan untuk filter 1 bulan penuh"
        "Minggu" -> "Pilih tanggal untuk filter 1 minggu penuh"
        else -> "Filter transaksi berdasarkan tanggal"
    }

    val daysInMonth = displayedYearMonth.lengthOfMonth()
    val monthName = INDONESIAN_MONTHS[displayedYearMonth.monthValue - 1]

    val (rangeStart, rangeEnd) = when (currentMode) {
        "Bulan" -> {
            val start = displayedYearMonth.atDay(1)
            val end = displayedYearMonth.atEndOfMonth()
            start to end
        }
        "Minggu" -> {
            val start = selectedDate.with(DayOfWeek.MONDAY)
            val end = selectedDate.with(DayOfWeek.SUNDAY)
            start to end
        }
        else -> {
            selectedDate to selectedDate
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FilterModalScrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(SurfaceWhite)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(top = 12.dp, bottom = 20.dp)
            ) {
                AppModalHeader(
                    title = resolvedTitle,
                    subtitle = resolvedSubtitle,
                    isTablet = false,
                    onDismiss = onDismiss
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Spacer(modifier = Modifier.height(8.dp))

                    // Month Navigation Selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { isSelectingMonthYear = !isSelectingMonthYear }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$monthName ${displayedYearMonth.year}",
                                style = ownerTextStyle(
                                    fontSize = 16.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Ink
                                )
                            )
                            Icon(
                                imageVector = if (isSelectingMonthYear) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = "Pilih Bulan dan Tahun",
                                tint = Muted,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        displayedYearMonth = displayedYearMonth.minusMonths(1)
                                        if (currentMode == "Bulan") {
                                            selectedDate = displayedYearMonth.atDay(1)
                                        }
                                    }
                                    .semantics { contentDescription = "Bulan Sebelumnya" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = null,
                                    tint = Ink,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        displayedYearMonth = displayedYearMonth.plusMonths(1)
                                        if (currentMode == "Bulan") {
                                            selectedDate = displayedYearMonth.atDay(1)
                                        }
                                    }
                                    .semantics { contentDescription = "Bulan Berikutnya" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Ink,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (isSelectingMonthYear) {
                        MonthYearQuickPicker(
                            currentYearMonth = displayedYearMonth,
                            onYearMonthSelected = { ym ->
                                displayedYearMonth = ym
                                selectedDate = ym.atDay(1)
                                isSelectingMonthYear = false
                            }
                        )
                    } else {
                        // Days of Week Header (Indonesian: S S R K J S M, Senin - Minggu)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            val daysHeader = listOf(
                                "S" to Muted,
                                "S" to Muted,
                                "R" to Muted,
                                "K" to Muted,
                                "J" to Muted,
                                "S" to Muted,
                                "M" to FieldErrorColor
                            )
                            daysHeader.forEach { (initial, color) ->
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initial,
                                        style = ownerTextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = color
                                        )
                                    )
                                }
                            }
                        }

                        // Calendar Month Matrix (Monday = 0 ... Sunday = 6)
                        val firstDayOfMonth = displayedYearMonth.atDay(1)
                        val startOffset = firstDayOfMonth.dayOfWeek.value - 1
                        val totalSlots = startOffset + daysInMonth
                        val rowCount = (totalSlots + 6) / 7

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (row in 0 until rowCount) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceAround,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    for (col in 0..6) {
                                        val slotIndex = row * 7 + col
                                        val dayNumber = slotIndex - startOffset + 1
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (dayNumber in 1..daysInMonth) {
                                                val date = displayedYearMonth.atDay(dayNumber)
                                                val isSunday = col == 6
                                                val isToday = date == today
                                                val isSelected = date == selectedDate

                                                when (currentMode) {
                                                    "Minggu" -> {
                                                        val isInWeek = !date.isBefore(rangeStart) && !date.isAfter(rangeEnd)
                                                        if (isInWeek) {
                                                            when {
                                                                date == rangeStart -> {
                                                                    Row(modifier = Modifier.fillMaxWidth().height(32.dp)) {
                                                                        Spacer(modifier = Modifier.weight(1f))
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .weight(1f)
                                                                                .fillMaxHeight()
                                                                                .background(BrandTint)
                                                                        )
                                                                    }
                                                                }
                                                                date == rangeEnd -> {
                                                                    Row(modifier = Modifier.fillMaxWidth().height(32.dp)) {
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .weight(1f)
                                                                                .fillMaxHeight()
                                                                                .background(BrandTint)
                                                                        )
                                                                        Spacer(modifier = Modifier.weight(1f))
                                                                    }
                                                                }
                                                                else -> {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .fillMaxWidth()
                                                                            .height(32.dp)
                                                                            .background(BrandTint)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    "Bulan" -> {
                                                        when {
                                                            date.dayOfMonth == 1 -> {
                                                                Row(modifier = Modifier.fillMaxWidth().height(32.dp)) {
                                                                    Spacer(modifier = Modifier.weight(1f))
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .weight(1f)
                                                                            .fillMaxHeight()
                                                                            .background(BrandTint)
                                                                    )
                                                                }
                                                            }
                                                            date.dayOfMonth == daysInMonth -> {
                                                                Row(modifier = Modifier.fillMaxWidth().height(32.dp)) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .weight(1f)
                                                                            .fillMaxHeight()
                                                                            .background(BrandTint)
                                                                    )
                                                                    Spacer(modifier = Modifier.weight(1f))
                                                                }
                                                            }
                                                            else -> {
                                                                val shape = when {
                                                                    col == 0 -> RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
                                                                    col == 6 -> RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
                                                                    else -> RoundedCornerShape(0.dp)
                                                                }
                                                                Box(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .height(32.dp)
                                                                        .background(BrandTint, shape)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }

                                                val isSolidStart = when (currentMode) {
                                                    "Hari" -> isSelected
                                                    "Minggu" -> date == rangeStart
                                                    "Bulan" -> date.dayOfMonth == 1
                                                    else -> isSelected
                                                }
                                                val isBorderEnd = when (currentMode) {
                                                    "Minggu" -> date == rangeEnd
                                                    "Bulan" -> date.dayOfMonth == daysInMonth
                                                    else -> false
                                                }
                                                val isInRangeMiddle = when (currentMode) {
                                                    "Minggu" -> !date.isBefore(rangeStart) && !date.isAfter(rangeEnd) && !isSolidStart && !isBorderEnd
                                                    "Bulan" -> date.dayOfMonth in 2 until daysInMonth
                                                    else -> false
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .then(
                                                            when {
                                                                isSolidStart -> Modifier.background(Brand, CircleShape)
                                                                isBorderEnd -> Modifier
                                                                    .background(SurfaceWhite, CircleShape)
                                                                    .border(2.dp, Brand, CircleShape)
                                                                else -> Modifier
                                                            }
                                                        )
                                                        .clip(CircleShape)
                                                        .clickable { selectedDate = date },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        Text(
                                                            text = dayNumber.toString(),
                                                            style = ownerTextStyle(
                                                                fontSize = 12.sp,
                                                                lineHeight = 14.sp,
                                                                fontWeight = when {
                                                                    isSolidStart || isBorderEnd || isInRangeMiddle -> FontWeight.Bold
                                                                    isSunday -> FontWeight.SemiBold
                                                                    else -> FontWeight.Medium
                                                                },
                                                                color = when {
                                                                    isSolidStart -> OnBrand
                                                                    isBorderEnd -> if (isSunday) FieldErrorColor else OwnerGreenInk
                                                                    isInRangeMiddle -> OwnerGreenInk
                                                                    isSunday -> FieldErrorColor
                                                                    else -> Ink
                                                                },
                                                                tabularNumbers = true
                                                            )
                                                        )
                                                        if (isToday && !isSolidStart) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(3.dp)
                                                                    .background(
                                                                        if (isInRangeMiddle || isBorderEnd) OwnerGreenInk else Brand,
                                                                        CircleShape
                                                                    )
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.size(32.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = OwnerDivider)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Selection Summary Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = Brand,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Periode terpilih:",
                                    style = ownerTextStyle(
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Muted
                                    )
                                )
                                Text(
                                    text = when (currentMode) {
                                        "Bulan", "Minggu" -> "${rangeStart.format(PreviewDateFormatter)} – ${rangeEnd.format(PreviewDateFormatter)}"
                                        else -> rangeStart.format(PreviewDateFormatter)
                                    },
                                    style = ownerTextStyle(
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Ink,
                                        tabularNumbers = true
                                    )
                                )
                            }
                        }
                        Text(
                            text = when (currentMode) {
                                "Bulan" -> "${displayedYearMonth.lengthOfMonth()} Hari"
                                "Minggu" -> "7 Hari"
                                else -> "1 Hari"
                            },
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = Muted,
                                tabularNumbers = true
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Footer Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppModalSecondaryButton(
                            text = "Batal",
                            onClick = onDismiss,
                            height = 48.dp,
                            cornerRadius = 14.dp,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f)
                        )
                        AppModalPrimaryButton(
                            text = "Terapkan",
                            onClick = {
                                if (onConfirmRange != null) {
                                    onConfirmRange.invoke(rangeStart.toString(), rangeEnd.toString(), currentMode)
                                } else {
                                    onConfirm(rangeStart.toString())
                                }
                            },
                            height = 48.dp,
                            cornerRadius = 14.dp,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1.4f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthYearQuickPicker(
    currentYearMonth: YearMonth,
    onYearMonthSelected: (YearMonth) -> Unit
) {
    var selectedYear by remember { mutableStateOf(currentYearMonth.year) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { selectedYear -= 1 }
                    .semantics { contentDescription = "Tahun Lalu" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = Ink
                )
            }
            Text(
                text = selectedYear.toString(),
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    tabularNumbers = true
                )
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { selectedYear += 1 }
                    .semantics { contentDescription = "Tahun Depan" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = Ink
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(INDONESIAN_MONTHS.indices.toList()) { monthIndex ->
                val month = monthIndex + 1
                val isSelected = selectedYear == currentYearMonth.year && month == currentYearMonth.monthValue
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) Brand else ChipBg)
                        .clickable {
                            onYearMonthSelected(YearMonth.of(selectedYear, month))
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = INDONESIAN_MONTHS[monthIndex],
                        style = ownerTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) OnBrand else Ink
                        )
                    )
                }
            }
        }
    }
}

