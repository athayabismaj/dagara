package id.dagara.app.ui.kasharian

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashSession
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.DetailSectionBlock
import id.dagara.app.ui.keuangan.shared.FilterChipPill
import id.dagara.app.ui.keuangan.shared.FilterDivider
import id.dagara.app.ui.keuangan.shared.FilterSectionHeader
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors

/**
 * Hubungan satu shift dengan jam buka toko. Status ringkas dari server tidak dipakai karena menyamakan shift yang dibuka
 * diam-diam dengan shift biasa yang masih melayani pembeli setelah jam tutup.
 */
internal enum class ShiftHours { OPENED_WITHOUT_PERMIT, OPENED_WITH_PERMIT, SOLD_AFTER_CLOSING }

internal val CashSession.hours: ShiftHours?
    get() = when {
        openedOutsideHours && outsideHoursPermit == null -> ShiftHours.OPENED_WITHOUT_PERMIT
        openedOutsideHours -> ShiftHours.OPENED_WITH_PERMIT
        outsideHoursTransactionCount > 0 -> ShiftHours.SOLD_AFTER_CLOSING
        else -> null
    }

enum class ShiftHoursFilter(val label: String) {
    SEMUA("Semua"),
    TANPA_IZIN("Dibuka tanpa izin"),
    DENGAN_IZIN("Dibuka dengan izin"),
    LEWAT_TUTUP("Jualan lewat jam tutup"),
}

internal fun ShiftHoursFilter.matches(session: CashSession): Boolean = when (this) {
    ShiftHoursFilter.SEMUA -> true
    ShiftHoursFilter.TANPA_IZIN -> session.hours == ShiftHours.OPENED_WITHOUT_PERMIT
    ShiftHoursFilter.DENGAN_IZIN -> session.hours == ShiftHours.OPENED_WITH_PERMIT
    ShiftHoursFilter.LEWAT_TUTUP -> session.hours == ShiftHours.SOLD_AFTER_CLOSING
}

internal fun shiftHoursText(session: CashSession): String? = when (session.hours) {
    ShiftHours.OPENED_WITHOUT_PERMIT -> "Dibuka di luar jam tanpa izin"
    ShiftHours.OPENED_WITH_PERMIT -> {
        val approver = session.outsideHoursPermit?.approvedByName?.trim().orEmpty()
        if (approver.isEmpty()) "Dibuka di luar jam dengan izin" else "Dibuka di luar jam, diizinkan $approver"
    }
    ShiftHours.SOLD_AFTER_CLOSING -> "Jualan lewat jam tutup"
    null -> null
}

/** Baris kecil di bawah nama shift. Hanya yang tanpa izin yang diberi warna. */
@Composable
internal fun ShiftHoursLine(session: CashSession, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    val text = shiftHoursText(session) ?: return
    val isWithoutPermit = session.hours == ShiftHours.OPENED_WITHOUT_PERMIT
    Text(
        text = text,
        style = keuanganTextStyle(
            13.sp,
            18.sp,
            if (isWithoutPermit) FontWeight.SemiBold else FontWeight.Normal,
            if (isWithoutPermit) colors.kuning else colors.teksKedua,
        ),
        modifier = modifier.testTag("shift-hours-${session.id}"),
    )
}

/** Bagian "Jam buka" pada detail shift. */
@Composable
internal fun ShiftHoursSection(session: CashSession, isTablet: Boolean, colors: DagaraColorTokens) {
    if (session.hours == null) return
    DetailSectionBlock(title = "Jam buka", isTablet = isTablet, colors = colors) {
        // Di tablet bagian ini berada di dalam kotak bergaris.
        Column(modifier = if (isTablet) Modifier.padding(horizontal = 16.dp, vertical = 11.dp) else Modifier) {
            ShiftHoursLine(session, colors)
            if (session.hours == ShiftHours.SOLD_AFTER_CLOSING) {
                Text(
                    text = "${session.outsideHoursTransactionCount} nota dibuat setelah jam tutup. Biasa terjadi bila masih ada pembeli.",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShiftHoursFilterSection(
    selected: ShiftHoursFilter,
    countOf: (ShiftHoursFilter) -> Int?,
    colors: DagaraColorTokens,
    onSelect: (ShiftHoursFilter) -> Unit,
) {
    FilterDivider(colors)
    FilterSectionHeader("Jam buka", colors = colors)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ShiftHoursFilter.entries.forEach { option ->
            FilterChipPill(
                label = option.label,
                count = countOf(option),
                selected = selected == option,
                leadingDotColor = null,
                showCheckIcon = false,
                colors = colors,
                onClick = { onSelect(option) },
                testTag = "filter-hours-${option.name}",
            )
        }
    }
}

@Preview
@Composable
private fun ShiftHoursLinePreview() {
    ShiftHoursLine(sampleShifts().first().copy(openedOutsideHours = true), LightDagaraColors)
}
