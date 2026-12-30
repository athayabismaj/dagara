package id.dagara.app.ui.keuangan.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import id.dagara.app.ui.components.window.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun FilterSectionHeader(
    title: String,
    colors: DagaraColorTokens,
    topPadding: Dp = 14.dp,
) {
    Text(
        text = title,
        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        modifier = Modifier.padding(top = topPadding, bottom = 12.dp),
    )
}

@Composable
internal fun FilterDivider(colors: DagaraColorTokens) {
    Spacer(modifier = Modifier.height(14.dp))
    HorizontalDivider(thickness = 1.dp, color = colors.garis)
}

@Composable
internal fun FilterChipPill(
    label: String,
    count: Int?,
    selected: Boolean,
    leadingDotColor: Color?,
    showCheckIcon: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(20.dp)
    val bg = when {
        selected -> colors.pilihanTerpilih
        pressed -> colors.disentuh
        else -> colors.permukaan
    }
    val borderColor = if (selected) colors.tautan else colors.garisHeader
    val borderWidth = if (selected) 1.5.dp else 1.dp
    val textColor = when {
        selected -> colors.tautan
        count == 0 -> colors.teksKedua
        else -> colors.teks
    }

    Row(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(bg)
            .border(borderWidth, borderColor, shape)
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
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            leadingDotColor != null -> Box(
                modifier = Modifier.size(8.dp).clip(CircleShape).background(leadingDotColor)
            )
            showCheckIcon || selected -> Icon(
                imageVector = KeuanganIcons.Check,
                contentDescription = null,
                tint = colors.tautan,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = keuanganTextStyle(
                14.sp,
                20.sp,
                if (selected) FontWeight.SemiBold else FontWeight.Medium,
                textColor,
            ),
            maxLines = 1,
        )
        if (count != null) {
            Box(
                modifier = Modifier
                    .widthIn(min = 20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) colors.permukaan else colors.disentuh)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = count.toString(),
                    style = keuanganTextStyle(
                        12.sp,
                        16.sp,
                        FontWeight.SemiBold,
                        if (selected) colors.tautan else colors.teksKedua,
                        tabularNumbers = true,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun PersonRadioRow(
    title: String,
    subtitle: String?,
    initials: String?,
    isInactive: Boolean,
    count: Int?,
    selected: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val circleBg = when {
            selected -> colors.pilihanTerpilih
            isInactive -> Color.Transparent
            else -> colors.disentuh
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(circleBg)
                .then(
                    if (isInactive && !selected) Modifier.border(1.dp, colors.garisHeader, CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (initials == null) {
                Icon(
                    imageVector = KeuanganIcons.Users,
                    contentDescription = null,
                    tint = if (selected) colors.tautan else colors.teksKedua,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Text(
                    text = initials,
                    style = keuanganTextStyle(
                        12.sp,
                        16.sp,
                        FontWeight.Bold,
                        when {
                            selected -> colors.tautan
                            isInactive -> colors.teksKedua
                            else -> colors.teks
                        },
                    ),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isInactive) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.labelNonaktif)
                        .padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = "Nonaktif",
                        style = keuanganTextStyle(12.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                    )
                }
            } else if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
            }
        }
        if (count != null) {
            Text(
                text = count.toString(),
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true),
            )
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .border(
                    width = if (selected) 6.dp else 2.dp,
                    color = if (selected) colors.tautan else colors.garisHeader,
                    shape = CircleShape,
                ),
        )
    }
}

@Composable
internal fun DateInputBox(
    label: String,
    date: LocalDate,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.disentuh)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = formatDateShort(date) + " ${date.year}",
                style = keuanganTextStyle(15.sp, 20.sp, FontWeight.Medium, colors.teks, tabularNumbers = true),
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatePickModal(
    initialDate: LocalDate,
    maxDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val maxMillis = maxDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            .coerceAtMost(maxMillis),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis ?: return@TextButton
                    val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    onConfirm(if (picked > maxDate) maxDate else picked)
                },
            ) { Text("Pilih") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    ) {
        DatePicker(state = state)
    }
}

/** Wadah adaptif: lembar bawah di HP (sudut atas 24 + pegangan), jendela 440 di tengah di tablet (sudut 20). */
@Composable
internal fun AdaptiveSheetContainer(
    isTablet: Boolean,
    fillHeight: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.lapisanGelap)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = if (isTablet) Alignment.Center else Alignment.BottomCenter,
        ) {
            val maxSheetHeight = if (isTablet) maxHeight - 96.dp else maxHeight - 56.dp
            val shape = if (isTablet) RoundedCornerShape(20.dp)
            else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

            Surface(
                color = colors.permukaan,
                shape = shape,
                modifier = Modifier
                    .then(
                        if (isTablet) Modifier.width(440.dp)
                        else Modifier.fillMaxWidth()
                    )
                    .heightIn(max = maxSheetHeight)
                    .then(if (fillHeight) Modifier.height(maxSheetHeight) else Modifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .testTag(testTag),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (!isTablet) {
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.garisHeader)
                                .align(Alignment.CenterHorizontally),
                        )
                    }
                    content()
                }
            }
        }
    }
}

@Composable
internal fun SheetIconButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun PrimarySheetButton(
    label: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
    icon: ImageVector? = null,
    height: Dp = 48.dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier,
    /** Bilah aksi bawah memakai teks 16 tebal, bukan 15. */
    isPageAction: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg = when {
        !enabled -> colors.garis
        pressed -> colors.tombolHijauTekan
        else -> colors.tombolHijau
    }
    val fg = if (enabled) colors.teksTombolHijau else colors.teksKedua
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = if (isPageAction) keuanganTextStyle(16.sp, 24.sp, FontWeight.Bold, fg)
            else keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, fg),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DetailSectionBlock(
    title: String,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    showTopDividerOnPhone: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        if (!isTablet && showTopDividerOnPhone) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis)
            Spacer(modifier = Modifier.height(14.dp))
        }
        Text(
            text = title,
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (isTablet) {
            Surface(
                color = colors.permukaan,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.garis),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
            }
        } else {
            Column(content = content)
        }
    }
}

@Composable
internal fun DetailKeyValueList(
    rows: List<Pair<String, String>>,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    emphasizedIndices: Set<Int> = emptySet(),
    valueColorOverride: Map<Int, Color> = emptyMap(),
    verticalPadding: Dp = 11.dp,
) {
    val hPad = if (isTablet) 16.dp else 0.dp
    rows.forEachIndexed { index, (label, value) ->
        if (index > 0) {
            HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(horizontal = hPad))
        }
        val isStrong = index in emphasizedIndices
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = hPad, vertical = verticalPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = keuanganTextStyle(14.sp, 20.sp, color = colors.teksKedua),
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = value,
                style = keuanganTextStyle(
                    14.sp,
                    20.sp,
                    if (isStrong) FontWeight.SemiBold else FontWeight.Medium,
                    valueColorOverride[index] ?: colors.teks,
                    tabularNumbers = true,
                ),
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Gaya pil aktif segmen sesuai `.seg button[aria-checked=true]` di `keuangan-dagara.html`:
 * Terang: latar kartu (`permukaan`), garis 1dp (`garis`), bayangan tipis.
 * Gelap: latar `#2E2E2E` (`garis`), tanpa garis & tanpa bayangan.
 */
internal fun Modifier.segmentPillStyle(
    active: Boolean,
    colors: DagaraColorTokens,
    cornerRadius: Dp = 9.dp,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    if (!active) return this.clip(shape)
    return if (colors.isDark) {
        this.clip(shape).background(colors.garis)
    } else {
        this
            .shadow(elevation = 1.dp, shape = shape, clip = false)
            .clip(shape)
            .background(colors.permukaan)
            .border(1.dp, colors.garis, shape)
    }
}

@Composable
internal fun SingleFocusField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    colors: DagaraColorTokens,
    testTag: String,
    isError: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val borderWidth = if (isError || focused) 2.dp else 0.dp
    val borderColor = when {
        isError -> colors.merah
        focused -> colors.fokus
        else -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.disentuh)
            .border(width = borderWidth, color = borderColor, shape = RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            interactionSource = interactionSource,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            textStyle = keuanganTextStyle(16.sp, 24.sp, FontWeight.Medium, colors.teks),
            cursorBrush = SolidColor(colors.fokus),
            modifier = Modifier.fillMaxWidth().testTag(testTag),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(placeholder, style = keuanganTextStyle(16.sp, 24.sp, color = colors.teksContoh))
                }
                inner()
            },
        )
    }
}

@Composable
internal fun KeuanganToast(
    message: String,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = colors.toast,
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 8.dp,
        modifier = modifier
            .statusBarsPadding()
            .padding(top = if (isTablet) 40.dp else 56.dp, start = 16.dp, end = 16.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = KeuanganIcons.Check,
                contentDescription = null,
                tint = colors.toastIkonSukses,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = message,
                style = keuanganTextStyle(14.sp, 20.sp, FontWeight.Medium, colors.teksToast),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
