package id.dagara.app.ui.checkout

import id.dagara.app.data.local.checkout.OfflineCheckoutV1Data
import id.dagara.app.data.model.CheckoutPaymentLine
import id.dagara.app.data.remote.v1.SyncCheckoutItemRequestDto
import id.dagara.app.data.remote.v1.SyncCheckoutTotalsDto
import id.dagara.app.data.remote.v1.SyncEntityRefDto
import id.dagara.app.data.repository.v1.CheckoutV1PaymentMapper
import id.dagara.app.data.repository.v1.V1PaymentPlan
import id.dagara.app.data.repository.v1.toV1Dto
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.data.sync.v1.SyncSettlementCalculator
import id.dagara.app.domain.pricing.CalculateResult
import id.dagara.app.domain.pricing.PaymentType
import id.dagara.app.ui.common.parseWholeRupiahInput

/** Hasil perencanaan body `/sync/checkouts` untuk checkout offline. */
internal sealed interface OfflineCheckoutPlan {
    data class Ready(val data: OfflineCheckoutV1Data, val pricing: CalculateResult) : OfflineCheckoutPlan
    data class Rejected(val reason: String) : OfflineCheckoutPlan
}

/**
 * Menyusun angka checkout offline PERSIS seperti yang akan dihitung ulang server saat sync:
 * mesin harga lokal ([CartPricing]) + rencana pembayaran v1 + pelunasan backend. Server tetap
 * hakim akhir (OFFLINE_PRICE_CONFLICT / IN_REVIEW); angka tidak pernah "disesuaikan" agar lolos.
 */
internal object OfflineCheckoutPayloadPlanner {
    const val QUOTATION_OFFLINE_MESSAGE =
        "Checkout dari RAB hanya bisa online agar harga RAB berlaku. Sambungkan internet atau lepas tautan RAB."

    const val MANUAL_DISCOUNT_OFFLINE_MESSAGE =
        "Diskon manual tidak tersedia saat offline. Hapus diskon manual atau tunggu koneksi kembali."
    private const val DEFAULT_DUE_DAYS = 30

    fun hasManualDiscount(state: CheckoutUiState): Boolean =
        state.transactionDiscount != null || state.cartItems.any { CartPricing.manualDiscountOf(it) != null }

    /**
     * @param unitIds id satuan server per baris keranjang (urutan sama dengan `state.cartItems`).
     * @param customerRef rujukan pelanggan (serverId, atau clientGeneratedId bila pelanggan offline).
     */
    fun plan(
        state: CheckoutUiState,
        unitIds: List<String?>,
        customerRef: SyncEntityRefDto?,
        notes: String?,
    ): OfflineCheckoutPlan {
        if (state.cartItems.isEmpty()) return OfflineCheckoutPlan.Rejected("Keranjang masih kosong.")
        if (hasManualDiscount(state)) return OfflineCheckoutPlan.Rejected(MANUAL_DISCOUNT_OFFLINE_MESSAGE)
        // RAB wajib online: harga snapshot & konversi CONVERTED hanya bisa diputuskan server.
        if (!state.activeQuotationId.isNullOrBlank()) return OfflineCheckoutPlan.Rejected(QUOTATION_OFFLINE_MESSAGE)
        require(unitIds.size == state.cartItems.size) { "unitIds harus sejajar dengan keranjang" }

        val paymentType = CartPricing.paymentTypeOf(state)
        val firstPass = price(state, paymentType, state.hasCashPaymentFor(paymentType))
            ?: return OfflineCheckoutPlan.Rejected("Harga lokal keranjang belum bisa dihitung.")
        var plan = paymentPlan(state, firstPass.total).getOrElse {
            return OfflineCheckoutPlan.Rejected(it.message ?: "Pembayaran tidak valid.")
        }
        // Pembulatan tunai bergantung pada ada/tidaknya baris CASH yang benar-benar dikirim.
        val pricing = if (plan.hasCashPayment == state.hasCashPaymentFor(paymentType)) {
            firstPass
        } else {
            val repriced = price(state, paymentType, plan.hasCashPayment)
                ?: return OfflineCheckoutPlan.Rejected("Harga lokal keranjang belum bisa dihitung.")
            plan = paymentPlan(state, repriced.total).getOrElse {
                return OfflineCheckoutPlan.Rejected(it.message ?: "Pembayaran tidak valid.")
            }
            repriced
        }
        val settlement = SyncSettlementCalculator.settle(plan.paymentType, plan.payments, pricing.total).getOrElse {
            return OfflineCheckoutPlan.Rejected(it.message ?: "Pembayaran tidak valid.")
        }

        val items = state.cartItems.mapIndexed { index, cartItem ->
            val calc = pricing.items[index]
            SyncCheckoutItemRequestDto(
                productId = cartItem.productId,
                productName = SyncPayloads.productName(cartItem.productName),
                unitId = unitIds[index],
                qty = calc.quantity.stripTrailingZeros(),
                discountSource = calc.discountSource.name,
                discount = null,
                grossAmount = calc.grossAmount,
                discountAmount = calc.discountAmount,
                subtotal = calc.subtotal,
                note = cartItem.note?.trim()?.takeIf(String::isNotEmpty),
            )
        }
        val data = OfflineCheckoutV1Data(
            items = items,
            transactionDiscount = state.transactionDiscount.toV1Dto(),
            paymentType = plan.paymentType,
            payments = plan.payments,
            totals = SyncCheckoutTotalsDto(
                grossSubtotal = pricing.grossSubtotal,
                itemDiscountTotal = pricing.itemDiscountTotal,
                transactionDiscountAmount = pricing.transactionDiscountAmount,
                taxableBase = pricing.taxableBase,
                taxAmount = pricing.taxAmount,
                roundingAmount = pricing.roundingAmount,
                total = pricing.total,
                paidAmount = settlement.paidAmount,
                changeAmount = settlement.changeAmount,
                remainingAmount = settlement.remainingAmount,
            ),
            customerRef = customerRef,
            dueDays = if (plan.paymentType == CheckoutV1PaymentMapper.PAID) {
                null
            } else {
                state.selectedCustomer?.paymentTermDays?.takeIf { it > 0 } ?: DEFAULT_DUE_DAYS
            },
            notes = notes,
        )
        return OfflineCheckoutPlan.Ready(data, pricing)
    }

    private fun price(state: CheckoutUiState, paymentType: PaymentType, hasCash: Boolean): CalculateResult? =
        CartPricing.price(
            items = state.cartItems,
            transactionDiscount = state.transactionDiscount,
            customerId = state.selectedCustomer?.id,
            isContractor = state.selectedCustomer?.isContractor == true,
            paymentType = paymentType,
            hasCashPayment = hasCash,
            settings = CartPricing.settingsOf(state),
        )?.result

    private fun paymentPlan(state: CheckoutUiState, total: Long): Result<V1PaymentPlan> {
        val split = state.isSplitPaymentEnabled
        val lines = if (split) {
            state.splitPaymentLines.mapNotNull { line ->
                val amount = parseWholeRupiahInput(line.amountInput) ?: return@mapNotNull null
                CheckoutPaymentLine(
                    method = line.method.apiValue(),
                    amount = amount.toPlainString(),
                    reference = line.reference.trim().takeIf(String::isNotEmpty),
                )
            }
        } else {
            null
        }
        val paymentMethod = if (split) {
            if (state.isSplitDpMode) "dp" else ""
        } else {
            state.selectedPaymentMethod.apiValue()
        }
        val amountPaid = when {
            split -> "0"
            state.selectedPaymentMethod == PaymentMethod.DP -> state.amountPaidInput
            state.selectedPaymentMethod == PaymentMethod.TUNAI ->
                // Uang diterima (kembalian dihitung seperti server); kosong = uang pas.
                parseWholeRupiahInput(state.amountPaidInput)?.takeIf { it.toLong() >= total }?.toPlainString()
                    ?: total.toString()
            else -> total.toString()
        }
        return CheckoutV1PaymentMapper.plan(
            paymentMethod = paymentMethod,
            amountPaid = amountPaid,
            payments = lines,
            expectedTotal = total,
        )
    }
}
