package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite

@Composable
internal fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = ownerTextStyle(
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ink
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .padding(bottom = 16.dp)
            .cssLineBoxHeight(20.dp)
            .semantics { heading() }
    )
}

@Composable
internal fun SelectField(
    label: String,
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    testTag: String = ""
) {
    val isError = errorText != null
    val borderWidth = if (isError) 1.5.dp else 1.dp
    val borderColor = if (isError) FieldErrorColor else OwnerBorder
    val horizontalPad = if (isError) 15.5.dp else 16.dp
    val displayText = value?.takeIf { it.isNotBlank() }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(bottom = 8.dp)
                .cssLineBoxHeight(20.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceWhite)
                .border(borderWidth, borderColor, RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(horizontal = horizontalPad)
                .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = displayText ?: placeholder,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = if (displayText != null) Ink else FormPlaceholderColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .cssLineBoxHeight(20.dp)
            )

            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronDown,
                tint = Muted,
                size = 20.dp
            )
        }

        if (errorText != null) {
            Text(
                text = errorText,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = FieldErrorColor
                ),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
internal fun MoneyField(
    label: String,
    digits: String,
    onDigitsChange: (String) -> Unit,
    placeholder: String = "0",
    modifier: Modifier = Modifier,
    errorText: String? = null,
    labelEndAction: (@Composable () -> Unit)? = null,
    testTag: String = ""
) {
    FormField(
        label = label,
        value = digits,
        onValueChange = { raw -> onDigitsChange(raw.filter(Char::isDigit)) },
        placeholder = placeholder,
        prefixText = "Rp",
        errorText = errorText,
        showErrorIcon = false,
        helperTopPadding = 8.dp,
        tabularNumbers = true,
        visualTransformation = ThousandSeparatorVisualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        labelEndAction = labelEndAction,
        testTag = testTag,
        modifier = modifier
    )
}

@Composable
internal fun DateReadOnlyField(
    label: String,
    displayValue: String?,
    placeholder: String,
    helperText: String?,
    errorText: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val isError = errorText != null
    val borderWidth = if (isError) 1.5.dp else 1.dp
    val borderColor = if (isError) FieldErrorColor else OwnerBorder
    val startPad = if (isError) 15.5.dp else 16.dp
    val endPad = if (isError) 3.5.dp else 4.dp

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(bottom = 8.dp)
                .cssLineBoxHeight(20.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceWhite)
                .border(borderWidth, borderColor, RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(start = startPad, end = endPad)
                .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displayValue?.takeIf { it.isNotBlank() } ?: placeholder,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = if (!displayValue.isNullOrBlank()) Ink else FormPlaceholderColor,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .cssLineBoxHeight(20.dp)
            )

            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.CalendarRange,
                    tint = Muted,
                    size = 24.dp
                )
            }
        }

        if (errorText != null) {
            Text(
                text = errorText,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = FieldErrorColor
                ),
                modifier = Modifier.padding(top = 8.dp)
            )
        } else if (helperText != null) {
            Text(
                text = helperText,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted
                ),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
internal fun LabelValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    labelColor: Color = Muted,
    valueColor: Color = Ink,
    valueTestTag: String? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = labelColor
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f, fill = false)
                .cssLineBoxHeight(20.dp)
                .let { if (valueTestTag != null) it.testTag(valueTestTag) else it }
        )
    }
}

@Composable
internal fun ProductPickerModal(
    products: List<ProductStock>,
    selectedProductId: String?,
    onSelect: (ProductStock) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(products, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            products
        } else {
            products.filter {
                it.productName.contains(trimmed, ignoreCase = true) ||
                    (it.sku?.contains(trimmed, ignoreCase = true) == true) ||
                    it.categoryName.contains(trimmed, ignoreCase = true)
            }
        }
    }

    PickerSheetContainer(
        title = "Pilih produk",
        searchQuery = query,
        searchPlaceholder = "Cari nama produk atau SKU...",
        onSearchChange = { query = it },
        onDismiss = onDismiss,
        emptyText = "Produk tidak ditemukan",
        itemCount = filtered.size
    ) {
        itemsIndexed(filtered, key = { _, item -> item.productId }) { index, item ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(OwnerDivider)
                )
            }
            val unitLabel = item.unitName?.takeIf { it.isNotBlank() } ?: "Pieces"
            val isSelected = item.productId == selectedProductId
            PickerOptionRow(
                title = item.productName,
                subtitle = "${item.sku ?: "-"} \u00B7 Stok ${formatStockWhole(item.quantity)} $unitLabel",
                selected = isSelected,
                onClick = { onSelect(item) },
                testTag = "product-picker-item-${item.productId}"
            )
        }
    }
}

@Composable
internal fun PickerSheetContainer(
    title: String,
    searchQuery: String,
    searchPlaceholder: String,
    onSearchChange: (String) -> Unit,
    onDismiss: () -> Unit,
    emptyText: String,
    itemCount: Int,
    modalTestTag: String = "",
    itemsContent: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    AppSheetModal(
        title = title,
        onDismiss = onDismiss,
        tabletWidth = 560.dp,
        maxPhoneHeightFraction = 0.82f,
        scrollable = false,
        sheetTestTag = modalTestTag.ifBlank { null }
    ) { isTablet ->
        val horizontalPadding = if (isTablet) 24.dp else 20.dp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Search,
                    tint = Muted,
                    size = 20.dp
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = searchPlaceholder,
                            style = ownerTextStyle(
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = FormPlaceholderColor
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = ownerTextStyle(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal,
                            color = Ink
                        ),
                        cursorBrush = SolidColor(Brand),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = { onSearchChange("") }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.CloseX,
                            tint = Muted,
                            size = 18.dp
                        )
                    }
                }
            }
        }

        if (itemCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp, horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyText,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    )
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = if (isTablet) 420.dp else 460.dp)
                    .padding(horizontal = horizontalPadding)
            ) {
                itemsContent()
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
internal fun PickerOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    titleFontSize: TextUnit = 15.sp
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle.isNullOrBlank()) 52.dp else 60.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = titleFontSize,
                    lineHeight = 20.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) Brand else Ink
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (selected) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.CheckPlain,
                tint = Brand,
                size = 20.dp
            )
        }
    }
}
