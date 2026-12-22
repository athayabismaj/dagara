package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.ui.components.HistoryDatePickerDialog
import id.dagara.app.ui.salestransactions.AdminTransactionHistoryUiState
import id.dagara.app.ui.salestransactions.SalesSortOrder
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.DagaraTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset


internal const val OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION = 2f / 3f
internal val OWNER_FILTER_TABLET_BREAKPOINT = 840.dp
private val FILTER_MODAL_TABLET_BREAKPOINT = OWNER_FILTER_TABLET_BREAKPOINT
internal val FilterModalScrimColor = Color(0x7A14201B) // #14201B alpha 0.48
internal val FilterSheetHandleColor = Color(0xFFD5DAD7)
private val FilterZoneWib = ZoneId.of("Asia/Jakarta")

@Immutable
internal data class SalesFilterChipOption(
    val id: String,
    val label: String,
    val selected: Boolean,
    val span: Int = 1,
    val icon: ImageVector? = null,
    val testTag: String,
    val onClick: () -> Unit
)


internal fun formatSalesFilterCustomDateLabel(
    startDate: LocalDate?,
    endDate: LocalDate?
): String {
    if (startDate == null || endDate == null) return "Pilih tanggal"
    val startMillis = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val endMillis = endDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    return formatCustomRangeChipLabel(startMillis to endMillis)
}


@Composable
internal fun FilterSheetContainer(
    title: String,
    isTablet: Boolean,
    availableHeight: Dp,
    onDismiss: () -> Unit,
    footer: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    sheetTestTag: String = "sales-history-filter-sheet",
    closeTestTag: String = "sales-history-filter-close",
    maxPhoneHeightFraction: Float? = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
    content: @Composable ColumnScope.() -> Unit
) {
    if (isTablet) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FilterModalScrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.Center
            ) {
                val maxDialogHeight = (availableHeight - 48.dp).coerceAtLeast(320.dp)
                Column(
                    modifier = modifier
                        .width(560.dp)
                        .heightIn(max = maxDialogHeight)
                        .clip(RoundedCornerShape(24.dp))
                        .background(SurfaceWhite)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag(sheetTestTag)
                ) {
                    FilterSheetHeader(
                        title = title,
                        isTablet = true,
                        onDismiss = onDismiss,
                        closeTestTag = closeTestTag
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 28.dp),
                        content = content
                    )
                    footer()
                }
            }
        }
    } else {
        val density = LocalDensity.current
        val statusBarTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
        val minTopClearance = maxOf(56.dp, statusBarTopDp + 8.dp)
        val fullSheetHeight = (availableHeight - minTopClearance).coerceAtLeast(320.dp)
        val cappedSheetHeight = if (maxPhoneHeightFraction != null) {
            (availableHeight * maxPhoneHeightFraction)
                .coerceAtMost(fullSheetHeight)
                .coerceAtLeast(320.dp)
        } else {
            fullSheetHeight
        }

        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FilterModalScrimColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss
                        )
                )
                Column(
                    modifier = modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .imePadding()
                        .then(
                            if (maxPhoneHeightFraction != null) {
                                Modifier.heightIn(max = cappedSheetHeight)
                            } else {
                                Modifier.height(cappedSheetHeight)
                            }
                        )
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(SurfaceWhite)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .testTag(sheetTestTag)
                ) {
                    FilterSheetDragHandle()
                    FilterSheetHeader(
                        title = title,
                        isTablet = false,
                        onDismiss = onDismiss,
                        closeTestTag = closeTestTag
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = maxPhoneHeightFraction == null)
                            .verticalScroll(rememberScrollState())
                            .testTag("filter-sheet-scroll")
                            .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 16.dp),
                        content = content
                    )
                    footer()
                }
            }
        }
    }
}

@Composable
internal fun FilterSheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(FilterSheetHandleColor)
        )
    }
}

@Composable
internal fun FilterSheetHeader(
    title: String,
    isTablet: Boolean,
    onDismiss: () -> Unit,
    closeTestTag: String = "sales-history-filter-close"
) {
    val rowHeight = if (isTablet) 64.dp else 48.dp
    val startPadding = if (isTablet) 24.dp else 20.dp
    val endPadding = if (isTablet) 12.dp else 8.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .padding(start = startPadding, end = endPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .cssLineBoxHeight(26.dp)
                .semantics { heading() }
        )

        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onDismiss
                )
                .semantics { contentDescription = "Tutup" }
                .testTag(closeTestTag),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.CloseX,
                tint = Muted,
                size = 24.dp
            )
        }
    }
}

@Composable
internal fun FilterSection(
    label: String,
    options: List<SalesFilterChipOption>,
    modifier: Modifier = Modifier,
    columns: Int = 3,
    headerEndContent: (@Composable () -> Unit)? = null
) {
    val rows = remember(options, columns) { partitionColumnRows(options, columns) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 1,
                modifier = Modifier
                    .cssLineBoxHeight(20.dp)
                    .semantics { heading() }
            )
            headerEndContent?.invoke()
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rows.forEach { rowOptions ->
                ColumnChipRow(options = rowOptions, columns = columns)
            }
        }
    }
}

private fun partitionColumnRows(
    options: List<SalesFilterChipOption>,
    columns: Int
): List<List<SalesFilterChipOption>> {
    val safeColumns = columns.coerceAtLeast(1)
    val rows = mutableListOf<List<SalesFilterChipOption>>()
    var current = mutableListOf<SalesFilterChipOption>()
    var usedColumns = 0
    options.forEach { option ->
        val span = option.span.coerceIn(1, safeColumns)
        if (usedColumns + span > safeColumns && current.isNotEmpty()) {
            rows.add(current)
            current = mutableListOf()
            usedColumns = 0
        }
        current.add(option)
        usedColumns += span
        if (usedColumns == safeColumns) {
            rows.add(current)
            current = mutableListOf()
            usedColumns = 0
        }
    }
    if (current.isNotEmpty()) {
        rows.add(current)
    }
    return rows
}

/**
 * Menata satu baris grid dengan jarak tetap 8dp. Chip dengan span > 1 melebar proporsional
 * sehingga tepi sejajar dengan kolom di baris lain, sekaligus memberi tinggi sentuh 48dp
 * tanpa mengubah jarak visual 40dp + 8dp.
 */
@Composable
internal fun ColumnChipRow(
    options: List<SalesFilterChipOption>,
    columns: Int = 3,
    modifier: Modifier = Modifier
) {
    val safeColumns = columns.coerceAtLeast(1)
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            options.forEach { option ->
                SalesFilterChip(option = option)
            }
        }
    ) { measurables, constraints ->
        val gapPx = 8.dp.roundToPx()
        val chipVisualHeightPx = 40.dp.roundToPx()
        val touchExtraVerticalPx = 4.dp.roundToPx()
        val touchHeightPx = chipVisualHeightPx + (touchExtraVerticalPx * 2)

        val totalWidth = constraints.maxWidth
        val colWidthPx = (totalWidth - ((safeColumns - 1) * gapPx)).coerceAtLeast(0) / safeColumns.toFloat()

        var xCursor = 0
        val placeables = measurables.mapIndexed { index, measurable ->
            val span = options[index].span.coerceIn(1, safeColumns)
            val isLastInFullRow = index == measurables.lastIndex &&
                options.sumOf { it.span.coerceIn(1, safeColumns) } == safeColumns
            val itemWidth = if (isLastInFullRow) {
                (totalWidth - xCursor).coerceAtLeast(0)
            } else {
                (colWidthPx * span + gapPx * (span - 1)).toInt().coerceAtLeast(0)
            }
            val placeable = measurable.measure(
                Constraints.fixed(width = itemWidth, height = touchHeightPx)
            )
            xCursor += itemWidth + gapPx
            placeable
        }

        layout(width = totalWidth, height = chipVisualHeightPx) {
            var placeX = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(x = placeX, y = -touchExtraVerticalPx)
                placeX += placeable.width + gapPx
            }
        }
    }
}

@Composable
internal fun SalesFilterChip(
    option: SalesFilterChipOption,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var chipWidthPx by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .height(48.dp)
            .selectable(
                selected = option.selected,
                onClick = option.onClick,
                role = Role.RadioButton,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            )
            .testTag(option.testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(shape)
                .background(SurfaceWhite)
                .border(
                    width = if (option.selected) 2.dp else 1.dp,
                    color = if (option.selected) Brand else OwnerBorder,
                    shape = shape
                )
                .onSizeChanged { chipWidthPx = it.width }
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconWidthPx = if (option.icon != null) {
                with(density) { (18.dp + 8.dp).toPx().toInt() }
            } else {
                0
            }
            val horizontalPaddingPx = with(density) { 16.dp.toPx().toInt() }
            val availableTextWidthPx = (chipWidthPx - horizontalPaddingPx - iconWidthPx).coerceAtLeast(1)
            val fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Medium
            val textSize = remember(option.label, availableTextWidthPx, fontWeight, density.fontScale) {
                if (chipWidthPx <= 0) {
                    14.sp
                } else {
                    val candidates = listOf(14f, 13f, 12f, 11f)
                    candidates.firstOrNull { sizeSp ->
                        textMeasurer.measure(
                            text = option.label,
                            style = ownerTextStyle(
                                fontSize = sizeSp.sp,
                                lineHeight = 20.sp,
                                fontWeight = fontWeight,
                                color = Ink
                            ),
                            maxLines = 1,
                            softWrap = false
                        ).size.width <= availableTextWidthPx
                    }?.sp ?: 11.sp
                }
            }

            if (option.icon != null) {
                OwnerVectorIcon(
                    imageVector = option.icon,
                    tint = if (option.selected) Brand else Ink,
                    size = 18.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Text(
                text = option.label,
                style = ownerTextStyle(
                    fontSize = textSize,
                    lineHeight = if (textSize == 14.sp) 20.sp else (textSize.value * 1.4f).sp,
                    fontWeight = fontWeight,
                    color = if (option.selected) Brand else Ink
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun FilterFooter(
    isTablet: Boolean,
    onReset: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
    resetTestTag: String = "sales-history-filter-reset",
    applyTestTag: String = "sales-history-filter-done"
) {
    val startEndPadding = if (isTablet) 24.dp else 20.dp
    val buttonShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceWhite)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTablet) Modifier else Modifier.navigationBarsPadding())
                .padding(start = startEndPadding, top = 12.dp, end = startEndPadding, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(buttonShape)
                    .background(SurfaceWhite)
                    .border(width = 1.dp, color = OwnerBorder, shape = buttonShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onReset
                    )
                    .testTag(resetTestTag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Reset",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .weight(2f)
                    .height(52.dp)
                    .clip(buttonShape)
                    .background(Brand)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onApply
                    )
                    .testTag(applyTestTag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Terapkan",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

