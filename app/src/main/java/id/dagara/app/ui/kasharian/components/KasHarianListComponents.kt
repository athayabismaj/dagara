package id.dagara.app.ui.kasharian.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.kasharian.ShiftStatusTone
import id.dagara.app.ui.kasharian.displayCashAmount
import id.dagara.app.ui.kasharian.formatDateShort
import id.dagara.app.ui.kasharian.formatTimeDot
import id.dagara.app.ui.kasharian.isOpenShift
import id.dagara.app.ui.kasharian.parseLocalDateTime
import id.dagara.app.ui.kasharian.shiftShortNumber
import id.dagara.app.ui.kasharian.shiftStatusBadge
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun ShiftRow(
    session: CashSession,
    grouped: Boolean,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val shiftNo = shiftShortNumber(session)
    val openDate = parseLocalDateTime(session.openedAt)?.toLocalDate()
    val datePrefix = when {
        grouped || openDate == null -> ""
        openDate == today -> "Hari ini, "
        else -> "${formatDateShort(openDate)}, "
    }
    val subtitle = if (session.isOpenShift()) {
        "Shift $shiftNo · ${datePrefix}sejak ${formatTimeDot(session.openedAt)}"
    } else {
        "Shift $shiftNo · $datePrefix${formatTimeDot(session.openedAt)}–${formatTimeDot(session.closedAt)}"
    }
    val (statusLabel, showDot, tone) = shiftStatusBadge(session)
    val statusColor = when (tone) {
        ShiftStatusTone.OK -> colors.hijau
        ShiftStatusTone.NEUTRAL -> colors.teksKedua
        ShiftStatusTone.RED -> colors.merah
        ShiftStatusTone.AMBER -> colors.kuning
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 16.dp else 12.dp,
                top = 12.dp,
                bottom = 12.dp,
            )
            .testTag("shift-row-${session.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = session.userName ?: "Kasir",
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatRupiahFull(session.displayCashAmount()),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showDot) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                }
                Text(
                    text = statusLabel,
                    style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, statusColor),
                    maxLines = 1,
                )
            }
        }
        Icon(
            imageVector = KeuanganIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun ExpenseRow(
    expense: CashExpense,
    grouped: Boolean,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val category = expense.category?.takeIf(String::isNotBlank) ?: "Pengeluaran"
    val expDate = parseLocalDateTime(expense.createdAt)?.toLocalDate()
    val dateMid = when {
        grouped || expDate == null -> ""
        expDate == today -> " · Hari ini"
        else -> " · ${formatDateShort(expDate)}"
    }
    val subtitle = "$category$dateMid · ${expense.userName ?: "-"}"
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 16.dp else 12.dp,
                top = 12.dp,
                bottom = 12.dp,
            )
            .testTag("expense-row-${expense.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = expense.description,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatRupiahFull(expense.amount.toLong()),
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatTimeDot(expense.createdAt),
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Normal, colors.teksKedua, tabularNumbers = true),
                maxLines = 1,
            )
        }
        Icon(
            imageVector = KeuanganIcons.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}
