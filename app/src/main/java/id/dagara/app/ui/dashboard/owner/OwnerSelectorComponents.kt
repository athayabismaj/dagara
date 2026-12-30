package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.SurfaceWhite

private val SelectorScrimColor = FilterModalScrimColor
private val SelectorHandleColor = FilterSheetHandleColor

internal data class OwnerSelectorOptionSpec<T>(
    val value: T,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val iconSize: Dp = 20.dp,
    val unselectedIconTint: Color = Ink,
    val testTag: String
)

/**
 * Dialog/sheet pemilih opsi bersama untuk hub Owner (bottom sheet di ponsel,
 * dialog tengah 480dp di tablet) dengan scrim #14201B alpha 0.40.
 */
@Composable
internal fun <T> OwnerSelectorDialog(
    title: String,
    options: List<OwnerSelectorOptionSpec<T>>,
    selectedValue: T,
    isTablet: Boolean,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    scrimTestTag: String,
    sheetTestTag: String,
    handleTestTag: String
) {
    val panelFocusRequester = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        LaunchedEffect(Unit) {
            runCatching { panelFocusRequester.requestFocus() }
        }

        OwnerSelectorFrame(
            title = title,
            options = options,
            selectedValue = selectedValue,
            isTablet = isTablet,
            onSelect = onSelect,
            onDismiss = onDismiss,
            panelFocusRequester = panelFocusRequester,
            scrimTestTag = scrimTestTag,
            sheetTestTag = sheetTestTag,
            handleTestTag = handleTestTag
        )
    }
}

@Composable
internal fun <T> OwnerSelectorFrame(
    title: String,
    options: List<OwnerSelectorOptionSpec<T>>,
    selectedValue: T,
    isTablet: Boolean,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    scrimTestTag: String,
    sheetTestTag: String,
    handleTestTag: String,
    panelFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SelectorScrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onDismiss
                )
                .semantics { contentDescription = "Tutup $title" }
                .testTag(scrimTestTag)
        )

        val baseModifier = if (isTablet) {
            Modifier
                .align(Alignment.Center)
                .width(480.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(SurfaceWhite)
                .pointerInput(Unit) { detectTapGestures { } }
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(SurfaceWhite)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
        }
        val contentPaddingModifier = if (isTablet) {
            Modifier.padding(start = 24.dp, top = 28.dp, end = 24.dp, bottom = 24.dp)
        } else {
            Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 28.dp)
        }

        Column(
            modifier = baseModifier
                .then(if (panelFocusRequester != null) Modifier.focusRequester(panelFocusRequester) else Modifier)
                .focusable()
                .semantics { contentDescription = title }
                .testTag(sheetTestTag)
                .then(contentPaddingModifier)
        ) {
            if (!isTablet) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(SelectorHandleColor)
                        .testTag(handleTestTag)
                )
                Spacer(modifier = Modifier.height(20.dp))
            }

            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                modifier = Modifier.semantics { heading() }
            )

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                options.forEach { spec ->
                    OwnerSelectorOptionRow(
                        spec = spec,
                        selected = spec.value == selectedValue,
                        onClick = { onSelect(spec.value) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun <T> OwnerSelectorOptionRow(
    spec: OwnerSelectorOptionSpec<T>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titleColor = if (selected) Brand else Ink
    val iconTint = if (selected) Brand else spec.unselectedIconTint

    val borderModifier = if (selected) {
        Modifier
            .border(width = 1.dp, color = Brand, shape = RoundedCornerShape(16.dp))
            .drawBehind {
                val strokePx = 1.dp.toPx()
                val halfStroke = strokePx * 1.5f
                val radiusPx = (16.dp.toPx() - halfStroke).coerceAtLeast(0f)
                drawRoundRect(
                    color = Brand,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = Size(size.width - halfStroke * 2f, size.height - halfStroke * 2f),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokePx)
                )
            }
    } else {
        Modifier.border(width = 1.dp, color = OwnerBorder, shape = RoundedCornerShape(16.dp))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceWhite)
            .then(borderModifier)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(spec.testTag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .border(width = 1.dp, color = OwnerBorder, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = spec.icon,
                tint = iconTint,
                size = spec.iconSize
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = spec.title,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = titleColor
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = spec.description,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (selected) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.CheckPlain,
                tint = Brand,
                size = 22.dp
            )
        }
    }
}

internal fun Period.displayLabel(customRange: Pair<Long, Long>? = null): String = when (this) {
    Period.HARI -> "Hari"
    Period.MINGGU -> "Minggu"
    Period.BULAN -> "Bulan"
    Period.KUSTOM -> formatCustomRangeChipLabel(customRange)
}

@Composable
internal fun OwnerPeriodDropdown(
    selectedPeriod: Period,
    customRange: Pair<Long, Long>?,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLabel = selectedPeriod.displayLabel(customRange)
    GreenHeaderActionChip(
        label = activeLabel,
        expanded = expanded,
        contentDescription = "Periode: $activeLabel",
        testTag = "owner-period-dropdown",
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
internal fun buildPeriodSelectorOptions(
    selectedPeriod: Period,
    customRange: Pair<Long, Long>?
): List<OwnerSelectorOptionSpec<Period>> {
    val customDesc = if (selectedPeriod == Period.KUSTOM && customRange != null) {
        formatCustomRangeChipLabel(customRange)
    } else {
        "Pilih rentang tanggal"
    }
    return listOf(
        OwnerSelectorOptionSpec(
            value = Period.HARI,
            title = "Hari",
            description = "Ringkasan penjualan hari ini",
            icon = OwnerIcons.ActivityClock,
            testTag = "owner-period-HARI"
        ),
        OwnerSelectorOptionSpec(
            value = Period.MINGGU,
            title = "Minggu",
            description = "Ringkasan 7 hari terakhir",
            icon = OwnerIcons.Chart,
            testTag = "owner-period-MINGGU"
        ),
        OwnerSelectorOptionSpec(
            value = Period.BULAN,
            title = "Bulan",
            description = "Ringkasan 30 hari terakhir",
            icon = OwnerIcons.CalendarRange,
            testTag = "owner-period-BULAN"
        ),
        OwnerSelectorOptionSpec(
            value = Period.KUSTOM,
            title = "Kustom",
            description = customDesc,
            icon = OwnerIcons.FilterSliders,
            unselectedIconTint = Brand,
            testTag = "owner-period-KUSTOM"
        )
    )
}

@Composable
internal fun OwnerPeriodSelector(
    selectedPeriod: Period,
    customRange: Pair<Long, Long>?,
    isTablet: Boolean,
    onSelect: (Period) -> Unit,
    onDismiss: () -> Unit
) {
    OwnerSelectorDialog(
        title = "Pilih periode",
        options = buildPeriodSelectorOptions(selectedPeriod, customRange),
        selectedValue = selectedPeriod,
        isTablet = isTablet,
        onSelect = onSelect,
        onDismiss = onDismiss,
        scrimTestTag = "owner-period-selector-scrim",
        sheetTestTag = "owner-period-selector-sheet",
        handleTestTag = "owner-period-selector-handle"
    )
}

@Composable
internal fun OwnerPeriodSelectorFrame(
    selectedPeriod: Period,
    customRange: Pair<Long, Long>?,
    isTablet: Boolean,
    onSelect: (Period) -> Unit,
    onDismiss: () -> Unit
) {
    OwnerSelectorFrame(
        title = "Pilih periode",
        options = buildPeriodSelectorOptions(selectedPeriod, customRange),
        selectedValue = selectedPeriod,
        isTablet = isTablet,
        onSelect = onSelect,
        onDismiss = onDismiss,
        scrimTestTag = "owner-period-selector-scrim",
        sheetTestTag = "owner-period-selector-sheet",
        handleTestTag = "owner-period-selector-handle"
    )
}
