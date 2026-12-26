package id.dagara.app.ui.checkout

import id.dagara.app.data.local.checkout.LocalCheckoutCommand
import id.dagara.app.data.local.checkout.LocalCheckoutItemCommand
import id.dagara.app.data.local.checkout.LocalCheckoutCustomerLookup
import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.local.checkout.LocalCheckoutProductLookup
import id.dagara.app.data.local.checkout.LocalCheckoutPaymentLineCommand
import id.dagara.app.data.local.checkout.OfflineItemUnitResolution
import id.dagara.app.data.local.checkout.resolveOfflineCheckoutItemUnit
import id.dagara.app.data.repository.v1.CheckoutV1PaymentMapper
import id.dagara.app.ui.common.parseWholeRupiahInput
import java.math.BigDecimal

internal sealed interface LocalCheckoutCommandBuildResult {
    /** [warning]: peringatan non-blokir (mis. melewati limit kredit cache). */
    data class Success(val command: LocalCheckoutCommand, val warning: String? = null) : LocalCheckoutCommandBuildResult
    data class Failed(val reason: String) : LocalCheckoutCommandBuildResult
}

internal data class PreAllocatedLocalReceipt(
    val clientGeneratedId: String,
    val receiptNumber: String,
    val occurredAtMillis: Long?,
)

private data class LocalCheckoutProductLookupAndUnit(
    val product: LocalCheckoutProductLookup,
    val unit: OfflineItemUnitResolution.Success,
)

internal fun PaymentMethod.requiresRegisteredCustomer(): Boolean =
    this == PaymentMethod.HUTANG || this == PaymentMethod.DP

/** Menyusun [LocalCheckoutCommand] untuk checkout offline dari state keranjang. */
internal class CheckoutLocalCommandAssembler(
    private val lookupService: LocalCheckoutLookupService?,
) {
    suspend fun build(
        state: CheckoutUiState,
        preAllocated: PreAllocatedLocalReceipt? = null,
    ): LocalCheckoutCommandBuildResult {
        if (state.cartItems.isEmpty()) {
            return LocalCheckoutCommandBuildResult.Failed("Keranjang masih kosong.")
        }

        val lookupService = lookupService
            ?: return LocalCheckoutCommandBuildResult.Failed("Lookup data lokal belum tersedia.")

        val activeSession = state.activeCashSession
            ?: return LocalCheckoutCommandBuildResult.Failed("Sesi kasir aktif belum tersedia.")

        if (activeSession.cashierUserId.isBlank()) {
            return LocalCheckoutCommandBuildResult.Failed("Kasir sesi aktif belum valid.")
        }

        val cashSessionLocalId = activeSession.localId
            ?: lookupService.findCashSessionByServerId(activeSession.serverId)?.localId
            ?: return LocalCheckoutCommandBuildResult.Failed("Sesi kasir lokal belum tersedia.")

        val selectedCustomer = state.selectedCustomer
        if (state.isSplitPaymentEnabled) {
            val splitValidation = validateSplitCheckoutPayment(
                lines = state.splitPaymentLines,
                total = state.finalTotal,
                isDpMode = state.isSplitDpMode,
                customerSelected = selectedCustomer != null
            )
            splitValidation.error?.let { return LocalCheckoutCommandBuildResult.Failed(it) }
        }
        if (OfflineCheckoutPayloadPlanner.hasManualDiscount(state)) {
            return LocalCheckoutCommandBuildResult.Failed(OfflineCheckoutPayloadPlanner.MANUAL_DISCOUNT_OFFLINE_MESSAGE)
        }
        val needsCustomer = if (state.isSplitPaymentEnabled) state.isSplitDpMode else state.selectedPaymentMethod.requiresRegisteredCustomer()
        if (needsCustomer && selectedCustomer == null) {
            return LocalCheckoutCommandBuildResult.Failed("Hutang/DP wajib memakai pelanggan terdaftar.")
        }

        val customerLookup = selectedCustomer?.let { customer -> lookupService.findCustomer(customer.id) }
        if (selectedCustomer != null && customerLookup == null) {
            return LocalCheckoutCommandBuildResult.Failed("Data lokal pelanggan ${selectedCustomer.name} belum tersedia.")
        }
        val typedCustomerName = state.customerSearchQuery.trim()
        val resolvedUnits = mutableListOf<Pair<LocalCheckoutProductLookupAndUnit, CartItem>>()

        for (cartItem in state.cartItems) {
            if (cartItem.quantity.signum() <= 0) {
                return LocalCheckoutCommandBuildResult.Failed("Qty ${cartItem.productName} belum valid.")
            }

            val productLookup = lookupService.findProductByServerId(cartItem.productId)
                ?: return LocalCheckoutCommandBuildResult.Failed(
                    "Data lokal produk ${cartItem.productName} belum tersedia."
                )
            val unitResolution = resolveOfflineCheckoutItemUnit(
                productName = cartItem.productName,
                quantity = cartItem.quantity,
                isSecondaryUnit = cartItem.isSecondaryUnit,
                cartBaseUnitId = cartItem.baseUnitId,
                cartSecondaryUnitId = cartItem.secondaryUnitId,
                cartSecondaryUnitFactor = cartItem.secondaryUnitFactor,
                cachedBaseUnitId = productLookup.baseUnitServerId,
                cachedSecondaryUnitId = productLookup.secondaryUnitServerId,
                cachedSecondaryUnitFactor = productLookup.secondaryUnitFactor
            )
            if (unitResolution is OfflineItemUnitResolution.Error) {
                return LocalCheckoutCommandBuildResult.Failed(unitResolution.reason)
            }
            unitResolution as OfflineItemUnitResolution.Success
            // Stok lokal TIDAK memblokir penjualan offline: konflik stok diputuskan server (IN_REVIEW).
            resolvedUnits += LocalCheckoutProductLookupAndUnit(productLookup, unitResolution) to cartItem
        }

        val notes = checkoutCustomerNote(state, typedCustomerName)
        val plan = OfflineCheckoutPayloadPlanner.plan(
            state = state,
            unitIds = resolvedUnits.map { (resolved, _) -> resolved.unit.unitServerId },
            customerRef = customerLookup?.syncRef,
            notes = notes,
        )
        if (plan is OfflineCheckoutPlan.Rejected) return LocalCheckoutCommandBuildResult.Failed(plan.reason)
        plan as OfflineCheckoutPlan.Ready
        val pricing = plan.pricing
        val totals = plan.data.totals

        val items = resolvedUnits.mapIndexed { index, (resolved, cartItem) ->
            val calc = pricing.items[index]
            val unit = resolved.unit
            LocalCheckoutItemCommand(
                productLocalId = resolved.product.localId,
                productServerId = cartItem.productId,
                productNameSnapshot = cartItem.productName,
                skuSnapshot = cartItem.sku.takeIf(String::isNotBlank),
                unitNameSnapshot = cartItem.unitName.takeIf(String::isNotBlank),
                quantity = calc.quantity,
                baseQuantity = unit.baseQuantity,
                conversionFactor = unit.conversionFactor,
                priceAtTransaction = BigDecimal.valueOf(calc.unitPrice),
                cogsAtTransaction = resolved.product.cogsAtTransaction
                    .multiply(unit.conversionFactor)
                    .setScale(2, java.math.RoundingMode.HALF_UP),
                discount = BigDecimal.valueOf(calc.discountAmount),
                subtotal = BigDecimal.valueOf(calc.subtotal),
                note = cartItem.note,
                unitServerId = unit.unitServerId,
                baseQuantityExact = unit.baseQuantity,
                conversionFactorExact = unit.conversionFactor
            )
        }

        val total = BigDecimal.valueOf(totals.total)
        val paidAmount = BigDecimal.valueOf(totals.paidAmount)
        val remainingAmount = BigDecimal.valueOf(totals.remainingAmount)
        val localSplitLines = if (state.isSplitPaymentEnabled) {
            val nonCashPaid = plan.data.payments.filter { it.method != CheckoutV1PaymentMapper.CASH }.sumOf { it.amount }
            val remainingCashApplied = if (!state.isSplitDpMode) {
                total.subtract(BigDecimal.valueOf(nonCashPaid)).coerceAtLeast(BigDecimal.ZERO)
            } else null
            state.splitPaymentLines.mapNotNull { line ->
                val rawAmt = parseWholeRupiahInput(line.amountInput) ?: return@mapNotNull null
                val appliedAmt = if (line.method == PaymentMethod.TUNAI && remainingCashApplied != null) {
                    remainingCashApplied
                } else rawAmt
                LocalCheckoutPaymentLineCommand(
                    method = line.method.apiValue(),
                    amount = appliedAmt,
                    reference = line.reference.trim().takeIf { it.isNotEmpty() }
                )
            }
        } else null
        return LocalCheckoutCommandBuildResult.Success(
            LocalCheckoutCommand(
                cashierUserId = activeSession.cashierUserId,
                cashSessionLocalId = cashSessionLocalId,
                cashSessionServerId = activeSession.serverId,
                customerLocalId = customerLookup?.localId,
                customerServerId = customerLookup?.serverId,
                customerName = selectedCustomer?.name ?: typedCustomerName.takeIf(String::isNotBlank),
                paymentMethod = if (state.isSplitPaymentEnabled) {
                    if (state.isSplitDpMode) "dp" else "tunai"
                } else state.selectedPaymentMethod.apiValue(),
                payments = localSplitLines,
                subtotal = BigDecimal.valueOf(totals.grossSubtotal),
                discount = BigDecimal.valueOf(pricing.totalDiscount),
                taxEnabled = state.taxEnabled,
                taxMode = if (state.taxEnabled) state.taxMode else null,
                taxRate = if (state.taxEnabled) state.taxRate else BigDecimal.ZERO,
                taxLabel = if (state.taxEnabled) state.taxLabel else null,
                taxableBase = BigDecimal.valueOf(totals.taxableBase),
                taxAmount = BigDecimal.valueOf(totals.taxAmount),
                roundingAmount = BigDecimal.valueOf(totals.roundingAmount),
                total = total,
                paidAmount = paidAmount,
                remainingAmount = remainingAmount,
                items = items,
                occurredAt = preAllocated?.occurredAtMillis,
                note = notes,
                preAllocatedClientGeneratedId = preAllocated?.clientGeneratedId,
                preAllocatedReceiptNumber = preAllocated?.receiptNumber,
                v1 = plan.data,
            ),
            warning = creditLimitWarning(customerLookup, remainingAmount),
        )
    }

    /**
     * Limit kredit dari cache lokal hanya peringatan saat offline: penjualan tetap jalan dan server
     * memberi flag saat sync.
     */
    internal fun creditLimitWarning(customer: LocalCheckoutCustomerLookup?, newDebt: BigDecimal): String? {
        if (customer == null || newDebt.signum() <= 0 || customer.creditLimit.signum() <= 0) return null
        val projected = customer.outstandingAmount.add(newDebt)
        if (projected <= customer.creditLimit) return null
        return "Piutang pelanggan melewati limit kredit (data offline). Transaksi tetap disimpan dan akan ditandai saat sinkron."
    }

    internal fun resolveLocalCheckoutPaidAmount(state: CheckoutUiState): BigDecimal? {
        return when (state.selectedPaymentMethod) {
            PaymentMethod.HUTANG -> BigDecimal.ZERO
            PaymentMethod.DP -> parseWholeRupiahInput(state.amountPaidInput)
            else -> state.finalTotal
        }
    }
}

internal fun checkoutCustomerNote(state: CheckoutUiState, typedCustomerName: String): String? {
    val customerName = state.selectedCustomer?.name
        ?: typedCustomerName.takeIf(String::isNotBlank)

    val parts = mutableListOf<String>()
    customerName?.let { parts.add("Pelanggan: $it") }
    if (state.isDeliveryEnabled) {
        val deliveryInfo = buildString {
            append("[PENGIRIMAN] Ongkir: Rp ${state.deliveryFee.toPlainString()}")
            if (state.deliveryAddress.isNotBlank()) append(" | Alamat: ${state.deliveryAddress.asNotePart()}")
            if (state.deliveryFleet.isNotBlank()) append(" | Armada: ${state.deliveryFleet.asNotePart()}")
            if (state.deliveryCourier.isNotBlank()) append(" | Supir: ${state.deliveryCourier.asNotePart()}")
            if (state.deliveryRecipientPhone.isNotBlank()) append(" | Telp: ${state.deliveryRecipientPhone.asNotePart()}")
            if (state.deliveryVehiclePlate.isNotBlank()) append(" | Plat: ${state.deliveryVehiclePlate.asNotePart()}")
            if (state.deliverySpecialInstructions.isNotBlank()) append(" | Catatan: ${state.deliverySpecialInstructions.asNotePart()}")
        }
        parts.add(deliveryInfo)
    }
    return if (parts.isNotEmpty()) parts.joinToString(" • ") else null
}

/** `|` dan `•` memisahkan isian di catatan; bila ikut terketik, surat jalan terpotong di sana. */
private fun String.asNotePart(): String = trim().replace(NOTE_SEPARATOR, ", ")

private val NOTE_SEPARATOR = Regex("\\s*[|•]\\s*")
