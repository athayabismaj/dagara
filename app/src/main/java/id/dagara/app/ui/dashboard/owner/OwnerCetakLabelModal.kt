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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import id.dagara.app.data.printer.PriceTagItem
import id.dagara.app.data.printer.PriceTagPrintHelper
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.components.notifications.LocalAppNotifier
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.Placeholder
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal
import kotlinx.coroutines.launch

private val SINGLE_LABEL_TABLET_BREAKPOINT = 840.dp
private const val MAX_SINGLE_LABEL_COPIES = 50

/**
 * Modal Cetak Label satuan bergaya Owner (bottom sheet responsif di ponsel, dialog 480dp di tablet)
 * dengan pemilih format stiker, pratinjau kartu bergaris putus-putus, pengatur jumlah, serta cetak PDF/Thermal.
 */
@Composable
internal fun OwnerCetakLabelModal(
    productName: String,
    sku: String,
    barcode: String? = null,
    price: BigDecimal,
    unitName: String = "Pcs",
    storeName: String = LocalStoreIdentity.current.displayStoreName(),
    thermalPrinterManager: ThermalPrinterManager? = null,
    onDismissRequest: () -> Unit,
    onPrintPdfOverride: ((List<PriceTagItem>) -> Unit)? = null,
    onPrintThermalOverride: (suspend (List<PriceTagItem>) -> PrinterResult)? = null
) {
    val context = LocalContext.current
    val appNotifier = LocalAppNotifier.current
    val coroutineScope = rememberCoroutineScope()

    var labelMode by remember { mutableStateOf(BatchLabelContentMode.PRICE_TAG) }
    var copies by remember { mutableIntStateOf(1) }
    var isPrinting by remember { mutableStateOf(false) }
    var printError by remember { mutableStateOf<String?>(null) }

    val resolvedCode = sku.ifBlank { barcode.orEmpty() }.ifBlank { "000000" }
    val resolvedStore = storeName.trim()

    fun buildItems(): List<PriceTagItem> = listOf(
        PriceTagItem(
            productName = productName,
            sku = sku,
            barcode = barcode,
            price = price,
            unitName = unitName,
            copies = copies,
            showPrice = labelMode.showPrice
        )
    )

    val triggerPdfPrint: () -> Unit = {
        val items = buildItems()
        if (onPrintPdfOverride != null) {
            onPrintPdfOverride(items)
        } else {
            PriceTagPrintHelper.printPriceTagSheetPdf(
                context = context,
                items = items,
                storeName = resolvedStore
            )
        }
    }

    val triggerThermalPrint: () -> Unit = {
        val items = buildItems()
        isPrinting = true
        coroutineScope.launch {
            val result = if (onPrintThermalOverride != null) {
                onPrintThermalOverride(items)
            } else {
                PriceTagPrintHelper.printThermalLabels(
                    context = context,
                    items = items,
                    storeName = resolvedStore,
                    thermalPrinterManager = thermalPrinterManager
                )
            }
            when (result) {
                is PrinterResult.Success -> {
                    appNotifier?.success(
                        title = "$copies label dikirim ke printer thermal.",
                        key = "print_single_label",
                    )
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
        val isTablet = maxWidth >= SINGLE_LABEL_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        val modalBody: @Composable (Modifier) -> Unit = { containerModifier ->
            Column(modifier = containerModifier) {
                if (!isTablet) {
                    FilterSheetDragHandle()
                }
                FilterSheetHeader(
                    title = "Cetak label",
                    isTablet = isTablet,
                    onDismiss = onDismissRequest,
                    closeTestTag = "single-label-close"
                )

                val horizontalPad = if (isTablet) 24.dp else 20.dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad)
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OwnerLabelFormatSegmentedRow(
                        labelMode = labelMode,
                        onModeChange = { labelMode = it },
                        tagPrefix = "single-label"
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    OwnerLabelStickerPreviewCard(
                        productName = productName,
                        code = resolvedCode,
                        price = price,
                        unitName = unitName,
                        storeName = resolvedStore,
                        showPrice = labelMode.showPrice,
                        tagPrefix = "single-label"
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    SingleLabelQuantityRow(
                        copies = copies,
                        enabled = !isPrinting,
                        onDecrease = { if (copies > 1) copies-- },
                        onIncrease = { if (copies < MAX_SINGLE_LABEL_COPIES) copies++ }
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                }

                OwnerLabelPrintFooter(
                    isTablet = isTablet,
                    enabled = !isPrinting,
                    isPrinting = isPrinting,
                    thermalLabel = if (copies > 1) "Cetak thermal ($copies)" else "Cetak thermal",
                    onPrintPdf = triggerPdfPrint,
                    onPrintThermal = triggerThermalPrint,
                    tagPrefix = "single-label"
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
                    modalBody(
                        Modifier
                            .align(Alignment.Center)
                            .width(480.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(SurfaceWhite)
                            .pointerInput(Unit) { detectTapGestures { } }
                            .testTag("single-label-modal")
                    )
                } else {
                    val maxSheetHeight = (availableHeight * (2f / 3f)).coerceAtLeast(320.dp)
                    modalBody(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .imePadding()
                            .heightIn(max = maxSheetHeight)
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(SurfaceWhite)
                            .pointerInput(Unit) { detectTapGestures { } }
                            .testTag("single-label-modal")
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
                        .zIndex(99f),
                )
            }
        }
    }
}

@Composable
private fun SingleLabelQuantityRow(
    copies: Int,
    enabled: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    val stepperShape = RoundedCornerShape(10.dp)
    val canDecrease = enabled && copies > 1
    val canIncrease = enabled && copies < MAX_SINGLE_LABEL_COPIES

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Jumlah",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = Ink
            )
        )

        Row(
            modifier = Modifier
                .height(38.dp)
                .clip(stepperShape)
                .background(SurfaceWhite)
                .border(1.dp, OwnerBorder, stepperShape),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .fillMaxHeight()
                    .clickable(
                        role = Role.Button,
                        enabled = canDecrease,
                        onClick = onDecrease
                    )
                    .semantics { contentDescription = "Kurangi jumlah label" }
                    .testTag("single-label-dec"),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Minus,
                    tint = if (canDecrease) Ink else Placeholder,
                    size = 16.dp
                )
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 34.dp)
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp)
                    .testTag("single-label-qty"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$copies",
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

            Box(
                modifier = Modifier
                    .width(38.dp)
                    .fillMaxHeight()
                    .clickable(
                        role = Role.Button,
                        enabled = canIncrease,
                        onClick = onIncrease
                    )
                    .semantics { contentDescription = "Tambah jumlah label" }
                    .testTag("single-label-inc"),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.Plus,
                    tint = if (canIncrease) Ink else Placeholder,
                    size = 16.dp
                )
            }
        }
    }
}

@Preview(name = "Cetak Label - Ponsel (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
internal fun OwnerCetakLabelModalPhonePreview() {
    TbterminalappTheme {
        OwnerCetakLabelModal(
            productName = "Besi Beton Ulir 10mm",
            sku = "BSI-10",
            barcode = "BSI-10",
            price = BigDecimal("85000"),
            unitName = "Btg",
            onDismissRequest = {}
        )
    }
}

@Preview(name = "Cetak Label - Tablet (1024x768)", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
internal fun OwnerCetakLabelModalTabletPreview() {
    TbterminalappTheme {
        OwnerCetakLabelModal(
            productName = "Besi Beton Ulir 10mm",
            sku = "BSI-10",
            barcode = "BSI-10",
            price = BigDecimal("85000"),
            unitName = "Btg",
            onDismissRequest = {}
        )
    }
}
