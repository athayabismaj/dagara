package id.dagara.app.ui.salestransactions

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.TbTerminalApplication
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.printer.DeliveryOrderFormatter
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerTabletNavRail
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.cssLineBoxHeight
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandSoftText
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.net.URLEncoder
import kotlin.math.max

private val DELIVERY_ORDER_TABLET_BREAKPOINT = 840.dp

/**
 * Halaman penuh Surat Jalan (Delivery Order) terpadu untuk semua role (Owner, Admin, Kasir).
 * Mengikuti hak akses masing-masing role melalui [resolveDeliveryOrderAccess], dengan tata letak
 * adaptif ponsel (tab Formulir/Pratinjau) dan tablet (split view pratinjau langsung & formulir).
 */
@Composable
fun DeliveryOrderScreen(
    transaction: CashTransactionDetail,
    role: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showOwnerNavRail: Boolean = false,
    onNavSelect: (DashboardNavDestination) -> Unit = {},
    initialPhoneTab: Int? = null
) {
    BackHandler(onBack = onBack)

    val access = remember(role) { resolveDeliveryOrderAccess(role) }
    if (!access.isAllowed) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(SurfaceWhite),
            contentAlignment = Alignment.Center
        ) {
            DeliveryOrderAccessDeniedBlock(onBack = onBack)
        }
        return
    }

    val context = LocalContext.current
    val storeIdentity = LocalStoreIdentity.current
    val scope = rememberCoroutineScope()
    var activeTab by remember(transaction.id, initialPhoneTab) {
        mutableIntStateOf(initialPhoneTab ?: resolveInitialDeliveryOrderTab(transaction.notes))
    }
    var modeSelectorExpanded by remember { mutableStateOf(false) }
    var draft by remember(transaction.id) {
        mutableStateOf(DeliveryOrderDraft.fromTransaction(transaction))
    }
    var isPrintingThermal by remember { mutableStateOf(false) }
    var showWhatsAppModal by remember { mutableStateOf(false) }
    var screenFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val deliveryData = remember(draft) { draft.toDeliveryOrderData() }
    val isVoided = transaction.status.equals("voided", ignoreCase = true) ||
        transaction.status.equals("void", ignoreCase = true)
    val isRefunded = transaction.status.equals("refunded", ignoreCase = true) ||
        transaction.status.equals("refund", ignoreCase = true)

    fun handlePrintPdf() {
        if (!access.canPrintPdf) return
        DeliveryOrderFormatter.printDeliveryOrderPdf(
            context = context,
            transaction = transaction,
            deliveryData = deliveryData,
            storeConfig = storeIdentity
        )
    }

    fun handlePrintThermal() {
        if (!access.canPrintThermal || isPrintingThermal) return
        isPrintingThermal = true
        scope.launch {
            val app = context.applicationContext as? TbTerminalApplication
            val printerManager = app?.appContainer?.thermalPrinterManager
            if (printerManager == null) {
                screenFeedback = "Layanan printer belum siap." to true
                isPrintingThermal = false
                return@launch
            }
            val paperSize = withContext(Dispatchers.IO) { printerManager.getPaperSize() }
            val bytes = DeliveryOrderFormatter.buildDeliveryOrderBytes(
                transaction = transaction,
                storeName = storeIdentity.storeName,
                storeAddress = storeIdentity.address.orEmpty(),
                storePhone = storeIdentity.phone.orEmpty(),
                paperSize = paperSize,
                deliveryData = deliveryData
            )
            val result = printerManager.printCustomBytes(context, bytes)
            isPrintingThermal = false
            when (result) {
                is PrinterResult.Success -> {
                    screenFeedback = "Surat Jalan berhasil dicetak ke printer." to false
                }
                is PrinterResult.Error -> {
                    screenFeedback = "Gagal mencetak: ${result.message}" to true
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .testTag("delivery-order-screen")
    ) {
        val isTablet = maxWidth >= DELIVERY_ORDER_TABLET_BREAKPOINT
        if (isTablet) {
            TabletDeliveryOrderLayout(
                transaction = transaction,
                access = access,
                draft = draft,
                deliveryData = deliveryData,
                isVoided = isVoided,
                isRefunded = isRefunded,
                isPrintingThermal = isPrintingThermal,
                showOwnerNavRail = showOwnerNavRail && access.isOwnerShell,
                onBack = onBack,
                onDraftChange = { draft = it },
                onPrintPdfClick = ::handlePrintPdf,
                onPrintThermalClick = ::handlePrintThermal,
                onWhatsAppClick = { showWhatsAppModal = true },
                onNavSelect = onNavSelect
            )
        } else {
            PhoneDeliveryOrderLayout(
                transaction = transaction,
                access = access,
                activeTab = activeTab,
                modeSelectorExpanded = modeSelectorExpanded,
                draft = draft,
                deliveryData = deliveryData,
                isVoided = isVoided,
                isRefunded = isRefunded,
                isPrintingThermal = isPrintingThermal,
                onBack = onBack,
                onOpenModeSelector = { modeSelectorExpanded = true },
                onDraftChange = { draft = it },
                onPrintPdfClick = ::handlePrintPdf,
                onPrintThermalClick = ::handlePrintThermal,
                onWhatsAppClick = { showWhatsAppModal = true }
            )
        }

        TopFloatingCapsule(
            message = screenFeedback?.takeIf { !it.second }?.first,
            error = screenFeedback?.takeIf { it.second }?.first,
            onDismiss = { screenFeedback = null },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 84.dp)
                .zIndex(99f),
        )
    }

    if (modeSelectorExpanded) {
        DeliveryOrderModeSelectorDialog(
            activeTab = activeTab,
            isTablet = false,
            onSelect = { selectedMode ->
                activeTab = selectedMode
                modeSelectorExpanded = false
            },
            onDismiss = { modeSelectorExpanded = false }
        )
    }

    if (showWhatsAppModal) {
        val waText = remember(deliveryData, transaction, storeIdentity) {
            DeliveryOrderFormatter.buildDeliveryOrderWhatsAppText(
                transaction = transaction,
                storeName = storeIdentity.storeName,
                deliveryData = deliveryData
            )
        }
        WhatsAppReceiptDialog(
            transaction = transaction,
            defaultPhoneNumber = deliveryData.recipientPhone,
            storeName = storeIdentity.storeName,
            onDismissRequest = { showWhatsAppModal = false },
            onSend = { phone ->
                showWhatsAppModal = false
                val targetPhone = phone.ifBlank { deliveryData.recipientPhone }
                val formattedPhone = WhatsAppReceiptHelper.formatPhoneNumber(targetPhone)
                try {
                    val encodedText = URLEncoder.encode(waText, "UTF-8")
                    val uri = if (formattedPhone.isNotBlank()) {
                        Uri.parse("https://api.whatsapp.com/send?phone=$formattedPhone&text=$encodedText")
                    } else {
                        Uri.parse("https://api.whatsapp.com/send?text=$encodedText")
                    }
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    screenFeedback = "Aplikasi WhatsApp tidak ditemukan di perangkat." to true
                }
            }
        )
    }
}

@Composable
private fun PhoneDeliveryOrderLayout(
    transaction: CashTransactionDetail,
    access: DeliveryOrderAccess,
    activeTab: Int,
    modeSelectorExpanded: Boolean,
    draft: DeliveryOrderDraft,
    deliveryData: DeliveryOrderFormatter.DeliveryOrderData,
    isVoided: Boolean,
    isRefunded: Boolean,
    isPrintingThermal: Boolean,
    onBack: () -> Unit,
    onOpenModeSelector: () -> Unit,
    onDraftChange: (DeliveryOrderDraft) -> Unit,
    onPrintPdfClick: () -> Unit,
    onPrintThermalClick: () -> Unit,
    onWhatsAppClick: () -> Unit
) {
    val density = LocalDensity.current
    val statusTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val headerTopPadding = maxOf(56.dp, statusTopDp + 8.dp)
    val scrollState = rememberScrollState()

    LaunchedEffect(activeTab) {
        scrollState.scrollTo(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .imePadding()
            .testTag("delivery-order-phone")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(SurfaceWhite)
                .verticalScroll(scrollState)
        ) {
            OverlappingHeaderAndSheet(overlap = 28.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brand)
                        .clipToBounds()
                ) {
                    Box(modifier = Modifier.matchParentSize()) {
                        RingsPattern(
                            radii = listOf(50.dp, 95.dp, 140.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                                .offset(x = 90.dp, y = (-90).dp)
                                .size(300.dp)
                        )
                        DotsPattern(
                            dotRadius = 1.5.dp,
                            step = 20.dp,
                            maskAtBottomRight = true,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(width = 190.dp, height = 110.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 20.dp,
                                top = headerTopPadding,
                                end = 20.dp,
                                bottom = 44.dp
                            )
                    ) {
                        DeliveryOrderTopBar(
                            onBack = onBack,
                            trailingContent = {
                                DeliveryOrderModeDropdown(
                                    activeTab = activeTab,
                                    expanded = modeSelectorExpanded,
                                    onClick = onOpenModeSelector
                                )
                            }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                        .background(SurfaceWhite)
                        .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 28.dp)
                ) {
                    if (isVoided || isRefunded) {
                        DeliveryOrderVoidNotice(
                            isVoided = isVoided,
                            isRefunded = isRefunded
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    if (activeTab == 0) {
                        DeliveryOrderFormContent(
                            draft = draft,
                            onDraftChange = onDraftChange
                        )
                    } else {
                        DeliveryNotePreview(
                            transaction = transaction,
                            draft = draft,
                            deliveryData = deliveryData,
                            showBorder = true
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceWhite)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(OwnerDivider)
            )
            ActionFooter(
                access = access,
                isPrintingThermal = isPrintingThermal,
                onPrintPdfClick = onPrintPdfClick,
                onPrintThermalClick = onPrintThermalClick,
                onWhatsAppClick = onWhatsAppClick,
                modifier = Modifier
                    .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 24.dp)
                    .navigationBarsPadding()
            )
        }
    }
}

@Composable
private fun TabletDeliveryOrderLayout(
    transaction: CashTransactionDetail,
    access: DeliveryOrderAccess,
    draft: DeliveryOrderDraft,
    deliveryData: DeliveryOrderFormatter.DeliveryOrderData,
    isVoided: Boolean,
    isRefunded: Boolean,
    isPrintingThermal: Boolean,
    showOwnerNavRail: Boolean,
    onBack: () -> Unit,
    onDraftChange: (DeliveryOrderDraft) -> Unit,
    onPrintPdfClick: () -> Unit,
    onPrintThermalClick: () -> Unit,
    onWhatsAppClick: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .testTag("delivery-order-tablet")
    ) {
        if (showOwnerNavRail) {
            OwnerTabletNavRail(
                activeDestination = DashboardNavDestination.TRANSAKSI,
                onNavSelect = onNavSelect
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            val greenPanelWidth = if (maxWidth >= 900.dp) {
                432.dp
            } else {
                (maxWidth * 0.44f).coerceAtLeast(340.dp)
            }
            val rightPanelStartPadding = greenPanelWidth - 32.dp

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(greenPanelWidth)
                    .fillMaxHeight()
                    .background(Brand)
                    .clipToBounds()
            ) {
                RingsPattern(
                    radii = listOf(50.dp, 95.dp, 140.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                        .offset(x = 90.dp, y = (-90).dp)
                        .size(300.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, top = 40.dp, end = 56.dp, bottom = 24.dp)
                ) {
                    DeliveryOrderTopBar(onBack = onBack)

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "PRATINJAU",
                        style = ownerTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandSoftText,
                            letterSpacing = (12f * 0.04f).sp
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    DeliveryNotePreview(
                        transaction = transaction,
                        draft = draft,
                        deliveryData = deliveryData,
                        showBorder = false
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = rightPanelStartPadding)
                    .clip(RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp))
                    .background(SurfaceWhite)
                    .imePadding()
                    .padding(start = 64.dp, top = 32.dp, end = 32.dp, bottom = 20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp)
                ) {
                    if (isVoided || isRefunded) {
                        DeliveryOrderVoidNotice(
                            isVoided = isVoided,
                            isRefunded = isRefunded
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    DeliveryOrderFormContent(
                        draft = draft,
                        onDraftChange = onDraftChange
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(OwnerDivider)
                )
                ActionFooter(
                    access = access,
                    isPrintingThermal = isPrintingThermal,
                    onPrintPdfClick = onPrintPdfClick,
                    onPrintThermalClick = onPrintThermalClick,
                    onWhatsAppClick = onWhatsAppClick,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun DeliveryOrderTopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val title = "Surat jalan"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val startOutsetPx = 12.dp.roundToPx()
                val expandedWidth = if (constraints.hasBoundedWidth) {
                    constraints.maxWidth + startOutsetPx
                } else {
                    constraints.maxWidth
                }
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = if (constraints.hasFixedWidth) expandedWidth else 0,
                        maxWidth = expandedWidth,
                        minHeight = constraints.minHeight,
                        maxHeight = constraints.maxHeight
                    )
                )
                val layoutWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                layout(layoutWidth, placeable.height) {
                    placeable.placeRelative(x = -startOutsetPx, y = 0)
                }
            }
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DeliveryBackButton(onBack = onBack)

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            var maxTitleWidthPx by remember { mutableIntStateOf(0) }
            val titleSize = remember(maxTitleWidthPx, density.fontScale) {
                if (maxTitleWidthPx <= 0) {
                    18.sp
                } else {
                    listOf(18f, 17f, 16f, 15f, 14f, 13f).firstOrNull { sizeSp ->
                        textMeasurer.measure(
                            text = title,
                            style = ownerTextStyle(
                                fontSize = sizeSp.sp,
                                lineHeight = if (sizeSp == 18f) 22.sp else (sizeSp * 1.22f).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OnBrand,
                                letterSpacing = (-0.01).em
                            ),
                            maxLines = 1,
                            softWrap = false
                        ).size.width <= maxTitleWidthPx
                    }?.sp ?: 13.sp
                }
            }
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = titleSize,
                    lineHeight = if (titleSize == 18.sp) 22.sp else (titleSize.value * 1.22f).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand,
                    letterSpacing = (-0.01).em
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { maxTitleWidthPx = it.width }
                    .cssLineBoxHeight(22.dp)
                    .semantics { heading() }
            )
        }

        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailingContent()
        }
    }
}

@Composable
private fun DeliveryBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onBack
            )
            .semantics { contentDescription = "Kembali" }
            .testTag("delivery-order-back-btn"),
        contentAlignment = Alignment.Center
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.ChevronLeft,
            tint = OnBrand,
            size = 24.dp
        )
    }
}

@Composable
private fun OverlappingHeaderAndSheet(
    overlap: Dp,
    content: @Composable () -> Unit
) {
    Layout(content = content) { measurables, constraints ->
        require(measurables.size == 2) {
            "OverlappingHeaderAndSheet mengharapkan tepat 2 anak: header dan sheet"
        }
        val childConstraints = constraints.copy(minHeight = 0)
        val header = measurables[0].measure(childConstraints)
        val sheet = measurables[1].measure(childConstraints)
        val overlapPx = overlap.roundToPx().coerceAtMost(header.height)
        val width = max(header.width, sheet.width)
        val totalHeight = header.height - overlapPx + sheet.height
        layout(width = width, height = totalHeight) {
            header.placeRelative(x = 0, y = 0)
            sheet.placeRelative(x = 0, y = header.height - overlapPx)
        }
    }
}

internal fun sampleDeliveryOrderPreviewTransaction(): CashTransactionDetail = CashTransactionDetail(
    id = "trx-do-preview",
    receiptId = "TRX-20261129-0041",
    sessionId = "sess-29",
    customerId = null,
    customerName = "Pelanggan Umum",
    cashierName = "Kasir Shift Pagi",
    type = "PENJUALAN",
    status = "completed",
    total = BigDecimal("1805000"),
    paidAmount = BigDecimal("1805000"),
    amountTendered = BigDecimal("1805000"),
    changeAmount = BigDecimal.ZERO,
    createdAt = "2026-11-29T07:15:00Z",
    notes = null,
    items = listOf(
        CashTransactionItem(
            productId = "p1",
            productName = "Besi Beton 10mm",
            unitId = "u1",
            unitName = "Btg",
            quantity = BigDecimal("10"),
            priceAtTransaction = BigDecimal("72000"),
            subtotal = BigDecimal("720000")
        ),
        CashTransactionItem(
            productId = "p2",
            productName = "Semen Gresik 50kg",
            unitId = "u2",
            unitName = "Sak",
            quantity = BigDecimal("2"),
            priceAtTransaction = BigDecimal("67500"),
            subtotal = BigDecimal("135000")
        ),
        CashTransactionItem(
            productId = "p3",
            productName = "Pasir Beton Muntilan",
            unitId = "u3",
            unitName = "Colt",
            quantity = BigDecimal("1"),
            priceAtTransaction = BigDecimal("950000"),
            subtotal = BigDecimal("950000")
        )
    )
)

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
internal fun DeliveryOrderPhonePreview() {
    TbterminalappTheme {
        DeliveryOrderScreen(
            transaction = sampleDeliveryOrderPreviewTransaction(),
            role = "OWNER",
            showOwnerNavRail = true,
            initialPhoneTab = 0,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
internal fun DeliveryOrderPhonePratinjauPreview() {
    TbterminalappTheme {
        DeliveryOrderScreen(
            transaction = sampleDeliveryOrderPreviewTransaction(),
            role = "OWNER",
            showOwnerNavRail = true,
            initialPhoneTab = 1,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 1024, heightDp = 768)
@Composable
internal fun DeliveryOrderTabletPreview() {
    TbterminalappTheme {
        DeliveryOrderScreen(
            transaction = sampleDeliveryOrderPreviewTransaction().copy(
                receiptId = "TRX-20261129-0042"
            ),
            role = "OWNER",
            showOwnerNavRail = true,
            onBack = {}
        )
    }
}
