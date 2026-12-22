package id.dagara.app.ui.transaksi

import id.dagara.app.data.model.CashTransaction
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionItem
import id.dagara.app.data.model.HistoryDailyTotal
import id.dagara.app.data.model.HistoryListSummary
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseItemDetail
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.Supplier
import id.dagara.app.data.model.TransactionPaymentDetail
import id.dagara.app.ui.keuangan.shared.KeuanganPeriodPreset
import id.dagara.app.ui.transaksi.detail.DetailNotaPembelianUiState
import id.dagara.app.ui.transaksi.riwayat.RiwayatPembelianUiState
import id.dagara.app.ui.transaksi.riwayat.RiwayatPenjualanUiState
import java.math.BigDecimal
import java.time.LocalDate

internal val sampleToday: LocalDate = LocalDate.of(2026, 12, 22)

internal fun sampleSuppliers() = listOf(
    Supplier(
        id = "sup-1",
        name = "PT Sumber Makmur",
        phone = "081234567890",
        address = "Jl. Merdeka No. 12, Surabaya",
        paymentTermDays = 14,
        isActive = true,
        createdAt = "2026-01-01T00:00:00+07:00",
        updatedAt = "2026-01-01T00:00:00+07:00",
    ),
    Supplier(
        id = "sup-2",
        name = "CV Bintang Jaya",
        phone = "081987654321",
        address = "Jl. Raya Timur 88, Sidoarjo",
        paymentTermDays = 30,
        isActive = true,
        createdAt = "2026-01-01T00:00:00+07:00",
        updatedAt = "2026-01-01T00:00:00+07:00",
    ),
)

internal fun sampleSalesList() = listOf(
    CashTransaction(
        id = "tx-1",
        receiptId = "STR-20261222-001",
        sessionId = "s-1",
        customerId = "cust-1",
        customerName = "Toko Berkah Jaya",
        cashierId = "u-2",
        cashierName = "Rina",
        paymentMethods = listOf("CASH"),
        type = "SALE",
        status = "PAID",
        total = BigDecimal("485000"),
        paidAmount = BigDecimal("485000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-12-22T10:15:00+07:00",
    ),
    CashTransaction(
        id = "tx-2",
        receiptId = "STR-20261222-002",
        sessionId = "s-1",
        customerId = "cust-2",
        customerName = "Warung Maju",
        cashierId = "u-2",
        cashierName = "Rina",
        paymentMethods = listOf("TEMPO"),
        type = "SALE",
        status = "PARTIAL",
        total = BigDecimal("1200000"),
        paidAmount = BigDecimal("500000"),
        remainingAmount = BigDecimal("700000"),
        createdAt = "2026-12-22T09:40:00+07:00",
    ),
    CashTransaction(
        id = "tx-3",
        receiptId = "STR-20261221-014",
        sessionId = "s-0",
        customerId = null,
        customerName = "Pelanggan umum",
        cashierId = "u-2",
        cashierName = "Dedi",
        paymentMethods = listOf("QRIS"),
        type = "SALE",
        status = "VOIDED",
        total = BigDecimal("75000"),
        paidAmount = BigDecimal("75000"),
        remainingAmount = BigDecimal.ZERO,
        createdAt = "2026-12-21T16:20:00+07:00",
    ),
)

internal fun samplePurchasesList() = listOf(
    PurchaseSummary(
        id = "p-1",
        supplierId = "sup-1",
        supplierName = "PT Sumber Makmur",
        invoiceNo = "INV-SM-2026-089",
        purchaseNumber = "PB-20261222-001",
        paymentMethod = "TEMPO",
        total = BigDecimal("4500000"),
        amountPaid = BigDecimal("1500000"),
        remainingAmount = BigDecimal("3000000"),
        status = "PARTIAL",
        dueDate = "2026-12-18",
        receivedAt = "2026-12-22T08:30:00+07:00",
        createdAt = "2026-12-22T08:30:00+07:00",
    ),
    PurchaseSummary(
        id = "p-2",
        supplierId = "sup-2",
        supplierName = "CV Bintang Jaya",
        invoiceNo = "INV-BJ-102",
        purchaseNumber = "PB-20261221-004",
        paymentMethod = "TRANSFER",
        total = BigDecimal("2150000"),
        amountPaid = BigDecimal("2150000"),
        remainingAmount = BigDecimal.ZERO,
        status = "PAID",
        dueDate = null,
        receivedAt = "2026-12-21T14:10:00+07:00",
        createdAt = "2026-12-21T14:10:00+07:00",
    ),
)

internal fun sampleTransaksiState(tab: TransaksiTab = TransaksiTab.PENJUALAN) = TransaksiUiState(
    userName = "Budi Santoso",
    role = "OWNER",
    storeName = "Toko Berkah",
    isPrinterConfigured = true,
    selectedTab = tab,
    canViewPurchases = true,
    hideAmounts = false,
    isOffline = false,
    today = sampleToday,
    salesSummary = HistoryListSummary(
        totalAmount = 6_845_000L,
        transactionCount = 24L,
        voidedCount = 2L,
        unpaidAmount = 700_000L,
        unpaidCount = 1L,
    ),
    salesCountFallback = 24L,
    recentSales = sampleSalesList(),
    salesLoaded = true,
    salesLoading = false,
    purchasesSummary = HistoryListSummary(
        totalAmount = 18_650_000L,
        transactionCount = 9L,
        voidedCount = 0L,
        unpaidAmount = 3_000_000L,
        unpaidCount = 1L,
    ),
    purchasesCountFallback = 9L,
    recentPurchases = samplePurchasesList(),
    purchasesLoaded = true,
    purchasesLoading = false,
)

internal fun sampleRiwayatPenjualanState() = RiwayatPenjualanUiState(
    items = sampleSalesList(),
    summary = HistoryListSummary(
        totalAmount = 42_350_000L,
        transactionCount = 128L,
        voidedCount = 3L,
        unpaidAmount = 2_400_000L,
        unpaidCount = 4L,
    ),
    dailyTotals = mapOf(
        "2026-12-22" to HistoryDailyTotal("2026-12-22", 1_685_000L, 2L, 0L),
        "2026-12-21" to HistoryDailyTotal("2026-12-21", 3_120_000L, 6L, 1L),
    ),
    totalCount = 128L,
    page = 1,
    totalPages = 7,
    hasMore = true,
    isLoading = false,
    period = KeuanganPeriodPreset.BULAN_INI,
    customStart = sampleToday.withDayOfMonth(1),
    customEnd = sampleToday,
    today = sampleToday,
)

internal fun sampleRiwayatPembelianState() = RiwayatPembelianUiState(
    items = samplePurchasesList(),
    suppliers = sampleSuppliers(),
    summary = HistoryListSummary(
        totalAmount = 18_650_000L,
        transactionCount = 9L,
        voidedCount = 0L,
        unpaidAmount = 3_000_000L,
        unpaidCount = 1L,
    ),
    dailyTotals = mapOf(
        "2026-12-22" to HistoryDailyTotal("2026-12-22", 4_500_000L, 1L, 0L),
        "2026-12-21" to HistoryDailyTotal("2026-12-21", 2_150_000L, 1L, 0L),
    ),
    totalCount = 9L,
    page = 1,
    totalPages = 1,
    hasMore = false,
    isLoading = false,
    period = KeuanganPeriodPreset.BULAN_INI,
    customStart = sampleToday.withDayOfMonth(1),
    customEnd = sampleToday,
    today = sampleToday,
)

internal fun sampleSaleDetail(
    status: String = "PARTIAL",
    remaining: Boolean = true,
) = CashTransactionDetail(
    id = "tx-detail-1",
    receiptId = "STR-20261222-002",
    sessionId = "s-1",
    customerId = "cust-2",
    customerName = "Warung Maju",
    userId = "u-2",
    cashierName = "Rina",
    paymentMethods = listOf("CASH", "TEMPO"),
    payments = listOf(
        TransactionPaymentDetail(
            id = "pay-1",
            method = "CASH",
            amount = BigDecimal("500000"),
            paidAt = "2026-12-22T09:40:00+07:00",
        )
    ),
    type = "SALE",
    status = status,
    grossSubtotal = BigDecimal("1100000"),
    itemDiscountTotal = BigDecimal("20000"),
    transactionDiscountAmount = BigDecimal("0"),
    totalDiscountAmount = BigDecimal("20000"),
    taxEnabled = true,
    taxMode = "EXCLUDE",
    taxRate = BigDecimal("11"),
    taxLabel = "PPN",
    taxableBase = BigDecimal("1080000"),
    taxAmount = BigDecimal("118800"),
    roundingAmount = BigDecimal("1200"),
    total = BigDecimal("1200000"),
    paidAmount = if (remaining) BigDecimal("500000") else BigDecimal("1200000"),
    amountTendered = BigDecimal("500000"),
    changeAmount = BigDecimal.ZERO,
    createdAt = "2026-12-22T09:40:00+07:00",
    items = listOf(
        CashTransactionItem(
            productId = "prod-1",
            productName = "Beras Pandan Wangi 5 kg",
            unitId = "u-sak",
            unitName = "sak",
            quantity = BigDecimal("10"),
            priceAtTransaction = BigDecimal("78000"),
            subtotal = BigDecimal("780000"),
            unitCost = BigDecimal("65000"),
            cogsSubtotal = BigDecimal("650000"),
            grossProfit = BigDecimal("130000"),
        ),
        CashTransactionItem(
            productId = "prod-2",
            productName = "Minyak Goreng 2 L",
            unitId = "u-pcs",
            unitName = "pcs",
            quantity = BigDecimal("8"),
            priceAtTransaction = BigDecimal("40000"),
            subtotal = BigDecimal("320000"),
            unitCost = BigDecimal("34000"),
            cogsSubtotal = BigDecimal("272000"),
            grossProfit = BigDecimal("48000"),
        ),
    ),
    totalCogs = BigDecimal("922000"),
    grossProfit = BigDecimal("178000"),
    receivableId = if (remaining) "rec-1" else null,
    receivableRemainingAmount = if (remaining) BigDecimal("700000") else BigDecimal.ZERO,
)

internal fun samplePurchaseDetailState(isUnpaid: Boolean = true) = DetailNotaPembelianUiState(
    purchase = PurchaseDetail(
        id = "p-1",
        supplierId = "sup-1",
        supplierName = "PT Sumber Makmur",
        invoiceNo = "INV-SM-2026-089",
        purchaseNumber = "PB-20261222-001",
        paymentMethod = if (isUnpaid) "TEMPO" else "TRANSFER",
        total = BigDecimal("4500000"),
        amountPaid = if (isUnpaid) BigDecimal("1500000") else BigDecimal("4500000"),
        notes = "Kirim pagi ke gudang belakang",
        receivedAt = "2026-12-22T08:30:00+07:00",
        createdAt = "2026-12-22T08:30:00+07:00",
        items = listOf(
            PurchaseItemDetail(
                productId = "prod-1",
                productName = "Beras Pandan Wangi 5 kg",
                quantity = BigDecimal("50"),
                priceAtTransaction = BigDecimal("65000"),
                subtotal = BigDecimal("3250000"),
                unitSymbol = "sak",
            ),
            PurchaseItemDetail(
                productId = "prod-3",
                productName = "Gula Pasir 1 kg",
                quantity = BigDecimal("100"),
                priceAtTransaction = BigDecimal("12500"),
                subtotal = BigDecimal("1250000"),
                unitSymbol = "kg",
            ),
        ),
        payableId = if (isUnpaid) "payb-1" else null,
        status = if (isUnpaid) "PARTIAL" else "PAID",
        remainingAmount = if (isUnpaid) BigDecimal("3000000") else BigDecimal.ZERO,
        dueDate = if (isUnpaid) "2026-12-18" else null,
    ),
    payableId = if (isUnpaid) "payb-1" else null,
    status = if (isUnpaid) "PARTIAL" else "PAID",
    remainingAmount = if (isUnpaid) BigDecimal("3000000") else BigDecimal.ZERO,
    dueDate = if (isUnpaid) "2026-12-18" else null,
    isLoading = false,
    today = sampleToday,
)
