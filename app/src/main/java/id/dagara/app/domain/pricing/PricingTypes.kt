package id.dagara.app.domain.pricing

import java.math.BigDecimal

/**
 * Port Kotlin murni dari `dagara-be/internal/pricing` (types.go).
 *
 * Uang = rupiah bulat [Long]; kuantitas = [BigDecimal] scale ≤ 2. ID memakai string UUID
 * (dibandingkan case-insensitive). Hasil mesin ini hanya ESTIMASI tampilan keranjang;
 * kebenaran checkout online tetap hasil `/sales/checkout/preview` server.
 */
object PricingConstants {
    const val MAX_CHECKOUT_ITEMS = 100
    const val MAX_ITEM_NOTE_LEN = 300
    const val QTY_SCALE = 2
    const val DISCOUNT_SCALE = 2
    const val MAX_PERCENT_VALUE = 100L
    const val EFFECTIVE_PCT_SCALE = 4
    val MAX_QUANTITY: BigDecimal = BigDecimal("9999999999.99")
}

enum class DiscountType { PERCENTAGE, FIXED_AMOUNT }

enum class DiscountSource { NONE, CATALOG, MANUAL }

enum class PricingSource { CATALOG, QUOTATION }

enum class PriceTierBasis { RETAIL, CONTRACTOR }

enum class PaymentType { PAID, DOWN_PAYMENT, CREDIT }

enum class TaxMode { EXCLUDE, INCLUDE }

enum class CashRoundingRule { NEAREST, DOWN, UP }

/** Subset `TenantSettings` yang dipakai mesin harga. */
data class PricingSettings(
    val cashierDiscountLimitPct: BigDecimal = BigDecimal.ZERO,
    val taxEnabled: Boolean = false,
    val taxRate: BigDecimal = BigDecimal.ZERO,
    val taxMode: TaxMode = TaxMode.EXCLUDE,
    val taxLabel: String = "",
    val cashRoundingUnit: Long = 0L,
    val cashRoundingRule: CashRoundingRule = CashRoundingRule.NEAREST,
)

data class DiscountInput(
    /** Nilai mentah dari input (dinormalisasi trim + uppercase seperti backend). */
    val type: String,
    val value: BigDecimal,
) {
    constructor(type: DiscountType, value: BigDecimal) : this(type.name, value)
}

data class QuotationLineOverride(
    val baseUnitPrice: Long,
    val discountSource: DiscountSource,
    val discountType: DiscountType?,
    val discountValue: BigDecimal,
)

data class ItemInput(
    val productId: String,
    val unitId: String? = null,
    val quantity: BigDecimal,
    val discount: DiscountInput? = null,
    val note: String = "",
    val quotationOverride: QuotationLineOverride? = null,
)

data class ProductPriceTier(
    val minQty: BigDecimal,
    val unitPrice: Long,
)

data class ProductSnapshot(
    val id: String,
    val name: String,
    val baseUnitId: String,
    val baseUnitSymbol: String,
    val secondaryUnitId: String? = null,
    val secondaryUnitSymbol: String = "",
    val secondaryUnitFactor: BigDecimal? = null,
    val priceRetail: Long,
    val priceContractor: Long = 0L,
    val catalogDiscountType: DiscountType? = null,
    val catalogDiscountValue: BigDecimal? = null,
    val priceTiers: List<ProductPriceTier> = emptyList(),
)

data class CalculateInput(
    val customerId: String? = null,
    val isContractor: Boolean = false,
    val canOverrideDiscount: Boolean = false,
    val paymentType: PaymentType,
    val hasCashPayment: Boolean = false,
    val settings: PricingSettings,
    /** Kunci = id produk (case-insensitive). */
    val products: Map<String, ProductSnapshot>,
    val items: List<ItemInput>,
    val transactionDiscount: DiscountInput? = null,
)

data class CalculatedItem(
    val productId: String,
    val productName: String,
    val unitId: String,
    val unitSymbol: String,
    val unitFactor: BigDecimal,
    val quantity: BigDecimal,
    val baseQuantity: BigDecimal,
    val baseUnitPrice: Long,
    val unitPrice: Long,
    val grossAmount: Long,
    val discountSource: DiscountSource,
    val discountType: DiscountType?,
    val discountValue: BigDecimal,
    val discountAmount: Long,
    val subtotal: Long,
    val pricingSource: PricingSource,
    val note: String,
    val manualDiscountAmt: Long,
    val catalogDiscountAmt: Long,
)

data class CalculateResult(
    val pricingSource: PricingSource,
    val priceTierBasis: PriceTierBasis,
    val items: List<CalculatedItem>,
    val grossSubtotal: Long,
    val itemDiscountTotal: Long,
    val manualItemDiscountTotal: Long,
    val catalogItemDiscountTotal: Long,
    val transactionDiscountType: DiscountType?,
    val transactionDiscountValue: BigDecimal,
    val transactionDiscountAmount: Long,
    val totalDiscount: Long,
    val manualDiscountTotal: Long,
    val effectiveDiscountPct: BigDecimal,
    val cashierLimitPct: BigDecimal,
    val approvalRequired: Boolean,
    val taxEnabled: Boolean,
    val taxMode: TaxMode?,
    val taxRate: BigDecimal,
    val taxLabel: String,
    val taxableBase: Long,
    val taxAmount: Long,
    val roundingAmount: Long,
    val totalBeforeRounding: Long,
    val total: Long,
    val discountFingerprint: String,
)

/** Kode error stabil, sama dengan `apperror` backend. */
object PricingErrorCodes {
    const val VALIDATION_ERROR = "VALIDATION_ERROR"
    const val PRODUCT_NOT_FOUND = "PRODUCT_NOT_FOUND"
}

class PricingException(val code: String, message: String) : RuntimeException(message)
