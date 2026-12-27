package id.dagara.app.ui.kasir.penawaran

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirQuickPicks
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.keuangan.shared.DateInputBox
import id.dagara.app.ui.keuangan.shared.DatePickModal
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.LocalDate

private val periods = listOf(
    KeuanganPeriodPreset.SEMUA,
    KeuanganPeriodPreset.HARI_INI,
    KeuanganPeriodPreset.MINGGU_INI,
    KeuanganPeriodPreset.BULAN_INI,
    KeuanganPeriodPreset.PILIH_TANGGAL,
)
private val statuses: List<PenawaranStatus?> = listOf(null) + PenawaranStatus.entries

@Composable
internal fun PenawaranFilterSheet(
    applied: PenawaranFilter,
    today: LocalDate,
    onApply: (PenawaranFilter) -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    var draft by remember { mutableStateOf(applied) }
    var picksStart by remember { mutableStateOf<Boolean?>(null) }
    KasirSheet(
        title = "Filter penawaran",
        testTag = "penawaran-filter",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            if (draft != PenawaranFilter()) {
                KasirOutlineButton("Reset", { draft = PenawaranFilter() }, "penawaran-filter-reset", colors, Modifier.weight(1f))
            }
            PrimarySheetButton("Terapkan", enabled = true, colors, { onApply(draft) }, "penawaran-filter-terapkan", modifier = Modifier.weight(1f))
        },
    ) {
        GroupTitle("Status", colors)
        KasirQuickPicks(
            labels = statuses.map { it?.label ?: "Semua" },
            testTag = "penawaran-status",
            colors = colors,
            onPick = { draft = draft.copy(status = statuses[it]) },
            selectedIndex = statuses.indexOf(draft.status),
        )
        GroupTitle("Dibuat", colors)
        KasirQuickPicks(
            labels = periods.map { it.label },
            testTag = "penawaran-periode",
            colors = colors,
            onPick = { index ->
                val isCustom = periods[index] == KeuanganPeriodPreset.PILIH_TANGGAL
                draft = draft.copy(
                    period = periods[index],
                    start = if (isCustom) draft.start ?: today.withDayOfMonth(1) else null,
                    end = if (isCustom) draft.end ?: today else null,
                )
            },
            selectedIndex = periods.indexOf(draft.period),
        )
        if (draft.period == KeuanganPeriodPreset.PILIH_TANGGAL) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateInputBox("Dari", draft.start ?: today, colors, { picksStart = true }, Modifier.weight(1f).testTag("penawaran-dari"))
                DateInputBox("Sampai", draft.end ?: today, colors, { picksStart = false }, Modifier.weight(1f).testTag("penawaran-sampai"))
            }
        }
        GroupTitle("Urutkan", colors)
        KasirQuickPicks(
            labels = PenawaranSort.entries.map { it.label },
            testTag = "penawaran-urutan",
            colors = colors,
            onPick = { draft = draft.copy(sort = PenawaranSort.entries[it]) },
            selectedIndex = draft.sort.ordinal,
        )
    }
    picksStart?.let { isStart ->
        DatePickModal(
            initialDate = (if (isStart) draft.start else draft.end) ?: today,
            maxDate = today,
            onDismiss = { picksStart = null },
            onConfirm = { date ->
                draft = if (isStart) draft.copy(start = date) else draft.copy(end = date)
                picksStart = null
            },
        )
    }
}

@Composable
private fun GroupTitle(text: String, colors: DagaraColorTokens) {
    Text(
        text,
        style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua),
        modifier = Modifier.semantics { heading() },
    )
}
