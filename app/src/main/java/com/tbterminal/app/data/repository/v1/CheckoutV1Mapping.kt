package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.model.CheckoutDiscount
import com.tbterminal.app.data.model.CheckoutPaymentLine
import com.tbterminal.app.data.model.CheckoutPreview
import com.tbterminal.app.data.model.CheckoutPreviewItem
import com.tbterminal.app.data.model.DiscountType
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.remote.v1.CheckoutDiscountDto
import com.tbterminal.app.data.remote.v1.CheckoutPaymentRequestDto
import com.tbterminal.app.data.remote.v1.CheckoutPreviewDto
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** Rencana pembayaran `/api/v1/sales/checkout` (dagara-be checkout_validate.go). */
data class V1PaymentPlan(
    val paymentType: String,
    val payments: List<CheckoutPaymentRequestDto>,
) {
    val hasCashPayment: Boolean get() = payments.any { it.method == CheckoutV1PaymentMapper.CASH }
}

object CheckoutV1PaymentMapper {
    const val PAID = "PAID"
    const val DOWN_PAYMENT = "DOWN_PAYMENT"
    const val CREDIT = "CREDIT"
    const val CASH = "CASH"
    const val TRANSFER = "TRANSFER"
    const val QRIS = "QRIS"

    /** Nilai `paymentMethod` lama aplikasi ("tunai", "hutang", "dp", "" untuk split lunas) → paymentType v1. */
    fun paymentType(paymentMethod: String): String = when (paymentMethod.trim().lowercase(Locale.ROOT)) {
        "hutang", "credit", "kredit" -> CREDIT
        "dp", "down_payment" -> DOWN_PAYMENT
        else -> PAID
    }

    fun method(raw: String): String? = when (raw.trim().lowercase(Locale.ROOT)) {
        "tunai", "cash" -> CASH
        "transfer" -> TRANSFER
        "qris" -> QRIS
        else -> null
    }

    /** Petunjuk untuk preview: paymentType + apakah ada pembayaran tunai (memengaruhi pembulatan). */
    fun previewHints(paymentMethod: String, splitMethods: List<String>?): Pair<String, Boolean> {
        val type = paymentType(paymentMethod)
        val hasCash = when {
            type == CREDIT -> false
            !splitMethods.isNullOrEmpty() -> splitMethods.any { method(it) == CASH }
            type == DOWN_PAYMENT -> true
            else -> method(paymentMethod) == CASH
        }
        return type to hasCash
    }

    /**
     * - CREDIT: tanpa `payments`.
     * - DOWN_PAYMENT: baris split, atau satu baris tunai senilai uang muka.
     * - PAID split: baris apa adanya (server memvalidasi jumlahnya).
     * - PAID satu metode: tunai = uang diterima (kembalian dihitung server); non-tunai = total server persis.
     */
    fun plan(
        paymentMethod: String,
        amountPaid: String,
        payments: List<CheckoutPaymentLine>?,
        expectedTotal: Long?,
    ): Result<V1PaymentPlan> = runCatching {
        val type = paymentType(paymentMethod)
        if (type == CREDIT) return@runCatching V1PaymentPlan(CREDIT, emptyList())
        val lines = if (!payments.isNullOrEmpty()) {
            payments.map { line ->
                CheckoutPaymentRequestDto(
                    method = method(line.method) ?: throw IllegalArgumentException("Metode pembayaran ${line.method} tidak didukung."),
                    amount = wholeRupiah(line.amount),
                    reference = line.reference?.trim()?.takeIf(String::isNotEmpty),
                )
            }
        } else {
            val singleMethod = if (type == DOWN_PAYMENT) CASH else method(paymentMethod)
                ?: throw IllegalArgumentException("Metode pembayaran $paymentMethod tidak didukung.")
            val amount = if (singleMethod == CASH || expectedTotal == null) wholeRupiah(amountPaid) else expectedTotal
            listOf(CheckoutPaymentRequestDto(method = singleMethod, amount = amount))
        }
        V1PaymentPlan(type, lines.filter { it.amount > 0 })
    }

    internal fun wholeRupiah(raw: String): Long {
        val value = raw.trim().ifEmpty { "0" }.toBigDecimal()
        return runCatching { value.setScale(0, RoundingMode.UNNECESSARY).longValueExact() }
            .getOrElse { throw IllegalArgumentException("Nominal pembayaran harus rupiah bulat.") }
    }
}

fun CheckoutDiscount?.toV1Dto(): CheckoutDiscountDto? = this?.let {
    CheckoutDiscountDto(type = it.type.name, value = it.value.stripTrailingZeros())
}

internal fun CheckoutPreviewDto.toCheckoutPreview(): CheckoutPreview {
    val netGoods = grossSubtotal - totalDiscount
    return CheckoutPreview(
        checkoutAttemptId = checkoutAttemptId.orEmpty(),
        discountFingerprint = discountFingerprint,
        items = items.map { item ->
            CheckoutPreviewItem(
                productId = item.productId,
                quantity = item.quantity,
                unitPrice = BigDecimal.valueOf(item.unitPrice),
                grossLineTotal = BigDecimal.valueOf(item.grossAmount),
                discountType = item.discountType?.let { raw -> DiscountType.entries.firstOrNull { it.name == raw } },
                discountValue = item.discountValue,
                discountAmount = BigDecimal.valueOf(item.discountAmount),
                netLineTotal = BigDecimal.valueOf(item.subtotal),
            )
        },
        grossSubtotal = BigDecimal.valueOf(grossSubtotal),
        itemDiscountTotal = BigDecimal.valueOf(itemDiscountTotal),
        transactionDiscountAmount = BigDecimal.valueOf(transactionDiscountAmount),
        totalDiscountAmount = BigDecimal.valueOf(totalDiscount),
        effectiveDiscountPercent = effectiveDiscountPct,
        netTotal = BigDecimal.valueOf(netGoods),
        cashierDiscountLimitPercent = cashierLimitPct,
        approvalRequired = approvalRequired,
        expiresAt = expiresAt.orEmpty(),
        taxEnabled = taxEnabled,
        taxMode = taxMode,
        taxRate = taxRate,
        taxLabel = taxLabel,
        taxableBase = BigDecimal.valueOf(taxableBase),
        taxAmount = BigDecimal.valueOf(taxAmount),
        totalWithTax = BigDecimal.valueOf(totalBeforeRounding),
        estimatedCashRoundingAmount = BigDecimal.valueOf(roundingAmount),
        estimatedTotalWithCashRounding = BigDecimal.valueOf(total),
        serverTotal = total,
    )
}

/** Notifikasi PRICE_CHANGED (details.expectedTotal / details.actualTotal). */
data class PriceChangeNotice(val expectedTotal: Long?, val actualTotal: Long?)

/** Pesan error checkout berdasarkan `error.code` + `details` — tidak pernah dari teks pesan server. */
object CheckoutV1Errors {
    const val PRICE_CHANGED = "PRICE_CHANGED"
    const val STOCK_INSUFFICIENT = "STOCK_INSUFFICIENT"
    const val CREDIT_LIMIT_EXCEEDED = "CREDIT_LIMIT_EXCEEDED"
    const val SESSION_NOT_OPEN = "SESSION_NOT_OPEN"
    const val RECEIPT_NUMBER_CONFLICT = "RECEIPT_NUMBER_CONFLICT"
    const val DISCOUNT_APPROVAL_REQUIRED = "DISCOUNT_APPROVAL_REQUIRED"

    val FRESH_PREVIEW_CODES = setOf(
        PRICE_CHANGED,
        "DISCOUNT_ATTEMPT_NOT_FOUND",
        "DISCOUNT_ATTEMPT_MISMATCH",
        "DISCOUNT_ATTEMPT_EXPIRED",
        "DISCOUNT_ATTEMPT_ALREADY_USED",
        "MANAGER_APPROVAL_RESOURCE_MISMATCH",
        "MANAGER_APPROVAL_RESOURCE_TYPE_MISMATCH",
    )

    fun priceChange(code: String, details: JsonObject?): PriceChangeNotice? {
        if (code != PRICE_CHANGED) return null
        return PriceChangeNotice(details.long("expectedTotal"), details.long("actualTotal"))
    }

    fun message(
        code: String,
        details: JsonObject?,
        fallback: String,
        productName: (String) -> String? = { null },
    ): String = when (code) {
        PRICE_CHANGED -> {
            val notice = priceChange(code, details)
            if (notice?.actualTotal != null) {
                "Harga berubah di server. Total baru ${rupiah(notice.actualTotal)}" +
                    (notice.expectedTotal?.let { " (sebelumnya ${rupiah(it)})" } ?: "") + "."
            } else {
                "Harga berubah di server. Periksa total baru sebelum melanjutkan."
            }
        }
        STOCK_INSUFFICIENT -> stockMessage(details, productName)
        CREDIT_LIMIT_EXCEEDED -> {
            val limit = details.long("creditLimit")
            val outstanding = details.long("outstanding")
            val newReceivable = details.long("newReceivable")
            if (limit != null && outstanding != null && newReceivable != null) {
                "Batas kredit pelanggan terlampaui: limit ${rupiah(limit)}, piutang berjalan ${rupiah(outstanding)}, " +
                    "piutang baru ${rupiah(newReceivable)}."
            } else {
                "Batas kredit pelanggan terlampaui."
            }
        }
        SESSION_NOT_OPEN -> "Sesi kas tidak terbuka di terminal ini. Buka sesi kas lalu coba lagi."
        "QUOTATION_EXPIRED" -> "Masa berlaku RAB sudah habis. Hapus tautan RAB atau buat RAB baru."
        "QUOTATION_NOT_CONVERTIBLE" -> "RAB ini sudah dikonversi atau dibatalkan sehingga tidak bisa dipakai checkout."
        "QUOTATION_NOT_FOUND" -> "RAB tidak ditemukan."
        DISCOUNT_APPROVAL_REQUIRED -> "Diskon melebihi batas kasir dan memerlukan persetujuan owner."
        "DISCOUNT_ATTEMPT_EXPIRED" -> "Preview diskon sudah kedaluwarsa. Tekan bayar untuk membuat preview baru dan minta persetujuan lagi."
        "DISCOUNT_ATTEMPT_ALREADY_USED" -> "Persetujuan diskon ini sudah dipakai. Tekan bayar untuk membuat preview baru."
        "DISCOUNT_ATTEMPT_MISMATCH", "DISCOUNT_ATTEMPT_NOT_FOUND" ->
            "Keranjang berbeda dari preview yang disetujui. Tekan bayar untuk membuat preview baru."
        ApiErrorCodes.TERMINAL_INACTIVE ->
            "Terminal ini dinonaktifkan oleh pemilik. Hubungi pemilik toko."
        else -> fallback
    }

    private fun stockMessage(details: JsonObject?, productName: (String) -> String?): String {
        val items = (details?.get("items") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        if (items.isEmpty()) return "Stok tidak mencukupi."
        val parts = items.take(3).map { item ->
            val id = (item["productId"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val name = productName(id) ?: "Produk"
            val available = (item["available"] as? JsonPrimitive)?.contentOrNull
            val requested = (item["requested"] as? JsonPrimitive)?.contentOrNull
            if (available != null && requested != null) "$name (tersedia $available, diminta $requested)" else name
        }
        val more = if (items.size > 3) " dan ${items.size - 3} produk lain" else ""
        return "Stok tidak mencukupi: ${parts.joinToString(", ")}$more."
    }

    fun rupiah(value: Long): String =
        "Rp " + NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(value)

    private fun JsonObject?.long(key: String): Long? = (this?.get(key) as? JsonPrimitive)?.let {
        it.longOrNull ?: it.contentOrNull?.toBigDecimalOrNull()?.toLong()
    }
}
