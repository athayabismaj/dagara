package id.dagara.app.ui.syncreviews.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

internal enum class ReviewNoticeTone { INFO, WARNING, DANGER, SUCCESS }

@Composable
internal fun ReviewNotice(
    title: String?,
    message: String?,
    tone: ReviewNoticeTone,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier = Modifier,
    points: List<String> = emptyList(),
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val (background, accent, icon) = when (tone) {
        ReviewNoticeTone.INFO -> Triple(colors.disentuh, colors.teksKedua, KeuanganIcons.Info)
        ReviewNoticeTone.WARNING -> Triple(colors.latarKuning, colors.teksPeringatan, KeuanganIcons.Alert)
        ReviewNoticeTone.DANGER -> Triple(colors.latarMerah, colors.merah, KeuanganIcons.Alert)
        ReviewNoticeTone.SUCCESS -> Triple(colors.latarHijau, colors.hijau, KeuanganIcons.Check)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .padding(12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon as ImageVector, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!title.isNullOrBlank()) {
                Text(title, style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, if (tone == ReviewNoticeTone.INFO) colors.teks else accent))
            }
            if (!message.isNullOrBlank()) Text(message, style = keuanganTextStyle(13.sp, 19.sp, color = colors.teks))
            points.forEach { Text("• $it", style = keuanganTextStyle(13.sp, 19.sp, color = colors.teks)) }
            content()
        }
    }
}

@Composable
internal fun ReviewTextLink(
    label: String,
    colors: DagaraColorTokens,
    testTag: String,
    enabled: Boolean = true,
    accessibilityLabel: String = label,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = accessibilityLabel }
            .testTag(testTag),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, if (enabled) colors.tautan else colors.teksKedua))
    }
}

@Composable
internal fun ReviewOutlinedButton(
    label: String,
    color: Color,
    enabled: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .border(1.dp, colors.garisHeader, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, if (enabled) color else colors.teksKedua))
    }
}

/** Kolom catatan beberapa baris dengan gaya yang sama seperti kolom isian Keuangan. */
@Composable
internal fun ReviewNoteField(
    label: String,
    value: String,
    placeholder: String,
    enabled: Boolean,
    isError: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onValueChange: (String) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)
    val borderColor = when {
        isError -> colors.merah
        focused -> colors.fokus
        else -> Color.Transparent
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            minLines = 2,
            maxLines = 5,
            interactionSource = interactionSource,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            textStyle = keuanganTextStyle(16.sp, 24.sp, FontWeight.Medium, if (enabled) colors.teks else colors.teksKedua),
            cursorBrush = SolidColor(colors.fokus),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }.testTag(testTag),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.disentuh)
                        .border(2.dp, borderColor, shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (value.isEmpty()) Text(placeholder, style = keuanganTextStyle(16.sp, 24.sp, color = colors.teksContoh))
                    inner()
                }
            },
        )
    }
}
