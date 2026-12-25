package id.dagara.app.ui.checkout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Schedule
import id.dagara.app.ui.kasir.jual.cartProblems
import id.dagara.app.ui.kasir.jual.summary
import id.dagara.app.ui.quotations.formatQuotationMoney
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.ui.managerapproval.ManagerApprovalDialog
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.AppAlertDialog
import id.dagara.app.ui.checkout.components.CheckoutPaymentPreviewEffect
import id.dagara.app.ui.checkout.components.PriceChangedDialog
import id.dagara.app.ui.components.AppModalPrimaryButton
import id.dagara.app.ui.components.AppModalSecondaryButton
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.checkout.components.HeldCartsSheet
import id.dagara.app.ui.checkout.components.HoldCartDialog
import id.dagara.app.ui.checkout.components.QuickPinLockOverlay
import id.dagara.app.ui.checkout.components.QrisPaymentDialog
import java.math.BigDecimal
import kotlinx.coroutines.flow.filterNotNull

@Composable
private fun RefreshCashSessionOnResume(
    onResume: () -> Unit,
) {
    val currentOnResume by rememberUpdatedState(onResume)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierCartRoute(
    name: String,
    role: String,
    checkoutRepository: CheckoutRepository,
    inventoryRepository: InventoryRepository,
    customerRepository: CustomerRepository,
    cashReconciliationRepository: CashReconciliationRepository,
    managerApprovalRepository: ManagerApprovalRepository,
    onBackToPos: () -> Unit,
    onNavigateToPayment: () -> Unit = {},
    onLogout: () -> Unit = {},
    onNavigateToReceipt: (String) -> Unit = {},
    onOpenQuotations: () -> Unit = {},
    viewModel: CheckoutViewModel = viewModel(
        factory = CheckoutViewModel.factory(
            checkoutRepository = checkoutRepository,
            inventoryRepository = inventoryRepository,
            customerRepository = customerRepository,
            cashReconciliationRepository = cashReconciliationRepository
        )
    )
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RefreshCashSessionOnResume { viewModel.refreshCashSessionOnResume() }
    val snackbarHostState = remember { SnackbarHostState() }
    var approvalAttemptId by remember { mutableStateOf<String?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.checkoutPreview?.checkoutAttemptId, uiState.checkoutPreview?.approvalRequired) {
        val preview = uiState.checkoutPreview
        if (preview?.approvalRequired == true) approvalAttemptId = preview.checkoutAttemptId
    }

    LaunchedEffect(viewModel.errorEvent) {
        viewModel.errorEvent
            .filterNotNull()
            .collect { error ->
                feedbackMessage = error.message()
                viewModel.clearErrorEvent()
            }
    }

    LaunchedEffect(viewModel.checkoutEvents, onNavigateToReceipt) {
        viewModel.checkoutEvents.collect { event ->
            when (event) {
                is CheckoutEvent.NavigateToReceipt -> onNavigateToReceipt(event.transactionId)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CashierCartScreen(
            name = name,
            role = role,
        state = uiState,
        snackbarHostState = snackbarHostState,
        onIncrease = { cartItemId ->
            val currentItem = uiState.cartItems.firstOrNull { it.cartItemId == cartItemId }
            if (currentItem != null) {
                viewModel.updateCartQuantity(cartItemId, currentItem.quantity + BigDecimal.ONE)
            }
        },
        onDecrease = { cartItemId ->
            val currentItem = uiState.cartItems.firstOrNull { it.cartItemId == cartItemId }
            if (currentItem != null) {
                viewModel.updateCartQuantity(cartItemId, currentItem.quantity - BigDecimal.ONE)
            }
        },
        onRemove = { cartItemId ->
            viewModel.updateCartQuantity(cartItemId, BigDecimal.ZERO)
        },
        onCustomerSearchChanged = viewModel::onCustomerSearchChanged,
        onSelectCustomer = viewModel::selectCustomer,
        onClearCustomer = viewModel::clearSelectedCustomer,
        onUseCustomerName = viewModel::useQuickCustomerName,
        onSelectPayment = viewModel::selectPaymentMethod,
        onAmountPaidChanged = viewModel::onAmountPaidChanged,
        onClearCart = {
            viewModel.replaceCart(emptyList())
        },
        onItemDiscountChanged = viewModel::setItemDiscount,
        onTransactionDiscountChanged = viewModel::setTransactionDiscount,
        onToggleUnit = viewModel::toggleCartItemUnit,
        onCheckout = {
            val preview = uiState.checkoutPreview
            if (uiState.hasAmbiguousCheckout) {
                viewModel.prepareCheckout(uiState.selectedPaymentMethod, uiState.finalTotal)
            } else if (preview?.approvalRequired == true) {
                val approvalId = uiState.approvedManagerApprovalId
                if (approvalId != null) {
                    viewModel.continueCheckoutWithApproval(approvalId, preview.checkoutAttemptId)
                } else {
                    approvalAttemptId = preview.checkoutAttemptId
                }
            } else {
                viewModel.prepareCheckout(
                    paymentMethod = uiState.selectedPaymentMethod,
                    amountPaid = uiState.finalTotal,
                )
            }
        },
        onBackToPos = onBackToPos,
        onNavigateToPayment = {
            val problem = uiState.cartProblems().summary().takeUnless { uiState.hasAmbiguousCheckout }
            if (problem != null) feedbackMessage = problem else onNavigateToPayment()
        },
        onOpenHoldCartDialog = viewModel::openHoldCartDialog,
        onOpenHeldCarts = viewModel::openHeldCartsSheet,
        onToggleDelivery = viewModel::toggleDelivery,
        onDeliveryFeeChanged = viewModel::updateDeliveryFee,
        onDeliveryAddressChanged = viewModel::updateDeliveryAddress,
        onDeliveryCourierChanged = viewModel::updateDeliveryCourier,
        onLogout = onLogout,
        onScanBarcode = { barcode -> viewModel.onScanBarcode(barcode, context) },
        onOpenQrisDialog = viewModel::openQrisDialog,
        onOpenPettyCashDialog = { viewModel.openPettyCashDialog() },
        onOpenQuickAddCustomer = viewModel::openQuickAddCustomer,
        onDismissQuickAddCustomer = viewModel::dismissQuickAddCustomer,
        onQuickCreateCustomer = viewModel::quickCreateCustomer,
        onLockScreen = viewModel::lockScreen,
        onOpenSaveQuotation = viewModel::openSaveQuotationDialog,
        onOpenQuotations = onOpenQuotations,
    )

        TopFloatingCapsule(
            message = feedbackMessage ?: uiState.quickFeedbackMessage,
            isError = feedbackMessage != null,
            onDismiss = {
                feedbackMessage = null
                viewModel.clearQuickFeedback()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .zIndex(99f),
        )
    }
    if (uiState.isHoldCartDialogOpen) {
        HoldCartDialog(
            itemCount = uiState.cartItems.productKindCount(),
            defaultNote = uiState.selectedCustomer?.name?.let { "Pesanan $it" } ?: "",
            onDismiss = viewModel::dismissHoldCartDialog,
            onConfirm = viewModel::holdCurrentCart
        )
    }
    if (uiState.isSaveQuotationDialogOpen) {
        AppSheetModal(
            title = "Simpan penawaran (RAB)",
            subtitle = "Simpan keranjang menjadi dokumen RAB tanpa memotong stok",
            onDismiss = { if (!uiState.isSavingQuotation) viewModel.dismissSaveQuotationDialog() },
            dismissOnClickOutside = !uiState.isSavingQuotation,
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = { isTablet ->
                AppSheetFooter(
                    isTablet = isTablet,
                    primaryText = if (uiState.isSavingQuotation) "Menyimpan..." else "Simpan RAB",
                    onPrimaryClick = viewModel::submitQuotation,
                    secondaryText = "Batal",
                    onSecondaryClick = viewModel::dismissSaveQuotationDialog,
                    primaryEnabled = !uiState.isSavingQuotation,
                    secondaryEnabled = !uiState.isSavingQuotation,
                    isLoading = uiState.isSavingQuotation
                )
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ChipBg,
                    border = BorderStroke(1.dp, OwnerBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(38.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = OwnerAmberBg
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = OwnerAmberInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val custName = uiState.selectedCustomer?.name
                                ?: uiState.customerSearchQuery.trim().takeIf { it.isNotEmpty() }
                                ?: "Pelanggan Umum"
                            Text(
                                text = "Pelanggan: $custName",
                                style = ownerTextStyle(
                                    fontSize = 13.5.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    color = Ink
                                )
                            )
                            Text(
                                text = "${uiState.cartItems.size} barang • Total: ${formatQuotationMoney(uiState.finalTotal)}",
                                style = ownerTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                    color = Brand,
                                    tabularNumbers = true
                                )
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Masa berlaku (hari) *",
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = Ink
                        )
                    )
                    OutlinedTextField(
                        value = uiState.quotationValidDaysInput,
                        onValueChange = viewModel::onQuotationValidDaysChanged,
                        placeholder = {
                            Text("14", style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted))
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = Muted,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            Text(
                                text = "hari",
                                style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = Muted),
                                modifier = Modifier.padding(end = 12.dp)
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Brand,
                            unfocusedBorderColor = OwnerBorder,
                            focusedContainerColor = SurfaceWhite,
                            unfocusedContainerColor = ChipBg,
                            cursorColor = Brand,
                            focusedTextColor = Ink,
                            unfocusedTextColor = Ink
                        )
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Catatan penawaran (opsional)",
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = Ink
                        )
                    )
                    OutlinedTextField(
                        value = uiState.quotationNotesInput,
                        onValueChange = viewModel::onQuotationNotesChanged,
                        placeholder = {
                            Text(
                                "Contoh: Penawaran renovasi ruko, ongkir ditanggung pembeli...",
                                style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.EditNote,
                                contentDescription = null,
                                tint = Muted,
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
                            unfocusedContainerColor = ChipBg,
                            cursorColor = Brand,
                            focusedTextColor = Ink,
                            unfocusedTextColor = Ink
                        )
                    )
                }
            }
        }
    }
    if (uiState.isHeldCartsSheetOpen) {
        HeldCartsSheet(
            heldCarts = uiState.heldCarts,
            uncertainOrderIds = uiState.uncertainOrderIds,
            checkingOrderId = uiState.checkingOrderId,
            onRecheck = viewModel::recheckOrder,
            onDismiss = viewModel::dismissHeldCartsSheet,
            onResumeCart = viewModel::resumeHeldCart,
            onDeleteCart = viewModel::deleteHeldCart
        )
    }
    if (uiState.isScreenLocked) {
        QuickPinLockOverlay(
            cashierName = name,
            pinInput = uiState.lockPinInput,
            errorMessage = uiState.lockPinError,
            onPinChange = viewModel::updateLockPinInput,
            onUnlock = { viewModel.unlockScreen() },
            isLoading = uiState.isUnlockingScreen,
            isLockedOut = uiState.lockScreenRemainingSeconds > 0L,
        )
    }
    CheckoutQrisDialog(uiState, viewModel)
    if (uiState.isPettyCashDialogOpen) {
        id.dagara.app.ui.cash.components.PettyCashDialog(
            selectedType = uiState.pettyCashType,
            amountInput = uiState.pettyCashAmountInput,
            categoryInput = uiState.pettyCashCategoryInput,
            descriptionInput = uiState.pettyCashDescriptionInput,
            isSubmitting = uiState.isPettyCashSubmitting,
            errorMessage = uiState.pettyCashError,
            onTypeChanged = viewModel::onPettyCashTypeChanged,
            onAmountChanged = viewModel::onPettyCashAmountChanged,
            onCategoryChanged = viewModel::onPettyCashCategoryChanged,
            onDescriptionChanged = viewModel::onPettyCashDescriptionChanged,
            onDismiss = viewModel::dismissPettyCashDialog,
            onConfirm = viewModel::submitPettyCash
        )
    }
    if (uiState.pendingReorderConflict != null) {
        val conflict = uiState.pendingReorderConflict!!
        AppAlertDialog(
            title = "Keranjang sudah berisi barang",
            message = "Anda menyalin ${conflict.plan.items.size} item dari nota #${conflict.receiptNumber}. Pilih cara memuat ke keranjang:",
            onDismiss = viewModel::dismissReorderConflict,
            confirmText = "Ganti keranjang",
            onConfirm = { viewModel.resolveReorderConflict(replaceExisting = true) },
            customActions = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppModalPrimaryButton(
                        text = "Ganti keranjang",
                        onClick = { viewModel.resolveReorderConflict(replaceExisting = true) },
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    AppModalSecondaryButton(
                        text = "Tambahkan",
                        onClick = { viewModel.resolveReorderConflict(replaceExisting = false) },
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    AppModalSecondaryButton(
                        text = "Batal",
                        onClick = viewModel::dismissReorderConflict,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        ) {
            if (conflict.plan.adjustedItems.isNotEmpty() || conflict.plan.skippedItems.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(OwnerAmberBg, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = conflict.plan.buildFeedbackMessage(),
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                            color = OwnerAmberInk
                        )
                    )
                }
            }
        }
    }
    uiState.priceChangeNotice?.let { notice ->
        PriceChangedDialog(
            notice = notice,
            onConfirm = viewModel::acknowledgePriceChange,
            onDismiss = viewModel::dismissPriceChange,
        )
    }
    approvalAttemptId?.let { attemptId ->
        ManagerApprovalDialog(
            context = ManagerApprovalContext(
                action = ManagerApprovalAction.DISCOUNT_OVERRIDE,
                resourceId = attemptId,
            ),
            repository = managerApprovalRepository,
            onDismiss = { approvalAttemptId = null },
            onApproved = { grant ->
                approvalAttemptId = null
                viewModel.continueCheckoutWithApproval(grant.approvalId, grant.resourceId)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckoutQrisDialog(uiState: CheckoutUiState, viewModel: CheckoutViewModel) {
    if (!uiState.isQrisDialogOpen) return
    QrisPaymentDialog(
        amount = uiState.finalTotal,
        storeName = LocalStoreIdentity.current.displayStoreName().ifBlank { uiState.storeName },
        imageFile = LocalReceiptIdentity.current.qrisFile,
        isDownloading = uiState.isQrisImageDownloading,
        onDownload = viewModel::downloadQrisImage,
        onConfirmPayment = viewModel::confirmQrisPayment,
        onDismissRequest = viewModel::dismissQrisDialog,
    )
}

@Composable
fun CashierPaymentRoute(
    name: String,
    role: String,
    checkoutRepository: CheckoutRepository,
    inventoryRepository: InventoryRepository,
    customerRepository: CustomerRepository,
    cashReconciliationRepository: CashReconciliationRepository,
    managerApprovalRepository: ManagerApprovalRepository,
    onBackToCart: () -> Unit,
    onLogout: () -> Unit = {},
    onNavigateToReceipt: (String) -> Unit = {},
    onOpenQuotations: () -> Unit = {},
    viewModel: CheckoutViewModel = viewModel(
        factory = CheckoutViewModel.factory(
            checkoutRepository = checkoutRepository,
            inventoryRepository = inventoryRepository,
            customerRepository = customerRepository,
            cashReconciliationRepository = cashReconciliationRepository
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RefreshCashSessionOnResume { viewModel.refreshCashSessionOnResume() }
    val snackbarHostState = remember { SnackbarHostState() }
    var approvalAttemptId by remember { mutableStateOf<String?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiState.checkoutPreview?.checkoutAttemptId, uiState.checkoutPreview?.approvalRequired) {
        val preview = uiState.checkoutPreview
        if (preview?.approvalRequired == true) approvalAttemptId = preview.checkoutAttemptId
    }

    LaunchedEffect(viewModel.errorEvent) {
        viewModel.errorEvent
            .filterNotNull()
            .collect { error ->
                feedbackMessage = error.message()
                viewModel.clearErrorEvent()
            }
    }

    LaunchedEffect(viewModel.checkoutEvents, onNavigateToReceipt) {
        viewModel.checkoutEvents.collect { event ->
            when (event) {
                is CheckoutEvent.NavigateToReceipt -> onNavigateToReceipt(event.transactionId)
            }
        }
    }

    CheckoutPaymentPreviewEffect(state = uiState, onRefreshPreview = viewModel::refreshPaymentPreview)

    Box(modifier = Modifier.fillMaxSize()) {
        CashierPaymentScreen(
            name = name,
            role = role,
            state = uiState,
            snackbarHostState = snackbarHostState,
            customerRepository = customerRepository,
            onCustomerSearchChanged = viewModel::onCustomerSearchChanged,
            onSelectCustomer = viewModel::selectCustomer,
            onClearCustomer = viewModel::clearSelectedCustomer,
            onUseCustomerName = viewModel::useQuickCustomerName,
            onSelectPayment = viewModel::selectPaymentMethod,
            onAmountPaidChanged = viewModel::onAmountPaidChanged,
            onToggleSplitPayment = viewModel::toggleSplitPayment,
            onSplitDpModeChanged = viewModel::setSplitDpMode,
            onAddSplitLine = viewModel::addSplitPaymentLine,
            onRemoveSplitLine = viewModel::removeSplitPaymentLine,
            onSplitLineMethodChanged = viewModel::updateSplitPaymentLineMethod,
            onSplitLineAmountChanged = viewModel::updateSplitPaymentLineAmount,
            onSplitLineReferenceChanged = viewModel::updateSplitPaymentLineReference,
            onTransactionDiscountChanged = viewModel::setTransactionDiscount,
            onCheckout = {
                val preview = uiState.checkoutPreview
                if (uiState.hasAmbiguousCheckout) {
                    viewModel.prepareCheckout(uiState.selectedPaymentMethod, uiState.finalTotal)
                } else if (preview?.approvalRequired == true) {
                    val approvalId = uiState.approvedManagerApprovalId
                    if (approvalId != null) {
                        viewModel.continueCheckoutWithApproval(approvalId, preview.checkoutAttemptId)
                    } else {
                        approvalAttemptId = preview.checkoutAttemptId
                    }
                } else {
                    viewModel.prepareCheckout(
                        paymentMethod = uiState.selectedPaymentMethod,
                        amountPaid = uiState.finalTotal,
                    )
                }
            },
            onBackToCart = onBackToCart,
            onOpenHoldCartDialog = viewModel::openHoldCartDialog,
            onToggleDelivery = viewModel::toggleDelivery,
            onDeliveryFeeChanged = viewModel::updateDeliveryFee,
            onDeliveryAddressChanged = viewModel::updateDeliveryAddress,
            onDeliveryCourierChanged = viewModel::updateDeliveryCourier,
            onDeliveryFleetChanged = viewModel::updateDeliveryFleet,
            onDeliveryRecipientPhoneChanged = viewModel::updateDeliveryRecipientPhone,
            onDeliveryVehiclePlateChanged = viewModel::updateDeliveryVehiclePlate,
            onDeliverySpecialInstructionsChanged = viewModel::updateDeliverySpecialInstructions,
            onLogout = onLogout,
            onOpenQrisDialog = viewModel::openQrisDialog,
            onOpenQuickAddCustomer = viewModel::openQuickAddCustomer,
            onDismissQuickAddCustomer = viewModel::dismissQuickAddCustomer,
            onQuickCreateCustomer = viewModel::quickCreateCustomer,
            onLockScreen = viewModel::lockScreen
        )

        TopFloatingCapsule(
            message = feedbackMessage ?: uiState.quickFeedbackMessage,
            isError = feedbackMessage != null,
            onDismiss = {
                feedbackMessage = null
                viewModel.clearQuickFeedback()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .zIndex(99f),
        )
    }

    if (uiState.isHoldCartDialogOpen) {
        HoldCartDialog(
            itemCount = uiState.cartItems.productKindCount(),
            defaultNote = uiState.selectedCustomer?.name?.let { "Pesanan $it" } ?: "",
            onDismiss = viewModel::dismissHoldCartDialog,
            onConfirm = viewModel::holdCurrentCart
        )
    }
    if (uiState.isScreenLocked) {
        QuickPinLockOverlay(
            cashierName = name,
            pinInput = uiState.lockPinInput,
            errorMessage = uiState.lockPinError,
            onPinChange = viewModel::updateLockPinInput,
            onUnlock = { viewModel.unlockScreen() },
            isLoading = uiState.isUnlockingScreen,
            isLockedOut = uiState.lockScreenRemainingSeconds > 0L,
        )
    }
    CheckoutQrisDialog(uiState, viewModel)
    uiState.priceChangeNotice?.let { notice ->
        PriceChangedDialog(
            notice = notice,
            onConfirm = viewModel::acknowledgePriceChange,
            onDismiss = viewModel::dismissPriceChange,
        )
    }
    approvalAttemptId?.let { attemptId ->
        ManagerApprovalDialog(
            context = ManagerApprovalContext(
                action = ManagerApprovalAction.DISCOUNT_OVERRIDE,
                resourceId = attemptId,
            ),
            repository = managerApprovalRepository,
            onDismiss = { approvalAttemptId = null },
            onApproved = { grant ->
                approvalAttemptId = null
                viewModel.continueCheckoutWithApproval(grant.approvalId, grant.resourceId)
            },
        )
    }
}

private fun UiText.message(): String {
    return when (this) {
        is UiText.DynamicString -> value
    }
}
