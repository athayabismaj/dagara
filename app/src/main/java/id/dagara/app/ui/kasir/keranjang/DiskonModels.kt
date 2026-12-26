package id.dagara.app.ui.kasir.keranjang

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.DiscountChange
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.discountBase
import id.dagara.app.ui.checkout.manualDiscountAmount
import id.dagara.app.ui.checkout.needsApproval
import id.dagara.app.ui.checkout.remainingDiscountWithoutApproval
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.checkout.typeQuantity
import id.dagara.app.ui.checkout.validateCheckoutDiscount
import id.dagara.app.ui.checkout.withDiscountChange
import id.dagara.app.ui.common.toRupiahText
import java.math.BigDecimal

/** Isian diskon yang belum disimpan. Persen boleh berkoma; rupiah hanya angka bulat. */
@Immutable
internal data class DiskonInput(val isPercent: Boolean = true, val text: String = "") {
    fun typed(value: String): DiskonInput = copy(
        text = if (isPercent) {
            typeQuantity(text, value.removeSuffix("%"), BigDecimal.ONE, "").text
        } else {
            // Koma dibiarkan terlihat dan ditolak; membuangnya akan mengubah 1500,50 menjadi 150050.
            value.filter { it.isDigit() || it == ',' }.trimStart('0').take(MAX_RUPIAH_DIGITS)
        },
    )

    val hasRupiahComma: Boolean get() = !isPercent && ',' in text

    /** Kosong atau 0 berarti tanpa diskon. */
    fun toDiscount(): CheckoutDiscount? {
        val value = text.replace(',', '.').removeSuffix(".").toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: return null
        return CheckoutDiscount(if (isPercent) DiscountType.PERCENTAGE else DiscountType.FIXED_AMOUNT, value)
    }

    companion object {
        fun of(discount: CheckoutDiscount?): DiskonInput = when (discount?.type) {
            null -> DiskonInput()
            DiscountType.PERCENTAGE -> DiskonInput(isPercent = true, text = discount.value.toQuantityText())
            DiscountType.FIXED_AMOUNT -> DiskonInput(isPercent = false, text = discount.value.toBigInteger().toString())
        }

        private const val MAX_RUPIAH_DIGITS = 12
    }
}

/** Hasil isian itu bila dipasang sekarang. */
@Immutable
internal data class DiskonPreview(
    val base: String,
    val result: String,
    /** Sebab isian ini tidak bisa dipasang; ditulis di tombolnya. */
    val problem: String?,
    val needsApproval: Boolean,
    /** "Sisa diskon tanpa persetujuan: Rp 12.500". */
    val limit: String,
)

internal fun CheckoutUiState.previewDiscount(target: DiscountTarget, input: DiskonInput, nowMillis: Long): DiskonPreview {
    val discount = input.toDiscount()
    val base = discountBase(target)
    val problem = when {
        input.hasRupiahComma -> "Rupiah ditulis tanpa koma"
        validateCheckoutDiscount(base.toBigDecimal(), discount) != null -> "Diskon terlalu besar"
        else -> null
    }
    val changed = if (problem != null) this else withDiscountChange(DiscountChange(target, discount))
    val cut = if (problem != null) 0L else changed.manualDiscountAmount(target)
    return DiskonPreview(
        base = base.toRupiahText(),
        result = (base - cut).toRupiahText(),
        problem = problem,
        needsApproval = discount != null && problem == null && changed.needsApproval(nowMillis),
        limit = if (cashierDiscountLimitPct.signum() > 0) {
            "Diskon di atas ${cashierDiscountLimitPct.toQuantityText()}% dari seluruh nota perlu disetujui pemilik. " +
                "Sisa diskon tanpa persetujuan: ${remainingDiscountWithoutApproval(target).toRupiahText()}."
        } else {
            "Setiap diskon perlu disetujui pemilik."
        },
    )
}
