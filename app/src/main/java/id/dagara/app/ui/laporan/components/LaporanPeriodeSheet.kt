package id.dagara.app.ui.laporan.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.DateInputBox
import id.dagara.app.ui.keuangan.shared.DatePickModal
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.laporan.LaporanPeriodOption
import id.dagara.app.ui.laporan.formatLaporanRangeCaption
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun LaporanPeriodeSheet(
    initialPeriod: LaporanPeriodOption,
    initialStart: LocalDate,
    initialEnd: LocalDate,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onApply: (LaporanPeriodOption, LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftPeriod by remember(initialPeriod) { mutableStateOf(initialPeriod) }
    var draftStart by remember(initialStart) { mutableStateOf(initialStart) }
    var draftEnd by remember(initialEnd) { mutableStateOf(initialEnd) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    val canReset = draftPeriod != LaporanPeriodOption.BULAN_INI
    val buttonLabel = "Tampilkan ${formatLaporanRangeCaption(draftPeriod, draftStart, draftEnd, today)}"

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "laporan-period-sheet",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) {
                SheetIconButton(
                    icon = KeuanganIcons.Close,
                    description = "Tutup",
                    tint = colors.teks,
                    colors = colors,
                    onClick = onDismiss,
                    testTag = "laporan-period-close",
                )
            }
            Text(
                text = "Periode laporan",
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
                Text(
                    text = "Reset",
                    style = keuanganTextStyle(
                        15.sp,
                        22.sp,
                        FontWeight.SemiBold,
                        if (canReset) colors.tautan else colors.teksKedua.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .let {
                            if (canReset) {
                                it.clickable(role = Role.Button) {
                                    draftPeriod = LaporanPeriodOption.BULAN_INI
                                    draftStart = today.withDayOfMonth(1)
                                    draftEnd = today
                                }
                            } else it
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("laporan-period-reset"),
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 4.dp),
        ) {
            LaporanPeriodOption.entries.forEachIndexed { index, option ->
                val selectedOption = draftPeriod == option
                val caption = when (option) {
                    LaporanPeriodOption.PILIH_TANGGAL -> if (selectedOption) "" else "Tentukan sendiri"
                    else -> formatLaporanRangeCaption(option, draftStart, draftEnd, today)
                }
                PeriodRadioRow(
                    title = option.label,
                    caption = caption,
                    selected = selectedOption,
                    colors = colors,
                    onClick = { draftPeriod = option },
                    testTag = "laporan-period-option-${option.name.lowercase()}",
                )
                if (option == LaporanPeriodOption.PILIH_TANGGAL && selectedOption) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DateInputBox(
                            label = "Dari",
                            date = draftStart,
                            colors = colors,
                            onClick = { pickingStart = true },
                            modifier = Modifier.weight(1f).testTag("laporan-period-date-start"),
                        )
                        DateInputBox(
                            label = "Sampai",
                            date = draftEnd,
                            colors = colors,
                            onClick = { pickingEnd = true },
                            modifier = Modifier.weight(1f).testTag("laporan-period-date-end"),
                        )
                    }
                }
                if (index < LaporanPeriodOption.entries.lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = colors.garis)
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            PrimarySheetButton(
                label = buttonLabel,
                enabled = true,
                colors = colors,
                onClick = { onApply(draftPeriod, draftStart, draftEnd) },
                testTag = "laporan-period-apply",
            )
        }
    }

    if (pickingStart) {
        DatePickModal(
            initialDate = draftStart,
            maxDate = today,
            onDismiss = { pickingStart = false },
            onConfirm = { picked ->
                draftStart = picked
                if (draftEnd.isBefore(picked)) draftEnd = picked
                pickingStart = false
            },
        )
    }

    if (pickingEnd) {
        DatePickModal(
            initialDate = draftEnd,
            maxDate = today,
            onDismiss = { pickingEnd = false },
            onConfirm = { picked ->
                draftEnd = picked
                if (picked.isBefore(draftStart)) draftStart = picked
                pickingEnd = false
            },
        )
    }
}

@Composable
private fun PeriodRadioRow(
    title: String,
    caption: String,
    selected: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = keuanganTextStyle(
                    15.sp,
                    22.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = colors.teks,
                ),
            )
            if (caption.isNotBlank()) {
                Text(
                    text = caption,
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(
                    width = if (selected) 6.dp else 2.dp,
                    color = if (selected) colors.tautan else colors.garisHeader,
                    shape = CircleShape,
                ),
        )
    }
}
