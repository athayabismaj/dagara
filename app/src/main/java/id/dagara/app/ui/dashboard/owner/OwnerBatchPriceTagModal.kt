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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.ProductStock
import id.dagara.app.data.printer.PriceTagPrintHelper
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.products.components.BatchPriceTagEntry
import id.dagara.app.ui.products.components.selectAllProductsForPrintQueue
import id.dagara.app.ui.products.components.toPriceTagItems
import id.dagara.app.ui.products.components.toggleProductInPrintQueue
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.Placeholder
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme
import kotlinx.coroutines.launch

private val BATCH_LABEL_TABLET_BREAKPOINT = 840.dp
private val UncheckedCheckboxBorderColor = Color(0xFFB9C1BD)

internal enum class BatchQueueTab {
    ALL,
    SELECTED
}

internal fun filterBatchPrintActiveProducts(
    products: List<ProductStock>,
    query: String,
    queue: Map<String, BatchPriceTagEntry>,
    tab: BatchQueueTab
): List<ProductStock> {
    val trimmed = query.trim()
    return products.asSequence()
        .filter { it.isActive }
        .filter { product ->
            tab == BatchQueueTab.ALL || product.productId in queue
        }
        .filter { product ->
            trimmed.isEmpty() ||
                product.productName.contains(trimmed, ignoreCase = true) ||
                product.sku.contains(trimmed, ignoreCase = true) ||
                product.categoryName.contains(trimmed, ignoreCase = true)
        }
        .toList()
}

/**
 * Modal Label Massal bergaya Owner yang ringkas dan minimalis: pilih produk (1 label per produk),
 * pilih format stiker, lihat pratinjau langsung, lalu cetak ke PDF A4 atau printer thermal.
 */
@Composable
internal fun OwnerBatchPriceTagModal(
    products: List<ProductStock>,
    storeName: String = LocalStoreIdentity.current.displayStoreName(),
    thermalPrinterManager: ThermalPrinterManager? = null,
    onDismissRequest: () -> Unit,
    initialSelectedIds: Set<String> = emptySet(),
    onPrintPdfOverride: ((List<id.dagara.app.data.printer.PriceTagItem>) -> Unit)? = null,
    onPrintThermalOverride: (suspend (List<id.dagara.app.data.printer.PriceTagItem>) -> PrinterResult)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var filterQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(BatchQueueTab.ALL) }
    var labelMode by remember { mutableStateOf(BatchLabelContentMode.PRICE_TAG) }
    var isPrinting by remember { mutableStateOf(false) }
    var printError by remember { mutableStateOf<String?>(null) }

    val activeProducts = remember(products) { products.filter { it.isActive } }
    var queue by remember(initialSelectedIds, activeProducts) {
        val prefilled = activeProducts
            .filter { it.productId in initialSelectedIds }
            .associate { it.productId to BatchPriceTagEntry(product = it, copies = 1) }
        mutableStateOf(prefilled)
    }
    var focusedPreviewProductId by remember(initialSelectedIds, activeProducts) {
        mutableStateOf(
            activeProducts.firstOrNull { it.productId in initialSelectedIds }?.productId
        )
    }

    val filteredProducts = remember(activeProducts, filterQuery, queue, activeTab) {
        filterBatchPrintActiveProducts(
            products = activeProducts,
            query = filterQuery,
            queue = queue,
            tab = activeTab
        )
    }
    val selectedEntries = remember(queue) { queue.values.toList() }
    val previewEntry = remember(selectedEntries, focusedPreviewProductId) {
        selectedEntries.firstOrNull { it.product.productId == focusedPreviewProductId }
            ?: selectedEntries.firstOrNull()
    }
    val selectedCount = queue.size
    val resolvedStore = storeName.trim()

    val triggerPdfPrint: () -> Unit = {
        val tagItems = toPriceTagItems(queue, showPrice = labelMode.showPrice)
        if (onPrintPdfOverride != null) {
            onPrintPdfOverride(tagItems)
        } else {
            PriceTagPrintHelper.printPriceTagSheetPdf(
                context = context,
                items = tagItems,
                storeName = resolvedStore
            )
        }
    }

    val triggerThermalPrint: () -> Unit = {
        val tagItems = toPriceTagItems(queue, showPrice = labelMode.showPrice)
        isPrinting = true
        coroutineScope.launch {
            val result = if (onPrintThermalOverride != null) {
                onPrintThermalOverride(tagItems)
            } else {
                PriceTagPrintHelper.printThermalLabels(
                    context = context,
                    items = tagItems,
                    storeName = resolvedStore,
                    thermalPrinterManager = thermalPrinterManager
                )
            }
            when (result) {
                is PrinterResult.Success -> {
                    printError = null
                    onDismissRequest()
                }
                is PrinterResult.Error -> {
                    printError = "Gagal mencetak: ${result.message}"
                }
            }
            isPrinting = false
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= BATCH_LABEL_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        val sheetContent: @Composable (Modifier) -> Unit = { containerModifier ->
            Column(modifier = containerModifier) {
                if (!isTablet) {
                    FilterSheetDragHandle()
                }
                FilterSheetHeader(
                    title = "Label massal",
                    isTablet = isTablet,
                    onDismiss = onDismissRequest,
                    closeTestTag = "batch-label-close"
                )

                val horizontalPad = if (isTablet) 24.dp else 20.dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad)
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                    BatchModalSearchBar(
                        query = filterQuery,
                        onQueryChange = { filterQuery = it }
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    OwnerLabelFormatSegmentedRow(
                        labelMode = labelMode,
                        onModeChange = { labelMode = it },
                        tagPrefix = "batch-label"
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    BatchQueueUnderlineTabs(
                        activeTab = activeTab,
                        totalActiveCount = activeProducts.size,
                        selectedCount = selectedCount,
                        filteredCount = filteredProducts.size,
                        onTabChange = { activeTab = it },
                        onSelectAll = {
                            val nextQueue = selectAllProductsForPrintQueue(queue, filteredProducts)
                            queue = nextQueue
                            if (focusedPreviewProductId == null || focusedPreviewProductId !in nextQueue) {
                                focusedPreviewProductId = nextQueue.keys.firstOrNull()
                            }
                        },
                        onClearAll = {
                            queue = emptyMap()
                            focusedPreviewProductId = null
                            if (activeTab == BatchQueueTab.SELECTED) {
                                activeTab = BatchQueueTab.ALL
                            }
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(OwnerDivider)
                )

                if (filteredProducts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = isTablet)
                            .heightIn(min = 140.dp)
                            .padding(horizontal = horizontalPad, vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OwnerVectorIcon(
                                imageVector = if (activeTab == BatchQueueTab.SELECTED) OwnerIcons.PriceTag else OwnerIcons.SearchNotFound,
                                tint = Muted,
                                size = 28.dp
                            )
                            Text(
                                text = if (activeTab == BatchQueueTab.SELECTED) {
                                    "Belum ada produk dipilih"
                                } else {
                                    "Produk tidak ditemukan"
                                },
                                style = ownerTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Muted
                                ),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = isTablet)
                            .testTag("batch-label-product-list"),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        if (previewEntry != null) {
                            item(key = "preview") {
                                OwnerLabelStickerPreviewCard(
                                    productName = previewEntry.product.productName,
                                    code = previewEntry.product.sku.ifBlank { previewEntry.product.productId },
                                    price = previewEntry.product.priceRetail,
                                    unitName = previewEntry.product.unitName,
                                    storeName = resolvedStore,
                                    showPrice = labelMode.showPrice,
                                    tagPrefix = "batch-label",
                                    canCyclePreview = selectedEntries.size > 1,
                                    onCyclePreview = {
                                        if (selectedEntries.size > 1) {
                                            val currentIdx = selectedEntries.indexOfFirst {
                                                it.product.productId == previewEntry.product.productId
                                            }.coerceAtLeast(0)
                                            val nextIdx = (currentIdx + 1) % selectedEntries.size
                                            focusedPreviewProductId = selectedEntries[nextIdx].product.productId
                                        }
                                    },
                                    modifier = Modifier.padding(
                                        start = horizontalPad,
                                        top = 16.dp,
                                        end = horizontalPad,
                                        bottom = 6.dp
                                    )
                                )
                            }
                        }

                        itemsIndexed(filteredProducts, key = { _, product -> product.productId }) { index, product ->
                            BatchLabelProductRow(
                                product = product,
                                selected = product.productId in queue,
                                horizontalPadding = horizontalPad,
                                showBottomDivider = index < filteredProducts.lastIndex,
                                onToggle = {
                                    val wasSelected = product.productId in queue
                                    val nextQueue = toggleProductInPrintQueue(queue, product)
                                    queue = nextQueue
                                    focusedPreviewProductId = if (!wasSelected) {
                                        product.productId
                                    } else if (focusedPreviewProductId == product.productId) {
                                        nextQueue.keys.firstOrNull()
                                    } else {
                                        focusedPreviewProductId
                                    }
                                }
                            )
                        }
                    }
                }

                OwnerLabelPrintFooter(
                    isTablet = isTablet,
                    enabled = selectedCount > 0 && !isPrinting,
                    isPrinting = isPrinting,
                    thermalLabel = if (selectedCount > 0) "Cetak thermal ($selectedCount)" else "Cetak thermal",
                    onPrintPdf = triggerPdfPrint,
                    onPrintThermal = triggerThermalPrint,
                    tagPrefix = "batch-label"
                )
            }
        }

        Dialog(
            onDismissRequest = onDismissRequest,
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
                            onClick = onDismissRequest
                        )
                )
                if (isTablet) {
                    val dialogHeight = (availableHeight - 48.dp).coerceIn(480.dp, 720.dp)
                    sheetContent(
                        Modifier
                            .align(Alignment.Center)
                            .width(600.dp)
                            .height(dialogHeight)
                            .clip(RoundedCornerShape(24.dp))
                            .background(SurfaceWhite)
                            .pointerInput(Unit) { detectTapGestures { } }
                            .testTag("batch-label-modal")
                    )
                } else {
                    val maxSheetHeight = (availableHeight * (2f / 3f)).coerceAtLeast(360.dp)
                    sheetContent(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .imePadding()
                            .heightIn(max = maxSheetHeight)
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(SurfaceWhite)
                            .pointerInput(Unit) { detectTapGestures { } }
                            .testTag("batch-label-modal")
                    )
                }

                TopFloatingCapsule(
                    message = null,
                    error = printError,
                    onDismiss = { printError = null },
                    preferLocalRender = true,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .zIndex(99f)
                )
            }
        }
    }
}

@Composable
private fun BatchModalSearchBar(
    query: String,
    onQueryChange: (String) -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.Search,
            tint = Muted,
            size = 20.dp
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = "Cari produk atau SKU",
                    style = ownerTextStyle(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = Placeholder
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = ownerTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = Ink
                ),
                cursorBrush = SolidColor(Brand),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("batch-label-search-input")
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onQueryChange("") }
                    .semantics { contentDescription = "Bersihkan pencarian" }
                    .testTag("batch-label-search-clear"),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.CloseX,
                    tint = Muted,
                    size = 16.dp
                )
            }
        }
    }
}

@Composable
private fun BatchQueueUnderlineTabs(
    activeTab: BatchQueueTab,
    totalActiveCount: Int,
    selectedCount: Int,
    filteredCount: Int,
    onTabChange: (BatchQueueTab) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        BatchQueueUnderlineTab(
            label = "Semua",
            count = totalActiveCount,
            selected = activeTab == BatchQueueTab.ALL,
            testTag = "batch-label-tab-all",
            onClick = { onTabChange(BatchQueueTab.ALL) }
        )
        BatchQueueUnderlineTab(
            label = "Dipilih",
            count = selectedCount,
            selected = activeTab == BatchQueueTab.SELECTED,
            testTag = "batch-label-tab-selected",
            onClick = { onTabChange(BatchQueueTab.SELECTED) }
        )

        Spacer(modifier = Modifier.weight(1f))

        if (selectedCount > 0) {
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClearAll
                    )
                    .testTag("batch-label-clear"),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = "Batal pilih",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Brand
                    ),
                    maxLines = 1
                )
            }
        } else if (filteredCount > 0) {
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onSelectAll
                    )
                    .testTag("batch-label-select-all"),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = "Pilih semua",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Brand
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun BatchQueueUnderlineTab(
    label: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val textColor = if (selected) Brand else Muted
    Box(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .fillMaxHeight()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor
                ),
                maxLines = 1
            )
            Text(
                text = "$count",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                    tabularNumbers = true
                ),
                maxLines = 1
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Brand)
            )
        }
    }
}

@Composable
private fun BatchLabelProductRow(
    product: ProductStock,
    selected: Boolean,
    horizontalPadding: Dp,
    showBottomDivider: Boolean,
    onToggle: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .testTag("batch-label-row-${product.productId}")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Checkbox,
                    onClick = onToggle
                )
                .padding(horizontal = horizontalPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val checkShape = RoundedCornerShape(6.dp)
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(checkShape)
                    .background(if (selected) Brand else SurfaceWhite)
                    .border(
                        width = if (selected) 0.dp else 1.5.dp,
                        color = if (selected) Brand else UncheckedCheckboxBorderColor,
                        shape = checkShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.CheckPlain,
                        tint = OnBrand,
                        size = 14.dp
                    )
                }
            }

            OwnerProductThumbnail(
                productId = "batch-${product.productId}",
                photoUrl = product.photoUrl,
                productName = product.productName,
                isActive = product.isActive,
                iconTint = Brand,
                dotColor = Brand,
                statusDescription = product.productName,
                size = 44.dp,
                cornerRadius = 12.dp,
                iconSize = 20.dp,
                showStatusDot = false
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = product.productName,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (product.sku.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = product.sku,
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = Muted,
                            tabularNumbers = true
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = formatRupiahWhole(product.priceRetail),
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    tabularNumbers = true
                ),
                maxLines = 1
            )
        }

        if (showBottomDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = horizontalPadding + 34.dp, end = horizontalPadding)
                    .height(1.dp)
                    .background(OwnerDivider)
            )
        }
    }
}

@Preview(name = "Label Massal - Ponsel (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
internal fun OwnerBatchPriceTagModalPhonePreview() {
    TbterminalappTheme {
        OwnerBatchPriceTagModal(
            products = sampleReferenceOwnerProducts(),
            initialSelectedIds = setOf("p1", "p2"),
            onDismissRequest = {}
        )
    }
}

@Preview(name = "Label Massal - Tablet (1024x768)", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
internal fun OwnerBatchPriceTagModalTabletPreview() {
    TbterminalappTheme {
        OwnerBatchPriceTagModal(
            products = sampleReferenceOwnerProducts(),
            initialSelectedIds = setOf("p1", "p3"),
            onDismissRequest = {}
        )
    }
}
