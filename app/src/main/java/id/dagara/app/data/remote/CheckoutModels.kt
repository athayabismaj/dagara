package id.dagara.app.data.remote

import kotlinx.serialization.Serializable

/** Masih dipakai antrean offline lama (11b-2 akan memigrasikan ke `/api/v1/sync`). */
@Serializable
data class CheckoutPaymentLineRequestDto(
    val method: String,
    val amount: String,
    val reference: String? = null
)

@Serializable
data class DiscountRequestDto(
    val type: String,
    val value: String
)
