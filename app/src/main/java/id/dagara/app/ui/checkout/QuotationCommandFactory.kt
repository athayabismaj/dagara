package id.dagara.app.ui.checkout

import id.dagara.app.data.model.CreateQuotationCommand
import id.dagara.app.data.model.CreateQuotationItemCommand

/**
 * Keranjang → `POST /sales/quotations`. Item dibangun sama persis dengan checkout online
 * ([resolveOnlineCheckoutItems]): qty dalam satuan terpilih + `unitId`, diskon hanya yang manual,
 * sehingga snapshot harga RAB = harga yang akan dipakai saat RAB dikonversi.
 */
internal fun CheckoutUiState.buildCreateQuotationCommand(validDays: Int): Result<CreateQuotationCommand> {
    val items = when (val resolved = resolveOnlineCheckoutItems(cartItems)) {
        is OnlineCheckoutItemsResult.Error -> return Result.failure(IllegalArgumentException(resolved.message))
        is OnlineCheckoutItemsResult.Success -> resolved.items
    }
    return Result.success(
        CreateQuotationCommand(
            // Pelanggan yang belum terkirim belum dikenal server, jadi cukup namanya.
            customerId = selectedCustomer?.takeUnless { it.isUnsent }?.id,
            customerName = when {
                selectedCustomer == null -> quotationNameInput.ifBlank { customerSearchQuery }.trim().takeIf { it.isNotEmpty() }
                selectedCustomer.isUnsent -> selectedCustomer.name
                else -> null
            },
            items = items.map { item ->
                CreateQuotationItemCommand(
                    productId = item.productId,
                    qty = item.quantity,
                    discountRequest = item.discountRequest,
                    note = item.note,
                    unitId = item.unitId,
                )
            },
            transactionDiscount = transactionDiscount,
            validDays = validDays.coerceIn(1, 365),
            notes = quotationNotesInput.trim().takeIf { it.isNotEmpty() },
        )
    )
}
