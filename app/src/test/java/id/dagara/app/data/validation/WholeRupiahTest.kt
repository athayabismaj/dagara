package id.dagara.app.data.validation

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.customer.LocalCustomerService
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalCashExpenseEntity
import id.dagara.app.data.local.entity.LocalCashSessionEntity
import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CreateBatchSupplierPaymentCommand
import id.dagara.app.data.model.CreateOpeningPayableCommand
import id.dagara.app.data.model.CreatePayableAdjustmentCommand
import id.dagara.app.data.model.CreatePurchaseCommand
import id.dagara.app.data.model.CreateSupplierPaymentCommand
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.PurchaseItemCommand
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.V1PurchasingRepository
import id.dagara.app.data.repository.v1.fractionalDiscount
import id.dagara.app.data.repository.v1.toV1Dto
import id.dagara.app.data.sync.v1.SyncPayloads
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tidak ada nominal berpecahan yang dibulatkan diam-diam lalu terkirim atau masuk antrean. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WholeRupiahTest {
    private val fraction = BigDecimal("1500.50")
    private val whole = BigDecimal("1500.00")

    @Test fun `hanya rupiah bulat yang lolos`() {
        assertEquals(1500L, whole.wholeRupiahOrNull())
        assertEquals(1500L, BigDecimal("1.5E+3").requireWholeRupiah())
        assertEquals("tanda minus dibiarkan", -20L, BigDecimal("-20").wholeRupiahOrNull())
        listOf("0.01", "1500.5", "-0.5", "1500.999").forEach { assertNull(it, BigDecimal(it).wholeRupiahOrNull()) }
        assertNull("di luar jangkauan", BigDecimal("1e30").wholeRupiahOrNull())
        val error = assertThrows(IllegalArgumentException::class.java) { fraction.requireWholeRupiah("Modal awal") }
        assertEquals("Modal awal harus rupiah bulat.", error.message)
    }

    @Test fun `uang ke supplier yang berpecahan ditolak sebelum server dihubungi`() = runBlocking {
        val repository = V1PurchasingRepository(purchasingApiProvider = { error("server tidak boleh dihubungi") })
        fun purchase(price: BigDecimal, paid: BigDecimal) = CreatePurchaseCommand(
            supplierId = "s", invoiceNo = null, paymentMethod = "tunai", amountPaid = paid, notes = null, dueDays = null,
            items = listOf(PurchaseItemCommand("p", BigDecimal("2.5"), price)),
        )
        val results = listOf(
            repository.createPurchase(purchase(price = fraction, paid = whole)),
            repository.createPurchase(purchase(price = whole, paid = fraction)),
            repository.createPurchase(purchase(price = whole, paid = BigDecimal("-1"))),
            repository.createSupplierPayment(CreateSupplierPaymentCommand("h", fraction, "tunai", null, null)),
            repository.createBatchSupplierPayment(CreateBatchSupplierPaymentCommand("s", fraction, "tunai")),
            repository.createOpeningBalance(CreateOpeningPayableCommand("s", fraction, "2026-12-01", "2026-12-02", null, null)),
            repository.createAdjustment(CreatePayableAdjustmentCommand("s", fraction, "2026-12-01", "2026-12-02", "R", "Koreksi")),
        )
        results.forEach { result ->
            val error = result as RepositoryResult.Error
            assertEquals("VALIDATION_ERROR", error.code)
            assertTrue(error.message, error.message.contains("harus rupiah bulat"))
        }
    }

    private fun session(opening: BigDecimal, closing: BigDecimal, expected: BigDecimal) = LocalCashSessionEntity(
        localId = 1, clientGeneratedId = "s", cashierUserId = "k", status = "CLOSED", openedAt = 1_000, closedAt = 2_000,
        startingCash = ScaledDecimal2.ofExact(opening), actualCash = ScaledDecimal2.ofExact(closing), expectedCash = ScaledDecimal2.ofExact(expected),
    )

    @Test fun `payload antrean menolak pecahan dan tidak menebak angkanya`() {
        assertThrows(IllegalArgumentException::class.java) { SyncPayloads.openSession(session(fraction, whole, whole)) }
        assertThrows(IllegalArgumentException::class.java) { SyncPayloads.closeSession(session(whole, fraction, whole), "c") }
        val expense = LocalCashExpenseEntity(clientGeneratedId = "e", category = "Lainnya", description = "Es", amount = ScaledDecimal2.ofExact(fraction), occurredAt = 1_500)
        assertThrows(IllegalArgumentException::class.java) { SyncPayloads.cashEntry(expense, session(whole, whole, whole)) }
        val customer = LocalCustomerEntity(clientGeneratedId = "c", name = "Budi", creditLimit = ScaledDecimal2.ofExact(fraction))
        assertThrows(IllegalArgumentException::class.java) { SyncPayloads.customer(customer, "hp") }
    }

    /** Kas menurut HP hanya pembanding; catatan lama yang tidak bulat tidak boleh membuat shift tidak bisa ditutup. */
    @Test fun `tutup shift tetap bisa walau kas menurut HP tidak bulat`() {
        val odd = SyncPayloads.closeSession(session(whole, whole, fraction), "c")
        assertTrue(odd, odd.contains("\"closingCash\":1500"))
        assertFalse(odd, odd.contains("clientExpectedCash"))
        assertTrue(SyncPayloads.closeSession(session(whole, whole, whole), "c").contains("\"clientExpectedCash\":1500"))
    }

    @Test fun `pelanggan baru offline dengan batas kredit berpecahan tidak tersimpan`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val service = LocalCustomerService(db, "hp")
            val command = CustomerCommand("Budi", null, null, false, fraction, 0, "kunci")
            assertTrue(runCatching { service.createOffline(command, "k") }.exceptionOrNull() is IllegalArgumentException)
            assertNull(db.customerDao().getByClientGeneratedId("kunci"))
            assertEquals(1500L, service.createOffline(command.copy(creditLimit = whole), "k").creditLimit.toLong())
        } finally {
            db.close()
        }
    }

    @Test fun `potongan rupiah berpecahan ditolak, persen boleh dua desimal`() {
        val percent = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("2.50"))
        assertEquals("2.5", percent.toV1Dto()!!.value.toPlainString())
        assertNull(fractionalDiscount(percent, listOf(null, CheckoutDiscount(DiscountType.FIXED_AMOUNT, whole))))
        val refused = fractionalDiscount(null, listOf(CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("100.50"))))
        assertEquals("Diskon rupiah harus rupiah bulat.", refused!!.message)
    }
}
