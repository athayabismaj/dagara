package com.tbterminal.app.ui.incominggoods

import com.tbterminal.app.data.model.CreatePurchaseCommand
import com.tbterminal.app.data.model.OutletSummary
import com.tbterminal.app.data.model.ProductStock
import com.tbterminal.app.data.model.ProductStockPage
import com.tbterminal.app.data.model.PurchaseReceipt
import com.tbterminal.app.data.model.Supplier
import com.tbterminal.app.data.model.SupplierPage
import com.tbterminal.app.data.numbering.DocumentNumberGenerator
import com.tbterminal.app.data.numbering.DocumentNumberType
import com.tbterminal.app.data.repository.InventoryRepository
import com.tbterminal.app.data.repository.PurchasingRepository
import com.tbterminal.app.data.repository.RepositoryResult
import java.lang.reflect.Proxy
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IncomingGoodsV1ViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val inventoryRepo: InventoryRepository = object : InventoryRepository by (
        Proxy.newProxyInstance(
            InventoryRepository::class.java.classLoader,
            arrayOf(InventoryRepository::class.java),
        ) { _, method, _ -> error("unexpected ${method.name}") } as InventoryRepository
        ) {
        override suspend fun getOutlets(): RepositoryResult<List<OutletSummary>> =
            RepositoryResult.Success(listOf(OutletSummary("out-1", "MAIN", "Pusat", true)))

        override suspend fun getProductStocks(
            page: Int,
            limit: Int,
            search: String?,
            outletId: String?,
            categoryId: String?,
            lowStock: Boolean?,
            isActive: Boolean?,
        ): RepositoryResult<ProductStockPage> = RepositoryResult.Success(
            ProductStockPage(
                data = listOf(
                    ProductStock(
                        productId = "p-1",
                        sku = "PRD-1",
                        productName = "Semen",
                        categoryName = "Material",
                        unitName = "sak",
                        quantity = BigDecimal("10"),
                        minStock = BigDecimal("2"),
                        priceBuy = BigDecimal("50000"),
                        priceRetail = BigDecimal("65000"),
                        priceContractor = BigDecimal("63000"),
                        discount = BigDecimal.ZERO,
                        isActive = true,
                        baseUnitId = "u-sak",
                        secondaryUnitId = "u-dus",
                        secondaryUnitName = "Dus",
                        secondaryUnitFactor = BigDecimal("10"),
                    )
                ),
                total = 1L,
                page = 1,
                limit = limit,
                totalPages = 1,
            )
        )
    }

    @Test
    fun submitsMultiItemDraftLinesAndUnitIdAndReturnsPoNumber() = runTest {
        val sentCommands = mutableListOf<CreatePurchaseCommand>()
        val purchasingRepo: PurchasingRepository = object : PurchasingRepository by (
            Proxy.newProxyInstance(
                PurchasingRepository::class.java.classLoader,
                arrayOf(PurchasingRepository::class.java),
            ) { _, method, _ -> error("unexpected ${method.name}") } as PurchasingRepository
            ) {
            override suspend fun getSuppliers(page: Int, limit: Int, search: String?, status: String?) =
                RepositoryResult.Success(
                    SupplierPage(
                        data = listOf(Supplier("sup-1", "PT Maju", "081", null, 30, true, "", "", code = "SUP-001")),
                        total = 1L,
                        page = 1,
                        limit = limit,
                        totalPages = 1,
                    )
                )

            override suspend fun createPurchase(command: CreatePurchaseCommand): RepositoryResult<PurchaseReceipt> {
                sentCommands += command
                return RepositoryResult.Success(
                    PurchaseReceipt(
                        id = "pur-1",
                        supplierId = "sup-1",
                        supplierName = "PT Maju",
                        invoiceNo = command.invoiceNo,
                        total = BigDecimal("100000"),
                        receivedAt = "2026-12-13",
                        purchaseNumber = "PO-13122026-01-001",
                    )
                )
            }
        }
        val numGen = object : DocumentNumberGenerator {
            override fun generate(type: DocumentNumberType, date: java.time.LocalDate) =
                if (type == DocumentNumberType.IncomingGoods) "INV-01" else "DOC"
        }

        val vm = IncomingGoodsViewModel(inventoryRepo, purchasingRepo, numGen)
        advanceUntilIdle()

        vm.onUnitSelected("u-dus")
        vm.onQuantityChanged("2")
        vm.onBuyPriceChanged("500000")
        vm.addDraftItem()

        vm.onUnitSelected("u-sak")
        vm.onQuantityChanged("5")
        vm.onBuyPriceChanged("60000")

        var callbackPo: String? = null
        vm.submitOwnerIncomingGoods(
            invoiceNo = "INV-01",
            paymentMethod = IncomingPaymentMethod.CASH,
            amountPaid = BigDecimal("1300000"),
            dueDays = 0,
            notes = null,
            onSuccessWithNumber = { callbackPo = it },
        )
        advanceUntilIdle()

        val cmd = sentCommands.single()
        assertEquals("out-1", cmd.outletId)
        assertEquals(2, cmd.items.size)
        assertEquals("u-dus", cmd.items[0].unitId)
        assertEquals("u-sak", cmd.items[1].unitId)
        assertEquals("PO-13122026-01-001", callbackPo)
    }
}
