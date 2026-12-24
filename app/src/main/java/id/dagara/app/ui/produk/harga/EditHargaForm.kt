package id.dagara.app.ui.produk.harga

import id.dagara.app.data.costing.ProductMargin
import id.dagara.app.data.model.CatalogDiscount
import id.dagara.app.data.model.PricingTier
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductCostChange
import id.dagara.app.data.model.ProductPricing
import id.dagara.app.data.model.ProductPricingUpdate
import id.dagara.app.domain.pricing.PricingSettings
import id.dagara.app.ui.keuangan.formatRupiahFull
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.Serializable

internal const val MAX_TIERS = 10
internal const val MAX_REASON = 500
private const val MAX_MONEY_DIGITS = 12
private const val MAX_QTY_DIGITS = 9

@Serializable
internal enum class DiscountKind(val label: String, val apiValue: String?) {
    NONE("Tidak ada", null),
    PERCENT("Persen", "PERCENTAGE"),
    NOMINAL("Nominal", "FIXED_AMOUNT"),
}

/** [id] hanya pengenal baris di layar. */
@Serializable
internal data class TierInput(val id: Int, val minQty: String, val price: String)

/** Isian apa adanya: rupiah berupa angka saja, jumlah dan persen boleh memakai koma. */
@Serializable
internal data class PriceForm(
    /** Kosong = harga beli belum diisi. */
    val cost: String,
    val costReason: String = "",
    val retail: String,
    /** Kosong = ikut harga retail. */
    val contractor: String,
    val discountKind: DiscountKind,
    val discountValue: String,
    val tiers: List<TierInput>,
) {
    val costValue: Long get() = cost.money() ?: 0L
    val retailValue: Long? get() = retail.money()
    val contractorValue: Long? get() = contractor.money()?.takeIf { it > 0L }
    val discount: CatalogDiscount?
        get() {
            val type = discountKind.apiValue ?: return null
            val value = discountValue.decimal()?.takeIf { it.signum() > 0 } ?: return null
            return CatalogDiscount(type, value)
        }
}

/** Data server yang menjadi dasar isian; ikut disimpan supaya layar bisa dipulihkan tanpa memuat ulang. */
@Serializable
internal data class PriceBase(
    val updatedAt: String,
    val name: String,
    val sku: String,
    val category: String,
    val unit: String,
    val photoUrl: String? = null,
    /** Harga setelah diskon yang berlaku di kasir sekarang. */
    val currentPrice: Long,
    /** `null` = server tidak mengirim harga beli, jadi tidak bisa diubah. */
    val cost: Long?,
    val form: PriceForm,
)

internal fun ProductCatalogDetail.toPriceBase(): PriceBase {
    val kind = DiscountKind.entries.firstOrNull { it.apiValue != null && it.apiValue == product.catalogDiscountType }
    val discount = product.catalogDiscountValue?.takeIf { kind != null && it.signum() > 0 }
    val cost = stock?.avgCost
    return PriceBase(
        updatedAt = updatedAt,
        name = product.productName,
        sku = product.sku,
        category = product.categoryName,
        unit = product.unitName.trim().ifEmpty { "satuan" },
        photoUrl = product.photoUrl,
        currentPrice = retail?.price ?: (product.priceRetail - product.discount).rupiah(),
        cost = cost,
        form = PriceForm(
            cost = cost.toInput(),
            retail = product.priceRetail.rupiah().toString(),
            contractor = product.priceContractor.rupiah().toInput(),
            discountKind = if (discount != null) kind!! else DiscountKind.NONE,
            discountValue = discount?.toInput().orEmpty(),
            // Urutan naik supaya nomor tingkat di layar sama dengan `tierIndex` dari server.
            tiers = product.priceTiers.sortedBy { it.minQty }.mapIndexed { index, tier ->
                TierInput(index + 1, tier.minQty.toInput(), tier.unitPrice.rupiah().toString())
            },
        ),
    )
}

private fun BigDecimal.rupiah(): Long = setScale(0, RoundingMode.HALF_UP).toLong()
private fun Long?.toInput(): String = this?.takeIf { it > 0L }?.toString().orEmpty()
internal fun BigDecimal.toInput(): String =
    if (signum() == 0) "0" else stripTrailingZeros().toPlainString().replace('.', ',')

private fun String.money(): Long? = toLongOrNull()
internal fun String.decimal(): BigDecimal? = trimEnd(',').replace(',', '.').toBigDecimalOrNull()

/** Rupiah: angka saja, tanpa nol di depan. */
internal fun cleanMoney(input: String): String {
    val digits = input.filter { it in '0'..'9' }.take(MAX_MONEY_DIGITS)
    return digits.trimStart('0').ifEmpty { if (digits.isEmpty()) "" else "0" }
}

/** Jumlah atau persen: angka dengan satu koma dan paling banyak [maxFraction] angka di belakangnya. */
internal fun cleanDecimal(input: String, maxDigits: Int = MAX_QTY_DIGITS, maxFraction: Int = 2): String {
    val allowed = input.replace('.', ',').filter { it in '0'..'9' || it == ',' }
    val whole = allowed.substringBefore(',').take(maxDigits).trimStart('0')
    if (',' !in allowed) return whole.ifEmpty { if (allowed.isEmpty()) "" else "0" }
    return whole.ifEmpty { "0" } + "," + allowed.substringAfter(',').replace(",", "").take(maxFraction)
}

internal fun PriceForm.withNewTier(): PriceForm {
    if (tiers.size >= MAX_TIERS) return this
    val last = tiers.lastOrNull()?.minQty?.decimal()
    val minQty = if (last != null && last.signum() > 0) last.multiply(BigDecimal(2)) else BigDecimal.TEN
    return copy(tiers = tiers + TierInput((tiers.maxOfOrNull { it.id } ?: 0) + 1, minQty.toInput(), ""))
}

/** [isMissing] = belum diisi: cukup diberi petunjuk, belum perlu ditandai merah. */
internal data class FieldIssue(val message: String, val isMissing: Boolean = false)

internal data class TierIssue(val minQty: FieldIssue? = null, val price: FieldIssue? = null)

internal data class PriceFormCheck(
    val reason: FieldIssue? = null,
    val retail: FieldIssue? = null,
    val discount: FieldIssue? = null,
    val tiers: List<TierIssue> = emptyList(),
) {
    val isValid: Boolean get() = firstBlocker == null

    val hasErrors: Boolean
        get() = (listOf(reason, retail, discount) + tiers.flatMap { listOf(it.minQty, it.price) })
            .any { it != null && !it.isMissing }

    /** Yang pertama perlu dibetulkan, untuk petunjuk di bilah bawah. */
    val firstBlocker: String?
        get() = when {
            reason != null -> reason.message
            retail != null -> retail.message
            else -> tierBlocker ?: discount?.message
        }

    private val tierBlocker: String?
        get() {
            val index = tiers.indexOfFirst { it.minQty != null || it.price != null }
            if (index < 0) return null
            val missing = listOfNotNull(tiers[index].minQty, tiers[index].price).all { it.isMissing }
            return if (missing) "Lengkapi Tingkat ${index + 1} atau hapus." else "Betulkan Tingkat ${index + 1}."
        }
}

/** Aturan yang sama dengan server, diperiksa sejak layar dibuka supaya data lama yang salah langsung terlihat. */
internal fun checkPriceForm(form: PriceForm, base: PriceBase): PriceFormCheck {
    val retail = form.retailValue
    return PriceFormCheck(
        reason = if (isCostChanged(form, base) && form.costReason.trim().length < 3) {
            FieldIssue("Tulis alasan mengubah harga beli.", isMissing = true)
        } else {
            null
        },
        retail = when {
            retail == null -> FieldIssue("Isi harga retail.")
            retail <= 0L -> FieldIssue("Harga retail harus lebih dari Rp 0.")
            else -> null
        },
        discount = discountIssue(form),
        tiers = form.tiers.mapIndexed { index, tier -> tierIssue(form, index, tier, base.unit) },
    )
}

private fun tierIssue(form: PriceForm, index: Int, tier: TierInput, unit: String): TierIssue {
    val previous = form.tiers.getOrNull(index - 1)
    val minQty = tier.minQty.decimal()
    val previousQty = previous?.minQty?.decimal()
    val price = tier.price.money()
    val previousPrice = previous?.price?.money()
    val retail = form.retailValue
    return TierIssue(
        minQty = when {
            minQty == null -> FieldIssue("Isi jumlahnya.", isMissing = true)
            minQty <= BigDecimal.ONE -> FieldIssue("Harus lebih dari 1 $unit.")
            previousQty != null && minQty <= previousQty ->
                FieldIssue("Harus lebih dari Tingkat $index (${previousQty.toInput()} $unit).")
            else -> null
        },
        price = when {
            price == null -> FieldIssue("Isi harganya.", isMissing = true)
            price <= 0L -> FieldIssue("Harus lebih dari Rp 0.")
            retail != null && retail > 0L && price >= retail -> FieldIssue("Harus di bawah harga retail ${rp(retail)}.")
            previousPrice != null && price >= previousPrice ->
                FieldIssue("Harus lebih murah dari Tingkat $index (${rp(previousPrice)}).")
            else -> null
        },
    )
}

private fun discountIssue(form: PriceForm): FieldIssue? {
    if (form.discountKind == DiscountKind.NONE) return null
    val value = form.discountValue.decimal() ?: return FieldIssue("Isi besar diskonnya, atau pilih Tidak ada.", isMissing = true)
    if (form.discountKind == DiscountKind.PERCENT) {
        val inRange = value >= BigDecimal.ONE && value <= BigDecimal(99)
        return if (inRange) null else FieldIssue("Diskon harus 1% sampai 99%.")
    }
    if (value.signum() <= 0) return FieldIssue("Diskon harus lebih dari Rp 0.")
    val (label, lowest) = lowestPrice(form) ?: return null
    return if (value >= BigDecimal.valueOf(lowest)) {
        FieldIssue("Diskon harus di bawah harga terendah, ${rp(lowest)} ($label).")
    } else {
        null
    }
}

private fun lowestPrice(form: PriceForm): Pair<String, Long>? = buildList {
    form.retailValue?.let { add("retail" to it) }
    form.contractorValue?.let { add("kontraktor" to it) }
    form.tiers.forEachIndexed { index, tier -> tier.price.money()?.let { add("Tingkat ${index + 1}" to it) } }
}.filter { it.second > 0L }.minByOrNull { it.second }

internal fun isCostChanged(form: PriceForm, base: PriceBase): Boolean = base.cost != null && form.costValue != base.cost

private fun PriceForm.tierPrices(): Map<String, Long?> =
    tiers.associate { (it.minQty.decimal()?.toInput() ?: "kosong-${it.id}") to it.price.money() }

/** Jumlah harga yang berbeda dari data server; satu tingkat grosir dihitung satu. */
internal fun countChanges(form: PriceForm, base: PriceBase): Int {
    val old = base.form.tierPrices()
    val new = form.tierPrices()
    val tiers = (old.keys + new.keys).count { it !in old || it !in new || old[it] != new[it] }
    return tiers + listOf(
        isCostChanged(form, base),
        form.retailValue != base.form.retailValue,
        form.contractorValue != base.form.contractorValue,
        !sameDiscount(form, base.form),
    ).count { it }
}

/** Ada isian yang akan hilang bila layar ditutup, termasuk yang belum lengkap. */
internal fun hasUnsavedInput(form: PriceForm, base: PriceBase): Boolean =
    countChanges(form, base) > 0 || form.discountKind != base.form.discountKind

internal fun sameDiscount(a: PriceForm, b: PriceForm): Boolean {
    val x = a.discount
    val y = b.discount
    if (x == null || y == null) return x == null && y == null
    return x.type == y.type && x.value.compareTo(y.value) == 0
}

/** Hanya dipanggil untuk isian yang sudah lolos [checkPriceForm]. */
internal fun buildPricingUpdate(form: PriceForm, base: PriceBase): ProductPricingUpdate = ProductPricingUpdate(
    expectedUpdatedAt = base.updatedAt,
    pricing = ProductPricing(
        retail = requireNotNull(form.retailValue),
        contractor = form.contractorValue,
        discount = form.discount,
        tiers = form.tiers.map { PricingTier(requireNotNull(it.minQty.decimal()), requireNotNull(it.price.money())) },
    ),
    cost = if (isCostChanged(form, base)) {
        ProductCostChange(form.costValue, requireNotNull(base.cost), form.costReason.trim())
    } else {
        null
    },
)

/** `true` bila data server sudah sama dengan yang diminta [form]. */
internal fun PriceBase.matches(form: PriceForm): Boolean = countChanges(form, this) == 0

/** Harga jual selain grosir sama dengan isian [form]. */
internal fun PriceBase.hasSameSellingPrices(form: PriceForm): Boolean =
    form.retailValue == this.form.retailValue && form.contractorValue == this.form.contractorValue && sameDiscount(form, this.form)

/** Harga di server sama persis; hanya `updatedAt` yang bergeser (foto, sakelar aktif, …). */
internal fun PriceBase.hasSamePrices(other: PriceBase): Boolean =
    cost == other.cost && unit == other.unit && countChanges(other.form, this) == 0

/** Isian yang belum disentuh mengikuti data terbaru; yang sudah diubah pengguna dipertahankan. */
internal fun rebaseForm(form: PriceForm, old: PriceBase, new: PriceBase): PriceForm {
    val before = old.form
    val latest = new.form
    val costEdited = isCostChanged(form, old)
    val discountEdited = form.discountKind != before.discountKind || !sameDiscount(form, before)
    val tiersEdited = form.tierPrices() != before.tierPrices()
    return PriceForm(
        cost = if (costEdited) form.cost else latest.cost,
        costReason = form.costReason,
        retail = if (form.retailValue != before.retailValue) form.retail else latest.retail,
        contractor = if (form.contractorValue != before.contractorValue) form.contractor else latest.contractor,
        discountKind = if (discountEdited) form.discountKind else latest.discountKind,
        discountValue = if (discountEdited) form.discountValue else latest.discountValue,
        tiers = if (tiersEdited) form.tiers else latest.tiers,
    )
}

/** Apa yang diubah orang lain, dalam bahasa pemilik toko. */
internal fun describeServerChanges(old: PriceBase, new: PriceBase): List<String> = buildList {
    if (old.unit != new.unit) add("satuan jadi ${new.unit}")
    if (old.cost != new.cost) add("harga beli jadi ${costText(new.cost)}")
    if (old.form.retailValue != new.form.retailValue) add("harga retail jadi ${rp(new.form.retailValue ?: 0L)}")
    if (old.form.contractorValue != new.form.contractorValue) {
        add(new.form.contractorValue?.let { "harga kontraktor jadi ${rp(it)}" } ?: "harga kontraktor dihapus")
    }
    if (!sameDiscount(old.form, new.form)) {
        val discount = new.form.discount
        add(
            when {
                discount == null -> "diskon dihapus"
                new.form.discountKind == DiscountKind.PERCENT -> "diskon jadi ${discount.value.toInput()}%"
                else -> "diskon jadi ${rp(discount.value.rupiah())}"
            },
        )
    }
    if (old.form.tierPrices() != new.form.tierPrices()) add("harga grosir berubah")
}

internal fun costText(cost: Long?): String = if (cost == null || cost <= 0L) "belum diisi" else rp(cost)

private fun rp(amount: Long): String = formatRupiahFull(amount)

/** Pratinjau dengan rumus yang sama dengan server; diskon yang belum benar dianggap belum ada. */
internal data class PricePreview(
    val retail: ProductMargin,
    val contractor: ProductMargin?,
    /** `null` bila harga tingkat belum diisi. */
    val tiers: List<ProductMargin?>,
    val hasDiscount: Boolean,
) {
    val hasLoss: Boolean get() = (listOf(retail, contractor) + tiers).any { it?.isLoss == true }

    /** Selisih dengan harga retail di kasir, sesudah diskon. */
    fun savingOf(tier: ProductMargin): Long = (retail.effectivePrice - tier.effectivePrice).coerceAtLeast(0L)
}

internal fun previewPrices(form: PriceForm, check: PriceFormCheck, tax: PricingSettings): PricePreview {
    val discount = form.discount.takeIf { check.discount == null }
    val cost = BigDecimal.valueOf(form.costValue)
    fun margin(price: Long) = ProductMargin.of(BigDecimal.valueOf(price), discount?.type, discount?.value, cost, tax)
    return PricePreview(
        retail = margin(form.retailValue ?: 0L),
        contractor = form.contractorValue?.let(::margin),
        tiers = form.tiers.map { tier -> tier.price.money()?.takeIf { it > 0L }?.let(::margin) },
        hasDiscount = discount != null,
    )
}
