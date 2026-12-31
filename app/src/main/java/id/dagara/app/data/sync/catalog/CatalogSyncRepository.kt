package id.dagara.app.data.sync.catalog

import androidx.room.withTransaction
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.ReceiptIdentityExtras
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.mapper.toLocalCategoryEntity
import id.dagara.app.data.local.mapper.toLocalCustomerEntity
import id.dagara.app.data.local.mapper.toLocalProductEntity
import id.dagara.app.data.local.mapper.toLocalUnitEntity
import id.dagara.app.data.local.mapper.toScaled2
import id.dagara.app.data.local.stock.StockRecheck
import id.dagara.app.data.local.stock.UnsentStockReader
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.media.ReceiptMediaSyncHelper
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.dto.ReceiptBankAccountDto
import id.dagara.app.data.remote.dto.SettingsDataDto
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CatalogV1Api
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.sync.TrustedOfflineClock
import id.dagara.app.data.sync.defaultElapsedRealtimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import retrofit2.Response
import java.math.BigDecimal
import java.math.RoundingMode

data class CatalogSyncReport(
    val outcomes: List<DeltaSyncOutcome>,
    val settingsSynced: Boolean,
) {
    val isSuccess: Boolean get() = settingsSynced && outcomes.all { it is DeltaSyncOutcome.Synced }
    val firstFailure: DeltaSyncOutcome.Failed? get() = outcomes.filterIsInstance<DeltaSyncOutcome.Failed>().firstOrNull()
}

/**
 * Sinkron katalog & referensi kasir dari backend Go (Fase 11b-1):
 * products (tier, diskon katalog, satuan sekunder), categories, units, customers → delta;
 * settings (pajak, pembulatan, batas diskon kasir, offlinePinValidDays, identitas struk outlet,
 * logo/QRIS URL, rekening showOnReceipt) → selalu penuh (endpoint tanpa `updatedSince`).
 * `meta.serverTime` juga dipakai mengkalibrasi [TrustedOfflineClock].
 *
 * Hanya dipanggil saat online; tidak pernah me-refresh token sendiri (lewat interceptor bersama).
 */
class CatalogSyncRepository(
    private val database: TbTerminalDatabase,
    private val catalogApiProvider: () -> CatalogV1Api,
    private val settingsApiProvider: () -> SettingsV1Api,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val trustedOfflineClock: TrustedOfflineClock? = null,
    private val elapsedRealtimeMillis: () -> Long = { defaultElapsedRealtimeMillis() },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val outletApiProvider: (() -> OutletV1Api)? = null,
    private val receiptMediaLocalCache: ReceiptMediaLocalCache? = null,
    /** `true` hanya selama pemilik yang masuk; selain itu harga beli tidak pernah ditulis ke HP. */
    private val storesCost: () -> Boolean = { false },
    /** Jam buka toko ikut disegarkan; gagal di sini tidak menggagalkan sinkron. */
    private val refreshBusinessHours: suspend (outletId: String) -> Unit = {},
) {
    private val mutex = Mutex()
    private val unsentStock = UnsentStockReader({ database.transactionItemDao() })
    private val stockRecheck = StockRecheck(database.appSettingDao())
    private val runner = DeltaSyncRunner(
        object : DeltaCursorStore {
            override suspend fun get(resource: String): String? {
                val cursor = localAppSettingsDataSource.getDeltaCursor(resource) ?: return null
                val recheck = if (resource == RESOURCE_STOCK) stockRecheck.since() else null
                return if (recheck != null && !DeltaSyncPolicy.isNewerOrSame(recheck, cursor)) recheck else cursor
            }

            override suspend fun set(resource: String, serverTime: String) =
                localAppSettingsDataSource.setDeltaCursor(resource, serverTime)
        }
    )

    /** Sinkron semua sumber; berjalan serial (panggilan bersamaan menunggu yang berjalan). */
    suspend fun syncAll(): CatalogSyncReport = mutex.withLock {
        val settingsOk = syncSettings()
        val outcomes = listOf(syncCategories(), syncUnits(), syncProducts(), syncStock(), syncCustomers())
        CatalogSyncReport(outcomes, settingsOk)
    }

    suspend fun syncCustomersOnly(): DeltaSyncOutcome = mutex.withLock { syncCustomers() }

    suspend fun syncStockOnly(): DeltaSyncOutcome = mutex.withLock { syncStock() }

    private suspend fun <T> page(
        call: suspend () -> Response<ApiEnvelope<List<T>>>,
    ): NetworkResult<DeltaPage<T>> {
        val reqElapsed = elapsedRealtimeMillis()
        val result = safeApiCall { call() }
        val resElapsed = elapsedRealtimeMillis()
        return when (result) {
            is NetworkResult.Success -> {
                val meta = result.data.paginationMeta()
                meta?.serverTime?.let { trustedOfflineClock?.recordServerSample(it, reqElapsed, resElapsed) }
                NetworkResult.Success(
                    DeltaPage(
                        items = result.data.data.orEmpty(),
                        page = meta?.page ?: 1,
                        totalPages = meta?.totalPages ?: 1,
                        serverTime = meta?.serverTime,
                    )
                )
            }
            is NetworkResult.Error -> result
            is NetworkResult.Exception -> result
        }
    }

    private suspend fun syncProducts(): DeltaSyncOutcome = runner.run(
        resource = RESOURCE_PRODUCTS,
        fetch = { p, l, since -> page { catalogApiProvider().listProducts(p, l, since) } },
        idOf = { it.id },
        updatedAtOf = { it.updatedAt },
        apply = { items ->
            val now = clockMillis()
            val dao = database.productDao()
            database.withTransaction {
                var changed = 0
                for (dto in items) {
                    val existing = dao.getByServerId(dto.id)
                    if (existing != null && !DeltaSyncPolicy.isNewerOrSame(dto.updatedAt, existing.remoteUpdatedAt)) continue
                    dao.upsert(dto.toLocalProductEntity(existing, now))
                    changed++
                }
                changed
            }
        },
    )

    private suspend fun syncCategories(): DeltaSyncOutcome = runner.run(
        resource = RESOURCE_CATEGORIES,
        fetch = { p, l, since -> page { catalogApiProvider().listCategories(p, l, since) } },
        idOf = { it.id },
        updatedAtOf = { it.updatedAt },
        apply = { items ->
            val now = clockMillis()
            val dao = database.categoryDao()
            database.withTransaction {
                var changed = 0
                for (dto in items) {
                    val existing = dao.getByServerId(dto.id)
                    if (existing != null && !DeltaSyncPolicy.isNewerOrSame(dto.updatedAt, existing.remoteUpdatedAt)) continue
                    dao.upsert(dto.toLocalCategoryEntity(existing, now))
                    changed++
                }
                changed
            }
        },
    )

    private suspend fun syncUnits(): DeltaSyncOutcome = runner.run(
        resource = RESOURCE_UNITS,
        fetch = { p, l, since -> page { catalogApiProvider().listUnits(p, l, since) } },
        idOf = { it.id },
        updatedAtOf = { it.updatedAt },
        apply = { items ->
            val now = clockMillis()
            val dao = database.unitDao()
            database.withTransaction {
                var changed = 0
                for (dto in items) {
                    val existing = dao.getByServerId(dto.id)
                    if (existing != null && !DeltaSyncPolicy.isNewerOrSame(dto.updatedAt, existing.remoteUpdatedAt)) continue
                    dao.upsert(dto.toLocalUnitEntity(existing, now))
                    changed++
                }
                changed
            }
        },
    )

    private suspend fun syncStock(): DeltaSyncOutcome {
        val unsentBefore = unsentStock.read()
        val recheckBefore = stockRecheck.since()
        val cursorBefore = localAppSettingsDataSource.getDeltaCursor(RESOURCE_STOCK)
        var hasKeptLocalStock = false
        val outcome = runner.run(
            resource = RESOURCE_STOCK,
            fetch = { p, l, since -> page { catalogApiProvider().listStock(page = p, limit = l, updatedSince = since) } },
            idOf = { it.productId },
            updatedAtOf = { it.updatedAt },
            apply = { items ->
                val now = clockMillis()
                val dao = database.productDao()
                database.withTransaction {
                    val unsent = unsentStock.reconcile(unsentBefore)
                    var changed = 0
                    for (dto in items) {
                        val existing = dao.getByServerId(dto.productId)
                        if (existing != null && !DeltaSyncPolicy.isNewerOrSame(dto.updatedAt, existing.stockUpdatedAt)) continue
                        val received = dto.toLocalProductEntity(existing, now, storesCost())
                        val keepsLocal = existing != null && unsent.keepsLocalStock(dto.productId)
                        hasKeptLocalStock = hasKeptLocalStock || keepsLocal
                        dao.upsert(
                            if (keepsLocal) {
                                received.copy(stock = existing.stock, stockUpdatedAt = existing.stockUpdatedAt)
                            } else {
                                received.copy(stock = unsent.stockFor(dto.productId, dto.quantity).toScaled2())
                            },
                        )
                        changed++
                    }
                    changed
                }
            },
        )
        if (outcome is DeltaSyncOutcome.Synced) {
            if (hasKeptLocalStock) {
                val since = listOfNotNull(cursorBefore, recheckBefore).mapNotNull(DeltaSyncPolicy::parseInstant).minOrNull()
                if (cursorBefore == null || since == null) stockRecheck.requestAll() else stockRecheck.request(since)
            } else {
                stockRecheck.clear(handled = recheckBefore)
            }
        }
        return outcome
    }

    private suspend fun syncCustomers(): DeltaSyncOutcome = runner.run(
        resource = RESOURCE_CUSTOMERS,
        fetch = { p, l, since -> page { catalogApiProvider().listCustomers(p, l, since) } },
        idOf = { it.id },
        updatedAtOf = { it.updatedAt },
        apply = { items ->
            val now = clockMillis()
            val dao = database.customerDao()
            database.withTransaction {
                var changed = 0
                for (dto in items) {
                    val existing = dao.getByServerId(dto.id)
                    if (existing != null && !DeltaSyncPolicy.isNewerOrSame(dto.updatedAt, existing.remoteUpdatedAt)) continue
                    dao.upsert(dto.toLocalCustomerEntity(existing, now))
                    changed++
                }
                changed
            }
        },
    )

    private suspend fun syncSettings(): Boolean {
        return when (val result = safeApiCall { settingsApiProvider().getSettings() }) {
            is NetworkResult.Success -> {
                val dto = result.data.data ?: return false
                applySettings(dto)
                true
            }
            else -> false
        }
    }

    private suspend fun applySettings(dto: SettingsDataDto) {
        localAppSettingsDataSource.setOfflinePinValidDays(dto.offlinePinValidDays)
        localAppSettingsDataSource.setCachedStoreConfig(dto.toStoreSettings())
        localAppSettingsDataSource.setReceiptIdentityExtras(
            ReceiptIdentityExtras(
                outletId = dto.outlet.id,
                cashierDiscountLimitPct = dto.cashierDiscountLimitPct.toScale2(),
                showLogoOnReceipt = dto.outlet.showLogoOnReceipt,
                receiptLogoUrl = dto.outlet.receiptLogoUrl,
                qrisUrl = dto.outlet.qrisUrl,
                bankAccountsJson = encodeBankAccounts(dto.outlet.bankAccounts),
            )
        )
        ReceiptMediaSyncHelper.syncOutletMediaBestEffort(
            cache = receiptMediaLocalCache,
            outletApi = outletApiProvider?.invoke(),
            tenantId = dto.tenantId,
            outletId = dto.outlet.id,
            receiptLogoUrl = dto.outlet.receiptLogoUrl,
            qrisUrl = dto.outlet.qrisUrl,
        )
        refreshBusinessHours(dto.outlet.id)
    }

    companion object {
        const val RESOURCE_PRODUCTS = "products"
        const val RESOURCE_CATEGORIES = "categories"
        const val RESOURCE_UNITS = "units"
        const val RESOURCE_STOCK = "stock"
        const val RESOURCE_CUSTOMERS = "customers"

        private val json = Json { ignoreUnknownKeys = true }

        fun encodeBankAccounts(accounts: List<ReceiptBankAccountDto>): String? {
            if (accounts.isEmpty()) return null
            return json.encodeToString(
                ListSerializer(ReceiptBankAccountDto.serializer()),
                accounts.sortedBy { it.sortOrder },
            )
        }

        fun decodeBankAccounts(raw: String?): List<ReceiptBankAccountDto> {
            val trimmed = raw?.trim()?.takeIf(String::isNotEmpty) ?: return emptyList()
            return runCatching { json.decodeFromString(ListSerializer(ReceiptBankAccountDto.serializer()), trimmed) }
                .getOrDefault(emptyList())
        }
    }
}

/** Pengaturan `/settings` → model StoreSettings yang dipakai struk & estimasi offline. */
internal fun SettingsDataDto.toStoreSettings(): StoreSettings = StoreSettings(
    id = tenantId,
    storeName = outlet.name,
    address = outlet.address,
    phone = outlet.phone,
    branchLabel = outlet.branchLabel,
    receiptHeader = outlet.receiptHeader,
    receiptFooter = outlet.receiptFooter,
    cashierDiscountLimitPercent = cashierDiscountLimitPct.toScale2(),
    taxEnabled = taxEnabled,
    taxRate = taxRate.toScale2(),
    taxMode = taxMode,
    taxLabel = taxLabel,
    storeNpwp = npwp,
    cashRoundingUnit = cashRoundingUnit,
    cashRoundingRule = cashRoundingRule,
    updatedAt = updatedAt,
)

private fun Double.toScale2(): BigDecimal = BigDecimal.valueOf(this).setScale(2, RoundingMode.HALF_UP)
