package id.dagara.app.ui.checkout

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.checkout.LocalCheckoutLookupService
import id.dagara.app.data.local.checkout.LocalCheckoutResult
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.LocalTransactionRouteId
import id.dagara.app.data.local.database.OfflineReceiptDetailResult
import id.dagara.app.data.local.database.OfflineTransactionHistoryLoader
import id.dagara.app.data.local.database.ProductLocalDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.entity.LocalUnitEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.DocumentBusinessProfile
import id.dagara.app.data.printer.ReceiptEscPosFormatter
import id.dagara.app.data.remote.v1.CashierTransactionDto
import id.dagara.app.data.remote.v1.SyncCheckoutRequestDto
import id.dagara.app.data.remote.v1.TransactionItemDto
import id.dagara.app.data.remote.v1.TransactionPaymentDto
import id.dagara.app.data.remote.v1.TransactionReceivableDto
import id.dagara.app.data.repository.v1.toCashTransactionDetail
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.ui.salestransactions.WhatsAppReceiptHelper
import id.dagara.app.ui.transaksi.detail.buildReceiptWhatsAppMessage
import id.dagara.app.ui.transaksi.detail.components.buildPaymentRows
import id.dagara.app.ui.transaksi.faktur.buildInvoiceA5Data
import java.math.BigDecimal
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Satu keranjang, dua struk: yang dibaca dari HP sebelum terkirim, dan yang dijawab server untuk penjualan yang sama.
 * Barang, diskon, pajak, pembulatan, total, uang diterima, dan kembalian harus sama di semua bentuk struk.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OfflineReceiptMatchesOnlineTest {
    private lateinit var db: TbTerminalDatabase
    private var sessionId = 0L
    private val phoneZone = TimeZone.getDefault()
    private val soldAt = 1_800_000_000_000L

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().build()
        db.unitDao().upsertUnits(
            listOf("unit-sak" to ("Sak" to "sak"), "unit-bh" to ("Buah" to "bh"), "unit-dus" to ("Dus isi 12" to "ds")).map { (id, name) ->
                LocalUnitEntity(serverId = id, clientGeneratedId = id, name = name.first, symbol = name.second)
            }
        )
        db.productDao().upsert(product("semen", "unit-sak"))
        db.productDao().upsert(product("paku", "unit-bh").copy(secondaryUnitServerId = "unit-dus", secondaryUnitFactor = BigDecimal("12")))
        db.customerDao().upsert(LocalCustomerEntity(serverId = "budi", clientGeneratedId = "c1", name = "Budi", syncStatus = SyncStatus.SYNCED))
        sessionId = db.cashSessionDao().upsert(
            LocalCashSessionEntity(
                serverId = "sess-1", clientGeneratedId = "sess", cashierUserId = "kasir-1", status = "OPEN",
                openedAt = soldAt - 1_000L, startingCash = ScaledDecimal2.ofWhole(100_000), syncStatus = SyncStatus.SYNCED,
            )
        )
    }

    @After fun tearDown() {
        TimeZone.setDefault(phoneZone)
        db.close()
    }

    @Test fun `tunai dengan kembalian`() = assertSameReceipts(cart().typedCash("500000"))

    @Test fun `tunai uang pas`() = assertSameReceipts(cart().let { it.copy(amountPaidInput = it.finalTotal.toPlainString()) })

    @Test fun `transfer dan QRIS`() {
        assertSameReceipts(cart(PaymentMethod.TRANSFER))
        assertSameReceipts(cart(PaymentMethod.QRIS))
    }

    @Test fun `campur tunai dengan QRIS atau transfer, dengan kembalian`() = listOf(PaymentMethod.QRIS, PaymentMethod.TRANSFER).forEach { other ->
        assertSameReceipts(
            cart(PaymentMethod.CAMPUR).copy(
                mixedPayment = MixedPayment(cashInput = "400000", otherInput = "50000", otherMethod = other),
                transferAccounts = listOf(bca), transferReference = "INV 77",
            )
        )
    }

    @Test fun `transfer dan DP transfer dengan rekening tujuan`() {
        assertSameReceipts(cart(PaymentMethod.TRANSFER).copy(transferAccounts = listOf(bca), transferReference = "12345"))
        assertSameReceipts(cart(PaymentMethod.DP).typedCash("50000").copy(dpMethod = PaymentMethod.TRANSFER, transferAccounts = listOf(bca)))
    }

    @Test fun `DP dan tempo`() {
        assertSameReceipts(cart(PaymentMethod.DP).typedCash("50000"))
        assertSameReceipts(cart(PaymentMethod.HUTANG))
    }

    @Test fun `pajak termasuk harga dan tanpa pajak`() {
        assertSameReceipts(cart { copy(taxMode = "INCLUDE") }.typedCash("500000"))
        assertSameReceipts(cart { copy(taxEnabled = false) }.typedCash("500000"))
    }

    @Test fun `HP di zona WIT menulis jam yang sama dengan struk online`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jayapura"))
        assertSameReceipts(cart().typedCash("500000"))
    }

    private val bca = TransferAccount("bca", "BCA", "123-456-7890", "Toko Maju")

    private fun assertSameReceipts(state: CheckoutUiState) = runBlocking {
        val assembler = CheckoutLocalCommandAssembler(
            LocalCheckoutLookupService(ProductLocalDataSource(db.productDao()), CustomerLocalDataSource(db.customerDao()), db.cashSessionDao())
        )
        val built = assembler.build(state)
        assertTrue("$built", built is LocalCheckoutCommandBuildResult.Success)
        val command = (built as LocalCheckoutCommandBuildResult.Success).command
        val saved = LocalCheckoutService(db, "device", { soldAt }).saveCheckout(command)
        assertTrue("$saved", saved is LocalCheckoutResult.Success)
        val localId = (saved as LocalCheckoutResult.Success).transactionLocalId

        val loader = OfflineTransactionHistoryLoader(db, { "kasir-1" }, { "Sari" })
        val offline = (loader.loadDetail(LocalTransactionRouteId.encode(localId)) as OfflineReceiptDetailResult.Found).detail
        val payload = SyncPayloads.decodeCheckout(db.syncQueueDao().getLatestForEntity(localId, SyncEntityType.TRANSACTION)!!.payloadJson)!!
        val online = serverAnswer(payload, state).toCashTransactionDetail()

        val label = "${state.selectedPaymentMethod} ${state.mixedPayment.otherMethod}"
        assertEquals(label, numbers(online), numbers(offline))
        val profile = DocumentBusinessProfile(storeName = "Toko Maju")
        assertEquals(label, buildReceiptWhatsAppMessage(online, profile), buildReceiptWhatsAppMessage(offline, profile, isLocalUnsynced = true))
        assertEquals(
            label,
            buildInvoiceA5Data(online, profile, printedAtText = "-"),
            buildInvoiceA5Data(offline, profile, isLocalUnsynced = true, printedAtText = "-"),
        )
        assertEquals(label, WhatsAppReceiptHelper.buildWhatsAppReceiptText(online), WhatsAppReceiptHelper.buildWhatsAppReceiptText(offline))
        assertEquals(label, printed(online), printed(offline))
        assertEquals(label, buildPaymentRows(online), buildPaymentRows(offline))
    }

    private fun printed(tx: CashTransactionDetail) = String(ReceiptEscPosFormatter.buildReceiptBytes(tx, "Toko Maju"), Charsets.ISO_8859_1)

    private fun numbers(tx: CashTransactionDetail) = listOf(
        tx.grossSubtotal, tx.itemDiscountTotal, tx.transactionDiscountAmount, tx.totalDiscountAmount, tx.taxableBase, tx.taxAmount,
        tx.roundingAmount, tx.total, tx.paidAmount, tx.amountTendered, tx.changeAmount,
    ).map { it.stripTrailingZeros().toPlainString() } +
        tx.items.map { "${it.productName} ${it.quantity.stripTrailingZeros().toPlainString()} ${it.unitName} ${it.subtotal.toLong()} ${it.discountAmount?.toLong()}" } +
        tx.payments.map { "${it.method} ${it.amount.toLong()} ${it.reference}" } +
        listOf(tx.paymentMethods.toString(), tx.status, "${tx.receivableRemainingAmount?.toLong()}")

    /** Jawaban `POST /sales/checkout` untuk angka yang sama; pelunasannya mengikuti `checkout_validate.go`. */
    private fun serverAnswer(sent: SyncCheckoutRequestDto, state: CheckoutUiState): CashierTransactionDto {
        val totals = sent.totals
        val pricing = CartPricing.price(
            items = state.cartItems, transactionDiscount = null, customerId = null, isContractor = false,
            paymentType = CartPricing.paymentTypeOf(state), hasCashPayment = sent.payments.any { it.method == "CASH" },
            settings = CartPricing.settingsOf(state),
        )!!.result
        val nonCash = sent.payments.filter { it.method != "CASH" }.sumOf { it.amount }
        val symbols = mapOf("unit-sak" to "sak", "unit-dus" to "ds")
        return CashierTransactionDto(
            id = "tx-1", cashSessionId = "sess-1", receiptNumber = sent.receiptNumber, cashierUserId = "kasir-1", cashierName = "Sari",
            customerId = sent.customerRef?.serverId, customerName = state.selectedCustomer?.name,
            status = if (totals.remainingAmount == 0L) "PAID" else if (totals.paidAmount > 0) "PARTIAL" else "UNPAID",
            paymentType = sent.paymentType,
            grossSubtotal = totals.grossSubtotal, itemDiscountTotal = totals.itemDiscountTotal,
            transactionDiscountAmount = totals.transactionDiscountAmount,
            totalDiscount = totals.itemDiscountTotal + totals.transactionDiscountAmount,
            taxEnabled = state.taxEnabled, taxMode = state.taxMode.takeIf { state.taxEnabled }, taxRate = if (state.taxEnabled) state.taxRate else BigDecimal.ZERO,
            taxLabel = state.taxLabel.takeIf { state.taxEnabled }, taxableBase = totals.taxableBase, taxAmount = totals.taxAmount,
            roundingAmount = totals.roundingAmount, total = totals.total, paidAmount = totals.paidAmount,
            amountTendered = sent.payments.sumOf { it.amount }, changeAmount = totals.changeAmount, remainingAmount = totals.remainingAmount,
            occurredAt = sent.occurredAt, notes = sent.notes,
            items = sent.items.mapIndexed { index, item ->
                TransactionItemDto(
                    productId = item.productId, productName = item.productName.orEmpty(), unitId = item.unitId.orEmpty(),
                    unitSymbol = symbols.getValue(item.unitId.orEmpty()), quantity = item.qty, unitPrice = pricing.items[index].unitPrice,
                    discountAmount = pricing.items[index].discountAmount, subtotal = item.subtotal, note = item.note,
                )
            },
            payments = sent.payments.mapIndexed { index, line ->
                val stored = if (line.method == "CASH" && sent.paymentType == "PAID") totals.total - nonCash else line.amount
                TransactionPaymentDto(id = "p$index", method = line.method, amount = stored, reference = line.reference, createdAt = sent.occurredAt)
            },
            receivable = TransactionReceivableDto(id = "r", status = if (totals.paidAmount > 0) "PARTIAL" else "UNPAID", amount = totals.remainingAmount, remainingAmount = totals.remainingAmount)
                .takeIf { totals.remainingAmount > 0 },
        )
    }

    private fun cart(method: PaymentMethod = PaymentMethod.TUNAI, tax: CheckoutUiState.() -> CheckoutUiState = { this }): CheckoutUiState {
        val semen = CartItem(
            productId = "semen", productName = "Semen", unitPrice = BigDecimal("12345"), quantity = BigDecimal("2.5"), unitName = "Sak",
            baseUnitId = "unit-sak", note = "potong", catalogDiscountType = "PERCENTAGE", catalogDiscountValue = BigDecimal("10"),
        )
        val paku = CartItem(
            productId = "paku", productName = "Paku", unitPrice = BigDecimal("180000"), quantity = BigDecimal("1.5"), unitName = "Dus isi 12",
            cartItemId = "paku|dus", baseUnitPrice = BigDecimal("15000"), baseUnitName = "Buah", baseUnitId = "unit-bh",
            secondaryUnitId = "unit-dus", secondaryUnitName = "Dus isi 12", secondaryUnitFactor = BigDecimal("12"), isSecondaryUnit = true,
        )
        return CheckoutUiState(
            selectedPaymentMethod = method,
            selectedCustomer = Customer(
                id = "budi", name = "Budi", phone = null, address = null, isContractor = false, creditLimit = BigDecimal.ZERO,
                paymentTermDays = 0, isActive = true, createdAt = "", updatedAt = "",
            ),
            activeCashSession = ActiveCashSessionUi(sessionId, "sess-1", "kasir-1", "", BigDecimal("100000"), "OPEN"),
            taxEnabled = true, taxMode = "EXCLUDE", cashRoundingUnit = 100,
        ).tax().recalculateCheckoutState(listOf(semen, paku), null)
    }

    private fun product(id: String, unitId: String) = LocalProductEntity(
        serverId = id, clientGeneratedId = id, name = id, unitServerId = unitId, unitName = unitId, priceRetail = ScaledDecimal2.ofWhole(15_000),
    )
}
