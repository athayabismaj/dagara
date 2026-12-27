package id.dagara.app.ui.kasir.bayar.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.ThousandSeparatorVisualTransformation
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.theme.DagaraColorTokens

/** Kartu satu kelompok isian. */
@Composable
internal fun BayarCard(testTag: String, colors: DagaraColorTokens, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

/** Judul isian dan kolomnya; [side] di kanan judul. */
@Composable
internal fun BayarField(
    title: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    side: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                title,
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.teksKedua),
                modifier = Modifier.weight(1f),
            )
            side()
        }
        content()
    }
}

@Composable
internal fun RupiahField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    testTag: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    placeholder: String = "0",
    /** Isian utama halaman, angkanya paling besar. */
    isLarge: Boolean = false,
) {
    val style = if (isLarge) {
        berandaTextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true)
    } else {
        berandaTextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = colors.teks, tabularNumbers = true)
    }
    KasirTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        testTag = testTag,
        colors = colors,
        modifier = modifier.heightIn(min = if (isLarge) 56.dp else 48.dp),
        label = label,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        visualTransformation = ThousandSeparatorVisualTransformation,
        leading = {
            Text(
                "Rp",
                style = berandaTextStyle(
                    fontSize = if (isLarge) 18.sp else 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.teksKedua,
                ),
            )
        },
        isFilled = true,
        textStyle = style,
    )
}

/** Satu pilihan di [BayarChoices]. */
internal data class BayarChoice(val label: String, val isSelected: Boolean, val testTag: String, val onClick: () -> Unit)

/** Pilihan cepat selebar kolomnya, berbagi rata. */
@Composable
internal fun BayarChoices(choices: List<BayarChoice>, enabled: Boolean, colors: DagaraColorTokens) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        choices.forEach { choice ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .selectable(selected = choice.isSelected, enabled = enabled, role = Role.Button, onClick = choice.onClick)
                    .testTag(choice.testTag),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .border(if (choice.isSelected) 2.dp else 1.dp, if (choice.isSelected) colors.fokus else colors.garisKolom, RoundedCornerShape(8.dp))
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        choice.label,
                        maxLines = 1,
                        style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.teks, tabularNumbers = true),
                    )
                }
            }
        }
    }
}

/** Baris [BayarRadioList]. */
internal data class BayarOption(val id: String, val title: String, val subtitle: String? = null, val isAvailable: Boolean = true)

@Composable
internal fun BayarRadioList(
    options: List<BayarOption>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    testTag: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
) {
    Column(modifier = Modifier.fillMaxWidth().border(1.dp, colors.garis, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).selectableGroup()) {
        options.forEachIndexed { index, option ->
            val isSelected = option.id == selectedId
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .selectable(selected = isSelected, enabled = enabled && option.isAvailable, role = Role.RadioButton) { onSelect(option.id) }
                    .alpha(if (option.isAvailable) 1f else 0.6f)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("$testTag-$index"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .border(if (isSelected) 6.dp else 2.dp, if (isSelected) colors.tombolHijau else colors.garisKolom, CircleShape),
                )
                Column {
                    Text(option.title, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
                    option.subtitle?.let {
                        Text(it, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true))
                    }
                }
            }
        }
    }
}
