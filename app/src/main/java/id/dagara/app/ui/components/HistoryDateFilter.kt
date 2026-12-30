package id.dagara.app.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HistoryBorder = Color(0xFFE2E8F0)
private val HistoryText = Color(0xFF0F172A)
private val HistoryMuted = Color(0xFF64748B)
private val HistoryPrimary = Color(0xFF059669)

@Composable
fun HistoryDateFilter(
    selectedDate: String?,
    onPreviousDate: () -> Unit,
    onNextDate: () -> Unit,
    onCalendarClick: () -> Unit,
    onClearDate: () -> Unit,
    displayTextOverride: String? = null,
    showClearButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    val displayText = displayTextOverride ?: selectedDate?.toDisplayDate() ?: "Hari ini"
    val isToday = selectedDate == LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HistoryBorder),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPreviousDate,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.Default.ChevronLeft,
                    "Hari sebelumnya",
                    tint = HistoryMuted,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .widthIn(min = 0.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onCalendarClick)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Outlined.CalendarMonth,
                        "Pilih tanggal",
                        tint = HistoryPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        displayText,
                        color = HistoryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 210.dp)
                    )
                    if (selectedDate != null && showClearButton) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onClearDate),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Close,
                                "Kembali ke hari ini",
                                tint = HistoryMuted.copy(alpha = 0.6f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onNextDate,
                enabled = selectedDate != null && !isToday,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.Default.ChevronRight,
                    "Hari berikutnya",
                    tint = if (selectedDate != null && !isToday) HistoryMuted else HistoryBorder,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun HistoryDatePickerDialog(
    currentDate: String?,
    initialMode: String = "Hari",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit = {},
    onConfirmRange: ((startDate: String, endDate: String, mode: String) -> Unit)? = null
) {
    AppDatePickerDialog(
        initialDate = currentDate,
        initialMode = initialMode,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        onConfirmRange = onConfirmRange
    )
}

private fun String.toDisplayDate(): String = runCatching {
    LocalDate.parse(this).format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.forLanguageTag("id-ID")))
}.getOrDefault(this)
