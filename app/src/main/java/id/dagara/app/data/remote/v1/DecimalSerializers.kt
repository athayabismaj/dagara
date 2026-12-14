package id.dagara.app.data.remote.v1

import java.math.BigDecimal
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * Desimal yang dikirim backend Go bisa berupa string (`"10.25"`, shopspring decimal) atau
 * angka JSON (`11`, float64 pengaturan). Serializer ini menerima keduanya dan selalu
 * mengirim string agar presisi tidak hilang (Go `decimal.Decimal` menerima string).
 */
object FlexibleDecimalSerializer : KSerializer<BigDecimal> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("dagara.FlexibleDecimal", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): BigDecimal {
        if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            if (element is JsonNull) return BigDecimal.ZERO
            val primitive = element as? JsonPrimitive ?: return BigDecimal.ZERO
            return primitive.content.trim().toBigDecimalOrNull() ?: BigDecimal.ZERO
        }
        return decoder.decodeString().trim().toBigDecimalOrNull() ?: BigDecimal.ZERO
    }

    override fun serialize(encoder: Encoder, value: BigDecimal) {
        encoder.encodeString(value.toPlainString())
    }
}
