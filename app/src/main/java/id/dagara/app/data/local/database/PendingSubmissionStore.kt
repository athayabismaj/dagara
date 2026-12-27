package id.dagara.app.data.local.database

import id.dagara.app.data.local.dao.PendingSubmissionDao
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.sync.isSameBootSession
import id.dagara.app.data.sync.runSuspendCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PendingSubmissionScopes {
    /** Bentuk lama: satu catatan penjualan per kasir. Hanya dibaca untuk dipindahkan ke [checkoutOrder]. */
    const val CHECKOUT = "checkout"
    const val CHECKOUT_ORDER_PREFIX = "checkout:"
    const val PURCHASE = "purchase"

    /** Isi layar "Pembayaran berhasil"; penjualannya sendiri sudah tersimpan. */
    const val LAST_SALE = "last-sale"

    /** Angka shift terakhir dari server, satu per shift; dasar perkiraan kas saat offline. */
    const val SHIFT_COPY_PREFIX = "shift-copy:"

    /** Kas masuk dan kas keluar shift itu yang terakhir diambil dari server. */
    const val SHIFT_ENTRIES_PREFIX = "shift-entries:"

    /** Siapa yang menutup shift terakhir, bila bukan kasir sendiri. */
    const val SHIFT_CLOSED_BY_OTHER = "shift-closed-by-other"
    private val SHIFT_STATE_PREFIXES = listOf(SHIFT_COPY_PREFIX, SHIFT_ENTRIES_PREFIX, SHIFT_CLOSED_BY_OTHER)

    /** Catatan layar Kas shift dari server, bukan isi yang harus diselamatkan saat ekspor darurat. */
    fun isShiftState(scope: String): Boolean = SHIFT_STATE_PREFIXES.any(scope.trim()::startsWith)
    const val SUPPLIER_PAYMENT_PREFIX = "supplier-pay:payable:"
    const val CASHIER_PAY_DEBT = "cashier-pay-debt"

    /** Bentuk lama: satu catatan untuk semua nota. Hanya dibaca untuk dipindahkan ke lingkup per nota. */
    const val CASHIER_VOID = "cashier-void"
    const val CASHIER_REFUND = "cashier-refund"

    /** Batalkan dan refund yang belum pasti, satu catatan per nota. */
    const val CASHIER_VOID_PREFIX = "$CASHIER_VOID:"
    const val CASHIER_REFUND_PREFIX = "$CASHIER_REFUND:"

    fun isReversal(scope: String): Boolean = scope.trim().substringBefore(':').let { it == CASHIER_VOID || it == CASHIER_REFUND }

    /** Satu catatan per pesanan kasir, jadi pesanan lain tetap bisa dijual. */
    fun checkoutOrder(orderId: String): String = "$CHECKOUT_ORDER_PREFIX${orderId.trim()}"

    fun checkoutOrderId(scope: String): String =
        scope.trim().takeIf { it.startsWith(CHECKOUT_ORDER_PREFIX) }?.removePrefix(CHECKOUT_ORDER_PREFIX).orEmpty()

    /** Kas keluar yang belum pasti, satu per shift. Awalannya sama dengan versi lama. */
    const val CASH_OUT_PREFIX = "v1-cash-expense:"

    /** Kunci buka dan tutup shift dari versi lama. Keduanya sekarang lewat antrean, jadi catatannya tidak dipakai lagi. */
    private val OBSOLETE_PREFIXES = listOf("v1-cash-open:", "v1-cash-close:")

    fun cashOut(shiftId: String): String = "$CASH_OUT_PREFIX${shiftId.trim()}"

    private const val CASH_IN_PREFIX = "v1-cash-in:"
    private const val CASH_CANCEL_PREFIX = "v1-cash-void:"

    /** Kas masuk, kas keluar, dan pembatalannya yang belum pasti; paling banyak satu per shift. */
    val CASH_ENTRY_PREFIXES = listOf(CASH_OUT_PREFIX, CASH_IN_PREFIX, CASH_CANCEL_PREFIX)

    fun cashIn(shiftId: String): String = "$CASH_IN_PREFIX${shiftId.trim()}"

    fun cashCancel(shiftId: String): String = "$CASH_CANCEL_PREFIX${shiftId.trim()}"

    fun isCashIn(scope: String): Boolean = scope.trim().startsWith(CASH_IN_PREFIX)

    fun isCashCancel(scope: String): Boolean = scope.trim().startsWith(CASH_CANCEL_PREFIX)

    fun cashEntryShiftId(scope: String): String = scope.trim().substringAfter(':')

    fun isCashEntry(scope: String): Boolean = CASH_ENTRY_PREFIXES.any(scope.trim()::startsWith)

    fun isObsolete(scope: String): Boolean = OBSOLETE_PREFIXES.any(scope.trim()::startsWith)

    /** Menghapusnya karena umur bisa membuat uang atau stok tercatat dua kali, atau hasilnya tidak pernah diketahui pengguna. */
    fun neverExpires(scope: String): Boolean = isCheckout(scope) || isCashEntry(scope) || isShiftState(scope) ||
        isReceivableBatchPayment(scope) || isSupplierBatchPayment(scope) || isReversal(scope) || isReceivableCancel(scope) ||
        isSupplierCancel(scope) || isPurchaseCreate(scope) || isPurchaseVoid(scope) || isStockAdjust(scope) || isProductSave(scope)

    /** Penjualan yang belum pasti tidak pernah kedaluwarsa: menghapusnya bisa membuat pesanan terjual dua kali. */
    fun isCheckout(scope: String): Boolean =
        scope.trim().let { it == CHECKOUT || it.startsWith(CHECKOUT_ORDER_PREFIX) }

    const val PRODUCT_PRICING_PREFIX = "product-pricing:"
    const val PRODUCT_CREATE_PREFIX = "product-create:"
    const val PRODUCT_EDIT_PREFIX = "product-edit:"

    /** Simpan produk dan harganya. */
    private val PRODUCT_SAVE_PREFIXES = listOf(PRODUCT_PRICING_PREFIX, PRODUCT_CREATE_PREFIX, PRODUCT_EDIT_PREFIX)

    fun isProductSave(scope: String): Boolean = PRODUCT_SAVE_PREFIXES.any(scope.trim()::startsWith)

    /** Terpisah per usaha dan per produk; pemilik barisnya (`ownerUserId`) memisahkan per pengguna. */
    fun productPricing(tenantId: String?, productId: String): String =
        "$PRODUCT_PRICING_PREFIX${tenantId?.trim().orEmpty()}:${productId.trim()}"

    fun productCreate(tenantId: String?): String = "$PRODUCT_CREATE_PREFIX${tenantId?.trim().orEmpty()}"

    fun productEdit(tenantId: String?, productId: String): String =
        "$PRODUCT_EDIT_PREFIX${tenantId?.trim().orEmpty()}:${productId.trim()}"

    /** Kunci pelanggan baru yang hasilnya belum diketahui. */
    const val CUSTOMER_CREATE = "customer-create"

    /** Catatan layar yang dihapus saat keluar akun. */
    val SCREEN_STATE_PREFIXES = PRODUCT_SAVE_PREFIXES + LAST_SALE + CUSTOMER_CREATE + SHIFT_STATE_PREFIXES

    /** Bukan data yang menunggu dikirim, jadi tidak dihitung dan tidak menahan pindah usaha. */
    fun isScreenState(scope: String): Boolean = SCREEN_STATE_PREFIXES.any(scope.trim()::startsWith)

    const val PURCHASE_CREATE_PREFIX = "purchase-create:"
    const val PURCHASE_VOID_PREFIX = "purchase-void:"

    /** Barang masuk dan pembatalannya: terpisah per usaha, dan per pengguna lewat pemilik barisnya. */
    fun purchaseCreate(tenantId: String?): String = "$PURCHASE_CREATE_PREFIX${tenantId?.trim().orEmpty()}"

    fun purchaseVoid(tenantId: String?, purchaseId: String): String =
        "$PURCHASE_VOID_PREFIX${tenantId?.trim().orEmpty()}:${purchaseId.trim()}"

    fun isPurchaseCreate(scope: String): Boolean = scope.trim().startsWith(PURCHASE_CREATE_PREFIX)

    fun isPurchaseVoid(scope: String): Boolean = scope.trim().startsWith(PURCHASE_VOID_PREFIX)

    fun isPurchase(scope: String): Boolean = scope.trim() == PURCHASE || isPurchaseCreate(scope) || isPurchaseVoid(scope)

    /** Barang masuk dan penyesuaian stok usaha lain tidak pernah dihitung atau ditampilkan, walau penggunanya sama. */
    fun isOfOtherTenant(scope: String, tenantId: String?): Boolean {
        val normalized = scope.trim()
        val prefix = listOf(PURCHASE_CREATE_PREFIX, PURCHASE_VOID_PREFIX, STOCK_ADJUST_PREFIX)
            .firstOrNull(normalized::startsWith) ?: return false
        return normalized.removePrefix(prefix).substringBefore(':') != tenantId?.trim().orEmpty()
    }

    const val STOCK_ADJUST_PREFIX = "stock-adjust:"

    /** Penyesuaian stok: satu catatan per usaha, outlet, dan produk, jadi barang lain tetap bisa dihitung. */
    fun stockAdjust(tenantId: String?, outletId: String, productId: String): String =
        "${stockAdjustPrefix(tenantId)}${outletId.trim()}:${productId.trim()}"

    fun stockAdjustPrefix(tenantId: String?): String = "$STOCK_ADJUST_PREFIX${tenantId?.trim().orEmpty()}:"

    fun isStockAdjust(scope: String): Boolean = scope.trim().startsWith(STOCK_ADJUST_PREFIX)

    fun supplierPayment(payableId: String): String = "$SUPPLIER_PAYMENT_PREFIX${payableId.trim()}"

    const val SUPPLIER_BATCH_PAYMENT_PREFIX = "supplier-pay:supplier:"
    const val RECEIVABLE_PAYMENT_PREFIX = "receivable-pay:"

    /** Pemilik membatalkan pembayaran piutang: satu catatan per pembayaran. */
    const val RECEIVABLE_CANCEL_PREFIX = "receivable-cancel:"

    fun receivableCancel(paymentId: String): String = "$RECEIVABLE_CANCEL_PREFIX${paymentId.trim()}"

    fun isReceivableCancel(scope: String): Boolean = scope.trim().startsWith(RECEIVABLE_CANCEL_PREFIX)

    /** Pemilik membatalkan pembayaran hutang supplier: satu catatan per pembayaran. */
    const val SUPPLIER_CANCEL_PREFIX = "supplier-cancel:"

    fun supplierCancel(paymentId: String): String = "$SUPPLIER_CANCEL_PREFIX${paymentId.trim()}"

    fun isSupplierCancel(scope: String): Boolean = scope.trim().startsWith(SUPPLIER_CANCEL_PREFIX)

    private const val BATCH_SUFFIX = ":batch"

    fun supplierBatchPayment(supplierId: String): String = "$SUPPLIER_BATCH_PAYMENT_PREFIX${supplierId.trim()}$BATCH_SUFFIX"

    fun receivablePayment(customerId: String): String = "$RECEIVABLE_PAYMENT_PREFIX${customerId.trim()}"

    /** Bayar piutang dari halaman Bayar, untuk satu nota maupun gabungan. */
    fun receivableBatchPayment(customerId: String): String = "${receivablePayment(customerId)}$BATCH_SUFFIX"

    fun isSupplierBatchPayment(scope: String): Boolean =
        scope.trim().let { it.startsWith(SUPPLIER_BATCH_PAYMENT_PREFIX) && it.endsWith(BATCH_SUFFIX) }

    fun isReceivableBatchPayment(scope: String): Boolean =
        scope.trim().let { it.startsWith(RECEIVABLE_PAYMENT_PREFIX) && it.endsWith(BATCH_SUFFIX) }
}

enum class PendingSubmissionStatus {
    IN_FLIGHT,
    AMBIGUOUS;

    companion object {
        fun fromRaw(raw: String): PendingSubmissionStatus? {
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
        }
    }
}

data class PendingSubmissionRecord(
    val scope: String,
    val idempotencyKey: String,
    val intentJson: String,
    val payloadJson: String? = null,
    val status: PendingSubmissionStatus,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val createdAt: Long,
    val updatedAt: Long,
    val createdAtElapsedMillis: Long? = null,
    val bootCount: Long? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

interface PendingSubmissionStore {
    suspend fun load(scope: String): PendingSubmissionRecord?
    suspend fun loadByScopePrefix(scopePrefix: String): List<PendingSubmissionRecord> = emptyList()
    suspend fun save(record: PendingSubmissionRecord): Boolean
    suspend fun saveForOwner(ownerUserId: String, record: PendingSubmissionRecord): Boolean {
        return save(record)
    }
    suspend fun clear(scope: String)

    /** Seperti [clear], tetapi `false` bila catatannya gagal dihapus. */
    suspend fun tryClear(scope: String): Boolean {
        clear(scope)
        return true
    }
    suspend fun purgeExpired()
}

class RoomPendingSubmissionStore(
    private val dao: PendingSubmissionDao,
    private val ownerUserIdProvider: () -> String,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val skipWhenOwnerBlank: Boolean = false,
    private val monotonicClockMillis: () -> Long = clockMillis,
    private val bootCountProvider: () -> Long? = { 1L },
    private val ioDispatcher: CoroutineDispatcher? = null,
) : PendingSubmissionStore {

    private suspend fun <T> withConfiguredIo(block: suspend () -> T): T {
        val dispatcher = ioDispatcher ?: return block()
        return withContext(dispatcher) { block() }
    }

    override suspend fun load(scope: String): PendingSubmissionRecord? = withConfiguredIo {
        val ownerUserId = resolveOwnerUserIdOrNull() ?: return@withConfiguredIo null
        val entity = runSuspendCatching { dao.get(ownerUserId, scope) }.getOrElse { return@withConfiguredIo null }
            ?: return@withConfiguredIo null
        validateOrDeleteEntity(ownerUserId, entity)
    }

    override suspend fun loadByScopePrefix(scopePrefix: String): List<PendingSubmissionRecord> = withConfiguredIo {
        val ownerUserId = resolveOwnerUserIdOrNull() ?: return@withConfiguredIo emptyList()
        val entities = runSuspendCatching { dao.getByScopePrefix(ownerUserId, scopePrefix) }
            .getOrElse { return@withConfiguredIo emptyList() }
        entities.mapNotNull { entity -> validateOrDeleteEntity(ownerUserId, entity) }
    }

    private suspend fun validateOrDeleteEntity(
        ownerUserId: String,
        entity: PendingSubmissionEntity
    ): PendingSubmissionRecord? {
        val isCheckout = PendingSubmissionScopes.isCheckout(entity.scope)
        val status = PendingSubmissionStatus.fromRaw(entity.status)
            ?: PendingSubmissionStatus.AMBIGUOUS.takeIf { isCheckout }
        val isExpired = isEntityExpired(
            entity = entity,
            wallNow = clockMillis(),
            elapsedNow = monotonicClockMillis(),
            bootNow = bootCountProvider(),
        )
        val isInvalid = entity.schemaVersion != PendingSubmissionRecord.CURRENT_SCHEMA_VERSION ||
            entity.idempotencyKey.isBlank() ||
            (entity.intentJson.isBlank() && !isCheckout) ||
            status == null ||
            isExpired

        // Penjualan yang belum pasti tidak pernah dibuang diam-diam; pemanggil memberi tahu kasir bahwa isinya tidak terbaca.
        val isUnreadableCheckout = isInvalid && isCheckout
        if (isInvalid && !isCheckout) {
            runSuspendCatching { dao.delete(ownerUserId, entity.scope) }
            return null
        }

        return PendingSubmissionRecord(
            scope = entity.scope,
            idempotencyKey = entity.idempotencyKey,
            intentJson = entity.intentJson,
            payloadJson = entity.payloadJson.takeUnless { isUnreadableCheckout },
            status = status ?: PendingSubmissionStatus.AMBIGUOUS,
            schemaVersion = entity.schemaVersion,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            createdAtElapsedMillis = entity.createdAtElapsedMillis,
            bootCount = entity.bootCount,
        )
    }

    override suspend fun save(record: PendingSubmissionRecord): Boolean {
        val ownerUserId = resolveOwnerUserIdOrNull() ?: return false
        return saveForOwner(ownerUserId, record)
    }

    override suspend fun saveForOwner(ownerUserId: String, record: PendingSubmissionRecord): Boolean =
        withConfiguredIo {
            val resolvedOwner = ownerUserId.trim().takeIf(String::isNotBlank) ?: return@withConfiguredIo false
            val existing = runSuspendCatching { dao.get(resolvedOwner, record.scope) }.getOrNull()
            val sameKeyExisting = existing?.takeIf { it.idempotencyKey == record.idempotencyKey }
            val resolvedElapsed = record.createdAtElapsedMillis
                ?: sameKeyExisting?.createdAtElapsedMillis
                ?: monotonicClockMillis()
            val resolvedBootCount = record.bootCount
                ?: sameKeyExisting?.bootCount
                ?: bootCountProvider()
            val entity = PendingSubmissionEntity(
                ownerUserId = resolvedOwner,
                scope = record.scope,
                idempotencyKey = record.idempotencyKey,
                intentJson = record.intentJson,
                payloadJson = record.payloadJson,
                status = record.status.name,
                schemaVersion = record.schemaVersion,
                // "Periksa lagi" menulis ulang catatannya; umurnya tetap dihitung dari kiriman pertama.
                createdAt = minOf(record.createdAt, sameKeyExisting?.createdAt?.takeIf { it > 0L } ?: record.createdAt),
                updatedAt = record.updatedAt,
                createdAtElapsedMillis = resolvedElapsed,
                bootCount = resolvedBootCount,
            )
            runSuspendCatching { dao.upsert(entity) }.isSuccess
        }

    override suspend fun clear(scope: String) {
        tryClear(scope)
    }

    override suspend fun tryClear(scope: String): Boolean = withConfiguredIo {
        val ownerUserId = resolveOwnerUserIdOrNull() ?: return@withConfiguredIo false
        runSuspendCatching { dao.delete(ownerUserId, scope) }.isSuccess
    }

    override suspend fun purgeExpired() {
        withConfiguredIo {
            val wallNow = clockMillis()
            val elapsedNow = monotonicClockMillis()
            val bootNow = bootCountProvider()
            val allEntities = runSuspendCatching { dao.getAll() }.getOrElse { return@withConfiguredIo }
            for (entity in allEntities) {
                if (isEntityExpired(entity, wallNow, elapsedNow, bootNow)) {
                    runSuspendCatching { dao.delete(entity.ownerUserId, entity.scope) }
                }
            }
        }
    }

    private fun isEntityExpired(
        entity: PendingSubmissionEntity,
        wallNow: Long,
        elapsedNow: Long,
        bootNow: Long?,
    ): Boolean {
        if (PendingSubmissionScopes.isObsolete(entity.scope)) return true
        if (PendingSubmissionScopes.neverExpires(entity.scope)) return false
        if (entity.createdAt <= 0L) return true
        val createdElapsed = entity.createdAtElapsedMillis
        if (createdElapsed != null &&
            isSameBootSession(entity.bootCount, bootNow) &&
            elapsedNow >= createdElapsed
        ) {
            return (elapsedNow - createdElapsed) > ttlMillis
        }
        val wallAge = wallNow - entity.createdAt
        if (wallAge < 0L) return false
        return wallAge > ttlMillis
    }

    private fun resolveOwnerUserIdOrNull(): String? {
        val trimmed = ownerUserIdProvider().trim()
        if (trimmed.isNotBlank()) return trimmed
        return if (skipWhenOwnerBlank) null else DEFAULT_OWNER_USER_ID
    }

    companion object {
        const val DEFAULT_TTL_MILLIS: Long = 72L * 60L * 60L * 1000L
        const val DEFAULT_OWNER_USER_ID: String = "anonymous"
    }
}
