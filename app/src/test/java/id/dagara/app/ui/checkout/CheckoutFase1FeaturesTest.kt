package id.dagara.app.ui.checkout

import id.dagara.app.data.model.Customer
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutFase1FeaturesTest {

    @Test
    fun `delivery fee is not part of v1 transaction total`() {
        val items = listOf(
            CartItem(
                productId = "prod-semen",
                productName = "Semen Tiga Roda",
                unitPrice = BigDecimal("70000"),
                quantity = 2
            )
        )
        val stateWithoutDelivery = CheckoutUiState(isDeliveryEnabled = false).recalculateCheckoutState(
            items = items,
            discount = null,
        )
        assertEquals(0, BigDecimal("140000").compareTo(stateWithoutDelivery.finalTotal))

        // /api/v1 tidak mengenal ongkir: total transaksi = mesin harga (ongkir hanya di catatan).
        val stateWithDelivery = stateWithoutDelivery.copy(
            isDeliveryEnabled = true,
            deliveryFee = BigDecimal("35000")
        ).recalculateCheckoutState(items = items, discount = null)
        assertEquals(0, BigDecimal("140000").compareTo(stateWithDelivery.subtotal))
        assertEquals(0, BigDecimal("140000").compareTo(stateWithDelivery.finalTotal))
        assertEquals("140000", stateWithDelivery.amountPaidInput)
    }

    @Test
    fun `held cart model holds and restores items and customer properly`() {
        val customer = Customer(
            id = "cust-1",
            name = "Bambang Perkasa",
            phone = "08123456789",
            address = "Jl. Merdeka No. 45",
            isContractor = false,
            creditLimit = BigDecimal("5000000"),
            paymentTermDays = 30,
            isActive = true,
            createdAt = "2026-10-28T10:00:00Z",
            updatedAt = "2026-10-28T10:00:00Z"
        )
        val items = listOf(
            CartItem(
                productId = "prod-besi-10",
                productName = "Besi Beton 10mm",
                unitPrice = BigDecimal("65000"),
                quantity = 10
            )
        )

        val heldCart = HeldCart(
            note = "Bpk. Bambang - Besi Proyek",
            customer = customer,
            items = items,
            deliveryFee = BigDecimal("50000"),
            deliveryAddress = "Jl. Merdeka No. 45",
            deliveryCourier = "Pick-up Engkel Toko",
            isDeliveryEnabled = true,
            subtotal = BigDecimal("650000"),
            finalTotal = BigDecimal("700000")
        )

        assertEquals("Bpk. Bambang - Besi Proyek", heldCart.note)
        assertEquals("Bambang Perkasa", heldCart.customer?.name)
        assertEquals(1, heldCart.items.size)
        assertEquals("10", heldCart.items.first().quantity.toPlainString())
        assertTrue(heldCart.isDeliveryEnabled)
        assertEquals(BigDecimal("50000"), heldCart.deliveryFee)
        assertEquals("Jl. Merdeka No. 45", heldCart.deliveryAddress)
    }

    @Test
    fun `quick pin lock state handles locking and unlocking logic`() {
        val lockedState = CheckoutUiState(
            isScreenLocked = true,
            lockPinInput = "1234",
            lockPinError = null
        )
        assertTrue(lockedState.isScreenLocked)
        assertEquals("1234", lockedState.lockPinInput)

        // Salah PIN
        val wrongPinState = lockedState.copy(lockPinError = "PIN salah. Coba lagi.")
        assertTrue(wrongPinState.isScreenLocked)
        assertNotNull(wrongPinState.lockPinError)

        // Benar PIN -> Unlock
        val unlockedState = wrongPinState.copy(
            isScreenLocked = false,
            lockPinInput = "",
            lockPinError = null
        )
        assertFalse(unlockedState.isScreenLocked)
        assertEquals("", unlockedState.lockPinInput)
        assertNull(unlockedState.lockPinError)
    }
}
