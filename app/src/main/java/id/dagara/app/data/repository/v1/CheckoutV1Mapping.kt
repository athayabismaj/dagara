package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CheckoutPaymentLine
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutPreviewItem
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.v1.CheckoutDiscountDto
import id.dagara.app.data.remote.v1.CheckoutPaymentRequestDto
import id.dagara.app.data.remote.v1.CheckoutPreviewDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.validation.requireWholeRupiah
import java.math.BigDecimal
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

    internal fun wholeRupiah(raw: String): Long =
        raw.trim().ifEmpty { "0" }.toBigDecimal().requireWholeRupiah("Nominal pembayaran")
}

/** Potongan rupiah berpecahan ditolak dengan [IllegalArgumentException]; persen boleh dua angka di belakang koma. */
fun CheckoutDiscount?.toV1Dto(): CheckoutDiscountDto? = this?.let {
    if (it.type == DiscountType.FIXED_AMOUNT) it.value.requireWholeRupiah("Diskon rupiah")
    CheckoutDiscountDto(type = it.type.name, value = it.value.stripTrailingZeros())
}

/** Draf lama masih bisa menyimpan potongan berpecahan; ditolak sebelum terkirim, dengan pesan yang bisa dibetulkan kasir. */
internal fun fractionalDiscount(transaction: CheckoutDiscount?, items: List<CheckoutDiscount?>): RepositoryResult.Error? =
    runCatching { (items + transaction).forEach { it.toV1Dto() } }.exceptionOrNull()
        ?.let { RepositoryResult.Error("VALIDATION_ERROR", it.message ?: "Diskon tidak bisa dipakai. Periksa angkanya.") }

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
                "Harga sudah berubah. Total baru ${rupiah(notice.actualTotal)}" +
                    (notice.expectedTotal?.let { " (sebelumnya ${rupiah(it)})" } ?: "") + "."
            } else {
                "Harga sudah berubah. Periksa total baru sebelum melanjutkan."
            }
        }
        STOCK_INSUFFICIENT -> stockMessage(details, productName)
        CREDIT_LIMIT_EXCEEDED -> {
            val limit = details.long("creditLimit")
            val outstanding = details.long("outstanding")
            val newReceivable = details.long("newReceivable")
            if (limit != null && outstanding != null && newReceivable != null) {
                "Melewati batas kredit pelanggan: batas ${rupiah(limit)}, sisa piutang ${rupiah(outstanding)}, " +
                    "penjualan ini menambah ${rupiah(newReceivable)}."
            } else {
                "Melewati batas kredit pelanggan."
            }
        }
        "STOCK_VERSION_CONFLICT" -> "Stok barang baru saja berubah. Tekan sekali lagi."
        "PRODUCT_INACTIVE", "PRODUCT_NOT_FOUND" -> "Ada barang yang sudah tidak dijual. Hapus dari keranjang lalu coba lagi."
        "CUSTOMER_INACTIVE", "CUSTOMER_NOT_FOUND" -> "Pelanggan tidak aktif lagi. Pilih yang lain."
        SESSION_NOT_OPEN -> "Shift sudah ditutup. Buka shift dulu."
        "QUOTATION_EXPIRED" -> "Penawaran ini sudah lewat masa berlakunya, jadi tidak bisa dijual."
        "QUOTATION_NOT_CONVERTIBLE", "QUOTATION_NOT_FOUND" -> "Penawaran ini sudah tidak bisa dijual."
        DISCOUNT_APPROVAL_REQUIRED -> "Diskon melebihi batas kasir dan memerlukan persetujuan pemilik."
        "DISCOUNT_ATTEMPT_EXPIRED" -> "Preview diskon sudah kedaluwarsa. Tekan bayar untuk membuat preview baru dan minta persetujuan lagi."
        "DISCOUNT_ATTEMPT_ALREADY_USED" -> "Persetujuan diskon ini sudah dipakai. Tekan bayar untuk membuat preview baru."
        "DISCOUNT_ATTEMPT_MISMATCH", "DISCOUNT_ATTEMPT_NOT_FOUND" ->
            "Keranjang berbeda dari preview yang disetujui. Tekan bayar untuk membuat preview baru."
        ApiErrorCodes.TERMINAL_INACTIVE ->
            "HP ini dinonaktifkan oleh pemilik. Hubungi pemilik toko."
        else -> fallback
    }

    private fun stockMessage(details: JsonObject?, productName: (String) -> String?): String {
        val items = (details?.get("items") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        if (items.isEmpty()) return "Stok kurang."
        val parts = items.take(3).map { item ->
            val id = (item["productId"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val name = productName(id) ?: "Barang"
            val available = (item["available"] as? JsonPrimitive)?.contentOrNull
            val requested = (item["requested"] as? JsonPrimitive)?.contentOrNull
            if (available != null && requested != null) "$name (sisa ${quantity(available)}, diminta ${quantity(requested)})" else name
        }
        val more = if (items.size > 3) " dan ${items.size - 3} barang lain" else ""
        return "Stok kurang: ${parts.joinToString(", ")}$more."
    }

    /** Jumlah dari server ("2.5000") ditulis seperti di layar ("2,5"). */
    private fun quantity(value: String): String =
        value.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString()?.replace('.', ',') ?: value

    fun rupiah(value: Long): String =
        "Rp " + NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(value)

    private fun JsonObject?.long(key: String): Long? = (this?.get(key) as? JsonPrimitive)?.let {
        it.longOrNull ?: it.contentOrNull?.toBigDecimalOrNull()?.toLong()
    }
}
