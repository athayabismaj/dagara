package id.dagara.app.ui.checkout

import id.dagara.app.data.local.checkout.hasTooPreciseUnitFactor
import id.dagara.app.ui.common.numberMeaning
import id.dagara.app.ui.common.readNumber
import id.dagara.app.ui.common.typeNumber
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

/** Isi kolom jumlah setelah satu ketikan. [quantity] `null` selama belum menjadi jumlah; keranjang memakai yang sebelumnya. */
internal data class TypedQuantity(
    val text: String,
    val quantity: BigDecimal?,
    val message: String? = null,
    /** Arti tulisan yang memakai titik, misalnya "Dibaca 1.500 (seribu lima ratus)."; bukan kesalahan. */
    val meaning: String? = null,
)

/**
 * Membaca ketikan di kolom jumlah dengan aturan angka yang sama untuk seluruh aplikasi ([typeNumber]). Ketikan yang tidak
 * terbaca ditolak seluruhnya, tidak pernah dibuang sebagian: "2;5" tidak boleh menjadi 25.
 */
internal fun typeQuantity(previous: String, typed: String, unitFactor: BigDecimal, baseUnitName: String): TypedQuantity {
    val number = typeNumber(previous, typed, MAX_WHOLE_DIGITS, CART_QUANTITY_SCALE)
    val read = readQuantity(number.text, unitFactor, baseUnitName)
    return if (number.message == null) read else read.copy(message = number.message)
}

/** Jumlah dalam satuan dasar juga dibatasi server dua angka di belakang koma, misalnya 0,33 roll isi 2,5 meter. */
private fun readQuantity(text: String, unitFactor: BigDecimal, baseUnitName: String): TypedQuantity {
    val quantity = readNumber(text)?.takeIf { it.signum() > 0 }?.asCartQuantity() ?: return TypedQuantity(text, null)
    if (quantity.hasValidBaseQuantity(unitFactor)) return TypedQuantity(text, quantity, meaning = numberMeaning(text))
    if (hasTooPreciseUnitFactor(unitFactor)) {
        return TypedQuantity(text, null, "Isi satuan ini belum bisa dihitung. Pakai satuan $baseUnitName.")
    }
    val base = quantity.multiply(unitFactor).toQuantityText()
    return TypedQuantity(text, null, "Jumlah ini sama dengan $base $baseUnitName. Paling banyak 2 angka di belakang koma.")
}

internal fun BigDecimal.hasValidBaseQuantity(unitFactor: BigDecimal): Boolean =
    multiply(unitFactor).asCartQuantity().scale() <= CART_QUANTITY_SCALE

private const val MAX_WHOLE_DIGITS = 7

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

/** Harga satu satuan berisi [unitFactor] satuan dasar, dibulatkan ke rupiah seperti di server. */
internal fun BigDecimal.unitPriceFor(unitFactor: BigDecimal): BigDecimal = multiply(unitFactor).setScale(0, RoundingMode.HALF_UP)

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
