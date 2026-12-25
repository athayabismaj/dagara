package id.dagara.app.ui.checkout

import id.dagara.app.data.validation.ServerTextLimit
import id.dagara.app.data.validation.limitChars
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.printer.DELIVERY_FEE_OUTSIDE_TOTAL_LABEL
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.barcode.CameraBarcodeScannerDialog
import id.dagara.app.ui.barcode.hardwareBarcodeScanner
import id.dagara.app.ui.checkout.components.CartCalculationRow
import id.dagara.app.ui.checkout.components.CartEmptyState
import id.dagara.app.ui.checkout.components.CartItemCard
import id.dagara.app.ui.checkout.components.PosMetrics
import id.dagara.app.ui.checkout.components.PosTypography
import id.dagara.app.ui.checkout.components.QuickAddCustomerSheet
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.components.AppAlertDialog
import id.dagara.app.ui.components.AppModalSecondaryButton
import id.dagara.app.ui.components.AppSheetFooterContainer
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.cashier.CashierDashboardShell
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerLightStatusBarIcons
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.dashboard.owner.rememberGreenHeaderStatusBarTopDp
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerCardBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private val CartSelectedBorder = Color(0xFF93C5AC)
private val CartAmberBorder = Color(0xFFEBD39E)

@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierCartScreen(
    name: String,
    role: String,
    state: CheckoutUiState,
    snackbarHostState: SnackbarHostState,
    onIncrease: (String) -> Unit,
    onDecrease: (String) -> Unit,
    onRemove: (String) -> Unit,
    onCustomerSearchChanged: (String) -> Unit,
    onSelectCustomer: (Customer) -> Unit,
    onClearCustomer: () -> Unit,
    onUseCustomerName: () -> Unit,
    onSelectPayment: (PaymentMethod) -> Unit,
    onAmountPaidChanged: (String) -> Unit,
    onClearCart: () -> Unit,
    onItemDiscountChanged: (String, CheckoutDiscount?) -> Unit,
    onItemNoteChanged: (String, String?) -> Unit = { _, _ -> },
    onTransactionDiscountChanged: (CheckoutDiscount?) -> Unit,
    onToggleUnit: (String, Boolean) -> Unit = { _, _ -> },
    onCheckout: () -> Unit,
    onBackToPos: () -> Unit,
    onNavigateToPayment: () -> Unit = onCheckout,
    onOpenHoldCartDialog: () -> Unit = {},
    onOpenHeldCarts: () -> Unit = {},
    onToggleDelivery: (Boolean) -> Unit = {},
    onDeliveryFeeChanged: (String) -> Unit = {},
    onDeliveryAddressChanged: (String) -> Unit = {},
    onDeliveryCourierChanged: (String) -> Unit = {},
    onDashboardClick: () -> Unit = {},
    onPosClick: () -> Unit = {},
    onCashSessionClick: () -> Unit = {},
    onTransactionHistoryClick: () -> Unit = {},
    onStockCheckClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit = {},
    onScanBarcode: (String) -> Unit = {},
    onOpenQrisDialog: () -> Unit = {},
    onOpenPettyCashDialog: () -> Unit = {},
    onOpenQuickAddCustomer: () -> Unit = {},
    onDismissQuickAddCustomer: () -> Unit = {},
    onQuickCreateCustomer: (String, String, String) -> Unit = { _, _, _ -> },
    onLockScreen: (() -> Unit)? = null,
    onOpenSaveQuotation: () -> Unit = {},
    onOpenQuotations: () -> Unit = {},
) {
    var discountItemId by remember { mutableStateOf<String?>(null) }
    var noteItemId by remember { mutableStateOf<String?>(null) }
    var showTransactionDiscount by remember { mutableStateOf(false) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var showClearCartDialog by remember { mutableStateOf(false) }
    var showParkirChooserDialog by remember { mutableStateOf(false) }

    OwnerLightStatusBarIcons()

    CashierDashboardShell(
        userName = name,
        role = role,
        activeDestination = CashierDestination.Pos,
        onDashboardClick = onDashboardClick,
        onPosClick = onPosClick,
        onCashSessionClick = onCashSessionClick,
        onTransactionHistoryClick = onTransactionHistoryClick,
        onStockCheckClick = onStockCheckClick,
        onProfileClick = onProfileClick,
        onSettingsClick = onSettingsClick,
        onLogout = onLogout,
        onLockScreen = onLockScreen,
        showHeader = false,
        showBottomBar = false
    ) { contentModifier ->
        Scaffold(
            containerColor = OwnerHeroGreen,
            modifier = contentModifier.hardwareBarcodeScanner(
                enabled = !state.isScreenLocked,
                onBarcodeScanned = onScanBarcode,
            ),
            contentWindowInsets = WindowInsets(0.dp)
        ) { contentPadding ->
            val totalItems = state.cartItems.sumOf { it.quantity }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .background(OwnerHeroGreen)
            ) {
                Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER)) {
                    CartHeroTopBar(
                        totalItems = totalItems,
                        activeQuotationNumber = state.activeQuotationNumber,
                        hasItems = state.cartItems.isNotEmpty(),
                        onBackToPos = onBackToPos,
                        onOpenCameraScanner = { showCameraScanner = true },
                        onOpenSaveQuotation = onOpenSaveQuotation,
                        onOpenQuotations = onOpenQuotations,
                        onClearCart = { showClearCartDialog = true },
                    )
                }

                val sheetShape = RoundedCornerShape(
                    topStart = PosMetrics.SheetRadius,
                    topEnd = PosMetrics.SheetRadius
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(color = OwnerPageBg, shape = sheetShape)
                        .clip(sheetShape)
                ) {
                    if (state.cartItems.isEmpty()) {
                        CartEmptyState(
                            onBackToPos = onBackToPos,
                            heldCartsCount = state.heldCarts.size,
                            onOpenHeldCarts = onOpenHeldCarts,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CartContent(
                            state = state,
                            onIncrease = onIncrease,
                            onDecrease = onDecrease,
                            onRemove = onRemove,
                            onSelectCustomer = onSelectCustomer,
                            onClearCustomer = onClearCustomer,
                            onEditItemDiscount = { discountItemId = it },
                            onRemoveItemDiscount = { cartItemId -> onItemDiscountChanged(cartItemId, null) },
                            onEditItemNote = { noteItemId = it },
                            onEditTransactionDiscount = { showTransactionDiscount = true },
                            onToggleUnit = onToggleUnit,
                            onBackToPos = onBackToPos,
                            onNavigateToPayment = onNavigateToPayment,
                            onOpenParkir = {
                                if (state.heldCarts.isNotEmpty()) {
                                    showParkirChooserDialog = true
                                } else {
                                    onOpenHoldCartDialog()
                                }
                            },
                            onOpenQuickAddCustomer = onOpenQuickAddCustomer,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    if (state.isQuickAddCustomerOpen) {
        QuickAddCustomerSheet(
            initialName = state.customerSearchQuery,
            isSubmitting = state.isQuickCustomerSubmitting,
            errorMessage = state.customerError?.toMessage(),
            onDismiss = onDismissQuickAddCustomer,
            onSubmit = onQuickCreateCustomer
        )
    }

    if (showCameraScanner) {
        CameraBarcodeScannerDialog(
            onDismissRequest = { showCameraScanner = false },
            onBarcodeScanned = { barcode ->
                showCameraScanner = false
                onScanBarcode(barcode)
            }
        )
    }

    discountItemId?.let { cartItemId ->
        val item = state.cartItems.firstOrNull { it.cartItemId == cartItemId }
        if (item != null) {
            DiscountInputDialog(
                title = "Diskon ${item.productName}",
                baseAmount = item.unitPrice.multiply(item.quantity.toBigDecimal()),
                initialValue = item.discountRequest,
                onDismiss = { discountItemId = null },
                onApply = { discount ->
                    onItemDiscountChanged(cartItemId, discount)
                    discountItemId = null
                },
            )
        }
    }

    noteItemId?.let { cartItemId ->
        val item = state.cartItems.firstOrNull { it.cartItemId == cartItemId }
        if (item != null) {
            CartItemNoteSheet(
                item = item,
                onDismiss = { noteItemId = null },
                onSave = { note ->
                    onItemNoteChanged(cartItemId, note)
                    noteItemId = null
                }
            )
        }
    }

    if (showTransactionDiscount) {
        val afterItemDiscount = state.subtotal.subtract(state.itemDiscountTotal)
        DiscountInputDialog(
            title = "Diskon Nota",
            baseAmount = afterItemDiscount,
            initialValue = state.transactionDiscount,
            onDismiss = { showTransactionDiscount = false },
            onApply = { discount ->
                onTransactionDiscountChanged(discount)
                showTransactionDiscount = false
            },
        )
    }

    if (showClearCartDialog) {
        val totalItems = state.cartItems.sumOf { it.quantity }
        CartClearConfirmDialog(
            totalItems = totalItems,
            onConfirm = {
                showClearCartDialog = false
                onClearCart()
            },
            onDismiss = { showClearCartDialog = false }
        )
    }

    if (showParkirChooserDialog) {
        CartParkirOptionsDialog(
            heldCount = state.heldCarts.size,
            onHoldCurrent = {
                showParkirChooserDialog = false
                onOpenHoldCartDialog()
            },
            onOpenHeldList = {
                showParkirChooserDialog = false
                onOpenHeldCarts()
            },
            onDismiss = { showParkirChooserDialog = false }
        )
    }
}

@Composable
private fun CartHeroTopBar(
    totalItems: Int,
    activeQuotationNumber: String?,
    hasItems: Boolean,
    onBackToPos: () -> Unit,
    onOpenCameraScanner: () -> Unit,
    onOpenSaveQuotation: () -> Unit,
    onOpenQuotations: () -> Unit,
    onClearCart: () -> Unit,
) {
    val statusBarTopDp = rememberGreenHeaderStatusBarTopDp(minTopDp = 24.dp)
    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(OwnerHeroGreen)
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clipToBounds()
        ) {
            DotsPattern(
                dotRadius = 1.5.dp,
                step = 20.dp,
                maskAtBottomRight = true,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(width = 190.dp, height = 110.dp)
            )
            RingsPattern(
                radii = listOf(56.dp, 98.dp, 140.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                    .offset(x = 90.dp, y = (-90).dp)
                    .size(300.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBarTopDp)
                .height(56.dp)
                .padding(start = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(PosMetrics.MinTouchTarget)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onBackToPos)
                        .semantics { contentDescription = "Kembali ke POS" }
                        .testTag("cart-back-button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = OwnerIcons.ChevronLeft,
                        contentDescription = null,
                        tint = OnBrand,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = "Keranjang",
                        style = PosTypography.title(OnBrand).copy(
                            fontSize = 20.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.01).em
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = buildString {
                        append("$totalItems item")
                        if (!activeQuotationNumber.isNullOrBlank()) {
                            append(" · RAB #$activeQuotationNumber")
                        }
                    }
                    Text(
                        text = subtitleText,
                        style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.Normal),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(width = 44.dp, height = 48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .wrapContentSize(align = Alignment.Center, unbounded = true)
                            .size(PosMetrics.MinTouchTarget)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onOpenCameraScanner)
                            .semantics { contentDescription = "Scan barcode" }
                            .testTag("cart-scan-barcode"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = null,
                            tint = OnBrand,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier.size(width = 36.dp, height = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.CenterStart, unbounded = true)
                                .size(PosMetrics.MinTouchTarget)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = { menuExpanded = true })
                                .semantics { contentDescription = "Opsi keranjang lainnya" }
                                .testTag("cart-more-menu"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = null,
                                tint = OnBrand,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = SurfaceWhite
                    ) {
                        if (hasItems) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Simpan sebagai RAB",
                                        style = PosTypography.bodyMedium(OwnerTextPrimary)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = OwnerTextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSaveQuotation()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Daftar penawaran (RAB)",
                                    style = PosTypography.bodyMedium(OwnerTextPrimary)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = OwnerIcons.Receipt,
                                    contentDescription = null,
                                    tint = OwnerTextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenQuotations()
                            }
                        )
                        if (hasItems) {
                            HorizontalDivider(color = OwnerDivider)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Kosongkan keranjang",
                                        style = PosTypography.bodyMedium(FieldErrorColor)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = OwnerIcons.Trash,
                                        contentDescription = null,
                                        tint = FieldErrorColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onClearCart()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CartContent(
    state: CheckoutUiState,
    onIncrease: (String) -> Unit,
    onDecrease: (String) -> Unit,
    onRemove: (String) -> Unit,
    onSelectCustomer: (Customer) -> Unit,
    onClearCustomer: () -> Unit,
    onEditItemDiscount: (String) -> Unit,
    onRemoveItemDiscount: (String) -> Unit,
    onEditItemNote: (String) -> Unit,
    onEditTransactionDiscount: () -> Unit,
    onToggleUnit: (String, Boolean) -> Unit,
    onBackToPos: () -> Unit,
    onNavigateToPayment: () -> Unit,
    onOpenParkir: () -> Unit,
    onOpenQuickAddCustomer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCustomerPickerSheet by remember { mutableStateOf(false) }

    if (showCustomerPickerSheet) {
        CustomerModalBottomSheet(
            customerRepository = null,
            initialCustomers = state.customers,
            currentSelectedCustomer = state.selectedCustomer,
            onCustomerSelected = { customer ->
                if (customer != null) onSelectCustomer(customer) else onClearCustomer()
                showCustomerPickerSheet = false
            },
            onAddNewCustomerClick = {
                showCustomerPickerSheet = false
                onOpenQuickAddCustomer()
            },
            onDismiss = { showCustomerPickerSheet = false }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 640.dp)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    PhoneCartQuickContextRow(
                        selectedCustomer = state.selectedCustomer,
                        transactionDiscountAmount = state.transactionDiscountAmount,
                        onCustomerClick = { showCustomerPickerSheet = true },
                        onClearCustomer = onClearCustomer,
                        onDiscountClick = onEditTransactionDiscount
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(PosMetrics.CardRadius),
                        color = SurfaceWhite,
                        border = BorderStroke(1.dp, OwnerCardBorder),
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Daftar pesanan",
                                    style = PosTypography.section(OwnerTextPrimary)
                                )
                                TextButton(
                                    onClick = onBackToPos,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("cart-add-more-btn")
                                ) {
                                    Text(
                                        text = "+ Tambah produk",
                                        style = PosTypography.caption(OwnerGreenInk, FontWeight.SemiBold)
                                    )
                                }
                            }

                            HorizontalDivider(color = OwnerDivider, thickness = 1.dp)

                            state.cartItems.forEachIndexed { index, item ->
                                if (index > 0) {
                                    HorizontalDivider(color = OwnerDivider, thickness = 1.dp)
                                }
                                val product = state.products.firstOrNull { it.productId == item.productId }
                                CartItemCard(
                                    item = item,
                                    sku = item.sku.ifBlank { product?.sku ?: "" },
                                    unitName = item.unitName.ifBlank { product?.unitName ?: "" },
                                    onIncrease = { onIncrease(item.cartItemId) },
                                    onDecrease = { onDecrease(item.cartItemId) },
                                    onRemove = { onRemove(item.cartItemId) },
                                    onDiscountClick = { onEditItemDiscount(item.cartItemId) },
                                    onRemoveDiscount = { onRemoveItemDiscount(item.cartItemId) },
                                    onNoteClick = { onEditItemNote(item.cartItemId) },
                                    onToggleUnit = { toSecondary -> onToggleUnit(item.cartItemId, toSecondary) },
                                    isReceiptMode = true
                                )
                            }
                        }
                    }
                }

                if (hasBreakdownDetails(state)) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(PosMetrics.CardRadius),
                            color = SurfaceWhite,
                            border = BorderStroke(1.dp, OwnerCardBorder),
                            shadowElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Rincian tagihan",
                                    style = PosTypography.caption(OwnerTextMuted, FontWeight.SemiBold),
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                                CartCalculationBreakdown(state = state)
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR)) {
                PhoneCartStickyFooter(
                    finalTotal = state.finalTotal,
                    totalDiscount = state.totalDiscount,
                    heldCartsCount = state.heldCarts.size,
                    hasItems = state.cartItems.isNotEmpty(),
                    onOpenParkir = onOpenParkir,
                    onProceedToPayment = onNavigateToPayment
                )
            }
        }
    }
}

@Composable
private fun PhoneCartQuickContextRow(
    selectedCustomer: Customer?,
    transactionDiscountAmount: BigDecimal,
    onCustomerClick: () -> Unit,
    onClearCustomer: () -> Unit,
    onDiscountClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onCustomerClick,
            shape = RoundedCornerShape(14.dp),
            color = SurfaceWhite,
            border = BorderStroke(
                width = 1.dp,
                color = if (selectedCustomer != null) CartSelectedBorder else OwnerCardBorder
            ),
            shadowElevation = 0.dp,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = PosMetrics.MinTouchTarget)
                .testTag("cart-customer-pill")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = OwnerIcons.Customers,
                        contentDescription = null,
                        tint = if (selectedCustomer != null) OwnerGreenInk else OwnerTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = selectedCustomer?.name ?: "Pelanggan Umum",
                        style = PosTypography.caption(
                            color = OwnerTextPrimary,
                            fontWeight = if (selectedCustomer != null) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selectedCustomer != null) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onClearCustomer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = OwnerIcons.CloseX,
                            contentDescription = "Hapus pelanggan",
                            tint = OwnerTextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = OwnerIcons.ChevronRight,
                        contentDescription = null,
                        tint = OwnerTextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        val hasTrxDiscount = transactionDiscountAmount > BigDecimal.ZERO
        Surface(
            onClick = onDiscountClick,
            shape = RoundedCornerShape(14.dp),
            color = if (hasTrxDiscount) OwnerAmberBg else SurfaceWhite,
            border = BorderStroke(
                width = 1.dp,
                color = if (hasTrxDiscount) CartAmberBorder else OwnerCardBorder
            ),
            shadowElevation = 0.dp,
            modifier = Modifier
                .weight(0.88f)
                .heightIn(min = PosMetrics.MinTouchTarget)
                .testTag("cart-discount-pill")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocalOffer,
                    contentDescription = null,
                    tint = if (hasTrxDiscount) OwnerAmberInk else OwnerTextMuted,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = if (hasTrxDiscount) "-${formatRupiah(transactionDiscountAmount)}" else "Diskon nota",
                    style = PosTypography.caption(
                        color = if (hasTrxDiscount) OwnerAmberInk else OwnerTextPrimary,
                        fontWeight = if (hasTrxDiscount) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PhoneCartStickyFooter(
    finalTotal: BigDecimal,
    totalDiscount: BigDecimal,
    heldCartsCount: Int,
    hasItems: Boolean,
    onOpenParkir: () -> Unit,
    onProceedToPayment: () -> Unit,
) {
    Surface(
        color = SurfaceWhite,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = OwnerLine, thickness = 1.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Total tagihan",
                            style = PosTypography.supporting(OwnerTextMuted)
                        )
                        if (totalDiscount > BigDecimal.ZERO) {
                            Text(
                                text = "Hemat ${formatRupiah(totalDiscount)}",
                                style = PosTypography.caption(OwnerGreenInk, FontWeight.Medium)
                            )
                        }
                    }
                    Text(
                        text = formatRupiah(finalTotal),
                        style = PosTypography.total(OwnerTextPrimary)
                    )
                }

                val showParkirButton = hasItems || heldCartsCount > 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showParkirButton) {
                        OutlinedButton(
                            onClick = onOpenParkir,
                            shape = RoundedCornerShape(PosMetrics.ControlRadius),
                            border = BorderStroke(1.dp, OwnerCardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SurfaceWhite,
                                contentColor = OwnerTextPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.height(PosMetrics.MinTouchTarget)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PauseCircleOutline,
                                contentDescription = null,
                                tint = OwnerAmberInk,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (heldCartsCount > 0) "Parkir ($heldCartsCount)" else "Parkir",
                                style = PosTypography.bodyMedium(OwnerTextPrimary)
                            )
                        }
                    }

                    Button(
                        onClick = onProceedToPayment,
                        enabled = hasItems,
                        shape = RoundedCornerShape(PosMetrics.ControlRadius),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Brand,
                            contentColor = OnBrand,
                            disabledContainerColor = ChipBg,
                            disabledContentColor = OwnerTextMuted
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(PosMetrics.MinTouchTarget)
                            .testTag("cart-proceed-payment-btn")
                    ) {
                        Text(
                            text = "Lanjut Bayar",
                            style = PosTypography.bodyMedium(Color.Unspecified).copy(fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun hasBreakdownDetails(state: CheckoutUiState): Boolean {
    return state.itemDiscountTotal > BigDecimal.ZERO ||
        state.transactionDiscountAmount > BigDecimal.ZERO ||
        (state.isDeliveryEnabled && state.deliveryFee > BigDecimal.ZERO) ||
        state.taxEnabled ||
        state.roundingAmount.compareTo(BigDecimal.ZERO) != 0
}

@Composable
internal fun CartCalculationBreakdown(
    state: CheckoutUiState,
) {
    CartCalculationRow("Subtotal", formatRupiah(state.subtotal))

    if (state.itemDiscountTotal > BigDecimal.ZERO) {
        CartCalculationRow(
            label = "Diskon item",
            value = "-${formatRupiah(state.itemDiscountTotal)}",
            isDiscount = true
        )
    }

    if (state.transactionDiscountAmount > BigDecimal.ZERO) {
        CartCalculationRow(
            label = "Diskon nota",
            value = "-${formatRupiah(state.transactionDiscountAmount)}",
            isDiscount = true
        )
    }

    if (state.taxEnabled) {
        val rateStr = state.taxRate.stripTrailingZeros().toPlainString()
        val isInclude = state.taxMode.equals("INCLUDE", ignoreCase = true)
        CartCalculationRow(
            label = "${state.taxLabel} ($rateStr%${if (isInclude) " · Incl." else ""})",
            value = if (isInclude) "(${formatRupiah(state.taxAmount)})" else "+${formatRupiah(state.taxAmount)}"
        )
    }

    if (state.roundingAmount.compareTo(BigDecimal.ZERO) != 0) {
        val sign = if (state.roundingAmount > BigDecimal.ZERO) "+" else "-"
        CartCalculationRow(
            label = "Pembulatan",
            value = "$sign${formatRupiah(state.roundingAmount.abs())}",
            isDiscount = state.roundingAmount < BigDecimal.ZERO
        )
    }

    if (state.isDeliveryEnabled && state.deliveryFee > BigDecimal.ZERO) {
        CartCalculationRow(DELIVERY_FEE_OUTSIDE_TOTAL_LABEL, formatRupiah(state.deliveryFee))
    }
}

@Composable
private fun CartItemNoteSheet(
    item: CartItem,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit,
) {
    var noteDraft by remember(item.cartItemId, item.note) { mutableStateOf(item.note.orEmpty()) }
    AppSheetModal(
        title = "Catatan item",
        subtitle = item.productName,
        onDismiss = onDismiss,
        maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        footer = { isTablet ->
            AppSheetFooterContainer(isTablet = isTablet) {
                Button(
                    onClick = { onSave(noteDraft.trim().takeIf { it.isNotEmpty() }) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Simpan catatan",
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OnBrand
                        )
                    )
                }

                if (!item.note.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onSave(null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, FieldErrorColor.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = FieldErrorColor.copy(alpha = 0.08f),
                            contentColor = FieldErrorColor
                        )
                    ) {
                        Icon(
                            imageVector = OwnerIcons.Trash,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = FieldErrorColor
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Hapus catatan",
                            style = ownerTextStyle(
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = FieldErrorColor
                            )
                        )
                    }
                }
            }
        }
    ) {
        OutlinedTextField(
            value = noteDraft,
            onValueChange = { noteDraft = it.limitChars(ServerTextLimit.ITEM_NOTE) },
            placeholder = {
                Text(
                    text = "Contoh: Potong 3 meter, titip gudang...",
                    style = PosTypography.body(OwnerTextMuted)
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = null,
                    tint = OwnerTextMuted,
                    modifier = Modifier.size(20.dp)
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            maxLines = 3,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Brand,
                unfocusedBorderColor = OwnerBorder,
                focusedContainerColor = SurfaceWhite,
                unfocusedContainerColor = OwnerPageBg,
                cursorColor = Brand,
                focusedTextColor = OwnerTextPrimary,
                unfocusedTextColor = OwnerTextPrimary,
            )
        )
    }
}

@Composable
private fun CartClearConfirmDialog(
    totalItems: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        title = "Kosongkan keranjang?",
        message = "Semua $totalItems item dalam keranjang ini akan dihapus.",
        onDismiss = onDismiss,
        confirmText = "Kosongkan",
        onConfirm = onConfirm,
        dismissText = "Batal",
        isDestructive = true
    )
}

@Composable
private fun CartParkirOptionsDialog(
    heldCount: Int,
    onHoldCurrent: () -> Unit,
    onOpenHeldList: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        title = "Parkir transaksi",
        message = "Ada $heldCount transaksi yang sedang diparkir:",
        onDismiss = onDismiss,
        confirmText = "Tutup",
        onConfirm = onDismiss,
        dismissText = null,
        customActions = {
            AppModalSecondaryButton(
                text = "Tutup",
                onClick = onDismiss,
                height = 48.dp,
                cornerRadius = 14.dp,
                fontSize = 15.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                onClick = onHoldCurrent,
                shape = RoundedCornerShape(14.dp),
                color = OwnerAmberBg,
                border = BorderStroke(1.dp, OwnerBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PauseCircleOutline,
                        contentDescription = null,
                        tint = OwnerAmberInk,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Parkir pesanan ini",
                        style = PosTypography.bodyMedium(OwnerAmberInk)
                    )
                }
            }

            Surface(
                onClick = onOpenHeldList,
                shape = RoundedCornerShape(14.dp),
                color = BrandTint,
                border = BorderStroke(1.dp, OwnerBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = OwnerGreenInk,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Buka daftar parkir ($heldCount)",
                        style = PosTypography.bodyMedium(OwnerGreenInk)
                    )
                }
            }
        }
    }
}

internal fun formatRupiah(amount: BigDecimal): String {
    val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"))
    return "Rp ${formatter.format(amount)}"
}

private fun UiText.toMessage(): String {
    return when (this) {
        is UiText.DynamicString -> value
    }
}
