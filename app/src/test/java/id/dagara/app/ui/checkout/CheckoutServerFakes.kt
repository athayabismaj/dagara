package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutPreviewCommand
import id.dagara.app.data.model.CheckoutPreviewItem
import id.dagara.app.data.model.CheckoutReceipt
import id.dagara.app.data.model.CheckoutSubmitCommand
import id.dagara.app.data.model.CheckoutSubmitItem
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.CheckoutRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred

/** Satu nota yang benar-benar tersimpan di server tiruan. */
internal data class SavedSale(val id: String, val command: CheckoutSubmitCommand, val total: Long)

/**
 * Meniru `POST /sales/checkout`: satu kunci hanya menghasilkan satu nota, dan kiriman ulang mendapat nota yang sama.
 * [quotePrices] meniru harga RAB, yang menggantikan harga katalog bila `quotationId` ikut terkirim.
 */
internal class FakeCheckoutServer(
    var catalogPrice: Long = 10_000L,
    private val quotePrices: Map<String, Long> = emptyMap(),
) : CheckoutRepository by unusedProxy<CheckoutRepository>() {
    val sales = mutableListOf<SavedSale>()
    val attempts = mutableListOf<CheckoutSubmitCommand>()

    /** Nota tersimpan, tetapi jawabannya tidak sampai ke HP. */
    var losesNextAnswer = false

    /** Permintaan tidak pernah sampai ke server. */
    var dropsNextRequest = false

    /** Dijawab sebelum kunci dicari, seperti penolakan 401/429 atau gangguan server. */
    var nextAnswer: RepositoryResult<CheckoutReceipt>? = null

    /** Setiap diskon dianggap melewati batas kasir. */
    var requiresApproval = false
    val previews = mutableListOf<CheckoutPreviewCommand>()

    /** Ditahan sampai diselesaikan test. */
    var gate: CompletableDeferred<Unit>? = null

    /** Total setelah diskon barang dan diskon nota, seperti yang dihitung server. */
    private fun totalOf(items: List<CheckoutSubmitItem>, quotationId: String?, discount: CheckoutDiscount?): Long {
        val afterItems = items.sumOf { item ->
            val line = item.quantity * (priceFor(quotationId) * factorOf(item.unitId)).toBigDecimal()
            line - item.discountRequest.amountOn(line)
        }
        return (afterItems - discount.amountOn(afterItems)).toLong()
    }

    private fun CheckoutDiscount?.amountOn(gross: BigDecimal): BigDecimal = when (this?.type) {
        null -> BigDecimal.ZERO
        DiscountType.PERCENTAGE -> gross * value / BigDecimal(100)
        DiscountType.FIXED_AMOUNT -> value
    }

    /** Isi satu satuan kedua dalam satuan dasar, menurut id satuannya. */
    var unitFactors = emptyMap<String, Long>()

    private fun factorOf(unitId: String?): Long = unitFactors[unitId] ?: 1L

    private fun priceFor(quotationId: String?): Long = quotationId?.let(quotePrices::get) ?: catalogPrice

    override suspend fun previewCheckout(command: CheckoutPreviewCommand): RepositoryResult<CheckoutPreview> {
        previews += command
        val needsApproval = requiresApproval && (command.transactionDiscount != null || command.items.any { it.discountRequest != null })
        val total = totalOf(command.items, command.quotationId, command.transactionDiscount).toBigDecimal()
        val price = priceFor(command.quotationId).toBigDecimal()
        return RepositoryResult.Success(
            CheckoutPreview(
                checkoutAttemptId = if (needsApproval) "attempt-${previews.size}" else "attempt-${command.items.hashCode()}",
                discountFingerprint = "fp",
                items = command.items.map {
                    val line = it.quantity.multiply(price).multiply(factorOf(it.unitId).toBigDecimal())
                    CheckoutPreviewItem(it.productId, it.quantity, price, line, null, BigDecimal.ZERO, BigDecimal.ZERO, line)
                },
                grossSubtotal = total,
                itemDiscountTotal = BigDecimal.ZERO,
                transactionDiscountAmount = BigDecimal.ZERO,
                totalDiscountAmount = BigDecimal.ZERO,
                effectiveDiscountPercent = BigDecimal.ZERO,
                netTotal = total,
                cashierDiscountLimitPercent = BigDecimal.TEN,
                approvalRequired = needsApproval,
                expiresAt = "2026-12-31T13:00:00Z",
                serverTotal = total.toLong(),
            )
        )
    }

    override suspend fun submitCheckout(command: CheckoutSubmitCommand): RepositoryResult<CheckoutReceipt> {
        attempts += command
        gate?.await()
        nextAnswer?.let { nextAnswer = null; return it }
        if (dropsNextRequest) {
            dropsNextRequest = false
            return RepositoryResult.Exception(IOException("Read timed out"))
        }
        val existing = sales.firstOrNull { it.command.idempotencyKey == command.idempotencyKey }
        val sale = existing ?: SavedSale("tx-${sales.size + 1}", command, totalOf(command.items, command.quotationId, command.transactionDiscount)).also(sales::add)
        if (losesNextAnswer) {
            losesNextAnswer = false
            return RepositoryResult.Exception(IOException("Read timed out"))
        }
        return RepositoryResult.Success(
            CheckoutReceipt(
                receiptId = "RCP-${sale.id}", transactionId = sale.id, amountTendered = command.amountPaid,
                changeAmount = (command.amountPaid.toLong() - sale.total).coerceAtLeast(0).toString(),
                idempotentReplay = existing != null,
            )
        )
    }

    fun byReceipt(receiptNumber: String): List<CashTransaction> = sales
        .filter { it.command.receiptNumber == receiptNumber }
        .map { savedTransaction(it.id, receiptNumber, it.total) }
}

internal fun savedTransaction(
    id: String,
    receiptNumber: String,
    total: Long,
    issuedAt: String = "2026-12-25T08:00:00+07:00",
) = CashTransaction(
    id = id,
    receiptId = receiptNumber,
    sessionId = "sess-1",
    customerId = null,
    customerName = null,
    type = "SALE",
    status = "COMPLETED",
    total = total.toBigDecimal(),
    paidAmount = total.toBigDecimal(),
    createdAt = issuedAt,
)

/** Shift terbuka dan pencarian nota lewat nomornya. */
internal class FakeOpenShift(
    private val findReceipt: (String) -> RepositoryResult<List<CashTransaction>> = { RepositoryResult.Success(emptyList()) },
) : CashReconciliationRepository by unusedProxy<CashReconciliationRepository>() {
    var session: CashSession? = openShift()
    val lookups = mutableListOf<String>()

    override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(session)

    override suspend fun getSessionById(id: String): RepositoryResult<CashSession> =
        session?.takeIf { it.id == id }?.let { RepositoryResult.Success(it) } ?: RepositoryResult.Error("CASH_SESSION_NOT_FOUND", "", httpStatus = 404)

    override suspend fun getTransactions(
        page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?,
        customerId: String?, paymentMethod: String?, status: String?, startDate: String?, endDate: String?,
    ): RepositoryResult<CashTransactionPage> {
        lookups += receiptNumber.orEmpty()
        return when (val found = findReceipt(receiptNumber.orEmpty())) {
            is RepositoryResult.Success ->
                RepositoryResult.Success(CashTransactionPage(found.data, found.data.size.toLong(), 1, limit, 1))
            is RepositoryResult.Error -> found
            is RepositoryResult.Exception -> found
        }
    }
}

internal fun openShift() = CashSession(
    id = "sess-1", userId = "kasir-1", openedAt = "2026-12-25T08:00:00+07:00", closedAt = null,
    openingCash = BigDecimal("100000"), closingCash = null, systemCash = BigDecimal("100000"), difference = null,
    totalExpenses = BigDecimal.ZERO, notes = null, status = "OPEN",
)

internal fun posProduct(sku: String, stock: String = "40", price: String = "10000") = Product(
    productId = "id-$sku",
    name = "Produk $sku",
    unitPrice = BigDecimal(price),
    sku = sku,
    unitName = "pcs",
    stockQty = BigDecimal(stock),
)

internal fun FakeCheckoutServer.byReceiptResult(receiptNumber: String): RepositoryResult<List<CashTransaction>> =
    RepositoryResult.Success(byReceipt(receiptNumber))
