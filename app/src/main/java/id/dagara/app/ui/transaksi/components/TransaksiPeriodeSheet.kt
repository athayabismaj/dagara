package id.dagara.app.ui.transaksi.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.DateInputBox
import id.dagara.app.ui.keuangan.shared.DatePickModal
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.TagihanFilterSheetHeader
import id.dagara.app.ui.keuangan.shared.formatDateRangeLabel
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.transaksi.formatPeriodButtonLabel
import java.time.LocalDate

/**
 * Lembar Pilih periode untuk Riwayat penjualan & pembelian (`SPESIFIKASI.md` poin 9).
 * Pilihan bawaan = Bulan ini; opsi `Semua` tanpa batas tanggal (backend transaksi/pembelian tidak membatasi rentang).
 */
@Composable
internal fun TransaksiPeriodeSheet(
    isTablet: Boolean,
    initialPeriod: KeuanganPeriodPreset,
    initialStart: LocalDate,
    initialEnd: LocalDate,
    today: LocalDate,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApply: (KeuanganPeriodPreset, LocalDate, LocalDate) -> Unit,
) {
    var draftPeriod by remember(initialPeriod) { mutableStateOf(initialPeriod) }
    var draftStart by remember(initialStart) { mutableStateOf(initialStart) }
    var draftEnd by remember(initialEnd) { mutableStateOf(initialEnd) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    val isDirty = draftPeriod != KeuanganPeriodPreset.BULAN_INI

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "transaksi-periode-sheet",
    ) {
        TagihanFilterSheetHeader(
            title = "Pilih periode",
            isDirty = isDirty,
            colors = colors,
            onDismiss = onDismiss,
            onReset = {
                draftPeriod = KeuanganPeriodPreset.BULAN_INI
                draftStart = today.withDayOfMonth(1)
                draftEnd = today
            },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 4.dp),
        ) {
            val presets = listOf(
                KeuanganPeriodPreset.HARI_INI,
                KeuanganPeriodPreset.MINGGU_INI,
                KeuanganPeriodPreset.BULAN_INI,
                KeuanganPeriodPreset.SEMUA,
                KeuanganPeriodPreset.PILIH_TANGGAL,
            )
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.garis),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    presets.forEachIndexed { index, preset ->
                        if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                        val isSelected = draftPeriod == preset
                        val label = if (preset == KeuanganPeriodPreset.SEMUA) "Semua" else preset.label
                        val sub = when (preset) {
                            KeuanganPeriodPreset.SEMUA -> "Tanpa batas tanggal"
                            KeuanganPeriodPreset.PILIH_TANGGAL -> if (isSelected) {
                                formatDateRangeLabel(preset, draftStart, draftEnd, today)
                            } else {
                                "Tentukan dari dan sampai"
                            }
                            else -> formatDateRangeLabel(preset, draftStart, draftEnd, today)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.RadioButton) { draftPeriod = preset }
                                .semantics {
                                    role = Role.RadioButton
                                    selected = isSelected
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("periode-option-${preset.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = label,
                                    style = keuanganTextStyle(
                                        15.sp,
                                        22.sp,
                                        if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        colors.teks,
                                    ),
                                )
                                Text(
                                    text = sub,
                                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (isSelected) 6.dp else 2.dp,
                                        color = if (isSelected) colors.tautan else colors.garisHeader,
                                        shape = CircleShape,
                                    )
                                    .background(colors.permukaan),
                            )
                        }
                    }
                }
            }
            if (draftPeriod == KeuanganPeriodPreset.PILIH_TANGGAL) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DateInputBox(
                        label = "Dari",
                        date = draftStart,
                        colors = colors,
                        onClick = { pickingStart = true },
                        modifier = Modifier.weight(1f).testTag("periode-date-start"),
                    )
                    DateInputBox(
                        label = "Sampai",
                        date = draftEnd,
                        colors = colors,
                        onClick = { pickingEnd = true },
                        modifier = Modifier.weight(1f).testTag("periode-date-end"),
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 12.dp,
                    bottom = if (isTablet) 20.dp else 28.dp,
                ),
        ) {
            val buttonLabel = if (draftPeriod == KeuanganPeriodPreset.SEMUA) {
                "Tampilkan semua"
            } else {
                "Tampilkan ${formatPeriodButtonLabel(draftPeriod, draftStart, draftEnd, today)}"
            }
            PrimarySheetButton(
                label = buttonLabel,
                enabled = true,
                colors = colors,
                onClick = {
                    val a = if (draftStart <= draftEnd) draftStart else draftEnd
                    val b = if (draftStart <= draftEnd) draftEnd else draftStart
                    onApply(draftPeriod, a, b)
                },
                testTag = "periode-apply-btn",
            )
        }
    }

    if (pickingStart) {
        DatePickModal(
            initialDate = draftStart,
            maxDate = today,
            onDismiss = { pickingStart = false },
            onConfirm = {
                draftStart = it
                pickingStart = false
            },
        )
    }
    if (pickingEnd) {
        DatePickModal(
            initialDate = draftEnd,
            maxDate = today,
            onDismiss = { pickingEnd = false },
            onConfirm = {
                draftEnd = it
                pickingEnd = false
            },
        )
    }
}
