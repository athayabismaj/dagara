package id.dagara.app.ui.checkout

import id.dagara.app.data.local.customer.CustomerCredit
import id.dagara.app.data.model.Customer
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Sebab tombol selesai belum aktif, untuk setiap cara bayar. */
class PaymentProblemTest {
    private val today = LocalDate.of(2026, 12, 26)
    private val budi = Customer("budi", "Budi", null, null, false, BigDecimal.ZERO, 0, true, "", "")

    private fun state(method: PaymentMethod, total: String = "180930", typed: String = "") = CheckoutUiState(
        selectedPaymentMethod = method, finalTotal = BigDecimal(total), amountPaidInput = typed, isExactCash = false,
        businessToday = today, selectedCustomer = budi, storeQris = StoreQrisStatus.READY,
    )

    @Test fun `tunai harus menutup total, juga dengan titik ribuan`() {
        assertEquals("Isi uang yang diterima", state(PaymentMethod.TUNAI).paymentProblem())
        assertEquals("Uang kurang Rp 130.930", state(PaymentMethod.TUNAI, typed = "50.000").paymentProblem())
        assertNull(state(PaymentMethod.TUNAI, typed = "180930").paymentProblem())
        val paid = state(PaymentMethod.TUNAI, typed = "200.000")
        assertNull(paid.paymentProblem())
        assertEquals(0, BigDecimal("19070").compareTo(paid.changeAmount))
        assertEquals("Isi uang yang diterima", state(PaymentMethod.TUNAI, typed = "200.000,50").paymentProblem())
        assertNull("uang pas", state(PaymentMethod.TUNAI).copy(isExactCash = true).paymentProblem())
    }

    @Test fun `QRIS menunggu gambarnya, transfer langsung bisa`() {
        assertNull(state(PaymentMethod.QRIS).paymentProblem())
        assertEquals("Gambar QRIS belum terunduh", state(PaymentMethod.QRIS).copy(storeQris = StoreQrisStatus.NOT_DOWNLOADED).paymentProblem())
        assertNull(state(PaymentMethod.TRANSFER).paymentProblem())
    }

    @Test fun `tempo dan DP wajib memilih pelanggan dan jatuh tempo setelah hari ini`() {
        listOf(state(PaymentMethod.HUTANG), state(PaymentMethod.DP, typed = "50000")).forEach { credit ->
            assertNull(credit.paymentProblem())
            assertEquals("Pilih pelanggan dulu", credit.copy(selectedCustomer = null).paymentProblem())
            assertEquals("Jatuh tempo harus setelah hari ini", credit.copy(chosenDueDate = today).paymentProblem())
            assertNull(credit.copy(chosenDueDate = today.plusDays(1)).paymentProblem())
        }
    }

    @Test fun `DP di atas nol dan di bawah total`() {
        assertEquals("Isi jumlah DP", state(PaymentMethod.DP).paymentProblem())
        assertEquals("DP harus di bawah total", state(PaymentMethod.DP, typed = "180930").paymentProblem())
        assertNull(state(PaymentMethod.DP, typed = "180929").paymentProblem())
    }

    @Test fun `batas kredit menahan hanya bila server baru saja menjawabnya`() {
        val credit = CustomerCredit("budi", BigDecimal("200000"), BigDecimal("100000"), BigDecimal.ZERO, dataAtMillis = 1, isFresh = true)
        val tempo = state(PaymentMethod.HUTANG).copy(customerCredit = credit)
        assertEquals("Melewati sisa batas kredit", tempo.paymentProblem())
        assertNull(tempo.copy(isOfflineMode = true).paymentProblem())
        assertNull(tempo.copy(customerCredit = credit.copy(isFresh = false)).paymentProblem())
        assertNull("DP cukup besar", state(PaymentMethod.DP, typed = "80930").copy(customerCredit = credit).paymentProblem())
    }

    @Test fun `bayar campur mengisi keduanya dan hanya tunai yang boleh berlebih`() {
        fun mixed(cash: String, other: String, method: PaymentMethod = PaymentMethod.TRANSFER) =
            state(PaymentMethod.CAMPUR, total = "181000").copy(mixedPayment = MixedPayment(cash, other, method))
        assertEquals("Isi jumlah tunai dan transfer", mixed("50000", "").paymentProblem())
        assertEquals("Isi jumlah tunai dan QRIS", mixed("", "50000", PaymentMethod.QRIS).paymentProblem())
        assertEquals("Kurang Rp 70", mixed("50000", "130930").paymentProblem())
        assertEquals("Transfer melebihi total", mixed("50000", "200000").paymentProblem())
        assertEquals("Transfer harus di bawah total", mixed("50000", "181000").paymentProblem())
        val paid = mixed("100000", "100000")
        assertNull(paid.paymentProblem())
        assertEquals(0, BigDecimal("19000").compareTo(paid.changeAmount))
        assertEquals(
            "Gambar QRIS belum terunduh",
            mixed("100000", "81000", PaymentMethod.QRIS).copy(storeQris = StoreQrisStatus.NOT_DOWNLOADED).paymentProblem(),
        )
    }

    @Test fun `total Rp 0 hanya bisa tunai, transfer, atau QRIS`() {
        assertNull(state(PaymentMethod.TUNAI, total = "0", typed = "0").paymentProblem())
        assertEquals("Totalnya Rp 0, jadi uang diterima juga Rp 0", state(PaymentMethod.TUNAI, total = "0", typed = "1").paymentProblem())
        assertNull(state(PaymentMethod.TRANSFER, total = "0").paymentProblem())
        assertEquals("Total Rp 0 tidak bisa dibayar tempo", state(PaymentMethod.HUTANG, total = "0").paymentProblem())
        assertEquals("Isi jumlah DP", state(PaymentMethod.DP, total = "0", typed = "0").paymentProblem())
    }

    @Test fun `kirim dengan armada wajib beralamat, setelah pembayarannya lengkap`() {
        val delivery = state(PaymentMethod.TUNAI, typed = "200000").copy(isDeliveryEnabled = true)
        assertEquals("Isi alamat kirim", delivery.paymentProblem())
        assertEquals("Isi uang yang diterima", delivery.copy(amountPaidInput = "").paymentProblem())
        assertNull(delivery.copy(deliveryAddress = "Jl. Melati 5").paymentProblem())
    }

    @Test fun `referensi transfer dan rekeningnya selalu muat dan pemotongannya diberitahukan`() {
        val long = TransferAccount("x", "Bank Pembangunan Daerah Khusus Ibukota Jakarta Cabang Pembantu Utama", "1234567890", "Toko")
        val state = state(PaymentMethod.TRANSFER).copy(transferAccounts = listOf(long)).withTransferReference("9".repeat(60))
        assertEquals(true, state.isTransferReferenceCut)
        val reference = state.paymentLines()!!.single().reference!!
        assertEquals(state.transferReference, id.dagara.app.data.model.PaymentReference.parse(reference)!!.reference)
        assertEquals("muat di server", true, reference.length <= 100)
        assertEquals(false, state.withTransferReference("12345").isTransferReferenceCut)
    }
}
