package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.hours.BusinessDay
import id.dagara.app.ui.settings.BusinessDayInput
import id.dagara.app.ui.settings.BusinessHoursForm
import id.dagara.app.ui.settings.BusinessHoursUiState
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.hoursLabel
import id.dagara.app.ui.settings.indonesianName
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors
import java.time.DayOfWeek

@Composable
internal fun ColumnScope.BusinessHoursContent(
    state: BusinessHoursUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onEdit: (BusinessHoursForm.() -> BusinessHoursForm) -> Unit,
    onSave: () -> Unit,
) {
    var editedDay by remember { mutableStateOf<BusinessDay?>(null) }
    val form = state.form

    SettingsCard(colors = colors, modifier = Modifier.testTag("settings-section-business-hours")) {
        SettingsSwitchRow(
            title = "Pakai jam buka",
            description = "Kasir hanya bisa buka shift pada jam ini, mulai 30 menit sebelumnya.",
            checked = form.isEnabled,
            onCheckedChange = { isEnabled -> onEdit { copy(isEnabled = isEnabled) } },
            colors = colors,
            modifier = Modifier.testTag("settings-business-hours-enabled"),
        )
        if (form.isEnabled) {
            Column {
                form.days.forEach { day ->
                    HorizontalDivider(color = colors.garis)
                    BusinessDayRow(day, colors) { editedDay = day }
                }
            }
            if (form.isEveryDayClosed) {
                SettingsWarning("Semua hari libur, jadi kasir tidak bisa buka shift tanpa izin kamu.", colors)
            }
        }
        SettingsSaveButton(state.isSaving, state.hasChanges, onSave, colors, "settings-business-hours-save")
    }

    editedDay?.let { day ->
        BusinessDaySheet(
            day = day,
            hasOtherOpenDay = form.days.any { it.day != day.day && !it.isClosed },
            isTablet = isTablet,
            colors = colors,
            onDismiss = { editedDay = null },
            onDone = { changed ->
                editedDay = null
                onEdit { withDay(changed) }
            },
            onUseForOpenDays = { changed ->
                editedDay = null
                onEdit { withSameHoursOnOpenDays(changed) }
            },
        )
    }
}

@Composable
private fun BusinessDayRow(day: BusinessDay, colors: DagaraColorTokens, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = "Ubah jam ${day.day.indonesianName}", onClick = onClick)
            .testTag("settings-business-day-${day.day.name}")
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingsLabel(day.day.indonesianName, colors)
        Text(
            text = day.hoursLabel(),
            textAlign = TextAlign.End,
            style = profileTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teksKedua),
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun BusinessDaySheet(
    day: BusinessDay,
    hasOtherOpenDay: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onDone: (BusinessDay) -> Unit,
    onUseForOpenDays: (BusinessDay) -> Unit,
) {
    var input by remember(day) { mutableStateOf(BusinessDayInput.of(day)) }
    var showErrors by remember(day) { mutableStateOf(false) }
    val submit: ((BusinessDay) -> Unit) -> Unit = { action ->
        val changed = input.toDayOrNull()
        if (changed == null) showErrors = true else action(changed)
    }
    SettingsFormSheet(
        title = day.day.indonesianName,
        isTablet = isTablet,
        colors = colors,
        onDismiss = onDismiss,
        onSubmit = { submit(onDone) },
        submitText = "Selesai",
        testTag = "settings-business-day-sheet",
    ) {
        SettingsSwitchRow(
            title = "Libur",
            checked = input.isClosed,
            onCheckedChange = { input = input.copy(isClosed = it) },
            colors = colors,
            modifier = Modifier.testTag("settings-business-day-closed"),
        )
        if (!input.isClosed) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ClockField("Jam buka", input.open, input.openError.takeIf { showErrors }, colors, "settings-business-day-open", Modifier.weight(1f)) {
                    input = input.copy(open = it)
                }
                ClockField("Jam tutup", input.close, input.closeError.takeIf { showErrors }, colors, "settings-business-day-close", Modifier.weight(1f)) {
                    input = input.copy(close = it)
                }
            }
            if (input.toDayOrNull()?.isOvernight == true) {
                SettingsHint("Tutup lewat tengah malam, jadi berlaku sampai besok.", colors)
            }
            if (hasOtherOpenDay) {
                SettingsOutlineButton(
                    text = "Samakan ke hari buka lainnya",
                    onClick = { submit(onUseForOpenDays) },
                    colors = colors,
                    modifier = Modifier.fillMaxWidth().testTag("settings-business-day-copy"),
                )
            }
        }
    }
}

@Composable
private fun ClockField(
    label: String,
    digits: String,
    error: String?,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    ProfileFormField(
        label = label,
        value = digits,
        onValueChange = { onChange(BusinessDayInput.digitsOf(it)) },
        colors = colors,
        modifier = modifier,
        placeholder = "08.00",
        errorMessage = error,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = ClockTransformation,
        fieldTestTag = testTag,
    )
}

/** Menampilkan `0800` sebagai `08.00`. */
private object ClockTransformation : VisualTransformation {
    private const val HOUR_DIGITS = 2

    override fun filter(text: AnnotatedString): TransformedText {
        if (text.length <= HOUR_DIGITS) return TransformedText(text, OffsetMapping.Identity)
        return TransformedText(
            AnnotatedString(text.text.take(HOUR_DIGITS) + "." + text.text.drop(HOUR_DIGITS)),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = if (offset <= HOUR_DIGITS) offset else offset + 1
                override fun transformedToOriginal(offset: Int) = if (offset <= HOUR_DIGITS) offset else offset - 1
            },
        )
    }
}

@Preview(widthDp = 390)
@Composable
private fun BusinessHoursContentPreview() {
    val form = BusinessHoursForm(isEnabled = true).withDay(BusinessDay(DayOfWeek.SUNDAY, isClosed = true))
    Column {
        BusinessHoursContent(BusinessHoursUiState(isLoading = false, isLoaded = true, form = form), false, LightDagaraColors, {}, {})
    }
}
