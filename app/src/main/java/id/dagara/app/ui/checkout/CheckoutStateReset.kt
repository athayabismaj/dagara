package id.dagara.app.ui.checkout

/**
 * State setelah checkout sukses: keranjang/pembayaran/pelanggan dikosongkan, sedangkan konteks
 * lingkungan (katalog, sesi kas, pengaturan toko, status offline, batas diskon, kunci layar) dipertahankan.
 * Status offline wajib ikut: aliran status koneksi hanya memancarkan perubahan, jadi nilai yang
 * hilang di sini tidak akan dipulihkan sampai koneksi benar-benar berubah.
 */
internal fun CheckoutUiState.resetAfterSuccessfulCheckout(): CheckoutUiState = CheckoutUiState(
    products = products.withSoldStockDeducted(soldBaseQuantities(cartItems)),
    catalog = catalog,
    productPage = productPage,
    productLimit = productLimit,
    productTotal = productTotal,
    productTotalPages = productTotalPages,
    customers = customers,
    activeCashSession = activeCashSession,
    hasActiveCashSession = hasActiveCashSession,
    canOpenCashSession = canOpenCashSession,
    heldCarts = heldCarts,
    uncertainOrderIds = uncertainOrderIds,
    checkingOrderId = checkingOrderId,
    storeQris = storeQris,
    transferAccounts = transferAccounts,
    storeName = storeName,
    storeNpwp = storeNpwp,
    taxEnabled = taxEnabled,
    taxMode = taxMode,
    taxRate = taxRate,
    taxLabel = taxLabel,
    cashRoundingUnit = cashRoundingUnit,
    cashRoundingRule = cashRoundingRule,
    businessToday = businessToday,
    cashierDiscountLimitPct = cashierDiscountLimitPct,
    isOfflineMode = isOfflineMode,
    isScreenLocked = isScreenLocked,
    lockPinError = lockPinError,
    isUnlockingScreen = isUnlockingScreen,
    lockScreenLockedUntilEpochMillis = lockScreenLockedUntilEpochMillis,
    lockScreenRemainingSeconds = lockScreenRemainingSeconds,
)
