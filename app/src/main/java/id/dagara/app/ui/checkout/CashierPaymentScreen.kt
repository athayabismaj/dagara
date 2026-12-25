package id.dagara.app.ui.checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.ui.checkout.components.PaymentApprovalWarningBanner
import id.dagara.app.ui.checkout.components.PaymentCashInputCard
import id.dagara.app.ui.checkout.components.PaymentCustomerSectionCard
import id.dagara.app.ui.checkout.components.PaymentDeliverySectionCard
import id.dagara.app.ui.checkout.components.PaymentHeroTopBar
import id.dagara.app.ui.checkout.components.PaymentMethodContextCard
import id.dagara.app.ui.checkout.components.PaymentMethodSectionCard
import id.dagara.app.ui.checkout.components.PaymentSplitBuilderCard
import id.dagara.app.ui.checkout.components.PaymentStickyBottomBar
import id.dagara.app.ui.checkout.components.PaymentTabletSummaryPane
import id.dagara.app.ui.checkout.components.PaymentTotalSummaryCard
import id.dagara.app.ui.checkout.components.PosMetrics
import id.dagara.app.ui.checkout.components.QuickAddCustomerSheet
import id.dagara.app.ui.checkout.components.hasPaymentBreakdown
import id.dagara.app.ui.dashboard.cashier.CashierDashboardShell
import id.dagara.app.ui.dashboard.cashier.CashierDestination
import id.dagara.app.ui.dashboard.owner.OwnerLightStatusBarIcons
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTabletLine

/**
 * Layar pembayaran kasir berstandar SaaS modern yang adaptif untuk ponsel (1 kolom + bar sticky)
 * dan tablet (2 kolom: formulir pembayaran di kiri + ringkasan pesanan dan tombol aksi di kanan).
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashierPaymentScreen(
    name: String,
    role: String,
    state: CheckoutUiState,
    snackbarHostState: SnackbarHostState,
    onCustomerSearchChanged: (String) -> Unit,
    onSelectCustomer: (Customer) -> Unit,
    onClearCustomer: () -> Unit,
    onUseCustomerName: () -> Unit,
    onSelectPayment: (PaymentMethod) -> Unit,
    onAmountPaidChanged: (String) -> Unit,
    onToggleSplitPayment: (Boolean) -> Unit = {},
    onSplitDpModeChanged: (Boolean) -> Unit = {},
    onAddSplitLine: (PaymentMethod) -> Unit = {},
    onRemoveSplitLine: (String) -> Unit = {},
    onSplitLineMethodChanged: (String, PaymentMethod) -> Unit = { _, _ -> },
    onSplitLineAmountChanged: (String, String) -> Unit = { _, _ -> },
    onSplitLineReferenceChanged: (String, String) -> Unit = { _, _ -> },
    onTransactionDiscountChanged: (CheckoutDiscount?) -> Unit,
    onCheckout: () -> Unit,
    onBackToCart: () -> Unit,
    customerRepository: CustomerRepository? = null,
    onToggleDelivery: (Boolean) -> Unit = {},
    onDeliveryFeeChanged: (String) -> Unit = {},
    onDeliveryAddressChanged: (String) -> Unit = {},
    onDeliveryCourierChanged: (String) -> Unit = {},
    onDeliveryFleetChanged: (String) -> Unit = {},
    onDeliveryRecipientPhoneChanged: (String) -> Unit = {},
    onDeliveryVehiclePlateChanged: (String) -> Unit = {},
    onDeliverySpecialInstructionsChanged: (String) -> Unit = {},
    onOpenHoldCartDialog: () -> Unit = {},
    onDashboardClick: () -> Unit = {},
    onPosClick: () -> Unit = {},
    onCashSessionClick: () -> Unit = {},
    onTransactionHistoryClick: () -> Unit = {},
    onStockCheckClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLogout: () -> Unit = {},
    onOpenQrisDialog: () -> Unit = {},
    onOpenQuickAddCustomer: () -> Unit = {},
    onDismissQuickAddCustomer: () -> Unit = {},
    onQuickCreateCustomer: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onLockScreen: (() -> Unit)? = null,
) {
    val totalItems = state.cartItems.sumOf { it.quantity }
    val splitValidation = if (state.isSplitPaymentEnabled) {
        validateSplitCheckoutPayment(
            lines = state.splitPaymentLines,
            total = state.finalTotal,
            isDpMode = state.isSplitDpMode,
            customerSelected = state.selectedCustomer != null
        )
    } else {
        null
    }
    val paymentIsValid = if (state.isSplitPaymentEnabled) {
        splitValidation?.error == null
    } else {
        validateCheckoutPaymentInput(
            paymentMethod = state.selectedPaymentMethod,
            amountPaidInput = state.amountPaidInput,
            total = state.finalTotal
        ).error == null
    }
    val isCustomerRequired = if (state.isSplitPaymentEnabled) {
        state.isSplitDpMode
    } else {
        state.selectedPaymentMethod in setOf(PaymentMethod.HUTANG, PaymentMethod.DP)
    }
    val creditCustomerIsValid = !isCustomerRequired || state.selectedCustomer != null
    val isSubmitEnabled = !state.isLoading &&
        !state.isPreviewLoading &&
        state.cartItems.isNotEmpty() &&
        (state.hasAmbiguousCheckout || (paymentIsValid && creditCustomerIsValid))

    val handleSubmitPayment: () -> Unit = {
        if (!state.hasAmbiguousCheckout && !state.isSplitPaymentEnabled && state.selectedPaymentMethod == PaymentMethod.QRIS) {
            onOpenQrisDialog()
        } else {
            onCheckout()
        }
    }

    var showCustomerPickerDialog by remember { mutableStateOf(false) }
    var showTransactionDiscountDialog by remember { mutableStateOf(false) }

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
            modifier = contentModifier,
            contentWindowInsets = WindowInsets(0.dp)
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OwnerHeroGreen)
                    .padding(contentPadding)
            ) {
                Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.HEADER)) {
                    PaymentHeroTopBar(
                        totalItems = totalItems,
                        transactionDiscountAmount = state.transactionDiscountAmount,
                        onBack = onBackToCart,
                        onOpenDiscount = { showTransactionDiscountDialog = true }
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val isTablet = maxWidth >= 768.dp

                    Surface(
                        shape = RoundedCornerShape(
                            topStart = PosMetrics.SheetRadius,
                            topEnd = if (isTablet) 0.dp else PosMetrics.SheetRadius
                        ),
                        color = OwnerPageBg,
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val methodInputsSection: @Composable () -> Unit = {
                            PaymentMethodSectionCard(
                                state = state,
                                onSelectMethod = onSelectPayment,
                                onToggleSplitPayment = onToggleSplitPayment
                            )

                            if (state.isSplitPaymentEnabled) {
                                PaymentSplitBuilderCard(
                                    state = state,
                                    splitValidation = splitValidation,
                                    onAddSplitLine = onAddSplitLine,
                                    onRemoveSplitLine = onRemoveSplitLine,
                                    onSplitLineMethodChanged = onSplitLineMethodChanged,
                                    onSplitLineAmountChanged = onSplitLineAmountChanged,
                                    onSplitLineReferenceChanged = onSplitLineReferenceChanged,
                                    onSplitDpModeChanged = onSplitDpModeChanged
                                )
                            } else if (state.selectedPaymentMethod == PaymentMethod.TUNAI) {
                                PaymentCashInputCard(
                                    state = state,
                                    onAmountPaidChanged = onAmountPaidChanged
                                )
                            } else {
                                PaymentMethodContextCard(
                                    state = state,
                                    onAmountPaidChanged = onAmountPaidChanged
                                )
                            }

                            PaymentCustomerSectionCard(
                                state = state,
                                isCustomerRequired = isCustomerRequired,
                                onOpenCustomerPicker = { showCustomerPickerDialog = true }
                            )

                            PaymentDeliverySectionCard(
                                state = state,
                                onToggleDelivery = onToggleDelivery,
                                onDeliveryFeeChanged = onDeliveryFeeChanged,
                                onDeliveryAddressChanged = onDeliveryAddressChanged,
                                onDeliveryCourierChanged = onDeliveryCourierChanged,
                                onDeliveryFleetChanged = onDeliveryFleetChanged,
                                onDeliveryRecipientPhoneChanged = onDeliveryRecipientPhoneChanged,
                                onDeliveryVehiclePlateChanged = onDeliveryVehiclePlateChanged,
                                onDeliverySpecialInstructionsChanged = onDeliverySpecialInstructionsChanged
                            )
                        }

                        if (isTablet) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Column(
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState())
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    methodInputsSection()
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(1.dp)
                                        .background(OwnerTabletLine)
                                )

                                PaymentTabletSummaryPane(
                                    state = state,
                                    isSubmitEnabled = isSubmitEnabled,
                                    onOpenHoldCartDialog = onOpenHoldCartDialog,
                                    onSubmitPayment = handleSubmitPayment,
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .syncButtonObstacle(SyncObstacleKind.CONTENT_END)
                                )
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .widthIn(max = 640.dp)
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        if (hasPaymentBreakdown(state) || state.totalDiscount > java.math.BigDecimal.ZERO) {
                                            PaymentTotalSummaryCard(state = state)
                                        }

                                        methodInputsSection()

                                        if (state.checkoutPreview?.approvalRequired == true) {
                                            PaymentApprovalWarningBanner()
                                        }
                                    }
                                }

                                Box(modifier = Modifier.syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR)) {
                                    PaymentStickyBottomBar(
                                        state = state,
                                        isSubmitEnabled = isSubmitEnabled,
                                        onSubmitPayment = handleSubmitPayment
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTransactionDiscountDialog) {
        val afterItemDiscount = state.subtotal.subtract(state.itemDiscountTotal)
        DiscountInputDialog(
            title = "Diskon Nota",
            baseAmount = afterItemDiscount,
            initialValue = state.transactionDiscount,
            onDismiss = { showTransactionDiscountDialog = false },
            onApply = { discount ->
                onTransactionDiscountChanged(discount)
                showTransactionDiscountDialog = false
            }
        )
    }

    if (showCustomerPickerDialog) {
        CustomerModalBottomSheet(
            customerRepository = customerRepository,
            initialCustomers = state.customers,
            currentSelectedCustomer = state.selectedCustomer,
            onCustomerSelected = { customer ->
                if (customer != null) {
                    onSelectCustomer(customer)
                } else {
                    onClearCustomer()
                }
                showCustomerPickerDialog = false
            },
            onAddNewCustomerClick = {
                showCustomerPickerDialog = false
                onOpenQuickAddCustomer()
            },
            onDismiss = { showCustomerPickerDialog = false }
        )
    }

    if (state.isQuickAddCustomerOpen) {
        QuickAddCustomerSheet(
            isSubmitting = state.isQuickCustomerSubmitting,
            onDismiss = onDismissQuickAddCustomer,
            onSubmit = onQuickCreateCustomer
        )
    }
}
