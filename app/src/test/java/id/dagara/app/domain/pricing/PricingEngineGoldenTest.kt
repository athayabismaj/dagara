package id.dagara.app.domain.pricing

import java.math.BigDecimal
import java.math.RoundingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Salinan 1:1 `dagara-be/internal/pricing/pricing_test.go`:
 * 30 golden case (TestCalculate_GoldenCases) + 7 validasi (TestCalculate_ValidationErrors)
 * + determinisme fingerprint. Input & output identik dengan versi Go.
 * Bila backend menambah/mengubah case, salin ulang di sini.
 */
class PricingEngineGoldenTest {

    private val prodId = "11111111-1111-4111-8111-111111111111"
    private val prod2Id = "22222222-2222-4222-8222-222222222222"
    private val custId = "33333333-3333-4333-8333-333333333333"
    private val baseUnitId = "44444444-4444-4444-8444-444444444444"
    private val secUnitId = "55555555-5555-4555-8555-555555555555"

    private fun d(v: String) = BigDecimal(v)
    private fun d(v: Long) = BigDecimal.valueOf(v)
    private fun disc(t: DiscountType, v: String) = DiscountInput(t, BigDecimal(v))

    private fun defaultSettings() = PricingSettings(
        cashierDiscountLimitPct = d(10),
        taxEnabled = false,
        taxRate = d(11),
        taxMode = TaxMode.EXCLUDE,
        taxLabel = "PPN",
        cashRoundingUnit = 0,
        cashRoundingRule = CashRoundingRule.NEAREST,
    )

    private fun baseProd(vararg opts: (ProductSnapshot) -> ProductSnapshot): ProductSnapshot =
        opts.fold(
            ProductSnapshot(
                id = prodId,
                name = "Semen Sak",
                baseUnitId = baseUnitId,
                baseUnitSymbol = "sak",
                priceRetail = 10000,
            ),
        ) { p, opt -> opt(p) }

    private fun withContractor(price: Long): (ProductSnapshot) -> ProductSnapshot = { it.copy(priceContractor = price) }
    private fun withTiers(vararg tiers: ProductPriceTier): (ProductSnapshot) -> ProductSnapshot = { it.copy(priceTiers = tiers.toList()) }
    private fun withSecondary(factor: String): (ProductSnapshot) -> ProductSnapshot = {
        it.copy(secondaryUnitId = secUnitId, secondaryUnitSymbol = "palet", secondaryUnitFactor = d(factor))
    }
    private fun withCatalogDiscount(t: DiscountType, v: String): (ProductSnapshot) -> ProductSnapshot = {
        it.copy(catalogDiscountType = t, catalogDiscountValue = d(v))
    }
    private fun withRetail(price: Long): (ProductSnapshot) -> ProductSnapshot = { it.copy(priceRetail = price) }
    private fun tier(minQty: Long, price: Long) = ProductPriceTier(d(minQty), price)

    private data class WantLine(
        val baseQty: String,
        val baseUnitPrice: Long,
        val unitPrice: Long,
        val gross: Long,
        val discountSource: DiscountSource,
        val discountAmt: Long = 0,
        val subtotal: Long,
    )

    private data class Want(
        val basis: PriceTierBasis,
        val gross: Long,
        val itemDisc: Long = 0,
        val txDisc: Long = 0,
        val totalDisc: Long = 0,
        val effectivePct: String,
        val approvalRequired: Boolean = false,
        val taxableBase: Long,
        val tax: Long = 0,
        val rounding: Long = 0,
        val total: Long,
        val lines: List<WantLine> = emptyList(),
    )

    private data class Case(val name: String, val input: CalculateInput, val want: Want)

    private fun input(
        products: Map<String, ProductSnapshot>,
        items: List<ItemInput>,
        settings: PricingSettings = defaultSettings(),
        paymentType: PaymentType = PaymentType.PAID,
        hasCashPayment: Boolean = false,
        customerId: String? = null,
        isContractor: Boolean = false,
        canOverrideDiscount: Boolean = false,
        transactionDiscount: DiscountInput? = null,
    ) = CalculateInput(
        customerId = customerId,
        isContractor = isContractor,
        canOverrideDiscount = canOverrideDiscount,
        paymentType = paymentType,
        hasCashPayment = hasCashPayment,
        settings = settings,
        products = products,
        items = items,
        transactionDiscount = transactionDiscount,
    )

    private val retail = PriceTierBasis.RETAIL
    private val contractor = PriceTierBasis.CONTRACTOR
    private val none = DiscountSource.NONE
    private val catalog = DiscountSource.CATALOG
    private val manual = DiscountSource.MANUAL
    private val pct = DiscountType.PERCENTAGE
    private val fixed = DiscountType.FIXED_AMOUNT

    private fun goldenCases(): List<Case> = listOf(
        Case(
            "01_retail_basic",
            input(mapOf(prodId to baseProd()), listOf(ItemInput(prodId, quantity = d(3)))),
            Want(
                basis = retail, gross = 30000, effectivePct = "0.0000", taxableBase = 30000, total = 30000,
                lines = listOf(WantLine("3.00", 10000, 10000, 30000, none, subtotal = 30000)),
            ),
        ),
        Case(
            "02_contractor_overrides_tier",
            input(
                mapOf(prodId to baseProd(withContractor(8500), withTiers(tier(2, 9000)))),
                listOf(ItemInput(prodId, quantity = d(5))),
                customerId = custId, isContractor = true,
            ),
            Want(
                basis = contractor, gross = 42500, effectivePct = "0.0000", taxableBase = 42500, total = 42500,
                lines = listOf(WantLine("5.00", 8500, 8500, 42500, none, subtotal = 42500)),
            ),
        ),
        Case(
            "03_contractor_zero_fallback_to_tier",
            input(
                mapOf(prodId to baseProd(withContractor(0), withTiers(tier(5, 9000)))),
                listOf(ItemInput(prodId, quantity = d(5))),
                customerId = custId, isContractor = true,
            ),
            Want(
                basis = contractor, gross = 45000, effectivePct = "0.0000", taxableBase = 45000, total = 45000,
                lines = listOf(WantLine("5.00", 9000, 9000, 45000, none, subtotal = 45000)),
            ),
        ),
        Case(
            "04_tier_below_min_qty_uses_retail",
            input(mapOf(prodId to baseProd(withTiers(tier(10, 9000)))), listOf(ItemInput(prodId, quantity = d("9.99")))),
            Want(
                basis = retail, gross = 99900, effectivePct = "0.0000", taxableBase = 99900, total = 99900,
                lines = listOf(WantLine("9.99", 10000, 10000, 99900, none, subtotal = 99900)),
            ),
        ),
        Case(
            "05_tier_exact_min_qty",
            input(mapOf(prodId to baseProd(withTiers(tier(10, 9000)))), listOf(ItemInput(prodId, quantity = d(10)))),
            Want(
                basis = retail, gross = 90000, effectivePct = "0.0000", taxableBase = 90000, total = 90000,
                lines = listOf(WantLine("10.00", 9000, 9000, 90000, none, subtotal = 90000)),
            ),
        ),
        Case(
            "06_multi_tier_picks_highest_matching",
            input(
                mapOf(prodId to baseProd(withTiers(tier(10, 9500), tier(100, 8000), tier(50, 8800)))),
                listOf(ItemInput(prodId, quantity = d(60))),
            ),
            Want(
                basis = retail, gross = 528000, effectivePct = "0.0000", taxableBase = 528000, total = 528000,
                lines = listOf(WantLine("60.00", 8800, 8800, 528000, none, subtotal = 528000)),
            ),
        ),
        Case(
            "07_aggregated_base_qty_across_secondary_and_base_units_hits_tier",
            input(
                mapOf(prodId to baseProd(withSecondary("40"), withTiers(tier(50, 8500)))),
                listOf(
                    ItemInput(prodId, unitId = secUnitId, quantity = d(1)),
                    ItemInput(prodId, unitId = baseUnitId, quantity = d(20)),
                ),
            ),
            Want(
                basis = retail, gross = 510000, effectivePct = "0.0000", taxableBase = 510000, total = 510000,
                lines = listOf(
                    WantLine("40.00", 8500, 340000, 340000, none, subtotal = 340000),
                    WantLine("20.00", 8500, 8500, 170000, none, subtotal = 170000),
                ),
            ),
        ),
        Case(
            "08_aggregated_units_contractor_wins_over_tier",
            input(
                mapOf(prodId to baseProd(withContractor(8000), withSecondary("40"), withTiers(tier(50, 8500)))),
                listOf(
                    ItemInput(prodId, unitId = secUnitId, quantity = d(1)),
                    ItemInput(prodId, quantity = d(20)),
                ),
                customerId = custId, isContractor = true,
            ),
            Want(
                basis = contractor, gross = 480000, effectivePct = "0.0000", taxableBase = 480000, total = 480000,
                lines = listOf(
                    WantLine("40.00", 8000, 320000, 320000, none, subtotal = 320000),
                    WantLine("20.00", 8000, 8000, 160000, none, subtotal = 160000),
                ),
            ),
        ),
        Case(
            "09_secondary_unit_round_factor",
            input(mapOf(prodId to baseProd(withSecondary("12"))), listOf(ItemInput(prodId, unitId = secUnitId, quantity = d("2.5")))),
            Want(
                basis = retail, gross = 300000, effectivePct = "0.0000", taxableBase = 300000, total = 300000,
                lines = listOf(WantLine("30.00", 10000, 120000, 300000, none, subtotal = 300000)),
            ),
        ),
        Case(
            "10_secondary_unit_fractional_factor_rounding",
            input(
                mapOf(prodId to baseProd(withSecondary("0.3333"), withRetail(1000))),
                listOf(ItemInput(prodId, unitId = secUnitId, quantity = d(3))),
            ),
            // 3 * 0.3333 = 0.9999 -> scale 2 = 1.00; gross = 1000; display unitPrice = round(1000 * 0.3333) = 333
            Want(
                basis = retail, gross = 1000, effectivePct = "0.0000", taxableBase = 1000, total = 1000,
                lines = listOf(WantLine("1.00", 1000, 333, 1000, none, subtotal = 1000)),
            ),
        ),
        Case(
            "11_catalog_percentage_discount_excluded_from_effective_pct",
            input(mapOf(prodId to baseProd(withCatalogDiscount(pct, "25"))), listOf(ItemInput(prodId, quantity = d(2)))),
            Want(
                basis = retail, gross = 20000, itemDisc = 5000, totalDisc = 5000,
                effectivePct = "0.0000", approvalRequired = false, taxableBase = 15000, total = 15000,
                lines = listOf(WantLine("2.00", 10000, 10000, 20000, catalog, 5000, 15000)),
            ),
        ),
        Case(
            "12_catalog_fixed_per_base_unit",
            input(
                mapOf(prodId to baseProd(withSecondary("10"), withCatalogDiscount(fixed, "500"))),
                listOf(ItemInput(prodId, unitId = secUnitId, quantity = d(2))),
            ),
            Want(
                basis = retail, gross = 200000, itemDisc = 10000, totalDisc = 10000,
                effectivePct = "0.0000", taxableBase = 190000, total = 190000,
                lines = listOf(WantLine("20.00", 10000, 100000, 200000, catalog, 10000, 190000)),
            ),
        ),
        Case(
            "13_catalog_fixed_capped_at_gross",
            input(mapOf(prodId to baseProd(withCatalogDiscount(fixed, "15000"))), listOf(ItemInput(prodId, quantity = d(2)))),
            Want(
                basis = retail, gross = 20000, itemDisc = 20000, totalDisc = 20000,
                effectivePct = "0.0000", taxableBase = 0, total = 0,
                lines = listOf(WantLine("2.00", 10000, 10000, 20000, catalog, 20000, 0)),
            ),
        ),
        Case(
            "14_manual_percentage_replaces_catalog_discount",
            input(
                mapOf(prodId to baseProd(withCatalogDiscount(pct, "20"))),
                listOf(ItemInput(prodId, quantity = d(2), discount = disc(pct, "5"))),
            ),
            Want(
                basis = retail, gross = 20000, itemDisc = 1000, totalDisc = 1000,
                effectivePct = "5.0000", approvalRequired = false, taxableBase = 19000, total = 19000,
                lines = listOf(WantLine("2.00", 10000, 10000, 20000, manual, 1000, 19000)),
            ),
        ),
        Case(
            "15_manual_zero_replaces_catalog_discount",
            input(
                mapOf(prodId to baseProd(withCatalogDiscount(pct, "20"))),
                listOf(ItemInput(prodId, quantity = d(2), discount = disc(fixed, "0"))),
            ),
            Want(
                basis = retail, gross = 20000, itemDisc = 0, totalDisc = 0,
                effectivePct = "0.0000", taxableBase = 20000, total = 20000,
                lines = listOf(WantLine("2.00", 10000, 10000, 20000, manual, 0, 20000)),
            ),
        ),
        Case(
            "16_transaction_percentage_discount_over_after_item_discount",
            input(
                mapOf(prodId to baseProd()),
                listOf(ItemInput(prodId, quantity = d(10), discount = disc(fixed, "10000"))),
                transactionDiscount = disc(pct, "10"),
            ),
            Want(
                basis = retail, gross = 100000, itemDisc = 10000, txDisc = 9000, totalDisc = 19000,
                effectivePct = "19.0000", approvalRequired = true, taxableBase = 81000, total = 81000,
            ),
        ),
        Case(
            "17_transaction_fixed_discount_exact_remaining",
            input(
                mapOf(prodId to baseProd()),
                listOf(ItemInput(prodId, quantity = d(2))),
                transactionDiscount = disc(fixed, "1500"),
            ),
            Want(
                basis = retail, gross = 20000, txDisc = 1500, totalDisc = 1500,
                effectivePct = "7.5000", approvalRequired = false, taxableBase = 18500, total = 18500,
            ),
        ),
        Case(
            "18_mixed_catalog_and_manual_effective_pct_ignores_catalog",
            input(
                mapOf(
                    prodId to baseProd(withCatalogDiscount(pct, "50")),
                    prod2Id to ProductSnapshot(prod2Id, "Cat", baseUnitId, "pcs", priceRetail = 10000),
                ),
                listOf(
                    ItemInput(prodId, quantity = d(5)),
                    ItemInput(prod2Id, quantity = d(5), discount = disc(fixed, "5000")),
                ),
                transactionDiscount = disc(fixed, "5000"),
            ),
            Want(
                basis = retail, gross = 100000, itemDisc = 30000, txDisc = 5000, totalDisc = 35000,
                effectivePct = "10.0000", approvalRequired = false, taxableBase = 65000, total = 65000,
            ),
        ),
        Case(
            "19_cashier_discount_exceeds_limit_by_0_0001_requires_approval",
            input(
                mapOf(prodId to baseProd(withRetail(1_000_000))),
                listOf(ItemInput(prodId, quantity = d(1), discount = disc(fixed, "100001"))),
            ),
            Want(
                basis = retail, gross = 1000000, itemDisc = 100001, totalDisc = 100001,
                effectivePct = "10.0001", approvalRequired = true, taxableBase = 899999, total = 899999,
            ),
        ),
        Case(
            "20_owner_can_override_discount_limit",
            input(
                mapOf(prodId to baseProd()),
                listOf(ItemInput(prodId, quantity = d(1), discount = disc(pct, "50"))),
                canOverrideDiscount = true,
            ),
            Want(
                basis = retail, gross = 10000, itemDisc = 5000, totalDisc = 5000,
                effectivePct = "50.0000", approvalRequired = false, taxableBase = 5000, total = 5000,
            ),
        ),
        Case(
            "21_tax_exclude_half_up_rounding",
            input(
                mapOf(prodId to baseProd(withRetail(1050))),
                listOf(ItemInput(prodId, quantity = d(1))),
                settings = defaultSettings().copy(taxEnabled = true, taxRate = d(11), taxMode = TaxMode.EXCLUDE),
            ),
            Want(basis = retail, gross = 1050, effectivePct = "0.0000", taxableBase = 1050, tax = 116, total = 1166),
        ),
        Case(
            "22_tax_include_extraction",
            input(
                mapOf(prodId to baseProd(withRetail(11100))),
                listOf(ItemInput(prodId, quantity = d(1))),
                settings = defaultSettings().copy(taxEnabled = true, taxRate = d(11), taxMode = TaxMode.INCLUDE),
            ),
            Want(basis = retail, gross = 11100, effectivePct = "0.0000", taxableBase = 10000, tax = 1100, total = 11100),
        ),
        Case(
            "23_cash_rounding_nearest_100_half_up",
            input(
                mapOf(prodId to baseProd(withRetail(10050))),
                listOf(ItemInput(prodId, quantity = d(1))),
                settings = defaultSettings().copy(cashRoundingUnit = 100, cashRoundingRule = CashRoundingRule.NEAREST),
                hasCashPayment = true,
            ),
            Want(basis = retail, gross = 10050, effectivePct = "0.0000", taxableBase = 10050, rounding = 50, total = 10100),
        ),
        Case(
            "24_cash_rounding_down_500",
            input(
                mapOf(prodId to baseProd(withRetail(10499))),
                listOf(ItemInput(prodId, quantity = d(1))),
                settings = defaultSettings().copy(cashRoundingUnit = 500, cashRoundingRule = CashRoundingRule.DOWN),
                hasCashPayment = true,
            ),
            Want(basis = retail, gross = 10499, effectivePct = "0.0000", taxableBase = 10499, rounding = -499, total = 10000),
        ),
        Case(
            "25_cash_rounding_up_1000",
            input(
                mapOf(prodId to baseProd(withRetail(10001))),
                listOf(ItemInput(prodId, quantity = d(1))),
                settings = defaultSettings().copy(cashRoundingUnit = 1000, cashRoundingRule = CashRoundingRule.UP),
                hasCashPayment = true,
            ),
            Want(basis = retail, gross = 10001, effectivePct = "0.0000", taxableBase = 10001, rounding = 999, total = 11000),
        ),
        Case(
            "26_paid_non_cash_never_rounded",
            input(
                mapOf(prodId to baseProd(withRetail(10300))),
                listOf(ItemInput(prodId, quantity = d(1))),
                settings = defaultSettings().copy(cashRoundingUnit = 500, cashRoundingRule = CashRoundingRule.NEAREST),
                hasCashPayment = false,
            ),
            Want(basis = retail, gross = 10300, effectivePct = "0.0000", taxableBase = 10300, rounding = 0, total = 10300),
        ),
        Case(
            "27_down_payment_with_cash_never_rounded",
            input(
                mapOf(prodId to baseProd(withRetail(10300))),
                listOf(ItemInput(prodId, quantity = d(1))),
                settings = defaultSettings().copy(cashRoundingUnit = 500, cashRoundingRule = CashRoundingRule.NEAREST),
                paymentType = PaymentType.DOWN_PAYMENT,
                hasCashPayment = true,
                customerId = custId,
            ),
            Want(basis = retail, gross = 10300, effectivePct = "0.0000", taxableBase = 10300, rounding = 0, total = 10300),
        ),
        Case(
            "28_credit_never_rounded",
            input(
                mapOf(prodId to baseProd(withRetail(10100))),
                listOf(ItemInput(prodId, quantity = d(1))),
                settings = defaultSettings().copy(cashRoundingUnit = 1000, cashRoundingRule = CashRoundingRule.UP),
                paymentType = PaymentType.CREDIT,
                hasCashPayment = false,
                customerId = custId,
            ),
            Want(basis = retail, gross = 10100, effectivePct = "0.0000", taxableBase = 10100, rounding = 0, total = 10100),
        ),
        Case(
            "29_zero_total_with_tax_and_cash_rounding",
            input(
                mapOf(prodId to baseProd()),
                listOf(ItemInput(prodId, quantity = d(1), discount = disc(pct, "100"))),
                settings = defaultSettings().copy(taxEnabled = true, cashRoundingUnit = 500, cashRoundingRule = CashRoundingRule.UP),
                hasCashPayment = true,
            ),
            Want(
                basis = retail, gross = 10000, itemDisc = 10000, totalDisc = 10000,
                effectivePct = "100.0000", approvalRequired = true, taxableBase = 0, tax = 0, rounding = 0, total = 0,
            ),
        ),
        Case(
            "30_large_amounts_no_overflow",
            input(
                mapOf(prodId to baseProd(withRetail(25_000_000))),
                listOf(ItemInput(prodId, quantity = d(10_000), discount = disc(fixed, "5000000000"))),
                settings = defaultSettings().copy(
                    taxEnabled = true, taxRate = d(11), taxMode = TaxMode.EXCLUDE,
                    cashRoundingUnit = 500, cashRoundingRule = CashRoundingRule.NEAREST,
                ),
                hasCashPayment = true,
            ),
            Want(
                basis = retail, gross = 250_000_000_000, itemDisc = 5_000_000_000, totalDisc = 5_000_000_000,
                effectivePct = "2.0000", approvalRequired = false,
                taxableBase = 245_000_000_000, tax = 26_950_000_000, rounding = 0, total = 271_950_000_000,
            ),
        ),
    )

    @Test
    fun goldenCases_count_matches_backend() {
        assertEquals(30, goldenCases().size)
    }

    @Test
    fun goldenCases_match_backend() {
        val failures = mutableListOf<String>()
        for (case in goldenCases()) {
            try {
                assertGolden(case.name, PricingEngine.calculate(case.input), case.want)
            } catch (e: Throwable) {
                failures += "${case.name}: ${e.message}"
            }
        }
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    private fun assertGolden(name: String, got: CalculateResult, want: Want) {
        assertEquals("$name basis", want.basis, got.priceTierBasis)
        assertEquals("$name gross", want.gross, got.grossSubtotal)
        assertEquals("$name itemDisc", want.itemDisc, got.itemDiscountTotal)
        assertEquals("$name txDisc", want.txDisc, got.transactionDiscountAmount)
        assertEquals("$name totalDisc", want.totalDisc, got.totalDiscount)
        assertEquals("$name effectivePct", want.effectivePct, got.effectiveDiscountPct.setScale(4, RoundingMode.HALF_UP).toPlainString())
        assertEquals("$name approvalRequired", want.approvalRequired, got.approvalRequired)
        assertEquals("$name taxableBase", want.taxableBase, got.taxableBase)
        assertEquals("$name tax", want.tax, got.taxAmount)
        assertEquals("$name rounding", want.rounding, got.roundingAmount)
        assertEquals("$name total", want.total, got.total)
        assertEquals("$name fingerprint length", 64, got.discountFingerprint.length)
        want.lines.forEachIndexed { i, wl ->
            val gl = got.items[i]
            assertEquals("$name line[$i].baseQty", wl.baseQty, gl.baseQuantity.setScale(2, RoundingMode.HALF_UP).toPlainString())
            assertEquals("$name line[$i].baseUnitPrice", wl.baseUnitPrice, gl.baseUnitPrice)
            assertEquals("$name line[$i].unitPrice", wl.unitPrice, gl.unitPrice)
            assertEquals("$name line[$i].gross", wl.gross, gl.grossAmount)
            assertEquals("$name line[$i].discountSource", wl.discountSource, gl.discountSource)
            assertEquals("$name line[$i].discountAmt", wl.discountAmt, gl.discountAmount)
            assertEquals("$name line[$i].subtotal", wl.subtotal, gl.subtotal)
        }
    }

    // region TestCalculate_ValidationErrors (7 case)

    private val besi = mapOf(
        prodId to ProductSnapshot(prodId, "Besi", baseUnitId, "btg", priceRetail = 50000),
    )
    private val unknownUnitId = "99999999-9999-4999-8999-999999999999"

    private fun validationCases(): List<Triple<String, CalculateInput, String>> = listOf(
        Triple("empty_items", input(besi, emptyList()), PricingErrorCodes.VALIDATION_ERROR),
        Triple(
            "duplicate_nil_and_base_unit",
            input(besi, listOf(ItemInput(prodId, quantity = d(1)), ItemInput(prodId, unitId = baseUnitId, quantity = d(2)))),
            PricingErrorCodes.VALIDATION_ERROR,
        ),
        Triple(
            "unknown_unit",
            input(besi, listOf(ItemInput(prodId, unitId = unknownUnitId, quantity = d(1)))),
            PricingErrorCodes.VALIDATION_ERROR,
        ),
        Triple(
            "unknown_product",
            input(besi, listOf(ItemInput(java.util.UUID.randomUUID().toString(), quantity = d(1)))),
            PricingErrorCodes.PRODUCT_NOT_FOUND,
        ),
        Triple(
            "item_fixed_discount_exceeds_gross",
            input(besi, listOf(ItemInput(prodId, quantity = d(1), discount = disc(fixed, "50001")))),
            PricingErrorCodes.VALIDATION_ERROR,
        ),
        Triple(
            "tx_fixed_discount_exceeds_after_item_discount",
            input(
                besi,
                listOf(ItemInput(prodId, quantity = d(1), discount = disc(fixed, "10000"))),
                transactionDiscount = disc(fixed, "40001"),
            ),
            PricingErrorCodes.VALIDATION_ERROR,
        ),
        Triple(
            "qty_scale_above_2",
            input(besi, listOf(ItemInput(prodId, quantity = d("1.234")))),
            PricingErrorCodes.VALIDATION_ERROR,
        ),
    )

    @Test
    fun validationCases_count_matches_backend() {
        assertEquals(7, validationCases().size)
    }

    @Test
    fun validationCases_return_backend_error_codes() {
        for ((name, caseInput, wantCode) in validationCases()) {
            try {
                PricingEngine.calculate(caseInput)
                fail("$name: expected PricingException($wantCode)")
            } catch (e: PricingException) {
                assertEquals("$name code", wantCode, e.code)
            }
        }
    }

    // endregion

    @Test
    fun discountFingerprint_isDeterministic_andSensitive() {
        val p1 = prodId
        val p2 = prod2Id
        val u1 = baseUnitId
        val prods = mapOf(
            p1 to ProductSnapshot(p1, "A", u1, "pcs", priceRetail = 10000),
            p2 to ProductSnapshot(p2, "B", u1, "pcs", priceRetail = 20000),
        )
        val res1 = PricingEngine.calculate(
            input(prods, listOf(ItemInput(p1, quantity = d(1), discount = disc(pct, "20")), ItemInput(p2, quantity = d(2)))),
        )
        val res2 = PricingEngine.calculate(
            input(prods, listOf(ItemInput(p2, quantity = d(2)), ItemInput(p1, quantity = d(1), discount = disc(pct, "20")))),
        )
        assertEquals(res1.discountFingerprint, res2.discountFingerprint)

        val res3 = PricingEngine.calculate(
            input(prods, listOf(ItemInput(p1, quantity = d(1), discount = disc(pct, "25")), ItemInput(p2, quantity = d(2)))),
        )
        assertNotEquals(res1.discountFingerprint, res3.discountFingerprint)
        assertTrue(res1.discountFingerprint.matches(Regex("^[0-9a-f]{64}$")))
    }

    @Test
    fun canonicalJson_sortsKeys_andMatchesGoEncoding() {
        val sb = StringBuilder()
        CanonicalJson.write(sb, mapOf("b" to 1L, "a" to listOf(null, "x<y"), "idempotencyKey" to "drop"))
        assertEquals("{\"a\":[null,\"x\\u003cy\"],\"b\":1}", sb.toString())
    }
}
