package com.tbterminal.app.data.local.mapper

import com.tbterminal.app.data.local.entity.LocalCategoryEntity
import com.tbterminal.app.data.local.entity.LocalCustomerEntity
import com.tbterminal.app.data.local.entity.LocalProductEntity
import com.tbterminal.app.data.local.entity.LocalUnitEntity
import com.tbterminal.app.data.local.model.ScaledDecimal2
import com.tbterminal.app.data.local.model.SyncStatus
import com.tbterminal.app.data.model.Customer
import com.tbterminal.app.data.model.Product
import com.tbterminal.app.data.model.ProductCategory
import com.tbterminal.app.data.model.ProductUnit
import com.tbterminal.app.data.remote.CustomerResponseDto
import java.math.BigDecimal

fun CustomerResponseDto.toLocalCustomerEntity(now: Long = System.currentTimeMillis()): LocalCustomerEntity {
    return LocalCustomerEntity(
        serverId = id,
        clientGeneratedId = "server-customer-$id",
        name = name,
        phone = phone,
        address = address,
        isContractor = isContractor,
        creditAllowed = creditLimit > BigDecimal.ZERO || paymentTermDays > 0,
        creditLimit = ScaledDecimal2.ofExact(creditLimit),
        paymentTermDays = paymentTermDays,
        isActive = isActive,
        syncStatus = SyncStatus.SYNCED,
        remoteCreatedAt = createdAt,
        remoteUpdatedAt = updatedAt,
        updatedAt = now
    )
}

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

fun LocalCategoryEntity.toProductCategory(): ProductCategory {
    return ProductCategory(
        id = serverId.orEmpty(),
        name = name,
        createdAt = remoteCreatedAt.orEmpty()
    )
}

fun LocalUnitEntity.toProductUnit(): ProductUnit {
    return ProductUnit(
        id = serverId.orEmpty(),
        name = name,
        symbol = symbol,
        createdAt = remoteCreatedAt.orEmpty()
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
