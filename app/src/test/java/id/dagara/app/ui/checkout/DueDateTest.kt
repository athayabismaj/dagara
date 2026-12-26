package id.dagara.app.ui.checkout

import android.app.Application
import id.dagara.app.data.local.checkout.DUE_DATE_IN_PAST_MESSAGE
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.common.UiText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Jatuh tempo online dan offline memakai aturan yang sama, dan yang tersimpan adalah tanggal yang dilihat kasir. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DueDateTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `tempo mengikuti termin pelanggan, atau 14 hari bila tidak diatur`() = runTest(dispatcher) {
        for ((term, expected) in listOf(0 to 14, 7 to 7, 45 to 45)) {
            for (method in listOf(PaymentMethod.HUTANG, PaymentMethod.DP)) {
                val phone = CheckoutPhone(this).also { it.open() }
                val customer = phone.knowCustomer(termDays = term)
                phone.sell(method, customer, amount = "20000")
                assertEquals("online $method termin $term", expected, phone.server.sales.single().command.dueDays)

                phone.goOffline()
                phone.sell(method, customer, amount = "20000")
                assertEquals("offline $method termin $term", expected, phone.queuedSales().single().dueDays)
                phone.close()
            }
        }
    }

    @Test fun `tanggal yang terlihat sama dengan yang tersimpan di semua zona, juga melewati tengah malam`() = runTest(dispatcher) {
        for (zone in listOf("Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura").map(ZoneId::of)) {
            val beforeMidnight = LocalDate.of(2026, 12, 31).atTime(23, 50).atZone(zone).toInstant().toEpochMilli()
            val phone = CheckoutPhone(this, now = beforeMidnight, zone = zone).also { it.open() }
            val customer = phone.knowCustomer()

            phone.fillCart(PaymentMethod.HUTANG, customer)
            assertEquals("$zone", LocalDate.of(2027, 1, 14), phone.app.uiState.value.dueDate)
            phone.now += 20 * 60_000L // Kasir baru menekan Selesaikan pukul 00.10.
            phone.pay(PaymentMethod.HUTANG)
            assertEquals("online $zone", LocalDate.of(2027, 1, 14), phone.server.sales.single().command.issuedDueDate())
            assertEquals(13, phone.server.sales.single().command.dueDays)

            phone.goOffline()
            phone.sell(PaymentMethod.HUTANG, customer)
            val sent = phone.queuedSales().single()
            val issuedOn = Instant.parse(sent.occurredAt).atZone(zone).toLocalDate()
            assertEquals("offline $zone", LocalDate.of(2027, 1, 15), issuedOn.plusDays(sent.dueDays!!.toLong()))
            val stored = phone.database.receivableDao().getBySyncStatus(SyncStatus.PENDING, 5).single().dueDate!!
            assertEquals(LocalDate.of(2027, 1, 15), Instant.ofEpochMilli(stored).atZone(zone).toLocalDate())
            phone.close()
        }
    }

    @Test fun `tanggal pilihan kasir dipakai, dan kembali ke termin saat pelanggannya diganti`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer(termDays = 7)
        phone.fillCart(PaymentMethod.HUTANG, customer)
        val today = phone.app.uiState.value.businessToday!!
        phone.app.chooseDueDate(today.plusDays(30))
        phone.pay(PaymentMethod.HUTANG)
        assertEquals(30, phone.server.sales.single().command.dueDays)

        phone.fillCart(PaymentMethod.HUTANG, customer)
        assertEquals("pesanan berikutnya memakai termin", today.plusDays(7), phone.app.uiState.value.dueDate)
        phone.app.chooseDueDate(today.plusDays(30))
        phone.app.selectCustomer(customer.copy(id = "sari", paymentTermDays = 0))
        assertEquals(today.plusDays(14), phone.app.uiState.value.dueDate)
        phone.app.selectPaymentMethod(PaymentMethod.TUNAI)
        assertEquals("lunas tidak punya jatuh tempo", null, phone.app.uiState.value.dueDate)
        phone.close()
    }

    @Test fun `tanggal hari ini atau yang sudah lewat tidak dikirim`() = runTest(dispatcher) {
        for (isOffline in listOf(false, true)) {
            val phone = CheckoutPhone(this).also { it.open() }
            val customer = phone.knowCustomer()
            if (isOffline) phone.goOffline()
            phone.fillCart(PaymentMethod.HUTANG, customer)
            phone.app.chooseDueDate(phone.app.uiState.value.businessToday!!)
            phone.pay(PaymentMethod.HUTANG)
            assertEquals(UiText.DynamicString(DUE_DATE_IN_PAST_MESSAGE), phone.app.uiState.value.errorEvent)
            assertEquals(0, phone.localSales() + phone.server.attempts.size)
            assertEquals(1, phone.app.uiState.value.cartItems.size)
            phone.close()
        }
    }

    @Test fun `mengganti jatuh tempo setelah ditolak adalah kiriman baru, bukan kiriman lama`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer()
        phone.fillCart(PaymentMethod.HUTANG, customer)
        phone.server.nextAnswer = RepositoryResult.Error("CREDIT_LIMIT_EXCEEDED", "Melewati batas kredit", 422)
        phone.pay(PaymentMethod.HUTANG)
        phone.app.chooseDueDate(phone.app.uiState.value.businessToday!!.plusDays(7))
        phone.pay(PaymentMethod.HUTANG)
        assertEquals(listOf(14, 7), phone.server.attempts.map { it.dueDays })
        assertEquals(2, phone.server.attempts.map { it.idempotencyKey }.distinct().size)
        phone.close()
    }

    @Test fun `periksa lagi mengirim dan menampilkan jatuh tempo yang sama setelah aplikasi dibuka lagi`() = runTest(dispatcher) {
        val phone = CheckoutPhone(this).also { it.open() }
        val customer = phone.knowCustomer()
        phone.fillCart(PaymentMethod.HUTANG, customer)
        val shown = phone.app.uiState.value.dueDate
        phone.server.losesNextAnswer = true
        phone.pay(PaymentMethod.HUTANG)
        phone.now += 26 * 60 * 60_000L
        phone.restart()

        assertEquals("tanggal yang sudah terkirim, bukan hari ini + 14", shown, phone.app.uiState.value.dueDate)
        phone.pay(PaymentMethod.HUTANG)
        assertEquals(1, phone.server.sales.size)
        assertEquals(listOf(14, 14), phone.server.attempts.map { it.dueDays })
        phone.close()
    }

    @Test fun `catatan dari versi lama terkirim lagi dengan 30 hari seperti semula`() {
        val old = """{"idempotencyKey":"k","items":[{"productId":"p","quantity":"1"}],"paymentMethod":"hutang","amountPaid":"0","receiptIssuedAt":"2026-12-26T09:00:00+07:00"}"""
        val command = CheckoutPersistenceJson.decodeFromString<PersistedCheckoutSubmitCommand>(old).toDomainOrNull("k")!!
        assertEquals(30, command.dueDays)
        assertEquals(LocalDate.of(2027, 1, 25), command.issuedDueDate())
    }
}
