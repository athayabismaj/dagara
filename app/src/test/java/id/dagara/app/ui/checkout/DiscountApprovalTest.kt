package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.DiscountType
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Persetujuan pemilik menempel pada isi keranjang, dan "Setujui" tidak pernah mengirim transaksi. */
@OptIn(ExperimentalCoroutinesApi::class)
class DiscountApprovalTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = FakeCheckoutServer().apply { requiresApproval = true }
    private var now = 1_000_000L
    private val palletized = posProduct("A").copy(secondaryUnitId = "u2", secondaryUnitName = "dus", secondaryUnitFactor = BigDecimal("2"))
    private val fifteen = CheckoutDiscount(DiscountType.PERCENTAGE, BigDecimal("15"))
    private val contractor = Customer(
        id = "c-1", name = "Budi", phone = null, address = null, isContractor = false, creditLimit = BigDecimal.ZERO,
        paymentTermDays = 0, isActive = true, createdAt = "", updatedAt = "",
    )

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.openApp() = CheckoutViewModel(
        checkoutRepository = server,
        inventoryRepository = FakeStockServer(stockOf("A")),
        customerRepository = FakeScanCustomers(),
        cashReconciliationRepository = FakeOpenShift(),
        clockMillis = { now },
    ).also { advanceUntilIdle() }

    private val CheckoutViewModel.state get() = uiState.value

    private fun grantFor(request: DiscountApprovalRequest) = ManagerApprovalGrant(
        approvalId = "izin-${request.attemptId}", action = ManagerApprovalAction.DISCOUNT_OVERRIDE,
        resourceType = ManagerApprovalResourceType.TRANSACTION, resourceId = request.attemptId, status = ManagerApprovalStatus.APPROVED,
        createdAt = "2026-12-26T08:00:00Z", expiresAt = "2026-12-26T08:05:00Z",
    )

    private fun TestScope.approve(vm: CheckoutViewModel) {
        advanceUntilIdle()
        val request = vm.state.approvalRequest!!
        vm.approveDiscount(request, grantFor(request))
        advanceUntilIdle()
    }

    private fun TestScope.approvedCart(): CheckoutViewModel = openApp().also { vm ->
        repeat(2) { vm.addProduct(palletized) }
        vm.setItemDiscount("id-A", fifteen)
        approve(vm)
        assertNotNull(vm.state.validApproval(now))
    }

    @Test fun `diskon di atas batas baru terpasang setelah disetujui, dan transaksi tidak terkirim`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(palletized)
        vm.setItemDiscount("id-A", fifteen)
        advanceUntilIdle()
        assertEquals(10_000L, vm.state.finalTotal.toLong())
        assertEquals("Diskon 15%", vm.state.approvalRequest!!.title)
        assertEquals(1_500L, vm.state.approvalRequest!!.amount)

        approve(vm)

        assertEquals(8_500L, vm.state.finalTotal.toLong())
        assertNull(vm.state.approvalRequest)
        assertTrue(server.attempts.isEmpty())
    }

    @Test fun `ditolak pemilik berarti diskon tidak terpasang`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(palletized)
        vm.setItemDiscount("id-A", fifteen)
        advanceUntilIdle()
        vm.dismissDiscountApproval()
        assertEquals(10_000L, vm.state.finalTotal.toLong())
        assertNull(vm.state.discountOf(DiscountTarget.Item("id-A")))
    }

    @Test fun `setiap perubahan isi keranjang menggugurkan persetujuan`() = runTest(dispatcher) {
        val changes = mapOf<String, (CheckoutViewModel) -> Unit>(
            "jumlah" to { it.typeCartQuantity("id-A", BigDecimal("2.5")) },
            "barang baru" to { it.addProduct(posProduct("B")) },
            "satuan" to { it.toggleCartItemUnit("id-A", toSecondary = true) },
            "diskon nota" to { it.setItemDiscount("id-A", null) },
            "pelanggan" to { it.selectCustomer(contractor) },
        )
        changes.forEach { (name, change) ->
            val vm = approvedCart()
            change(vm)
            advanceUntilIdle()
            assertNull(name, vm.state.validApproval(now))
        }
    }

    @Test fun `cara bayar dan catatan tidak menggugurkan persetujuan`() = runTest(dispatcher) {
        val vm = approvedCart()
        vm.selectPaymentMethod(PaymentMethod.TRANSFER)
        vm.setItemNote("id-A", "potong")
        assertNotNull(vm.state.validApproval(now))
    }

    @Test fun `isi yang kembali sama masih memakai persetujuan yang sama`() = runTest(dispatcher) {
        val vm = approvedCart()
        vm.updateCartQuantity("id-A", 3)
        assertNull(vm.state.validApproval(now))
        vm.updateCartQuantity("id-A", 2)
        assertNotNull(vm.state.validApproval(now))
    }

    @Test fun `saat membayar yang dikirim pratinjau yang disetujui`() = runTest(dispatcher) {
        val vm = approvedCart()
        val approved = vm.state.discountApproval!!
        vm.refreshPaymentPreview()
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("20000"))
        advanceUntilIdle()
        val sent = server.sales.single().command
        assertEquals(approved.attemptId, sent.checkoutAttemptId)
        assertEquals(approved.approvalId, sent.managerApprovalId)
        assertNotEquals("attempt-${server.previews.size}", sent.checkoutAttemptId)
        assertNull(vm.state.discountApproval)
    }

    @Test fun `persetujuan kedaluwarsa diminta lagi saat membayar dan diskonnya tetap`() = runTest(dispatcher) {
        val vm = approvedCart()
        now += 5 * 60_000L
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("20000"))
        advanceUntilIdle()
        assertTrue(server.attempts.isEmpty())
        assertNotNull(vm.state.approvalRequest)
        assertEquals(fifteen, vm.state.discountOf(DiscountTarget.Item("id-A")))

        approve(vm)
        assertTrue(server.attempts.isEmpty())
        vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("20000"))
        advanceUntilIdle()
        assertEquals(1, server.sales.size)
    }

    @Test fun `server yang menggugurkan persetujuan membuatnya diminta lagi`() = runTest(dispatcher) {
        listOf("DISCOUNT_ATTEMPT_EXPIRED", "DISCOUNT_ATTEMPT_MISMATCH", "DISCOUNT_ATTEMPT_ALREADY_USED", "MANAGER_APPROVAL_EXPIRED").forEach { code ->
            val vm = approvedCart()
            server.nextAnswer = RepositoryResult.Error(code, "ditolak", httpStatus = 409)
            vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("20000"))
            advanceUntilIdle()
            assertNull(code, vm.state.discountApproval)
            assertEquals(code, fifteen, vm.state.discountOf(DiscountTarget.Item("id-A")))
            vm.prepareCheckout(PaymentMethod.TUNAI, BigDecimal("20000"))
            advanceUntilIdle()
            assertNotNull(code, vm.state.approvalRequest)
        }
    }

    @Test fun `keranjang yang berubah saat pemilik mengetik PIN tidak ikut disetujui`() = runTest(dispatcher) {
        val vm = openApp()
        vm.addProduct(palletized)
        vm.setItemDiscount("id-A", fifteen)
        advanceUntilIdle()
        val request = vm.state.approvalRequest!!
        vm.addProduct(palletized)
        vm.approveDiscount(request, grantFor(request))
        assertNull(vm.state.discountApproval)
        assertEquals(20_000L, vm.state.finalTotal.toLong())
        assertTrue(vm.state.errorEvent.toString().contains("berubah"))
    }

    @Test fun `lanjut bayar meminta persetujuan dulu lalu membuka pembayaran`() = runTest(dispatcher) {
        val vm = approvedCart()
        val opened = mutableListOf<CheckoutEvent>()
        backgroundScope.launch { vm.checkoutEvents.collect(opened::add) }
        runCurrent()
        vm.updateCartQuantity("id-A", 3)
        vm.continueToPayment()
        advanceUntilIdle()
        assertTrue(opened.isEmpty())
        approve(vm)
        runCurrent()
        assertEquals(listOf<CheckoutEvent>(CheckoutEvent.OpenPayment), opened)
        assertTrue(server.attempts.isEmpty())
    }

    @Test fun `persetujuan ikut saat ditahan dan dimuat, tetapi tidak pernah masuk draf`() = runTest(dispatcher) {
        val vm = approvedCart()
        assertFalse(CheckoutCartDraftCodec.encodeActiveCart(vm.state)!!.contains("izin-"))
        vm.holdCurrentCart("Pak Budi")
        assertFalse(CheckoutCartDraftCodec.encodeHeldCarts(vm.state.heldCarts)!!.contains("izin-"))
        vm.resumeHeldCart(vm.state.heldCarts.single().id)
        assertNotNull(vm.state.validApproval(now))
    }

    @Test fun `jam HP yang salah tidak membuat persetujuan langsung kedaluwarsa`() {
        val request = DiscountApprovalRequest("a", "2026-12-26T08:03:00Z", "f", null, false, "", "", 0, BigDecimal.TEN)
        assertEquals(180_000L, approvalExpiry(grantFor(request), request.attemptExpiresAt, 0))
        assertEquals(300_000L, approvalExpiry(grantFor(request), "tidak terbaca", 0))
    }

    // Sisa batas untuk seluruh nota.

    private fun nota(limitPct: String, vararg items: CartItem, discount: CheckoutDiscount? = null) =
        CheckoutUiState(cashierDiscountLimitPct = BigDecimal(limitPct)).recalculateCheckoutState(items.toList(), discount)

    private fun line(sku: String, price: Long, discount: CheckoutDiscount? = null) =
        CartItem(productId = sku, productName = sku, unitPrice = price.toBigDecimal(), quantity = BigDecimal.ONE, discountRequest = discount)

    private fun rupiah(value: Long) = CheckoutDiscount(DiscountType.FIXED_AMOUNT, value.toBigDecimal())

    @Test fun `sisa diskon tanpa persetujuan dihitung dari seluruh nota`() {
        val first = DiscountTarget.Item("A")
        assertEquals("satu barang", 10_000L, nota("10", line("A", 100_000)).remainingDiscountWithoutApproval(first))
        assertEquals(
            "barang lain sudah didiskon", 12_500L,
            nota("10", line("A", 100_000), line("B", 100_000, rupiah(7_500))).remainingDiscountWithoutApproval(first),
        )
        assertEquals(
            "diskon nota ikut mengurangi", 5_000L,
            nota("10", line("A", 100_000), discount = rupiah(5_000)).remainingDiscountWithoutApproval(first),
        )
        assertEquals(
            "untuk diskon nota", 12_500L,
            nota("10", line("A", 100_000, rupiah(7_500)), line("B", 100_000)).remainingDiscountWithoutApproval(DiscountTarget.Nota),
        )
        assertEquals("batas 0", 0L, nota("0", line("A", 100_000)).remainingDiscountWithoutApproval(first))
        assertEquals(
            "sisa habis", 0L,
            nota("10", line("A", 100_000), line("B", 100_000, rupiah(20_000))).remainingDiscountWithoutApproval(first),
        )
        assertEquals(
            "diskonnya sendiri tidak dihitung", 10_000L,
            nota("10", line("A", 100_000, rupiah(9_000))).remainingDiscountWithoutApproval(first),
        )
    }

    @Test fun `tepat di sisa batas belum butuh persetujuan, lebih seribu sudah`() {
        val base = nota("10", line("A", 100_000), line("B", 100_000, rupiah(7_500)))
        val left = base.remainingDiscountWithoutApproval(DiscountTarget.Item("A"))
        assertFalse(base.withDiscountChange(DiscountChange(DiscountTarget.Item("A"), rupiah(left))).needsApproval(0))
        assertTrue(base.withDiscountChange(DiscountChange(DiscountTarget.Item("A"), rupiah(left + 1_000))).needsApproval(0))
    }
}
