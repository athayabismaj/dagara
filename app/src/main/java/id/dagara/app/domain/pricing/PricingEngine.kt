package id.dagara.app.domain.pricing

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.security.MessageDigest
import java.util.Locale

/**
 * Port 1:1 dari `dagara-be/internal/pricing` (pricing.go, discount.go, rounding.go).
 *
 * Urutan langkah, aturan pembulatan (HALF_UP menjauhi nol), dan pesan validasi
 * sengaja disamakan dengan backend; paritas dijaga oleh `PricingEngineServerExamplesTest` (600 keranjang acak yang
 * dijawab server) dan `PricingEngineGoldenTest`
 * (salinan 30 golden case + 7 validasi + fingerprint dari `pricing_test.go`).
 *
 * Fungsi murni tanpa dependensi Android. Melempar [PricingException] untuk input tidak sah.
 */
object PricingEngine {

    private const val PERCENT_DIVISOR = 100L
    private const val RATE_BASIS_POINTS_DENOM = 10_000L
    private const val EFFECTIVE_PCT_MULTIPLIER = 1_000_000L

    fun calculate(input: CalculateInput): CalculateResult {
        val products = input.products.entries.associate { normalizeId(it.key) to it.value }
        val (lines, totalBaseQty) = resolveAndAggregateItems(input.items, products)
        val basePriceByProduct = resolveProductBasePrices(lines, totalBaseQty, input.isContractor)
        val calc = calculateLines(lines, basePriceByProduct)
        val txDiscount = calculateTransactionDiscount(calc.grossSum - calc.discSum, input.transactionDiscount)
        return buildResult(input, calc, txDiscount)
    }

    // region result

    private fun buildResult(input: CalculateInput, calc: LinesResult, tx: TxDiscount): CalculateResult {
        val totalDiscount = calc.discSum + tx.amount
        val manualDiscountTotal = calc.manualDiscSum + tx.amount
        val net = calc.grossSum - totalDiscount
        val effectivePct = computeEffectiveDiscountPct(manualDiscountTotal, calc.grossSum)
        val limitPct = input.settings.cashierDiscountLimitPct.setScale(PricingConstants.QTY_SCALE, RoundingMode.HALF_UP)
        val approvalRequired = !input.canOverrideDiscount && effectivePct > limitPct

        val tax = computeTax(net, input.settings)
        val (roundingAmount, finalTotal) = computeCashRounding(
            totalBeforeRounding = tax.totalBeforeRounding,
            paymentType = input.paymentType,
            hasCashPayment = input.hasCashPayment,
            unit = input.settings.cashRoundingUnit,
            rule = input.settings.cashRoundingRule,
        )

        val fingerprint = buildDiscountFingerprint(
            customerId = input.customerId,
            items = calc.items,
            txDiscType = tx.type,
            txDiscVal = tx.value,
            grossSubtotal = calc.grossSum,
            manualDiscountTotal = manualDiscountTotal,
            effectivePct = effectivePct,
        )

        return CalculateResult(
            pricingSource = if (calc.items.any { it.pricingSource == PricingSource.QUOTATION }) {
                PricingSource.QUOTATION
            } else {
                PricingSource.CATALOG
            },
            priceTierBasis = if (input.isContractor) PriceTierBasis.CONTRACTOR else PriceTierBasis.RETAIL,
            items = calc.items,
            grossSubtotal = calc.grossSum,
            itemDiscountTotal = calc.discSum,
            manualItemDiscountTotal = calc.manualDiscSum,
            catalogItemDiscountTotal = calc.catalogDiscSum,
            transactionDiscountType = tx.type,
            transactionDiscountValue = tx.value,
            transactionDiscountAmount = tx.amount,
            totalDiscount = totalDiscount,
            manualDiscountTotal = manualDiscountTotal,
            effectiveDiscountPct = effectivePct,
            cashierLimitPct = limitPct,
            approvalRequired = approvalRequired,
            taxEnabled = tax.taxEnabled,
            taxMode = tax.taxMode,
            taxRate = tax.taxRate,
            taxLabel = tax.taxLabel,
            taxableBase = tax.taxableBase,
            taxAmount = tax.taxAmount,
            roundingAmount = roundingAmount,
            totalBeforeRounding = tax.totalBeforeRounding,
            total = finalTotal,
            discountFingerprint = fingerprint,
        )
    }

    // endregion

    // region lines

    private data class ResolvedLine(
        val input: ItemInput,
        val product: ProductSnapshot,
        val productId: String,
        val unitId: String,
        val unitSymbol: String,
        val unitFactor: BigDecimal,
        val baseQty: BigDecimal,
        val note: String,
    )

    private fun resolveAndAggregateItems(
        items: List<ItemInput>,
        products: Map<String, ProductSnapshot>,
    ): Pair<List<ResolvedLine>, Map<String, BigDecimal>> {
        if (items.isEmpty() || items.size > PricingConstants.MAX_CHECKOUT_ITEMS) {
            throw validation("Jumlah item checkout harus 1–${PricingConstants.MAX_CHECKOUT_ITEMS}")
        }
        val seen = HashSet<Pair<String, String>>()
        val totalBaseQty = LinkedHashMap<String, BigDecimal>()
        val lines = ArrayList<ResolvedLine>(items.size)
        for (item in items) {
            val line = resolveSingleLine(item, products)
            if (!seen.add(line.productId to line.unitId)) {
                throw validation("Pasangan produk dan satuan tidak boleh duplikat dalam keranjang")
            }
            totalBaseQty[line.productId] = (totalBaseQty[line.productId] ?: BigDecimal.ZERO).add(line.baseQty)
            lines += line
        }
        return lines to totalBaseQty
    }

    private fun resolveSingleLine(item: ItemInput, products: Map<String, ProductSnapshot>): ResolvedLine {
        val productId = normalizeId(item.productId)
        if (productId.isEmpty()) throw validation("productId wajib diisi")
        validateQuantityPos(item.quantity, "qty")
        val note = item.note.trim()
        if (note.codePointCount(0, note.length) > PricingConstants.MAX_ITEM_NOTE_LEN) {
            throw validation("Catatan item maksimal 300 karakter")
        }
        val product = products[productId]
            ?: throw PricingException(PricingErrorCodes.PRODUCT_NOT_FOUND, "Produk tidak ditemukan")

        val unit = resolveLineUnit(product, item.unitId)
        val baseQty = item.quantity.multiply(unit.factor).setScale(PricingConstants.QTY_SCALE, RoundingMode.HALF_UP)
        validateQuantityPos(baseQty, "baseQuantity")
        return ResolvedLine(
            input = item,
            product = product,
            productId = normalizeId(product.id),
            unitId = unit.id,
            unitSymbol = unit.symbol,
            unitFactor = unit.factor,
            baseQty = baseQty,
            note = note,
        )
    }

    private data class ResolvedUnit(val id: String, val symbol: String, val factor: BigDecimal)

    private fun resolveLineUnit(product: ProductSnapshot, requestedUnitId: String?): ResolvedUnit {
        val requested = requestedUnitId?.let(::normalizeId).orEmpty()
        val baseId = normalizeId(product.baseUnitId)
        if (requested.isEmpty() || requested == NIL_UUID || requested == baseId) {
            return ResolvedUnit(baseId, product.baseUnitSymbol, BigDecimal.ONE)
        }
        val secondaryId = product.secondaryUnitId?.let(::normalizeId)
        val factor = product.secondaryUnitFactor
        if (secondaryId != null && requested == secondaryId && factor != null && factor.signum() > 0) {
            return ResolvedUnit(secondaryId, product.secondaryUnitSymbol, factor)
        }
        throw validation("Satuan tidak terdaftar untuk produk ini")
    }

    private fun resolveProductBasePrices(
        lines: List<ResolvedLine>,
        totalBaseQty: Map<String, BigDecimal>,
        isContractor: Boolean,
    ): Map<String, Long> {
        val prices = HashMap<String, Long>()
        for (line in lines) {
            if (line.productId in prices) continue
            prices[line.productId] = selectBaseUnitPrice(
                product = line.product,
                totalBaseQty = totalBaseQty[line.productId] ?: BigDecimal.ZERO,
                isContractor = isContractor,
            )
        }
        return prices
    }

    /** Kontraktor (harga > 0) → tier tertinggi yang terpenuhi dari TOTAL baseQty → retail. */
    internal fun selectBaseUnitPrice(product: ProductSnapshot, totalBaseQty: BigDecimal, isContractor: Boolean): Long {
        if (isContractor && product.priceContractor > 0) return product.priceContractor
        var matched: ProductPriceTier? = null
        for (tier in product.priceTiers) {
            if (tier.minQty <= totalBaseQty) {
                if (matched == null || tier.minQty > matched.minQty) matched = tier
            }
        }
        return matched?.unitPrice ?: product.priceRetail
    }

    private data class LinesResult(
        val items: List<CalculatedItem>,
        val grossSum: Long,
        val discSum: Long,
        val manualDiscSum: Long,
        val catalogDiscSum: Long,
    )

    private fun calculateLines(lines: List<ResolvedLine>, basePriceByProduct: Map<String, Long>): LinesResult {
        val out = ArrayList<CalculatedItem>(lines.size)
        var grossSum = 0L
        var discSum = 0L
        var manualSum = 0L
        var catalogSum = 0L
        for (line in lines) {
            val basePrice = line.input.quotationOverride?.baseUnitPrice ?: (basePriceByProduct[line.productId] ?: 0L)
            val basePriceDec = BigDecimal.valueOf(basePrice)
            val gross = roundRupiahHalfUp(basePriceDec.multiply(line.baseQty))
            val unitPrice = roundRupiahHalfUp(basePriceDec.multiply(line.unitFactor))
            val calc = resolveLineDiscount(line, basePrice, unitPrice, gross)
            out += calc
            grossSum = Math.addExact(grossSum, calc.grossAmount)
            discSum = Math.addExact(discSum, calc.discountAmount)
            manualSum = Math.addExact(manualSum, calc.manualDiscountAmt)
            catalogSum = Math.addExact(catalogSum, calc.catalogDiscountAmt)
        }
        return LinesResult(out, grossSum, discSum, manualSum, catalogSum)
    }

    // endregion

    // region discount

    private fun resolveLineDiscount(line: ResolvedLine, basePrice: Long, unitPrice: Long, gross: Long): CalculatedItem {
        val override = line.input.quotationOverride
        val item = CalculatedItem(
            productId = line.productId,
            productName = line.product.name,
            unitId = line.unitId,
            unitSymbol = line.unitSymbol,
            unitFactor = line.unitFactor,
            quantity = line.input.quantity,
            baseQuantity = line.baseQty,
            baseUnitPrice = basePrice,
            unitPrice = unitPrice,
            grossAmount = gross,
            discountSource = DiscountSource.NONE,
            discountType = null,
            discountValue = BigDecimal.ZERO,
            discountAmount = 0L,
            subtotal = gross,
            pricingSource = if (override != null) PricingSource.QUOTATION else PricingSource.CATALOG,
            note = line.note,
            manualDiscountAmt = 0L,
            catalogDiscountAmt = 0L,
        )

        line.input.discount?.let { return applyManualLineDiscount(item, gross, it) }
        if (override != null) return applyQuotationLineDiscount(item, line.baseQty, gross, override)

        val catType = line.product.catalogDiscountType
        val catValue = line.product.catalogDiscountValue
        if (catType != null && catValue != null && catValue.signum() > 0) {
            return applyCatalogLineDiscount(item, line.baseQty, gross, catType, catValue)
        }
        return item
    }

    private fun applyManualLineDiscount(item: CalculatedItem, gross: Long, disc: DiscountInput): CalculatedItem {
        val manual = computeManualDiscount(gross, disc, "Diskon item")
        return item.copy(
            discountSource = DiscountSource.MANUAL,
            discountType = manual.type,
            discountValue = manual.value,
            discountAmount = manual.amount,
            manualDiscountAmt = manual.amount,
            subtotal = gross - manual.amount,
        )
    }

    private fun applyCatalogLineDiscount(
        item: CalculatedItem,
        baseQty: BigDecimal,
        gross: Long,
        type: DiscountType,
        value: BigDecimal,
    ): CalculatedItem {
        val amount = computeCatalogLineDiscount(gross, baseQty, type, value)
        return item.copy(
            discountSource = DiscountSource.CATALOG,
            discountType = type,
            discountValue = value.setScale(PricingConstants.DISCOUNT_SCALE, RoundingMode.HALF_UP),
            discountAmount = amount,
            catalogDiscountAmt = amount,
            subtotal = gross - amount,
        )
    }

    private fun applyQuotationLineDiscount(
        item: CalculatedItem,
        baseQty: BigDecimal,
        gross: Long,
        override: QuotationLineOverride,
    ): CalculatedItem {
        val type = override.discountType
        if (override.discountSource == DiscountSource.MANUAL && type != null) {
            return applyManualLineDiscount(item, gross, DiscountInput(type, override.discountValue))
        }
        if (override.discountSource == DiscountSource.CATALOG && type != null && override.discountValue.signum() > 0) {
            return applyCatalogLineDiscount(item, baseQty, gross, type, override.discountValue)
        }
        return item
    }

    private fun computeCatalogLineDiscount(gross: Long, baseQty: BigDecimal, type: DiscountType, value: BigDecimal): Long {
        val amount = if (type == DiscountType.PERCENTAGE) {
            roundRupiahHalfUp(BigDecimal.valueOf(gross).multiply(value).divide(BigDecimal.valueOf(PERCENT_DIVISOR)))
        } else {
            roundRupiahHalfUp(value.multiply(baseQty))
        }
        if (amount > gross) return gross
        return if (amount < 0) 0L else amount
    }

    private data class ManualDiscount(val type: DiscountType, val value: BigDecimal, val amount: Long)

    private fun computeManualDiscount(basis: Long, disc: DiscountInput, label: String): ManualDiscount {
        val type = when (disc.type.trim().uppercase(Locale.ROOT)) {
            DiscountType.PERCENTAGE.name -> DiscountType.PERCENTAGE
            DiscountType.FIXED_AMOUNT.name -> DiscountType.FIXED_AMOUNT
            else -> throw validation("$label harus bertipe PERCENTAGE atau FIXED_AMOUNT")
        }
        if (disc.value.signum() < 0) throw validation("$label tidak boleh bernilai negatif")
        if (!validateDecimalScale(disc.value, PricingConstants.DISCOUNT_SCALE)) {
            throw validation("$label maksimal 2 angka di belakang koma")
        }
        val roundedValue = disc.value.setScale(PricingConstants.DISCOUNT_SCALE, RoundingMode.HALF_UP)
        if (type == DiscountType.PERCENTAGE) {
            if (disc.value > BigDecimal.valueOf(PricingConstants.MAX_PERCENT_VALUE)) {
                throw validation("$label persentase maksimal 100")
            }
            val amount = roundRupiahHalfUp(
                BigDecimal.valueOf(basis).multiply(disc.value).divide(BigDecimal.valueOf(PERCENT_DIVISOR)),
            )
            return ManualDiscount(type, roundedValue, amount)
        }
        if (disc.value > BigDecimal.valueOf(basis)) throw validation("$label melebihi nilai dasar subtotal")
        val amount = roundRupiahHalfUp(disc.value)
        if (amount > basis) throw validation("$label melebihi nilai dasar subtotal")
        return ManualDiscount(type, roundedValue, amount)
    }

    private data class TxDiscount(val type: DiscountType?, val value: BigDecimal, val amount: Long)

    private fun calculateTransactionDiscount(afterItemDisc: Long, disc: DiscountInput?): TxDiscount {
        if (disc == null) return TxDiscount(null, BigDecimal.ZERO, 0L)
        val manual = computeManualDiscount(afterItemDisc, disc, "Diskon transaksi")
        return TxDiscount(manual.type, manual.value, manual.amount)
    }

    // endregion

    // region tax & rounding

    data class TaxResult(
        val taxEnabled: Boolean,
        val taxMode: TaxMode?,
        val taxRate: BigDecimal,
        val taxLabel: String,
        val taxableBase: Long,
        val taxAmount: Long,
        val totalBeforeRounding: Long,
    )

    /** DPP, pajak, dan total sebelum pembulatan dengan aritmetika rasional eksak. */
    fun computeTax(net: Long, settings: PricingSettings): TaxResult {
        val rate = settings.taxRate.setScale(PricingConstants.QTY_SCALE, RoundingMode.HALF_UP)
        if (!settings.taxEnabled || net <= 0 || rate.signum() <= 0) {
            return TaxResult(
                taxEnabled = settings.taxEnabled,
                taxMode = if (settings.taxEnabled) settings.taxMode else null,
                taxRate = rate,
                taxLabel = settings.taxLabel,
                taxableBase = net,
                taxAmount = 0L,
                totalBeforeRounding = net,
            )
        }
        val mode = settings.taxMode
        val rateBp = roundRupiahHalfUp(rate.multiply(BigDecimal.valueOf(PERCENT_DIVISOR)))
        val netBig = BigInteger.valueOf(net)
        val taxableBase: Long
        val taxAmount: Long
        val totalBeforeRounding: Long
        if (mode == TaxMode.EXCLUDE) {
            taxAmount = roundRationalHalfUp(netBig.multiply(BigInteger.valueOf(rateBp)), BigInteger.valueOf(RATE_BASIS_POINTS_DENOM))
            taxableBase = net
            totalBeforeRounding = Math.addExact(net, taxAmount)
        } else {
            taxableBase = roundRationalHalfUp(
                netBig.multiply(BigInteger.valueOf(RATE_BASIS_POINTS_DENOM)),
                BigInteger.valueOf(RATE_BASIS_POINTS_DENOM + rateBp),
            )
            taxAmount = net - taxableBase
            totalBeforeRounding = net
        }
        return TaxResult(true, mode, rate, settings.taxLabel, taxableBase, taxAmount, totalBeforeRounding)
    }

    /**
     * Pembulatan tunai hanya bila `PAID` + ada pembayaran tunai + total > 0 + unit 100/500/1000.
     * Bila hasil pembulatan menjadi 0, total sebelum pembulatan yang ditagih: belanja kecil tidak pernah
     * menjadi gratis. Mengembalikan (roundingAmount, finalTotal).
     */
    fun computeCashRounding(
        totalBeforeRounding: Long,
        paymentType: PaymentType,
        hasCashPayment: Boolean,
        unit: Long,
        rule: CashRoundingRule,
    ): Pair<Long, Long> {
        if (paymentType != PaymentType.PAID || !hasCashPayment || totalBeforeRounding <= 0) {
            return 0L to totalBeforeRounding
        }
        if (unit != 100L && unit != 500L && unit != 1000L) return 0L to totalBeforeRounding
        val rem = totalBeforeRounding % unit
        if (rem == 0L) return 0L to totalBeforeRounding
        val base = totalBeforeRounding - rem
        val rounded = when (rule) {
            CashRoundingRule.DOWN -> base
            CashRoundingRule.UP -> base + unit
            CashRoundingRule.NEAREST -> if (rem * 2 >= unit) base + unit else base
        }
        if (rounded == 0L) return 0L to totalBeforeRounding
        return (rounded - totalBeforeRounding) to rounded
    }

    /** Persen diskon MANUAL efektif (scale 4, HALF_UP); diskon katalog tidak dihitung. */
    fun computeEffectiveDiscountPct(manualDiscountTotal: Long, grossSubtotal: Long): BigDecimal {
        if (manualDiscountTotal <= 0 || grossSubtotal <= 0) {
            return BigDecimal.ZERO.setScale(PricingConstants.EFFECTIVE_PCT_SCALE)
        }
        val num = BigInteger.valueOf(manualDiscountTotal).multiply(BigInteger.valueOf(EFFECTIVE_PCT_MULTIPLIER))
        val scaled = roundRationalHalfUp(num, BigInteger.valueOf(grossSubtotal))
        return BigDecimal.valueOf(scaled, PricingConstants.EFFECTIVE_PCT_SCALE)
    }

    // endregion

    // region fingerprint

    private fun buildDiscountFingerprint(
        customerId: String?,
        items: List<CalculatedItem>,
        txDiscType: DiscountType?,
        txDiscVal: BigDecimal,
        grossSubtotal: Long,
        manualDiscountTotal: Long,
        effectivePct: BigDecimal,
    ): String {
        val sorted = items.sortedWith(compareBy<CalculatedItem> { it.productId }.thenBy { it.unitId })
        val itemEntries = sorted.map {
            mapOf(
                "productId" to it.productId,
                "unitId" to it.unitId,
                "quantity" to stringFixed(it.quantity, PricingConstants.QTY_SCALE),
                "baseUnitPrice" to it.baseUnitPrice,
                "grossAmount" to it.grossAmount,
                "discountSource" to it.discountSource.name,
                "discountType" to it.discountType?.name,
                "discountValue" to stringFixed(it.discountValue, PricingConstants.DISCOUNT_SCALE),
                "discountAmount" to it.discountAmount,
            )
        }
        val payload = mapOf(
            "customerId" to customerId?.let(::normalizeId),
            "items" to itemEntries,
            "transactionDiscount" to mapOf(
                "type" to txDiscType?.name,
                "value" to stringFixed(txDiscVal, PricingConstants.DISCOUNT_SCALE),
            ),
            "grossSubtotal" to grossSubtotal,
            "manualDiscountTotal" to manualDiscountTotal,
            "effectiveDiscountPct" to stringFixed(effectivePct, PricingConstants.EFFECTIVE_PCT_SCALE),
        )
        return CanonicalJson.sha256Hex(payload)
    }

    // endregion

    // region helpers (entity/money.go)

    private const val NIL_UUID = "00000000-0000-0000-0000-000000000000"

    internal fun normalizeId(raw: String): String = raw.trim().lowercase(Locale.ROOT)

    fun roundRupiahHalfUp(amount: BigDecimal): Long = amount.setScale(0, RoundingMode.HALF_UP).longValueExact()

    fun roundRationalHalfUp(numerator: BigInteger, denominator: BigInteger): Long {
        if (denominator.signum() <= 0 || numerator.signum() == 0) return 0L
        val sign = numerator.signum().toLong()
        val (quotient, rem) = numerator.abs().divideAndRemainder(denominator).let { it[0] to it[1] }
        val q = if (rem.shiftLeft(1) >= denominator) quotient.add(BigInteger.ONE) else quotient
        // BigInteger.longValueExact() butuh API 31; cek manual agar aman di minSdk lama.
        if (q.bitLength() > 63) throw ArithmeticException("BigInteger out of long range")
        return sign * q.toLong()
    }

    private fun validateDecimalScale(value: BigDecimal, maxScale: Int): Boolean = value.scale() <= maxScale

    private fun validateQuantityPos(value: BigDecimal, label: String) {
        if (value.signum() <= 0) throw validation("$label harus lebih besar dari 0")
        if (!validateDecimalScale(value, PricingConstants.QTY_SCALE)) {
            throw validation("$label maksimal ${PricingConstants.QTY_SCALE} angka di belakang koma")
        }
        if (value > PricingConstants.MAX_QUANTITY) {
            throw validation("$label melebihi batas maksimal ${PricingConstants.MAX_QUANTITY.toPlainString()}")
        }
    }

    private fun stringFixed(value: BigDecimal, scale: Int): String = value.setScale(scale, RoundingMode.HALF_UP).toPlainString()

    private fun validation(message: String) = PricingException(PricingErrorCodes.VALIDATION_ERROR, message)

    // endregion
}

/**
 * JSON kanonik + SHA-256 hex, setara `entity.CanonicalJSONFingerprint` (key objek terurut,
 * tanpa spasi, escape string ala `encoding/json` Go, tanpa field `idempotencyKey`).
 */
internal object CanonicalJson {
    fun sha256Hex(payload: Any?): String {
        val canonical = StringBuilder().also { write(it, payload) }.toString()
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun write(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is Map<*, *> -> {
                sb.append('{')
                value.keys.map { it.toString() }.filter { it != "idempotencyKey" }.sorted().forEachIndexed { i, key ->
                    if (i > 0) sb.append(',')
                    writeString(sb, key)
                    sb.append(':')
                    write(sb, value[key])
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                value.forEachIndexed { i, item ->
                    if (i > 0) sb.append(',')
                    write(sb, item)
                }
                sb.append(']')
            }
            is Long, is Int -> sb.append(value.toString())
            is Boolean -> sb.append(value.toString())
            is BigDecimal -> sb.append(value.toPlainString())
            else -> writeString(sb, value.toString())
        }
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' || c == '<' || c == '>' || c == '&' || c == '\u2028' || c == '\u2029' ->
                    sb.append("\\u%04x".format(c.code))
                else -> sb.append(c)
            }
        }
        sb.append('"')
    }
}
