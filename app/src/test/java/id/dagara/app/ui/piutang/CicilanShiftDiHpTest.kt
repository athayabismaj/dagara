package id.dagara.app.ui.piutang

import android.app.Application
import id.dagara.app.data.cash.ActiveShiftFinder
import id.dagara.app.data.cash.CashierShiftReader
import id.dagara.app.data.cash.FakeShiftServer
import id.dagara.app.ui.checkout.CheckoutPhone
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Dengan penyimpanan dan pengirim shift yang sungguhan: shift yang dibuka offline dikirim sebelum cicilannya. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CicilanShiftDiHpTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `shift yang hanya ada di HP dikirim dulu lalu cicilan membawa ID servernya`() = runTest(dispatcher) {
        lateinit var phone: CheckoutPhone
        val shifts = FakeShiftServer { phone.now }
        phone = CheckoutPhone(this, shiftServer = shifts)
        phone.open()
        phone.shiftService.openLocalSession("kasir-1", BigDecimal(100_000))
        shifts.isDown = true
        shifts.refusesConnection = true
        val finder = ActiveShiftFinder(phone.shiftRepository, phone.sessions, phone.shiftSender!!::sendOpening, { "01" })
        val payments = ReceivableTestServer(0).apply {
            debtors = listOf(ReceivableTestServer.Debtor("cust-1", "Pak Budi", 100_000L, listOf("TRX-001")))
        }
        val vm = PiutangBayarViewModel(
            "cust-1",
            receivableRepository = payments.repository,
            todayProvider = { LocalDate.of(2026, 12, 28) },
            readShift = CashierShiftReader(finder, phone.shiftService, "kasir-1")::read,
        )
        advanceUntilIdle()
        assertEquals(ReceivingShift.NOT_SENT, vm.uiState.value.shift)

        shifts.isDown = false
        shifts.refusesConnection = false
        vm.refreshShift()
        advanceUntilIdle()
        vm.submit()
        advanceUntilIdle()
        assertTrue("sync-open" in shifts.calls)
        assertEquals(shifts.shifts.single().id, payments.sentPayments.single().getValue("cashSessionId").jsonPrimitive.content)
    }
}
