package id.dagara.app.ui.checkout

import id.dagara.app.data.local.customer.CustomerCredit
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.repository.PosCatalogSort
import id.dagara.app.ui.checkout.controller.LoadedOrder
import id.dagara.app.ui.common.UiText
import id.dagara.app.ui.kasir.shared.PagedState
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Saringan dan kesegaran daftar produk Kasir. Dipertahankan selama pindah halaman dan layar diputar. */
data class PosCatalogUiState(
    /** Daftar berasal dari data di HP; saringan dan urutan hanya tersedia bila `true`. */
    val isLocal: Boolean = false,
    /** Waktu harga dan stok terakhir disamakan dengan server. */
    val syncedAt: Instant? = null,
    val isRefreshing: Boolean = false,
    val refreshFailed: Boolean = false,
    val hasMore: Boolean = false,
    val categories: List<PosCategory> = emptyList(),
    val categoryId: String? = null,
    val onlyInStock: Boolean = false,
    val sort: PosCatalogSort = PosCatalogSort.NAME,
    /** Produk yang cocok dengan pencarian dan kategori, dan berapa di antaranya yang stoknya tersedia. */
    val matchCount: Int = 0,
    val inStockCount: Int = 0,
)

/** Hasil pindaian terakhir untuk lembar pindai. [product] dan [problem] kosong selama kodenya masih dicari. */
data class ScanOutcome(val code: String, val product: Product? = null, val problem: String? = null)

data class PosCategory(val id: String, val name: String)

data class CheckoutUiState(
    val products: List<Product> = emptyList(),
    val catalog: PosCatalogUiState = PosCatalogUiState(),
    val searchQuery: String = "",
    val productPage: Int = 1,
    val productLimit: Int = 24,
    val productTotal: Long = 0,
    val productTotalPages: Int = 1,
    /** Pelanggan di lembar pemilih. */
    val customerList: PagedState<Customer> = PagedState(isLoading = false),
    val customerSearchQuery: String = "",
    val selectedCustomer: Customer? = null,
    /** Identitas pesanan di keranjang; kosong selama keranjang kosong. Ikut berpindah saat pesanan diparkir. */
    val activeOrderId: String = "",
    val cartItems: List<CartItem> = emptyList(),
    /** Stok dan status terbaru barang di keranjang; barang yang belum dikenal katalog HP tidak tercantum. */
    val cartProducts: Map<String, CartProduct> = emptyMap(),
    val subtotal: BigDecimal = BigDecimal.ZERO,
    val itemDiscountTotal: BigDecimal = BigDecimal.ZERO,
    val transactionDiscount: CheckoutDiscount? = null,
    val transactionDiscountAmount: BigDecimal = BigDecimal.ZERO,
    val totalDiscount: BigDecimal = BigDecimal.ZERO,
    val storeName: String = "",
    val storeNpwp: String? = null,
    val taxEnabled: Boolean = false,
    val taxMode: String = "EXCLUDE",
    val taxRate: BigDecimal = BigDecimal("11.00"),
    val taxLabel: String = "PPN",
    val taxableBase: BigDecimal = BigDecimal.ZERO,
    val taxAmount: BigDecimal = BigDecimal.ZERO,
    val cashRoundingUnit: Int = 0,
    val cashRoundingRule: String = "NEAREST",
    val cashierDiscountLimitPct: BigDecimal = BigDecimal.ZERO,
    /** Hasil mesin harga lokal terakhir (dipakai checkout offline & sync). */
    val localPricing: id.dagara.app.domain.pricing.CalculateResult? = null,
    /** Internet/server tidak tersedia: checkout disimpan lokal, diskon manual & fitur online dinonaktifkan. */
    val isOfflineMode: Boolean = false,
    val roundingAmount: BigDecimal = BigDecimal.ZERO,
    val finalTotal: BigDecimal = BigDecimal.ZERO,
    val checkoutPreview: CheckoutPreview? = null,
    val discountApproval: DiscountApproval? = null,
    val approvalRequest: DiscountApprovalRequest? = null,
    val discountSheet: DiscountSheet? = null,
    /** Pratinjau untuk meminta persetujuan pemilik sedang berjalan. */
    val isApprovalLoading: Boolean = false,
    /** Pesanan yang belum pasti tersimpan, baik di keranjang maupun di daftar parkir. */
    val uncertainOrderIds: Set<String> = emptySet(),
    /** Pesanan yang sedang diperiksa ke server. */
    val checkingOrderId: String? = null,
    val isPreviewLoading: Boolean = false,
    val selectedPaymentMethod: PaymentMethod = PaymentMethod.TUNAI,
    val amountPaidInput: String = "",
    /** Uang diterima mengikuti total sampai kasir mengetik jumlahnya sendiri. */
    val isExactCash: Boolean = true,
    /** Hari ini menurut zona waktu usaha. */
    val businessToday: LocalDate? = null,
    /** Jatuh tempo pilihan kasir; kosong = mengikuti termin pelanggan. */
    val chosenDueDate: LocalDate? = null,
    /** Hanya terisi selama pelanggan terpilih membeli tempo atau DP. */
    val customerCredit: CustomerCredit? = null,
    /** DP diterima lewat [PaymentMethod.TUNAI] atau [PaymentMethod.TRANSFER]. */
    val dpMethod: PaymentMethod = PaymentMethod.TUNAI,
    val mixedPayment: MixedPayment = MixedPayment(),
    /** Rekening toko; yang pertama dipakai sampai kasir memilih yang lain. */
    val transferAccounts: List<TransferAccount> = emptyList(),
    val chosenAccountId: String? = null,
    val transferReference: String = "",
    /** Ketikan terakhir melewati batas, jadi kasir perlu diberi tahu. */
    val isTransferReferenceCut: Boolean = false,
    val activeCashSession: ActiveCashSessionUi? = null,
    val hasActiveCashSession: Boolean = false,
    /** "Ditutup Budi hari ini, 21.05." bila shift kasir ini ditutup orang lain dan shift baru belum dibuka. */
    val shiftClosedText: String? = null,
    val canOpenCashSession: Boolean = true,
    val isCashSessionLoading: Boolean = false,
    val cashSessionError: UiText? = null,
    val isProductLoading: Boolean = false,
    val isLoadingMoreProducts: Boolean = false,
    val isLoading: Boolean = false,
    /** Penjualan yang baru selesai; tetap ada sampai kasir memulai transaksi baru. */
    val completedSale: CompletedSale? = null,
    val productError: UiText? = null,
    val customerError: UiText? = null,
    val errorEvent: UiText? = null,
    /** Total berubah sejak tombol bayar ditekan; kasir melihat keduanya lalu menekan lagi. */
    val priceChangeNotice: id.dagara.app.data.repository.v1.PriceChangeNotice? = null,
    val scanNotification: String? = null,
    val lastScan: ScanOutcome? = null,
    val heldCarts: List<HeldCart> = emptyList(),
    val isHoldCartDialogOpen: Boolean = false,
    val isHeldCartsSheetOpen: Boolean = false,
    val isDeliveryEnabled: Boolean = false,
    val deliveryFee: BigDecimal = BigDecimal.ZERO,
    val deliveryFeeInput: String = "",
    val deliveryAddress: String = "",
    val deliveryCourier: String = "",
    val deliveryFleet: String = "",
    val deliveryRecipientPhone: String = "",
    val deliveryVehiclePlate: String = "",
    val deliverySpecialInstructions: String = "",
    val isCustomerPickerOpen: Boolean = false,
    /** Kata cari di Pilih pelanggan; tidak memengaruhi pelanggan yang sudah terpilih. */
    val customerPickerQuery: String = "",
    val isQuickAddCustomerOpen: Boolean = false,
    val isQuickCustomerSubmitting: Boolean = false,
    val storeQris: StoreQrisStatus = StoreQrisStatus.NOT_DOWNLOADED,
    val isQrisImageDownloading: Boolean = false,
    val isCameraScannerOpen: Boolean = false,
    val quickFeedbackMessage: String? = null,
    val isReordering: Boolean = false,
    val pendingReorderConflict: PendingReorderConflict? = null,
    val loadedOrderNotice: LoadedOrderNotice? = null,
    /** Server menolak penawaran di keranjang saat dibayar. */
    val isQuotationRefused: Boolean = false,
    val activeQuotationId: String? = null,
    val activeQuotationNumber: String? = null,
    val isSaveQuotationDialogOpen: Boolean = false,
    val isSavingQuotation: Boolean = false,
    /** Nama untuk penawaran tanpa pelanggan terdaftar. */
    val quotationNameInput: String = "",
    val quotationValidDaysInput: String = "14",
    val quotationNotesInput: String = "",
    /** Sebab penawaran belum tersimpan, ditulis di lembarnya. */
    val quotationError: String? = null,
    /** Jawaban penyimpanan penawaran terakhir hilang; daftarnya perlu diperiksa sebelum menyimpan lagi. */
    val isQuotationSaveUncertain: Boolean = false,
) {
    /** Pesanan di keranjang belum pasti tersimpan: terkunci sampai diperiksa. */
    val hasAmbiguousCheckout: Boolean get() = activeOrderId in uncertainOrderIds
}

/** Nota lama disalin saat keranjang masih berisi. */
data class PendingReorderConflict(val receiptNumber: String, val order: LoadedOrder)

/** Yang perlu dibaca kasir setelah nota lama atau penawaran dimuat. */
data class LoadedOrderNotice(
    val title: String,
    /** Satu kalimat per barang yang dilewati atau jumlahnya berubah. */
    val problems: List<String> = emptyList(),
    val note: String? = null,
    /** Nama pesanan sebelumnya yang baru saja ditahan. */
    val parkedNote: String? = null,
) {
    val isWorthReading: Boolean get() = problems.isNotEmpty() || note != null || parkedNote != null
}

data class HeldCart(
    val id: String = java.util.UUID.randomUUID().toString(),
    val note: String,
    val customer: Customer? = null,
    val items: List<CartItem>,
    val transactionDiscount: CheckoutDiscount? = null,
    val deliveryFee: BigDecimal = BigDecimal.ZERO,
    val deliveryAddress: String = "",
    val deliveryCourier: String = "",
    val deliveryFleet: String = "",
    val deliveryRecipientPhone: String = "",
    val deliveryVehiclePlate: String = "",
    val deliverySpecialInstructions: String = "",
    val isDeliveryEnabled: Boolean = false,
    val subtotal: BigDecimal,
    val finalTotal: BigDecimal,
    val createdAt: Long = System.currentTimeMillis(),
    val quotationId: String? = null,
    val quotationNumber: String? = null,
    /** Hanya di memori; setelah aplikasi dibuka lagi, pemilik diminta menyetujui ulang. */
    val discountApproval: DiscountApproval? = null,
)

data class ActiveCashSessionUi(
    val localId: Long? = null,
    val serverId: String,
    val cashierUserId: String,
    val openedAt: String,
    val startingCash: BigDecimal,
    val status: String,
    val sessionNumber: String? = null,
)

/** Sesi yang hanya ada di perangkat (belum punya id server) → mutasi kas wajib lewat antrean lokal. */
fun ActiveCashSessionUi?.isLocalOnlySession(): Boolean {
    val id = this?.serverId?.trim().orEmpty()
    return id.isEmpty() || id.startsWith("LOCAL-", ignoreCase = true)
}

data class Product(
    val productId: String,
    val name: String,
    val unitPrice: BigDecimal,
    val sku: String = "",
    val barcode: String = "",
    val unitName: String = "",
    val categoryName: String = "",
    val stockQty: BigDecimal = BigDecimal.ZERO,
    val secondaryUnitId: String? = null,
    val secondaryUnitName: String? = null,
    val secondaryUnitFactor: BigDecimal? = null,
    val contractorPrice: BigDecimal = BigDecimal.ZERO,
    val priceTiers: List<ProductPriceTier> = emptyList(),
    val masterDiscount: BigDecimal = BigDecimal.ZERO,
    val photoUrl: String? = null,
    val baseUnitId: String? = null,
    val catalogDiscountType: String? = null,
    val catalogDiscountValue: BigDecimal? = null,
    val minStock: BigDecimal = BigDecimal.ZERO,
)

data class CartItem(
    val productId: String,
    val productName: String,
    val unitPrice: BigDecimal,
    /** Maksimal dua angka di belakang koma, selalu dalam bentuk [asCartQuantity]. */
    val quantity: BigDecimal,
    val sku: String = "",
    val unitName: String = "",
    val discountRequest: CheckoutDiscount? = null,
    val note: String? = null,
    val cartItemId: String = productId,
    val baseUnitPrice: BigDecimal = unitPrice,
    val baseUnitName: String = unitName,
    val secondaryUnitId: String? = null,
    val secondaryUnitName: String? = null,
    val secondaryUnitFactor: BigDecimal? = null,
    val isSecondaryUnit: Boolean = false,
    val retailBaseUnitPrice: BigDecimal = baseUnitPrice,
    val contractorBaseUnitPrice: BigDecimal = BigDecimal.ZERO,
    val priceTiers: List<ProductPriceTier> = emptyList(),
    val appliedPriceTierMinQty: BigDecimal? = null,
    val isContractorPriceApplied: Boolean = false,
    val masterUnitDiscount: BigDecimal = BigDecimal.ZERO,
    val hasManualDiscountOverride: Boolean = false,
    val isMasterDiscountApplied: Boolean = false,
    val baseUnitId: String? = null,
    /** Diskon katalog produk (`PERCENTAGE` | `FIXED_AMOUNT`), dihitung mesin harga. */
    val catalogDiscountType: String? = null,
    val catalogDiscountValue: BigDecimal? = null,
    /** Harga dari RAB yang sedang dipakai pesanan ini; `null` untuk barang biasa. */
    val quotationPrice: QuotationLinePrice? = null,
    /** Harga atau jumlah yang diubah toko, bukan kasir. */
    val notice: CartItemNotice? = null,
) {
    val hasSecondaryUnit: Boolean
        get() = secondaryUnitFactor != null && secondaryUnitFactor > BigDecimal.ONE

    /** Isi satu satuan yang sedang dipakai, dalam satuan dasar. */
    val unitFactor: BigDecimal
        get() = secondaryUnitFactor?.takeIf { isSecondaryUnit } ?: BigDecimal.ONE

    val equivalentBaseQuantity: Double
        get() = if (isSecondaryUnit && secondaryUnitFactor != null) {
            quantity.toDouble() * secondaryUnitFactor.toDouble()
        } else {
            quantity.toDouble()
        }

    val equivalentBaseQuantityBigDecimal: BigDecimal
        get() = if (isSecondaryUnit && secondaryUnitFactor != null) {
            quantity.multiply(secondaryUnitFactor)
        } else {
            quantity
        }
}

enum class PaymentMethod { TUNAI, TRANSFER, QRIS, HUTANG, DP, CAMPUR }

fun PaymentMethod.apiValue(): String = name.lowercase(java.util.Locale.ROOT)
