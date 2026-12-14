package id.dagara.app.data.local

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.local.cashexpense.LocalCashExpenseResult
import id.dagara.app.data.local.cashexpense.LocalCashExpenseService
import id.dagara.app.data.local.cashsession.LocalCashSessionResult
import id.dagara.app.data.local.cashsession.LocalCashSessionService
import id.dagara.app.data.local.checkout.LocalCheckoutCommand
import id.dagara.app.data.local.checkout.LocalCheckoutItemCommand
import id.dagara.app.data.local.checkout.LocalCheckoutPaymentLineCommand
import id.dagara.app.data.local.checkout.LocalCheckoutResult
import id.dagara.app.data.local.checkout.LocalCheckoutService
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.DiscountType
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.SplitPaymentLineUi
import id.dagara.app.ui.checkout.checkoutChange
import id.dagara.app.ui.checkout.validateSplitCheckoutPayment
import java.math.BigDecimal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OfflineExactMoneyAndParityTest {
    private lateinit var database: TbTerminalDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TbTerminalDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun scaledDecimal2_ofExact_rejectsMoreThanTwoDecimalPlacesWithoutSilentRounding() {
        assertThrows(IllegalArgumentException::class.java) {
            ScaledDecimal2.ofExact(BigDecimal("12.345"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ScaledDecimal2.ofExact(BigDecimal("0.001"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ScaledDecimal2.ofExact(BigDecimal("19999.999999"))
        }

        // Trailing zeros beyond 2 decimals are exact after stripTrailingZeros()
        val exact = ScaledDecimal2.ofExact(BigDecimal("12.3400"))
        assertEquals(1234L, exact.minorUnits)
        assertEquals("12.34", exact.toBigDecimal().toPlainString())
    }

    @Test
    fun offlineCheckoutTotalChangeAndCashSessionDifference_areExactWithoutDoubleDrift() = runBlocking {
        val sessionService = LocalCashSessionService(database, deviceId = "android-dev-1")
        val expenseService = LocalCashExpenseService(database, deviceId = "android-dev-1")
        val checkoutService = LocalCheckoutService(database, deviceId = "android-dev-1")

        // Kontrak v1 memakai rupiah bulat & tidak mendukung kas masuk:
        // 100000 + 20000 - 500 - 250 = 119250
        val openResult = sessionService.openLocalSession(
            cashierUserId = "kasir-1",
            startingCash = BigDecimal("100000"),
        ) as LocalCashSessionResult.Success
        val sessionId = openResult.session.localId

        val checkoutResult = checkoutService.saveCheckout(
            LocalCheckoutCommand(
                cashierUserId = "kasir-1",
                cashSessionLocalId = sessionId,
                paymentMethod = "tunai",
                payments = listOf(
                    LocalCheckoutPaymentLineCommand(method = "tunai", amount = BigDecimal("20000")),
                ),
                subtotal = BigDecimal("20000.00"),
                total = BigDecimal("20000.00"),
                paidAmount = BigDecimal("20000.00"),
                items = listOf(
                    LocalCheckoutItemCommand(
                        productServerId = "p-1",
                        productNameSnapshot = "Paku",
                        quantity = BigDecimal("2"),
                        priceAtTransaction = BigDecimal("10000.00"),
                        subtotal = BigDecimal("20000.00"),
                    )
                )
            )
        )
        assertTrue(checkoutResult is LocalCheckoutResult.Success)

        assertTrue(
            expenseService.addLocalCashMovement(
                cashSessionLocalId = sessionId,
                type = CashMovementType.CASH_IN,
                amount = BigDecimal("1000"),
                description = "Tambah modal"
            ) is LocalCashExpenseResult.Failed
        )
        assertTrue(
            expenseService.addLocalCashMovement(
                cashSessionLocalId = sessionId,
                type = CashMovementType.CASH_OUT,
                amount = BigDecimal("500"),
                description = "Plastik"
            ) is LocalCashExpenseResult.Success
        )
        assertTrue(
            expenseService.addLocalCashMovement(
                cashSessionLocalId = sessionId,
                type = CashMovementType.CASH_OUT,
                amount = BigDecimal("250"),
                description = "Lakban"
            ) is LocalCashExpenseResult.Success
        )

        val closeResult = sessionService.closeLocalSession(
            localId = sessionId,
            closingCash = BigDecimal("119249"),
            closingNote = "Cek selisih eksak"
        ) as LocalCashSessionResult.Success

        assertEquals("119250.00", closeResult.session.expectedCash!!.toBigDecimal().toPlainString())
        assertEquals("119249.00", closeResult.session.actualCash!!.toBigDecimal().toPlainString())
        assertEquals("-1.00", closeResult.session.difference!!.toBigDecimal().toPlainString())

        // Verify SQLite SUM & report projection produce the exact same integer totals
        val cashReport = database.offlineCashReportDao()
            .observeCashSessions(0L, Long.MAX_VALUE, 10)
            .first()
            .single()
        assertEquals("100000.00", cashReport.startingCash.toBigDecimal().toPlainString())
        assertEquals("20000.00", cashReport.totalCashSales.toBigDecimal().toPlainString())
        assertEquals("750.00", cashReport.totalExpense.toBigDecimal().toPlainString())

        // Verify exact change (kembalian) calculations
        val change = checkoutChange(amountPaidInput = "50000", total = BigDecimal("19999.95"))
        assertEquals("30000.05", change.toPlainString())

        val splitRes = validateSplitCheckoutPayment(
            lines = listOf(
                SplitPaymentLineUi(method = PaymentMethod.QRIS, amountInput = "10000"),
                SplitPaymentLineUi(method = PaymentMethod.TUNAI, amountInput = "20000"),
            ),
            total = BigDecimal("25000.30"),
            isDpMode = false,
            customerSelected = false
        )
        assertEquals("4999.70", splitRes.changeAmount.toPlainString())
    }

    @Test
    fun localCheckoutAndCashExpense_rejectClosedSessionAndUnsyncedSessionOver72Hours() = runBlocking {
        var fakeNowMillis = System.currentTimeMillis()
        val sessionService = LocalCashSessionService(
            database = database,
            deviceId = "android-dev-1",
        )
        val checkoutService = LocalCheckoutService(
            database = database,
            deviceId = "android-dev-1",
            clockMillis = { fakeNowMillis },
        )
        val expenseService = LocalCashExpenseService(
            database = database,
            deviceId = "android-dev-1",
            clockMillis = { fakeNowMillis },
        )

        val openResult = sessionService.openLocalSession(
            cashierUserId = "kasir-1",
            startingCash = BigDecimal("100000.00"),
        ) as LocalCashSessionResult.Success
        val openSessionId = openResult.session.localId

        // 1. Melebihi 72 jam pada sesi offline belum tersinkron (serverId == null) -> ditolak
        fakeNowMillis = openResult.session.openedAt + 72L * 60L * 60L * 1000L + 1_000L

        val expiredCheckout = checkoutService.saveCheckout(
            LocalCheckoutCommand(
                cashierUserId = "kasir-1",
                cashSessionLocalId = openSessionId,
                paymentMethod = "tunai",
                payments = listOf(LocalCheckoutPaymentLineCommand(method = "tunai", amount = BigDecimal("10000.00"))),
                subtotal = BigDecimal("10000.00"),
                total = BigDecimal("10000.00"),
                paidAmount = BigDecimal("10000.00"),
                items = listOf(
                    LocalCheckoutItemCommand(
                        productServerId = "prod-1",
                        productNameSnapshot = "Produk 1",
                        quantity = BigDecimal.ONE,
                        baseQuantity = BigDecimal.ONE,
                        conversionFactor = BigDecimal.ONE,
                        priceAtTransaction = BigDecimal("10000.00"),
                        subtotal = BigDecimal("10000.00"),
                    )
                ),
            )
        )
        assertTrue(expiredCheckout is LocalCheckoutResult.Failed)
        assertTrue((expiredCheckout as LocalCheckoutResult.Failed).reason.contains("72 jam"))

        val expiredExpense = expenseService.addLocalCashMovement(
            cashSessionLocalId = openSessionId,
            type = CashMovementType.CASH_OUT,
            amount = BigDecimal("5000.00"),
            description = "Beli lakban",
        )
        assertTrue(expiredExpense is LocalCashExpenseResult.Failed)
        assertTrue((expiredExpense as LocalCashExpenseResult.Failed).message.contains("72 jam"))

        // 2. Sesi yang sudah ditutup -> ditolak untuk checkout lokal & pengeluaran kas lokal
        fakeNowMillis = openResult.session.openedAt + 1_000L
        val closeResult = sessionService.closeLocalSession(
            localId = openSessionId,
            closingCash = BigDecimal("100000.00"),
        )
        assertTrue(closeResult is LocalCashSessionResult.Success)

        val closedCheckout = checkoutService.saveCheckout(
            LocalCheckoutCommand(
                cashierUserId = "kasir-1",
                cashSessionLocalId = openSessionId,
                paymentMethod = "tunai",
                payments = listOf(LocalCheckoutPaymentLineCommand(method = "tunai", amount = BigDecimal("10000.00"))),
                subtotal = BigDecimal("10000.00"),
                total = BigDecimal("10000.00"),
                paidAmount = BigDecimal("10000.00"),
                items = listOf(
                    LocalCheckoutItemCommand(
                        productServerId = "prod-1",
                        productNameSnapshot = "Produk 1",
                        quantity = BigDecimal.ONE,
                        baseQuantity = BigDecimal.ONE,
                        conversionFactor = BigDecimal.ONE,
                        priceAtTransaction = BigDecimal("10000.00"),
                        subtotal = BigDecimal("10000.00"),
                    )
                ),
            )
        )
        assertEquals(LocalCheckoutResult.Failed("Sesi kas lokal sudah ditutup."), closedCheckout)

        val closedExpense = expenseService.addLocalCashMovement(
            cashSessionLocalId = openSessionId,
            type = CashMovementType.CASH_OUT,
            amount = BigDecimal("5000.00"),
            description = "Beli lakban",
        )
        assertEquals(
            LocalCashExpenseResult.Failed("Mutasi kas hanya bisa dicatat pada sesi kas lokal terbuka."),
            closedExpense,
        )
    }
}
