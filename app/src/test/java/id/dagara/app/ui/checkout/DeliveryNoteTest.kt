package id.dagara.app.ui.checkout

import id.dagara.app.data.printer.DeliveryOrderFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

/** Yang diketik kasir di Kirim dengan armada harus utuh sampai ke surat jalan. */
class DeliveryNoteTest {
    @Test fun `tanda pemisah di alamat dan catatan tidak memotong surat jalan`() {
        val state = CheckoutUiState(
            isDeliveryEnabled = true,
            deliveryFee = 25_000.toBigDecimal(),
            deliveryAddress = "Jl. Melati 5 | Blok C, dekat masjid",
            deliveryFleet = "Pick up",
            deliveryRecipientPhone = "0812345",
            deliverySpecialInstructions = "Turunkan di belakang | jangan di jalan",
        )
        val read = DeliveryOrderFormatter.parseDeliveryInfo(checkoutCustomerNote(state, ""))
        assertEquals("Jl. Melati 5, Blok C, dekat masjid", read.address)
        assertEquals("Turunkan di belakang, jangan di jalan", read.specialInstructions)
        assertEquals("0812345", read.recipientPhone)
        assertEquals("Rp 25000", read.deliveryFeeText)
    }

    @Test fun `kata yang mirip label di alamat tidak tertukar dengan isian lain`() {
        val state = CheckoutUiState(
            isDeliveryEnabled = true,
            deliveryAddress = "Gudang B, Telp: tanya satpam",
            deliveryRecipientPhone = "0812345",
        )
        val read = DeliveryOrderFormatter.parseDeliveryInfo(checkoutCustomerNote(state, ""))
        assertEquals("Gudang B, Telp: tanya satpam", read.address)
        assertEquals("0812345", read.recipientPhone)
    }
}
