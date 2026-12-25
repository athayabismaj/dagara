package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.ProductPriceTier
import java.math.BigDecimal

/** Baris keranjang berjumlah bulat, supaya test lama tetap menulis `quantity = 2`. */
internal fun CartItem(
    productId: String,
    productName: String,
    unitPrice: BigDecimal,
    quantity: Int,
    sku: String = "",
    unitName: String = "",
    discountRequest: CheckoutDiscount? = null,
    note: String? = null,
    cartItemId: String = productId,
    baseUnitPrice: BigDecimal = unitPrice,
    baseUnitName: String = unitName,
    secondaryUnitId: String? = null,
    secondaryUnitName: String? = null,
    secondaryUnitFactor: BigDecimal? = null,
    isSecondaryUnit: Boolean = false,
    retailBaseUnitPrice: BigDecimal = baseUnitPrice,
    contractorBaseUnitPrice: BigDecimal = BigDecimal.ZERO,
    priceTiers: List<ProductPriceTier> = emptyList(),
    masterUnitDiscount: BigDecimal = BigDecimal.ZERO,
    isMasterDiscountApplied: Boolean = false,
    baseUnitId: String? = null,
    catalogDiscountType: String? = null,
    catalogDiscountValue: BigDecimal? = null,
) = CartItem(
    productId = productId, productName = productName, unitPrice = unitPrice, quantity = quantity.asCartQuantity(), sku = sku,
    unitName = unitName, discountRequest = discountRequest, note = note, cartItemId = cartItemId, baseUnitPrice = baseUnitPrice,
    baseUnitName = baseUnitName, secondaryUnitId = secondaryUnitId, secondaryUnitName = secondaryUnitName,
    secondaryUnitFactor = secondaryUnitFactor, isSecondaryUnit = isSecondaryUnit, retailBaseUnitPrice = retailBaseUnitPrice,
    contractorBaseUnitPrice = contractorBaseUnitPrice, priceTiers = priceTiers, masterUnitDiscount = masterUnitDiscount,
    isMasterDiscountApplied = isMasterDiscountApplied, baseUnitId = baseUnitId, catalogDiscountType = catalogDiscountType,
    catalogDiscountValue = catalogDiscountValue,
)

internal fun CheckoutViewModel.updateCartQuantity(cartItemId: String, quantity: Int) =
    updateCartQuantity(cartItemId, quantity.asCartQuantity())
