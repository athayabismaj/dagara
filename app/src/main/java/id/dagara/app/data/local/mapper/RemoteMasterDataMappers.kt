package id.dagara.app.data.local.mapper

import id.dagara.app.data.local.entity.LocalCustomerEntity
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.Product

fun LocalProductEntity.toProduct(): Product {
    return Product(
        id = serverId.orEmpty(),
        categoryId = categoryServerId.orEmpty(),
        baseUnitId = unitServerId.orEmpty(),
        sku = sku.orEmpty(),
        name = name,
        priceBuy = priceBuy.toBigDecimal(),
        priceRetail = priceRetail.toBigDecimal(),
        priceContractor = priceContractor.toBigDecimal(),
        discount = discount.toBigDecimal(),
        minStock = minimumStock.toBigDecimal(),
        photoUrl = photoFilename,
        isActive = isActive,
        secondaryUnitId = secondaryUnitServerId,
        secondaryUnitFactor = secondaryUnitFactor
    )
}

fun LocalCustomerEntity.toCustomer(): Customer {
    return Customer(
        id = serverId.orEmpty(),
        name = name,
        phone = phone,
        address = address,
        isContractor = isContractor,
        creditLimit = creditLimit.toBigDecimal(),
        paymentTermDays = paymentTermDays,
        isActive = isActive,
        createdAt = remoteCreatedAt.orEmpty(),
        updatedAt = remoteUpdatedAt.orEmpty()
    )
}
