package id.dagara.app.ui.checkout

import id.dagara.app.ui.common.ReceiptIdentityUi
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class StoreQrisStatusTest {
    @Test fun `tidak ada nomor merchant contoh di aplikasi`() {
        val offenders = File("src/main/java").walkTopDown()
            .filter { it.extension == "kt" && it.readText().contains("1020038829101") }
            .map { it.name }.toList()
        assertEquals(emptyList<String>(), offenders)
    }

    @Test fun `belum diunggah dibedakan dari belum terunduh`() {
        val file = File("qris.img")
        fun status(outlet: String?, url: String?, image: File?) =
            ReceiptIdentityUi(outletId = outlet, qrisUrl = url, qrisFile = image).storeQrisStatus()
        assertEquals(StoreQrisStatus.NOT_UPLOADED, status("o1", null, null))
        assertEquals(StoreQrisStatus.NOT_DOWNLOADED, status("o1", "/qris", null))
        assertEquals(StoreQrisStatus.READY, status("o1", "/qris", file))
        assertEquals("pengaturan belum pernah termuat", StoreQrisStatus.NOT_DOWNLOADED, status(null, null, null))
    }

    @Test fun `draf lama yang memilih QRIS pindah ke Tunai dan Bayar campur ke Transfer`() {
        val draft = CheckoutUiState(selectedPaymentMethod = PaymentMethod.QRIS)
        val state = draft.withStoreQris(StoreQrisStatus.NOT_UPLOADED)
        assertEquals(PaymentMethod.TUNAI, state.selectedPaymentMethod)
        val mixed = CheckoutUiState(selectedPaymentMethod = PaymentMethod.CAMPUR, mixedPayment = MixedPayment(otherMethod = PaymentMethod.QRIS))
            .withStoreQris(StoreQrisStatus.NOT_UPLOADED)
        assertEquals(PaymentMethod.CAMPUR to PaymentMethod.TRANSFER, mixed.selectedPaymentMethod to mixed.mixedPayment.otherMethod)
        assertEquals(PaymentMethod.QRIS, draft.withStoreQris(StoreQrisStatus.NOT_DOWNLOADED).selectedPaymentMethod)
    }

    @Test fun `pesanan QRIS yang belum pasti tidak diubah metodenya`() {
        val state = CheckoutUiState(activeOrderId = "a", uncertainOrderIds = setOf("a"), selectedPaymentMethod = PaymentMethod.QRIS)
        assertEquals(PaymentMethod.QRIS, state.withStoreQris(StoreQrisStatus.NOT_UPLOADED).selectedPaymentMethod)
    }
}
