package id.dagara.app.ui.checkout

import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

/** Batas server: jumlah barang paling banyak dua angka di belakang koma. */
internal const val CART_QUANTITY_SCALE = 2

/**
 * Bentuk baku jumlah: tanpa nol di belakang koma dan tanpa notasi pangkat, jadi 2,50 dan 2,5 sama persis, dan 10 tetap
 * ditulis "10". Kunci kiriman ulang memakai tulisan ini; untuk jumlah bulat hasilnya sama dengan versi aplikasi sebelumnya.
 */
internal fun BigDecimal.asCartQuantity(): BigDecimal =
    stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }

internal fun Int.asCartQuantity(): BigDecimal = BigDecimal.valueOf(toLong())

/** "2,5" seperti yang ditulis kasir. */
internal fun BigDecimal.toQuantityText(): String = asCartQuantity().toPlainString().replace('.', ',')

/**
 * Jumlah yang masih muat di stok, dalam satuan berisi [unitFactor] satuan dasar. Permintaan yang muat diterima utuh. Yang
 * tidak muat dikurangi ke bilangan bulat; sisa stok di bawah satu hanya diambil untuk satuan dasar, misalnya 0,5 meter.
 */
internal fun fitQuantityToStock(requested: BigDecimal, availableBase: BigDecimal, unitFactor: BigDecimal): BigDecimal {
    val available = availableBase.coerceAtLeast(BigDecimal.ZERO)
    if (requested.multiply(unitFactor) <= available) return requested.asCartQuantity()
    val whole = available.divide(unitFactor, 0, RoundingMode.DOWN)
    return when {
        whole.signum() > 0 -> whole.asCartQuantity()
        unitFactor.compareTo(BigDecimal.ONE) == 0 -> available.setScale(CART_QUANTITY_SCALE, RoundingMode.DOWN).asCartQuantity()
        else -> BigDecimal.ZERO
    }
}

/** Banyak macam barang; satu produk dengan dua satuan tetap satu macam. */
internal fun List<CartItem>.productKindCount(): Int = distinctBy { it.productId }.size

/** Jumlah bulat ditulis sebagai angka seperti draf versi sebelumnya; yang berkoma sebagai teks supaya tidak bergeser. */
internal object CartQuantitySerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("CartQuantity", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: BigDecimal) {
        val quantity = value.asCartQuantity()
        val whole = if (quantity.scale() == 0) runCatching { quantity.longValueExact() }.getOrNull() else null
        if (whole != null) encoder.encodeLong(whole) else encoder.encodeString(quantity.toPlainString())
    }

    override fun deserialize(decoder: Decoder): BigDecimal {
        val text = (decoder as? JsonDecoder)?.decodeJsonElement()?.jsonPrimitive?.content ?: decoder.decodeString()
        return text.toBigDecimalOrNull()?.asCartQuantity() ?: throw SerializationException("Jumlah barang tidak terbaca")
    }
}
