package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.validation.isWholeRupiah
import java.math.BigDecimal

/** Pemeriksaan bentuk diskon manual; besarnya potongan dihitung mesin harga dan server. */
internal fun validateCheckoutDiscount(
    baseAmount: BigDecimal,
    discount: CheckoutDiscount?,
): String? {
    discount ?: return null
    if (discount.value < BigDecimal.ZERO) return "Diskon tidak boleh negatif."
    return when (discount.type) {
        DiscountType.PERCENTAGE -> when {
            discount.value.stripTrailingZeros().scale() > MAX_PERCENT_DECIMALS -> "Diskon maksimal 2 angka desimal."
            discount.value > HUNDRED -> "Persentase diskon harus antara 0 dan 100."
            else -> null
        }
        DiscountType.FIXED_AMOUNT -> when {
            !discount.value.isWholeRupiah() -> "Diskon rupiah harus rupiah bulat."
            discount.value > baseAmount -> "Diskon tidak boleh melebihi nilai yang didiskon."
            else -> null
        }
    }
}

private const val MAX_PERCENT_DECIMALS = 2
private val HUNDRED = BigDecimal("100")
