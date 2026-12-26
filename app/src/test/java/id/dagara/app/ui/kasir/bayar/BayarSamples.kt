package id.dagara.app.ui.kasir.bayar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import id.dagara.app.data.local.customer.CustomerCredit
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.DiscountType
import id.dagara.app.ui.checkout.CartItem
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.MixedPayment
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.StoreQrisStatus
import id.dagara.app.ui.checkout.TransferAccount
import id.dagara.app.ui.checkout.recalculateCheckoutState
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal val sampleNow: Instant = Instant.parse("2026-12-26T03:30:00Z")
internal val sampleZone: ZoneId = ZoneId.of("Asia/Jakarta")
internal val sampleFleet = listOf("Pick-up toko", "Truk engkel")

internal val sampleAccounts = listOf(
    TransferAccount("bca", "BCA", "123 456 7890", "PT Dagara Bangunan"),
    TransferAccount("mandiri", "Mandiri", "137 00 1234 5678", "PT Dagara Bangunan"),
)

private val cipta = Customer("2", "CV Cipta Griya Sejahtera", "0812-5505-1005", "Jl. Melati 5", true, BigDecimal.ZERO, 0, true, "", "")

private val cart = listOf(
    CartItem("2", "Baja Ringan Kanal C75 0.75mm 6m", BigDecimal("105000"), BigDecimal("12"), unitName = "Batang", cartItemId = "2"),
    CartItem("3", "Kabel NYM 2x1.5", BigDecimal("9500"), BigDecimal("2.5"), unitName = "Meter", cartItemId = "3"),
)

/** Total Rp 1.369.100 tunai, Rp 1.369.074 selain tunai. */
internal fun samplePayment(method: PaymentMethod = PaymentMethod.TUNAI): CheckoutUiState = CheckoutUiState(
    activeOrderId = "o", hasActiveCashSession = true, taxEnabled = true, taxRate = BigDecimal("11"), cashRoundingUnit = 100, selectedPaymentMethod = method,
    businessToday = LocalDate.of(2026, 12, 26), storeQris = StoreQrisStatus.READY, transferAccounts = sampleAccounts,
    selectedCustomer = cipta.takeIf { method == PaymentMethod.HUTANG || method == PaymentMethod.DP },
    isExactCash = method == PaymentMethod.TUNAI,
).recalculateCheckoutState(cart, CheckoutDiscount(DiscountType.FIXED_AMOUNT, BigDecimal("50350")))

internal fun sampleMixed(other: PaymentMethod = PaymentMethod.TRANSFER, cash: String = "500000", rest: String = "900000") =
    samplePayment(PaymentMethod.CAMPUR).copy(mixedPayment = MixedPayment(cash, rest, other))

internal fun CheckoutUiState.withCredit(limit: String, outstanding: String, unsent: String = "0", isFresh: Boolean = true) = copy(
    customerCredit = CustomerCredit(
        "2", BigDecimal(limit), BigDecimal(outstanding), BigDecimal(unsent), dataAtMillis = sampleNow.toEpochMilli() - 1_200_000, isFresh = isFresh,
    ),
)

internal fun CheckoutUiState.withDelivery() = copy(
    isDeliveryEnabled = true, deliveryFleet = "Pick-up toko", deliveryAddress = "Jl. Melati 5, belakang masjid",
    deliveryRecipientPhone = "0812-5505-1005", deliveryFeeInput = "75000", deliveryFee = BigDecimal("75000"),
)

/** Kotak-kotak pengganti QRIS; bukan kode yang bisa dibayar. */
internal fun sampleQris(): Bitmap = Bitmap.createBitmap(210, 210, Bitmap.Config.ARGB_8888).also { bitmap ->
    val canvas = Canvas(bitmap).apply { drawColor(Color.WHITE) }
    val black = Paint().apply { color = Color.BLACK }
    for (x in 0 until 21) for (y in 0 until 21) {
        if ((x * 7 + y * 5 + x * y) % 3 == 0) canvas.drawRect(x * 10f, y * 10f, x * 10f + 10, y * 10f + 10, black)
    }
}
