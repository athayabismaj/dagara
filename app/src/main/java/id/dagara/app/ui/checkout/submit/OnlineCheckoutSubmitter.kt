package id.dagara.app.ui.checkout.submit

import id.dagara.app.data.local.checkout.DUE_DATE_IN_PAST_MESSAGE
import id.dagara.app.data.local.checkout.dueDays
import id.dagara.app.data.local.checkout.isDueDateAllowed
import id.dagara.app.data.local.database.AtomicLocalWrite
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.receipt.AllocatedReceiptNumber
import id.dagara.app.data.local.receipt.ReceiptAllocationResult
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.model.CheckoutPaymentLine
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutReceipt
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.CheckoutV1Errors
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.checkout.CheckoutCartDraftCoordinator
import id.dagara.app.ui.checkout.CheckoutOutcome
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CheckoutUncertainOrders
import id.dagara.app.ui.checkout.CompletedSale
import id.dagara.app.ui.checkout.DiscountApproval
import id.dagara.app.ui.checkout.MAX_RECEIPT_CONFLICT_RETRIES
import id.dagara.app.ui.checkout.OnlineCheckoutItemsResult
import id.dagara.app.ui.checkout.OrderClosing
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.RECEIPT_CONFLICT
import id.dagara.app.ui.checkout.ReceiptLookup
import id.dagara.app.ui.checkout.UNCERTAIN_ORDER_MESSAGE
import id.dagara.app.ui.checkout.UncertainOrder
import id.dagara.app.ui.checkout.apiValue
import id.dagara.app.ui.checkout.buildOnlineCheckoutIdempotencyFingerprint
import id.dagara.app.ui.checkout.checkoutCustomerNote
import id.dagara.app.ui.checkout.checkoutOutcome
import id.dagara.app.ui.checkout.dueDate
import id.dagara.app.ui.checkout.findSavedReceipt
import id.dagara.app.ui.checkout.isPreDispatchOfflineFallback
import id.dagara.app.ui.checkout.isPreDispatchOfflineFallbackThrowable
import id.dagara.app.ui.checkout.itemsOfOrder
import id.dagara.app.ui.checkout.knownToServerMessage
import id.dagara.app.ui.checkout.parkedOrderUnsavedMessage
import id.dagara.app.ui.checkout.reissueReceiptAfterConflict
import id.dagara.app.ui.checkout.requiresFreshDiscountPreview
import id.dagara.app.ui.checkout.requiresRegisteredCustomer
import id.dagara.app.ui.checkout.resolveOnlineCheckoutItems
import id.dagara.app.ui.checkout.soldBaseQuantities
import id.dagara.app.ui.checkout.stillUncertainMessage
import id.dagara.app.ui.checkout.toCheckoutUiText
import id.dagara.app.ui.checkout.toCompletedSale
import id.dagara.app.ui.checkout.validateCheckoutPaymentInput
import id.dagara.app.ui.checkout.validateSplitCheckoutPayment
import id.dagara.app.ui.checkout.withOrderSold
import id.dagara.app.ui.checkout.withOrderUncertain
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.common.parseWholeRupiahInput
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Yang terjadi pada data lain setelah nota tersimpan atau pasti ditolak. */
internal interface CheckoutAftermath {
    /** Pesanan di keranjang keluar dari layar. */
    fun onActiveOrderClosed()

    fun onSold(order: UncertainOrder, sale: CompletedSale)

    fun onCreditRefused()
}

/**
 * Mengirim pesanan ke server dan memastikan hasilnya. Satu pesanan paling banyak menjadi satu nota: kiriman dibekukan sebelum
 * berangkat, dan setiap pengulangan memakai kunci dan nomor nota yang sama.
 */
internal class OnlineCheckoutSubmitter(
    private val uiState: MutableStateFlow<CheckoutUiState>,
    private val checkoutRepository: CheckoutRepository,
    private val cashReconciliationRepository: CashReconciliationRepository,
    private val uncertainOrders: CheckoutUncertainOrders,
    private val drafts: CheckoutCartDraftCoordinator?,
    private val orderClosing: OrderClosing,
    private val receipts: TerminalReceiptSequenceManager?,
    private val offline: OfflineCheckoutSubmitter,
    private val connection: CheckoutConnection,
    private val products: ProductLocalDataSource?,
    private val customers: CustomerLocalDataSource?,
    private val atomicLocalWrite: AtomicLocalWrite,
    private val clockMillis: () -> Long,
    private val businessToday: () -> LocalDate,
    private val cashierUserId: () -> String?,
    private val aftermath: CheckoutAftermath,
) {
    private var attempt: Attempt? = null

    /** Isi pesanan berubah: kiriman berikutnya adalah kiriman baru dengan kunci baru. */
    fun forgetAttempt() {
        attempt = null
    }

    /** [approval]: pratinjau yang disetujui pemilik yang dikirim, bukan pratinjau terakhir. */
    suspend fun submit(paymentMethod: PaymentMethod, fallbackAmount: BigDecimal, preview: CheckoutPreview, approval: DiscountApproval?) {
        val state = uiState.value
        if (state.checkoutPreview?.checkoutAttemptId != preview.checkoutAttemptId) {
            return fail("Keranjang berubah. Silakan lakukan checkout ulang.")
        }
        val customerId = state.selectedCustomer?.id
        val isSplit = state.isSplitPaymentEnabled
        val split = if (isSplit) {
            validateSplitCheckoutPayment(state.splitPaymentLines, state.finalTotal, state.isSplitDpMode, customerSelected = customerId != null)
        } else {
            null
        }
        split?.error?.let { return fail(it) }
        if (!isSplit && customerId == null && paymentMethod.requiresRegisteredCustomer()) {
            return fail("Transaksi hutang/DP wajib memakai pelanggan terdaftar.")
        }
        val amountPaid = split?.totalTendered ?: run {
            val checked = checkAmountPaid(paymentMethod, fallbackAmount)
            checked.error?.let { return fail(it) }
            checked.amountPaid ?: return fail(UserFacingErrorMapper.message())
        }
        val paymentLines = if (isSplit) {
            state.splitPaymentLines.mapNotNull { line ->
                val amount = parseWholeRupiahInput(line.amountInput) ?: return@mapNotNull null
                CheckoutPaymentLine(line.method.apiValue(), amount.toPlainString(), line.reference.trim().takeIf { it.isNotEmpty() })
            }
        } else {
            null
        }
        val items = when (val resolution = resolveOnlineCheckoutItems(state.cartItems)) {
            is OnlineCheckoutItemsResult.Success -> resolution.items
            is OnlineCheckoutItemsResult.Error -> {
                forgetAttempt()
                return fail(resolution.message)
            }
        }
        val dueDate = state.dueDate
        if (dueDate != null && !isDueDateAllowed(dueDate, issuedOn = businessToday())) return fail(DUE_DATE_IN_PAST_MESSAGE)
        val notes = checkoutCustomerNote(state, state.customerSearchQuery.trim())
        val fingerprint = "${state.activeOrderId}|${state.activeQuotationId.orEmpty()}|" + buildOnlineCheckoutIdempotencyFingerprint(
            items = state.cartItems,
            paymentMethod = paymentMethod,
            amountPaid = amountPaid,
            paymentLines = paymentLines,
            isSplitDpMode = state.isSplitDpMode,
            customerId = customerId,
            notes = notes,
            transactionDiscount = state.transactionDiscount,
            checkoutAttemptId = approval?.attemptId,
            managerApprovalId = approval?.approvalId,
            dueDate = dueDate,
        )
        val key = attempt?.takeIf { it.fingerprint == fingerprint }?.key
            ?: UUID.randomUUID().toString().also { attempt = Attempt(it, fingerprint) }
        val allocation = when (val allocated = receipts?.allocateForOnlineCheckout()) {
            null -> null
            is ReceiptAllocationResult.Success -> allocated.allocation
            is ReceiptAllocationResult.TerminalNotRegistered -> return fail(allocated.message)
            is ReceiptAllocationResult.TerminalInactive -> return fail(allocated.message)
            is ReceiptAllocationResult.Failed -> return fail(allocated.message)
        }
        val command = CheckoutSubmitCommand(
            idempotencyKey = key,
            items = items,
            paymentMethod = if (!isSplit) paymentMethod.apiValue() else if (state.isSplitDpMode) "dp" else "",
            amountPaid = amountPaid.toPlainString(),
            payments = paymentLines,
            customerId = customerId,
            notes = notes,
            dueDays = dueDate?.let { dueDays(it, issuedOn = allocation?.issuedOn() ?: businessToday()) },
            transactionDiscount = state.transactionDiscount,
            checkoutAttemptId = approval?.attemptId,
            managerApprovalId = approval?.approvalId,
            receiptNumber = allocation?.receiptNumber,
            receiptIssuedAt = allocation?.issuedAtIso,
            deviceId = allocation?.let { receipts?.getDeviceId() },
            clientGeneratedId = key.takeIf { allocation != null },
            expectedTotal = preview.serverTotal,
            quotationId = state.activeQuotationId?.takeIf(String::isNotBlank),
        )
        freezeAndSend(command, fingerprint)
    }

    /** Keranjang beridentitas disimpan dulu, supaya catatan ini selalu menemukan pesanannya setelah aplikasi dibuka lagi. */
    private suspend fun freezeAndSend(command: CheckoutSubmitCommand, fingerprint: String) {
        drafts?.flushNow { uiState.value }
        val orderId = uiState.value.activeOrderId
        if (!uncertainOrders.begin(orderId, command, fingerprint, uiState.value)) {
            command.receiptNumber?.let { receipts?.rollbackIfLatest(it) }
            return fail(UserFacingErrorMapper.message())
        }
        uncertainOrders[orderId]?.let { send(it, isRecheck = false) }
    }

    /**
     * Pastikan pesanan yang belum pasti, di keranjang maupun di daftar parkir: kiriman yang sama persis diulang dengan
     * kunci dan nomor nota yang sama, jadi server mengembalikan nota yang sudah ada atau menyimpannya sekali.
     */
    suspend fun recheck(order: UncertainOrder) = send(order, isRecheck = true)

    private suspend fun send(order: UncertainOrder, isRecheck: Boolean, receiptConflictAttempt: Int = 0) {
        if (isRecheck && offline.closeIfSold(order)) return
        when (val result = checkoutRepository.submitCheckout(order.command)) {
            is RepositoryResult.Success -> finish(order, result.data.transactionId, result.data)
            is RepositoryResult.Error -> {
                if (result.code.equals("RECEIPT_NUMBER_CONFLICT", ignoreCase = true)) {
                    return resendWithNewReceiptNumber(order, isRecheck, receiptConflictAttempt)
                }
                if (ServerUnavailabilityClassifier.isServerUnavailable(result)) connection.markServerUnreachable()
                if (!isRecheck && result.isPreDispatchOfflineFallback() && savedOffline(order)) return
                when (checkoutOutcome(result.code, isRecheck, result.httpStatus)) {
                    CheckoutOutcome.NOT_SAVED -> release(order, result)
                    CheckoutOutcome.CHECK_RECEIPT -> checkReceipt(order, result)
                    CheckoutOutcome.UNCERTAIN -> keepUncertain(order.orderId, isRecheck)
                }
            }
            is RepositoryResult.Exception -> {
                if (ServerUnavailabilityClassifier.isServerUnavailable(result)) connection.markServerUnreachable()
                if (!isRecheck && isPreDispatchOfflineFallbackThrowable(result.throwable)) {
                    connection.markServerUnreachable()
                    if (savedOffline(order)) return
                }
                keepUncertain(order.orderId, isRecheck)
            }
        }
    }

    /** Kiriman pertama yang belum pernah berangkat boleh disimpan sebagai penjualan offline dengan nota yang sama. */
    private suspend fun savedOffline(order: UncertainOrder): Boolean = offline.saveInstead(order.command).also { if (it) forgetAttempt() }

    private suspend fun checkReceipt(order: UncertainOrder, refusal: RepositoryResult.Error) {
        when (val found = cashReconciliationRepository.findSavedReceipt(order, refusal.code, clockMillis(), cashierUserId())) {
            is ReceiptLookup.Saved -> finish(order, found.transactionId)
            ReceiptLookup.NotSaved -> release(order, refusal)
            is ReceiptLookup.KnownToServer -> {
                finish(order, transactionId = null)
                uiState.update { it.copy(errorEvent = UiText.DynamicString(knownToServerMessage(found.receiptNumber))) }
            }
            is ReceiptLookup.Unknown -> keepUncertain(order.orderId, isRecheck = true, found.isTooEarly)
        }
    }

    private suspend fun finish(order: UncertainOrder, transactionId: String?, answer: CheckoutReceipt? = null) {
        val orderId = order.orderId
        val sale = order.toCompletedSale(transactionId, answer)
        val sold = soldBaseQuantities(uiState.value.itemsOfOrder(orderId))
        if (orderId == uiState.value.activeOrderId) aftermath.onActiveOrderClosed()
        val debtor = order.command.customerId?.takeIf { sale.remaining > 0 }
        val isWritten = orderClosing.closeOrFalse(orderId) { writeRest ->
            atomicLocalWrite.run {
                products?.decrementStockByServerId(sold, clockMillis())
                debtor?.let { customers?.addOutstanding(it, sale.remaining.toBigDecimal()) }
                writeRest(sale)
            }
        }
        // Server sudah menyimpannya. Bila HP gagal mencatat, catatan belum pastinya tetap ada dan aman diperiksa lagi.
        if (!isWritten) uiState.update { it.withOrderSold(orderId, sale) }
        aftermath.onSold(order, sale)
    }

    /** Pasti tidak tersimpan: pesanan kembali biasa dan boleh diubah, dihapus, atau dibayar lagi dengan kunci baru. */
    private suspend fun release(order: UncertainOrder, refusal: RepositoryResult.Error) {
        order.command.receiptNumber?.let { number -> runSuspendCatching { receipts?.rollbackIfLatest(number) } }
        uncertainOrders.settle(order.orderId)
        val reason = refusal.toCheckoutUiText()
        if (refusal.code == CheckoutV1Errors.CREDIT_LIMIT_EXCEEDED) aftermath.onCreditRefused()
        if (attempt?.key == order.command.idempotencyKey) forgetAttempt()
        uiState.update { state ->
            val released = state.copy(uncertainOrderIds = state.uncertainOrderIds - order.orderId)
            if (order.orderId != state.activeOrderId) return@update released.copy(errorEvent = parkedOrderUnsavedMessage(reason))
            val refreshRequired = requiresFreshDiscountPreview(refusal.code)
            released.copy(
                isLoading = false,
                isPreviewLoading = false,
                checkoutPreview = if (refreshRequired) null else state.checkoutPreview,
                discountApproval = if (refreshRequired) null else state.discountApproval,
                priceChangeNotice = CheckoutV1Errors.priceChange(refusal.code, refusal.details),
                errorEvent = reason,
            )
        }
    }

    private suspend fun keepUncertain(orderId: String, isRecheck: Boolean, isTooEarly: Boolean = false) {
        uncertainOrders.markUncertain(orderId)
        val message = if (isRecheck) stillUncertainMessage(isTooEarly) else UNCERTAIN_ORDER_MESSAGE
        uiState.update { it.withOrderUncertain(orderId, UiText.DynamicString(message)) }
    }

    private suspend fun resendWithNewReceiptNumber(order: UncertainOrder, isRecheck: Boolean, conflicts: Int) {
        val reissued = receipts?.takeIf { conflicts < MAX_RECEIPT_CONFLICT_RETRIES }?.let { manager ->
            reissueReceiptAfterConflict(
                command = order.command,
                recover = { manager.recoverAfterConflict(it) },
                allocate = { (manager.allocateForOnlineCheckout() as? ReceiptAllocationResult.Success)?.allocation },
            )
        }
        val updated = reissued?.let { uncertainOrders.replaceCommand(order.orderId, it) }
        if (updated != null) return send(updated, isRecheck, conflicts + 1)
        release(order.copy(command = order.command.copy(receiptNumber = null)), RECEIPT_CONFLICT)
    }

    private fun checkAmountPaid(paymentMethod: PaymentMethod, fallbackAmount: BigDecimal) = validateCheckoutPaymentInput(
        paymentMethod = paymentMethod,
        amountPaidInput = when (paymentMethod) {
            PaymentMethod.TRANSFER, PaymentMethod.QRIS -> fallbackAmount.toPlainString()
            PaymentMethod.HUTANG -> "0"
            PaymentMethod.TUNAI, PaymentMethod.DP -> uiState.value.amountPaidInput
        },
        total = uiState.value.finalTotal,
    )

    private fun fail(message: String) =
        uiState.update { it.copy(isLoading = false, isPreviewLoading = false, errorEvent = UiText.DynamicString(message)) }

    private data class Attempt(val key: String, val fingerprint: String)
}

/** Tanggal nota menurut zona usaha, yang ikut tertulis di waktu terbitnya. */
private fun AllocatedReceiptNumber.issuedOn(): LocalDate? = runCatching { OffsetDateTime.parse(issuedAtIso).toLocalDate() }.getOrNull()
