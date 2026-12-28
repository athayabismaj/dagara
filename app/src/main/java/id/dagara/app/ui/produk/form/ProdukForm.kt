package id.dagara.app.ui.produk.form

import id.dagara.app.data.local.checkout.MAX_UNIT_FACTOR_DECIMALS
import id.dagara.app.data.local.checkout.hasTooPreciseUnitFactor
import id.dagara.app.data.model.ProductCatalogDetail
import id.dagara.app.data.model.ProductContent
import id.dagara.app.data.model.ProductCostChange
import id.dagara.app.data.model.SecondaryUnit
import id.dagara.app.data.remote.v1.ProductWriteBody
import id.dagara.app.data.validation.charCount
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.common.UNREADABLE_NUMBER
import id.dagara.app.ui.common.isUnreadableNumber
import id.dagara.app.ui.produk.harga.DiscountKind
import id.dagara.app.ui.produk.harga.PriceBase
import id.dagara.app.ui.produk.harga.PriceForm
import id.dagara.app.ui.produk.harga.PriceFormCheck
import id.dagara.app.ui.produk.harga.checkPriceForm
import id.dagara.app.ui.produk.harga.decimal
import id.dagara.app.ui.produk.harga.describeServerChanges
import id.dagara.app.ui.produk.harga.isCostChanged
import id.dagara.app.ui.produk.harga.rebaseForm
import id.dagara.app.ui.produk.harga.sameDiscount
import id.dagara.app.ui.produk.harga.toInput
import id.dagara.app.ui.produk.harga.toPriceBase
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

internal const val MAX_NAME_LENGTH = 200
internal const val MAX_SKU = 50
internal const val STOCK_DIGITS = 8
private val SKU_PATTERN = Regex("^[A-Z0-9][A-Z0-9._-]*$")

/** Kategori atau satuan yang dipilih; [symbol] hanya untuk satuan. */
@Serializable
internal data class FormOption(val id: String, val name: String, val symbol: String = "")

/** Foto baru di berkas sementara, atau permintaan menghapus foto lama. */
@Serializable
internal data class FormPhoto(val newPath: String? = null, val removeOld: Boolean = false) {
    val isChanged: Boolean get() = newPath != null || removeOld
}

/** Isian apa adanya. Di Edit produk, `price.tiers` hanya dibaca: grosir diubah lewat Edit harga. */
@Serializable
internal data class ProdukForm(
    val name: String = "",
    val sku: String = "",
    val category: FormOption? = null,
    val unit: FormOption? = null,
    val hasSecondUnit: Boolean = false,
    val secondUnit: FormOption? = null,
    val secondFactor: String = "",
    val price: PriceForm = EMPTY_PRICES,
    val minStock: String = "",
    /** Hanya saat menambah produk. */
    val openingStock: String = "",
    val isActive: Boolean = true,
    val photo: FormPhoto = FormPhoto(),
) {
    val unitName: String get() = unit?.name?.trim()?.ifEmpty { null } ?: "satuan"
    val openingQuantity: BigDecimal? get() = openingStock.decimal()?.takeIf { it.signum() > 0 }
}

internal val EMPTY_PRICES = PriceForm(
    cost = "",
    retail = "",
    contractor = "",
    discountKind = DiscountKind.NONE,
    discountValue = "",
    tiers = emptyList(),
)

/** Data server yang menjadi dasar Edit produk. */
@Serializable
internal data class ProdukBase(
    val price: PriceBase,
    val form: ProdukForm,
    val isUnitLocked: Boolean,
) {
    val updatedAt: String get() = price.updatedAt
    val photoUrl: String? get() = price.photoUrl
}

internal fun ProductCatalogDetail.toProdukBase(): ProdukBase {
    val price = toPriceBase()
    val factor = product.secondaryUnitFactor
    val secondUnit = product.secondaryUnitId?.takeIf { it.isNotBlank() && factor != null }
        ?.let { FormOption(it, product.secondaryUnitName?.trim().orEmpty()) }
    return ProdukBase(
        price = price,
        form = ProdukForm(
            name = product.productName,
            sku = product.sku,
            category = FormOption(categoryId, product.categoryName),
            unit = FormOption(product.baseUnitId.orEmpty(), product.unitName),
            hasSecondUnit = secondUnit != null,
            secondUnit = secondUnit,
            secondFactor = factor?.takeIf { secondUnit != null }?.toInput().orEmpty(),
            price = price.form,
            minStock = product.minStock.toInput(),
            isActive = product.isActive,
        ),
        isUnitLocked = baseUnitLocked == true,
    )
}

/** Dasar pemeriksaan harga: data server saat mengedit, kosong saat menambah. */
internal fun ProdukForm.priceBase(base: ProdukBase?): PriceBase = base?.price?.copy(unit = unitName) ?: PriceBase(
    updatedAt = "",
    name = name.trim(),
    sku = "",
    category = "",
    unit = unitName,
    currentPrice = 0L,
    cost = null,
    form = EMPTY_PRICES,
)

/** Kode dari alat pemindai atau ketikan: tanpa spasi dan baris baru, huruf besar seperti yang disimpan server. */
internal fun cleanSku(input: String): String =
    input.filterNot { it.isWhitespace() || it.isISOControl() }.uppercase(Locale.ROOT).take(MAX_SKU)

internal fun cleanName(input: String): String = input.replace('\n', ' ').replace('\r', ' ').limitChars(MAX_NAME_LENGTH)

internal enum class ProdukPart(val isProduct: Boolean = true) {
    NAME, SKU, CATEGORY, UNIT, SECOND_UNIT, COST, RETAIL, CONTRACTOR, DISCOUNT, MIN_STOCK, ACTIVE(false), PHOTO(false)
}

private val PRICE_PARTS = setOf(ProdukPart.RETAIL, ProdukPart.CONTRACTOR, ProdukPart.DISCOUNT)

private fun ProdukForm.secondUnitValue(): Pair<String?, BigDecimal?> =
    if (hasSecondUnit) secondUnit?.id to secondFactor.decimal()?.normalized() else null to null

private fun BigDecimal.normalized(): BigDecimal = if (signum() == 0) BigDecimal.ZERO else stripTrailingZeros()

private fun ProdukForm.minStockValue(): BigDecimal = minStock.decimal()?.normalized() ?: BigDecimal.ZERO

/** Bagian yang berbeda dari data server. */
internal fun changedParts(form: ProdukForm, base: ProdukBase): Set<ProdukPart> {
    val old = base.form
    return buildSet {
        if (form.name.trim() != old.name.trim()) add(ProdukPart.NAME)
        if (form.sku.trim() != old.sku) add(ProdukPart.SKU)
        if (form.category?.id != old.category?.id) add(ProdukPart.CATEGORY)
        if (form.unit?.id != old.unit?.id) add(ProdukPart.UNIT)
        if (form.hasSecondUnit != old.hasSecondUnit || form.secondUnitValue() != old.secondUnitValue()) add(ProdukPart.SECOND_UNIT)
        if (isCostChanged(form.price, base.price)) add(ProdukPart.COST)
        if (form.price.retailValue != old.price.retailValue) add(ProdukPart.RETAIL)
        if (form.price.contractorValue != old.price.contractorValue) add(ProdukPart.CONTRACTOR)
        if (form.price.discountKind != old.price.discountKind || !sameDiscount(form.price, old.price)) add(ProdukPart.DISCOUNT)
        if (form.minStockValue() != old.minStockValue()) add(ProdukPart.MIN_STOCK)
        if (form.isActive != old.isActive) add(ProdukPart.ACTIVE)
        if (form.photo.isChanged) add(ProdukPart.PHOTO)
    }
}

/** Ada isian yang akan hilang bila formulir ditutup. */
internal fun hasUnsavedInput(form: ProdukForm, base: ProdukBase?): Boolean =
    if (base == null) form != ProdukForm() else changedParts(form, base).isNotEmpty()

internal enum class FormField {
    NAME, SKU, CATEGORY, UNIT, SECOND_UNIT, SECOND_FACTOR, COST, RETAIL, CONTRACTOR, MIN_STOCK, OPENING_STOCK
}

internal data class ProdukFormCheck(
    /** Isian wajib yang masih kosong, sesuai urutan di layar. */
    val missing: List<String> = emptyList(),
    val errors: Map<FormField, String> = emptyMap(),
    val price: PriceFormCheck = PriceFormCheck(),
    /** Harga retail baru tidak lagi di atas harga grosir; dibetulkan lewat Edit harga. */
    val hasTierClash: Boolean = false,
    val firstBlocker: String? = null,
) {
    val isValid: Boolean get() = missing.isEmpty() && errors.isEmpty() && !hasTierClash && firstBlocker == null
}

internal fun checkProdukForm(form: ProdukForm, base: ProdukBase?): ProdukFormCheck {
    val changed = base?.let { changedParts(form, it) }
    val price = checkPriceForm(form.price, form.priceBase(base)).onlyChanged(form, changed)
    val hasTierClash = changed != null && ProdukPart.RETAIL in changed && hasTierClash(form)
    val errors = buildMap {
        val name = form.name.trim()
        if (name.charCount() > MAX_NAME_LENGTH) put(FormField.NAME, "Nama terlalu panjang.")
        val sku = form.sku.trim()
        val isSkuChecked = changed == null || ProdukPart.SKU in changed
        if (isSkuChecked && sku.isNotEmpty() && !SKU_PATTERN.matches(sku)) {
            put(FormField.SKU, "SKU hanya boleh huruf, angka, titik, garis bawah, dan tanda hubung.")
        } else if (sku.isEmpty() && base != null) {
            put(FormField.SKU, "SKU tidak boleh kosong.")
        }
        if (form.hasSecondUnit && (changed == null || ProdukPart.SECOND_UNIT in changed || ProdukPart.UNIT in changed)) {
            val factor = form.secondFactor.decimal()
            when {
                form.secondUnit == null -> put(FormField.SECOND_UNIT, "Pilih satuan kedua, atau matikan sakelarnya.")
                form.secondUnit.id == form.unit?.id -> put(FormField.SECOND_UNIT, "Harus berbeda dari satuan dasar.")
            }
            if (isUnreadableNumber(form.secondFactor)) put(FormField.SECOND_FACTOR, UNREADABLE_NUMBER)
            else if (factor == null || factor <= BigDecimal.ONE) put(FormField.SECOND_FACTOR, "Isinya harus lebih dari 1.")
            else if (hasTooPreciseUnitFactor(factor)) {
                put(FormField.SECOND_FACTOR, "Paling banyak $MAX_UNIT_FACTOR_DECIMALS angka di belakang koma.")
            }
        }
        if (isUnreadableNumber(form.openingStock)) put(FormField.OPENING_STOCK, UNREADABLE_NUMBER)
        if (isUnreadableNumber(form.minStock)) put(FormField.MIN_STOCK, UNREADABLE_NUMBER)
    }
    val missing = buildList {
        if (form.name.isBlank()) add("nama")
        if (form.category == null) add("kategori")
        if (form.unit == null) add("satuan")
        if (form.price.retailValue.let { it == null || it <= 0L } && (changed == null || ProdukPart.RETAIL in changed)) {
            add("harga retail")
        }
    }
    return ProdukFormCheck(
        missing = missing,
        errors = errors,
        price = price,
        hasTierClash = hasTierClash,
        firstBlocker = when {
            missing.isNotEmpty() -> "Belum diisi: ${missing.joinToString(", ")}"
            errors.isNotEmpty() -> errors.values.first()
            hasTierClash -> "Harga retail harus di atas semua harga grosir. Atur lewat Edit harga."
            else -> price.firstBlocker
        },
    )
}

/**
 * Isi satuan kedua yang tersimpan sejak dulu tetapi tidak bisa dipakai kasir, beserta cara membetulkannya. Tidak menahan
 * penyimpanan, supaya nama atau harga tetap bisa diubah; `null` bila isinya baik atau sudah diganti.
 */
internal fun storedSecondUnitProblem(form: ProdukForm, base: ProdukBase?): String? {
    if (base == null || !form.hasSecondUnit || form.secondUnitValue() != base.form.secondUnitValue()) return null
    val factor = form.secondFactor.decimal() ?: return null
    val unit = form.secondUnit?.name?.trim()?.ifEmpty { null } ?: "satuan kedua"
    val problem = "Kasir belum bisa menjual per $unit, hanya per ${form.unitName}."
    if (factor <= BigDecimal.ONE) return "$problem Ganti isinya menjadi lebih dari 1, atau matikan satuan kedua."
    if (!hasTooPreciseUnitFactor(factor)) return null
    val example = factor.setScale(MAX_UNIT_FACTOR_DECIMALS, RoundingMode.HALF_UP).takeIf { it > BigDecimal.ONE }
    val suggestion = example?.let { ", misalnya ${it.toInput()}" }.orEmpty()
    return "$problem Ganti isinya menjadi paling banyak $MAX_UNIT_FACTOR_DECIMALS angka di belakang koma$suggestion."
}

/**
 * Edit produk hanya menahan harga yang diubah di sini: data lama yang sudah melanggar aturan tidak boleh menghalangi
 * ganti nama. Isian grosir tidak ada di layar ini, jadi kesalahannya tidak ditampilkan per tingkat.
 */
private fun PriceFormCheck.onlyChanged(form: ProdukForm, changed: Set<ProdukPart>?): PriceFormCheck {
    val retail = retail.takeIf { form.price.retail.isNotEmpty() }
    if (changed == null) return copy(retail = retail)
    return copy(
        retail = retail.takeIf { ProdukPart.RETAIL in changed },
        discount = discount.takeIf { changed.any(PRICE_PARTS::contains) },
        tiers = emptyList(),
    )
}

private fun hasTierClash(form: ProdukForm): Boolean {
    val retail = form.price.retailValue ?: return false
    return form.price.tiers.any { tier -> (tier.price.toLongOrNull() ?: 0L) >= retail }
}

private fun ProdukForm.toContent() = ProductContent(
    name = name.trim(),
    sku = sku.trim(),
    categoryId = requireNotNull(category).id,
    baseUnitId = requireNotNull(unit).id,
    priceRetail = price.retailValue ?: 0L,
    priceContractor = price.contractorValue,
    discount = price.discount,
    minStock = minStockValue(),
    secondaryUnit = secondUnitValue().let { (id, factor) -> if (id != null && factor != null) SecondaryUnit(id, factor) else null },
)

/** Isi permintaan produk; hanya dipanggil untuk isian yang lolos [checkProdukForm]. */
internal fun ProdukForm.toRequest(base: ProdukBase?): JsonObject {
    if (base == null) return ProductWriteBody.create(toContent(), price.costValue)
    val cost = if (isCostChanged(price, base.price)) {
        ProductCostChange(price.costValue, requireNotNull(base.price.cost), price.costReason.trim())
    } else {
        null
    }
    return ProductWriteBody.update(toContent(), base.updatedAt, cost)
}

/** `true` bila isi produk di server sudah sama dengan yang dikirim [form]. */
internal fun ProdukBase.hasContentOf(form: ProdukForm): Boolean = changedParts(form, this).none { it.isProduct }

/** Dasar baru setelah server menyimpan isi produk, tanpa memuat ulang. */
internal fun ProdukBase.afterSaved(form: ProdukForm, updatedAt: String): ProdukBase = copy(
    price = price.copy(
        updatedAt = updatedAt,
        name = form.name.trim(),
        unit = form.unitName,
        cost = if (price.cost == null) null else form.price.costValue,
        form = form.price.copy(costReason = ""),
    ),
    form = form.copy(
        price = form.price.copy(costReason = ""),
        isActive = this.form.isActive,
        photo = this.form.photo,
    ),
)

/** Isian yang belum disentuh mengikuti data terbaru; yang sudah diubah pengguna dipertahankan. */
internal fun rebaseProdukForm(form: ProdukForm, old: ProdukBase, new: ProdukBase): ProdukForm {
    val changed = changedParts(form, old)
    fun <T> pick(part: ProdukPart, value: (ProdukForm) -> T): T = value(if (part in changed) form else new.form)
    val price = rebaseForm(form.price, old.price, new.price)
    return form.copy(
        name = pick(ProdukPart.NAME, ProdukForm::name),
        sku = pick(ProdukPart.SKU, ProdukForm::sku),
        category = pick(ProdukPart.CATEGORY, ProdukForm::category),
        unit = if (new.isUnitLocked) new.form.unit else pick(ProdukPart.UNIT, ProdukForm::unit),
        hasSecondUnit = pick(ProdukPart.SECOND_UNIT, ProdukForm::hasSecondUnit),
        secondUnit = pick(ProdukPart.SECOND_UNIT, ProdukForm::secondUnit),
        secondFactor = pick(ProdukPart.SECOND_UNIT, ProdukForm::secondFactor),
        price = price.copy(tiers = new.form.price.tiers),
        minStock = pick(ProdukPart.MIN_STOCK, ProdukForm::minStock),
        isActive = pick(ProdukPart.ACTIVE, ProdukForm::isActive),
    )
}

/** Apa yang diubah orang lain, dalam bahasa pemilik toko. */
internal fun describeProdukChanges(old: ProdukBase, new: ProdukBase): List<String> = buildList {
    val changed = changedParts(new.form, old)
    if (ProdukPart.NAME in changed) add("nama jadi ${new.form.name}")
    if (ProdukPart.SKU in changed) add("SKU jadi ${new.form.sku}")
    if (ProdukPart.CATEGORY in changed) add("kategori jadi ${new.form.category?.name.orEmpty()}")
    if (ProdukPart.SECOND_UNIT in changed) add("satuan kedua")
    addAll(describeServerChanges(old.price, new.price))
    if (ProdukPart.MIN_STOCK in changed) add("stok minimum jadi ${new.form.minStock}")
    if (ProdukPart.ACTIVE in changed) add(if (new.form.isActive) "produk diaktifkan" else "produk dinonaktifkan")
}
