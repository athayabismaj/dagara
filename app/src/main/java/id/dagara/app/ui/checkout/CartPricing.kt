package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType as CheckoutDiscountType
import id.dagara.app.domain.pricing.CalculateInput
import id.dagara.app.domain.pricing.CalculateResult
import id.dagara.app.domain.pricing.CashRoundingRule
import id.dagara.app.domain.pricing.DiscountInput
import id.dagara.app.domain.pricing.DiscountType
import id.dagara.app.domain.pricing.ItemInput
import id.dagara.app.domain.pricing.PaymentType
import id.dagara.app.domain.pricing.PricingEngine
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.domain.pricing.PricingSource
import id.dagara.app.domain.pricing.ProductPriceTier
import id.dagara.app.domain.pricing.ProductSnapshot
import id.dagara.app.domain.pricing.TaxMode
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/**
 * Harga keranjang dihitung PERSIS oleh [PricingEngine] (port Kotlin mesin harga backend):
 * tier dari total qty dasar per produk, harga kontraktor, diskon katalog PERCENTAGE/FIXED_AMOUNT,
 * diskon manual, pajak, dan pembulatan tunai. Checkout online tetap memakai preview server
 * sebagai kebenaran; hasil ini juga menjadi nilai yang dikirim saat sync offline.
 */
internal data class CartPricingOutcome(
    val items: List<CartItem>,
    val result: CalculateResult,
)

internal object CartPricing {

    fun settingsOf(state: CheckoutUiState): PricingSettings = PricingSettings(
        cashierDiscountLimitPct = state.cashierDiscountLimitPct,
        taxEnabled = state.taxEnabled,
        taxRate = state.taxRate,
        taxMode = if (state.taxMode.equals("INCLUDE", ignoreCase = true)) TaxMode.INCLUDE else TaxMode.EXCLUDE,
        taxLabel = state.taxLabel,
        cashRoundingUnit = state.cashRoundingUnit.toLong().coerceAtLeast(0L),
        cashRoundingRule = when (state.cashRoundingRule.uppercase(Locale.ROOT)) {
            "DOWN" -> CashRoundingRule.DOWN
            "UP" -> CashRoundingRule.UP
            else -> CashRoundingRule.NEAREST
        },
    )

    fun paymentTypeOf(state: CheckoutUiState): PaymentType = when {
        state.isSplitPaymentEnabled && state.isSplitDpMode -> PaymentType.DOWN_PAYMENT
        state.isSplitPaymentEnabled -> PaymentType.PAID
        state.selectedPaymentMethod == PaymentMethod.HUTANG -> PaymentType.CREDIT
        state.selectedPaymentMethod == PaymentMethod.DP -> PaymentType.DOWN_PAYMENT
        else -> PaymentType.PAID
    }

    /** Tanpa hasil (null) hanya bila keranjang kosong atau input ditolak mesin (mis. > 100 baris). */
    fun price(
        items: List<CartItem>,
        transactionDiscount: CheckoutDiscount?,
        customerId: String?,
        isContractor: Boolean,
        paymentType: PaymentType,
        hasCashPayment: Boolean,
        settings: PricingSettings,
    ): CartPricingOutcome? {
        if (items.isEmpty()) return null
        val input = CalculateInput(
            customerId = customerId,
            isContractor = isContractor,
            canOverrideDiscount = false,
            paymentType = paymentType,
            hasCashPayment = hasCashPayment,
            settings = settings,
            products = items.groupBy { it.productId }.mapValues { (_, lines) -> lines.first().toSnapshot() },
            items = items.map { it.toItemInput() },
            transactionDiscount = transactionDiscount?.toEngine(),
        )
        val result = runCatching { PricingEngine.calculate(input) }.getOrNull() ?: return null
        val baseQtyByProduct = result.items.groupBy { it.productId }.mapValues { (_, lines) ->
            lines.fold(BigDecimal.ZERO) { acc, line -> acc.add(line.baseQuantity) }
        }
        val priced = items.mapIndexed { index, item ->
            val calc = result.items[index]
            item.applyCalculated(calc, isContractor, baseQtyByProduct[calc.productId] ?: BigDecimal.ZERO)
        }
        return CartPricingOutcome(priced, result)
    }

    /** Diskon manual baris (yang dikirim ke server). Diskon katalog dihitung mesin, bukan diminta. */
    fun manualDiscountOf(item: CartItem): CheckoutDiscount? = item.discountRequest.takeUnless { item.isMasterDiscountApplied }

    fun baseUnitIdOf(item: CartItem): String = item.baseUnitId?.takeIf(String::isNotBlank) ?: "base:${item.productId}"

    fun secondaryUnitIdOf(item: CartItem): String =
        item.secondaryUnitId?.takeIf(String::isNotBlank) ?: "secondary:${item.productId}"

    private fun CartItem.toSnapshot(): ProductSnapshot {
        val catalog = catalogDiscount()
        return ProductSnapshot(
            id = productId,
            name = productName,
            baseUnitId = baseUnitIdOf(this),
            baseUnitSymbol = baseUnitName,
            secondaryUnitId = if (hasSecondaryUnit) secondaryUnitIdOf(this) else null,
            secondaryUnitSymbol = secondaryUnitName.orEmpty(),
            secondaryUnitFactor = secondaryUnitFactor?.takeIf { hasSecondaryUnit },
            priceRetail = retailBaseUnitPrice.rupiah(),
            priceContractor = contractorBaseUnitPrice.rupiah(),
            catalogDiscountType = catalog?.first,
            catalogDiscountValue = catalog?.second,
            priceTiers = priceTiers.map { ProductPriceTier(minQty = it.minQty, unitPrice = it.unitPrice.rupiah()) },
        )
    }

    private fun CartItem.catalogDiscount(): Pair<DiscountType, BigDecimal>? {
        val value = catalogDiscountValue
        val type = when (catalogDiscountType?.trim()?.uppercase(Locale.ROOT)) {
            "PERCENTAGE" -> DiscountType.PERCENTAGE
            "FIXED_AMOUNT", "FIXED" -> DiscountType.FIXED_AMOUNT
            else -> null
        }
        if (type != null && value != null && value.signum() > 0) return type to value
        // Draft lama: hanya potongan per satuan dasar.
        if (catalogDiscountType == null && masterUnitDiscount.signum() > 0) return DiscountType.FIXED_AMOUNT to masterUnitDiscount
        return null
    }

    private fun CartItem.toItemInput(): ItemInput = ItemInput(
        productId = productId,
        unitId = if (isSecondaryUnit && hasSecondaryUnit) secondaryUnitIdOf(this) else baseUnitIdOf(this),
        quantity = quantity.toBigDecimal(),
        discount = manualDiscountOf(this)?.toEngine(),
        note = note.orEmpty(),
        quotationOverride = quotationOverride(),
    )

    private fun CartItem.applyCalculated(
        calc: id.dagara.app.domain.pricing.CalculatedItem,
        isContractor: Boolean,
        totalBaseQty: BigDecimal,
    ): CartItem {
        val quoted = calc.pricingSource == PricingSource.QUOTATION
        val contractorApplied = !quoted && isContractor && contractorBaseUnitPrice.rupiah() > 0
        val tierMinQty = if (contractorApplied || quoted) null else priceTiers.filter { it.minQty <= totalBaseQty }.maxByOrNull { it.minQty }?.minQty
        // Diskon katalog dan diskon di RAB diterapkan otomatis; tidak dikirim sebagai permintaan diskon kasir.
        val catalogApplied = manualDiscountOf(this) == null && calc.discountAmount > 0
        return copy(
            baseUnitPrice = BigDecimal.valueOf(calc.baseUnitPrice),
            unitPrice = BigDecimal.valueOf(calc.unitPrice),
            appliedPriceTierMinQty = tierMinQty,
            isContractorPriceApplied = contractorApplied,
            discountRequest = when {
                catalogApplied -> CheckoutDiscount(CheckoutDiscountType.FIXED_AMOUNT, BigDecimal.valueOf(calc.discountAmount))
                isMasterDiscountApplied -> null
                else -> discountRequest
            },
            isMasterDiscountApplied = catalogApplied,
        )
    }

    private fun CheckoutDiscount.toEngine(): DiscountInput = DiscountInput(type.name, value)

    private fun BigDecimal.rupiah(): Long = setScale(0, RoundingMode.HALF_UP).toLong()
}
