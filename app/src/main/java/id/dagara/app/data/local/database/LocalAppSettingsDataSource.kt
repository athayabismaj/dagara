package id.dagara.app.data.local.database

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.local.mapper.toAppDataMode
import id.dagara.app.data.local.model.AppDataMode
import id.dagara.app.data.local.model.AppSettingKeys
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.model.StoreSettings
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object AutoLockPolicy {
    val ALLOWED_MINUTES: List<Int> = listOf(0, 1, 5, 15)

    fun defaultAutoLockMinutesForRole(role: String?): Int {
        return if (role?.trim().equals("OWNER", ignoreCase = true)) 0 else 5
    }

    fun normalizeAutoLockMinutes(rawMinutes: Int): Int {
        return when {
            rawMinutes <= 0 -> 0
            rawMinutes == 1 -> 1
            rawMinutes in 2..10 -> 5
            else -> 15
        }
    }
}

data class IdleActivitySnapshot(
    val elapsedMillis: Long,
    val bootCount: Long?,
)

data class DevicePreferences(
    val autoPrintReceipt: Boolean = false,
    val paperSize: String = "58mm",
    val printerConnectionType: String = "BLUETOOTH",
    val printerBluetoothAddress: String = "",
    val printerBluetoothName: String = "",
    val autoCutPaper: Boolean = true,
    val openCashDrawer: Boolean = false,
    val autoLockMinutes: Int = 5,
    val ownerBiometricUnlock: Boolean = false,
    val scannerSoundFeedback: Boolean = true,
    val scannerVibrateFeedback: Boolean = true
) {
    /** USB memakai printer yang terpasang dan printer bawaan Android dipilih saat mencetak, jadi keduanya tanpa alamat. */
    val isPrinterConfigured: Boolean
        get() = printerConnectionType != "BLUETOOTH" || printerBluetoothAddress.isNotBlank()

    /** Laci hanya bisa dibuka lewat perintah thermal, bukan lewat jendela cetak Android. */
    val usesCashDrawer: Boolean get() = openCashDrawer && printerConnectionType != "SYSTEM"
}

data class CachedStoreConfig(
    val storeName: String = "",
    val branchLabel: String? = null,
    val address: String? = null,
    val phone: String? = null,
    val receiptHeader: String? = null,
    val receiptFooter: String? = null,
    val storeNpwp: String? = null,
    val taxEnabled: Boolean = false,
    val taxRate: BigDecimal = BigDecimal("11.00"),
    val taxMode: String = "EXCLUDE",
    val taxLabel: String = "PPN",
    val cashRoundingUnit: Int = 0,
    val cashRoundingRule: String = "NEAREST"
)

data class TrustedClockAnchor(
    val serverAnchorMillis: Long,
    val elapsedAnchorMillis: Long,
    val bootCount: Long?,
    val lastTrustedMillis: Long,
)

/** Identitas struk & batas diskon dari `GET /api/v1/settings` (outlet kasir). */
data class ReceiptIdentityExtras(
    val outletId: String? = null,
    val cashierDiscountLimitPct: java.math.BigDecimal? = null,
    val showLogoOnReceipt: Boolean = false,
    val receiptLogoUrl: String? = null,
    val qrisUrl: String? = null,
    /** JSON `ReceiptBankAccountDto[]` (hanya rekening showOnReceipt, terurut sortOrder). */
    val bankAccountsJson: String? = null,
)

data class CachedTerminalConfig(
    val terminalCode: String? = null,
    val label: String? = null,
    val syncedAtMillis: Long? = null,
)

class LocalAppSettingsDataSource(
    private val appSettingDao: AppSettingDao
) {
    val userNames = DeviceUserNames(appSettingDao)

    suspend fun getDataMode(): AppDataMode {
        return appSettingDao.get(AppSettingKeys.DATA_MODE)?.toAppDataMode()
            ?: AppDataMode.SYNC_SERVER
    }

    fun observeDataMode(): Flow<AppDataMode> {
        return appSettingDao.observeSettings()
            .map { settings ->
                settings.firstOrNull { setting -> setting.key == AppSettingKeys.DATA_MODE }?.toAppDataMode()
                    ?: AppDataMode.SYNC_SERVER
            }
            .distinctUntilChanged()
    }

    suspend fun getDevicePreferences(role: String? = null): DevicePreferences {
        val storedAutoLock = appSettingDao.getValue(AppSettingKeys.AUTO_LOCK_MINUTES)
            ?.toIntOrNull()
        val effectiveAutoLock = if (storedAutoLock != null) {
            AutoLockPolicy.normalizeAutoLockMinutes(storedAutoLock)
        } else {
            AutoLockPolicy.defaultAutoLockMinutesForRole(role)
        }
        return DevicePreferences(
            autoPrintReceipt = appSettingDao.getValue(AppSettingKeys.AUTO_PRINT_SALE)
                ?.toBooleanStrictOrNull() ?: false,
            paperSize = appSettingDao.getValue(AppSettingKeys.PAPER_SIZE)
                ?.takeIf { it == "58mm" || it == "80mm" } ?: "58mm",
            printerConnectionType = appSettingDao.getValue(AppSettingKeys.PRINTER_CONNECTION_TYPE)
                ?.takeIf { it in listOf("BLUETOOTH", "USB", "SYSTEM") } ?: "BLUETOOTH",
            printerBluetoothAddress = appSettingDao.getValue(AppSettingKeys.PRINTER_BLUETOOTH_ADDRESS).orEmpty(),
            printerBluetoothName = appSettingDao.getValue(AppSettingKeys.PRINTER_BLUETOOTH_NAME).orEmpty(),
            autoCutPaper = appSettingDao.getValue(AppSettingKeys.PRINTER_AUTO_CUT)
                ?.toBooleanStrictOrNull() ?: true,
            openCashDrawer = appSettingDao.getValue(AppSettingKeys.PRINTER_OPEN_DRAWER)
                ?.toBooleanStrictOrNull() ?: false,
            autoLockMinutes = effectiveAutoLock,
            ownerBiometricUnlock = appSettingDao.getValue(AppSettingKeys.OWNER_BIOMETRIC_UNLOCK)
                ?.toBooleanStrictOrNull() ?: false,
            scannerSoundFeedback = appSettingDao.getValue(AppSettingKeys.SCANNER_SOUND_FEEDBACK)
                ?.toBooleanStrictOrNull() ?: true,
            scannerVibrateFeedback = appSettingDao.getValue(AppSettingKeys.SCANNER_VIBRATE_FEEDBACK)
                ?.toBooleanStrictOrNull() ?: true
        )
    }

    suspend fun setDevicePreferences(preferences: DevicePreferences) = appSettingDao.upsertAll(
        printerEntries(preferences) + screenLockEntries(preferences.autoLockMinutes, preferences.ownerBiometricUnlock),
    )

    /** Hanya printer dan pemindai; kunci aplikasi di HP yang dipakai bergantian tidak ikut berubah. */
    suspend fun setPrinterPreferences(preferences: DevicePreferences) = appSettingDao.upsertAll(printerEntries(preferences))

    /** Hanya kunci aplikasi. */
    suspend fun setScreenLock(autoLockMinutes: Int, ownerBiometricUnlock: Boolean) =
        appSettingDao.upsertAll(screenLockEntries(autoLockMinutes, ownerBiometricUnlock))

    private fun printerEntries(preferences: DevicePreferences): List<AppSettingEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            AppSettingEntity(AppSettingKeys.AUTO_PRINT_SALE, preferences.autoPrintReceipt.toString(), now),
            AppSettingEntity(AppSettingKeys.PAPER_SIZE, preferences.paperSize, now),
            AppSettingEntity(AppSettingKeys.PRINTER_CONNECTION_TYPE, preferences.printerConnectionType, now),
            AppSettingEntity(AppSettingKeys.PRINTER_BLUETOOTH_ADDRESS, preferences.printerBluetoothAddress, now),
            AppSettingEntity(AppSettingKeys.PRINTER_BLUETOOTH_NAME, preferences.printerBluetoothName, now),
            AppSettingEntity(AppSettingKeys.PRINTER_AUTO_CUT, preferences.autoCutPaper.toString(), now),
            AppSettingEntity(AppSettingKeys.PRINTER_OPEN_DRAWER, preferences.openCashDrawer.toString(), now),
            AppSettingEntity(AppSettingKeys.SCANNER_SOUND_FEEDBACK, preferences.scannerSoundFeedback.toString(), now),
            AppSettingEntity(AppSettingKeys.SCANNER_VIBRATE_FEEDBACK, preferences.scannerVibrateFeedback.toString(), now),
        )
    }

    private fun screenLockEntries(autoLockMinutes: Int, ownerBiometricUnlock: Boolean): List<AppSettingEntity> {
        val now = System.currentTimeMillis()
        val minutes = AutoLockPolicy.normalizeAutoLockMinutes(autoLockMinutes)
        return listOf(
            AppSettingEntity(AppSettingKeys.AUTO_LOCK_MINUTES, minutes.toString(), now),
            AppSettingEntity(AppSettingKeys.OWNER_BIOMETRIC_UNLOCK, (ownerBiometricUnlock && minutes > 0).toString(), now),
        )
    }

    suspend fun getEffectiveAutoLockMinutes(role: String?): Int {
        val stored = appSettingDao.getValue(AppSettingKeys.AUTO_LOCK_MINUTES)?.toIntOrNull()
        return if (stored != null) {
            AutoLockPolicy.normalizeAutoLockMinutes(stored)
        } else {
            AutoLockPolicy.defaultAutoLockMinutesForRole(role)
        }
    }

    fun observeEffectiveAutoLockMinutes(roleProvider: () -> String?): Flow<Int> {
        return appSettingDao.observeSettings()
            .map { settings ->
                val stored = settings.firstOrNull { it.key == AppSettingKeys.AUTO_LOCK_MINUTES }
                    ?.value?.toIntOrNull()
                if (stored != null) {
                    AutoLockPolicy.normalizeAutoLockMinutes(stored)
                } else {
                    AutoLockPolicy.defaultAutoLockMinutesForRole(roleProvider())
                }
            }
            .distinctUntilChanged()
    }

    suspend fun getOwnerBiometricUnlock(): Boolean {
        return appSettingDao.getValue(AppSettingKeys.OWNER_BIOMETRIC_UNLOCK)
            ?.toBooleanStrictOrNull() ?: false
    }

    fun observeOwnerBiometricUnlock(): Flow<Boolean> {
        return appSettingDao.observeSettings()
            .map { settings ->
                settings.firstOrNull { it.key == AppSettingKeys.OWNER_BIOMETRIC_UNLOCK }
                    ?.value?.toBooleanStrictOrNull() ?: false
            }
            .distinctUntilChanged()
    }

    suspend fun getIdleActivitySnapshot(): IdleActivitySnapshot? {
        val elapsed = appSettingDao.getValue(AppSettingKeys.IDLE_LAST_ACTIVITY_ELAPSED)
            ?.toLongOrNull() ?: return null
        val bootCount = appSettingDao.getValue(AppSettingKeys.IDLE_LAST_ACTIVITY_BOOT_COUNT)
            ?.trim()?.takeIf(String::isNotBlank)?.toLongOrNull()
        return IdleActivitySnapshot(elapsedMillis = elapsed, bootCount = bootCount)
    }

    suspend fun setIdleActivitySnapshot(snapshot: IdleActivitySnapshot) {
        val now = System.currentTimeMillis()
        appSettingDao.upsertAll(
            listOf(
                AppSettingEntity(
                    key = AppSettingKeys.IDLE_LAST_ACTIVITY_ELAPSED,
                    value = snapshot.elapsedMillis.toString(),
                    updatedAt = now,
                ),
                AppSettingEntity(
                    key = AppSettingKeys.IDLE_LAST_ACTIVITY_BOOT_COUNT,
                    value = snapshot.bootCount?.toString().orEmpty(),
                    updatedAt = now,
                ),
            )
        )
    }

    suspend fun clearIdleActivitySnapshot() {
        val now = System.currentTimeMillis()
        appSettingDao.upsertAll(
            listOf(
                AppSettingEntity(AppSettingKeys.IDLE_LAST_ACTIVITY_ELAPSED, "", now),
                AppSettingEntity(AppSettingKeys.IDLE_LAST_ACTIVITY_BOOT_COUNT, "", now),
            )
        )
    }

    suspend fun isPinConfirmed(userKey: String): Boolean {
        val normalized = userKey.trim().takeIf(String::isNotBlank) ?: return false
        return appSettingDao.getValue("${AppSettingKeys.PIN_CONFIRMED_PREFIX}$normalized")
            ?.toBooleanStrictOrNull() ?: false
    }

    suspend fun markPinConfirmed(userKey: String) {
        val normalized = userKey.trim().takeIf(String::isNotBlank) ?: return
        appSettingDao.upsert(
            AppSettingEntity(
                key = "${AppSettingKeys.PIN_CONFIRMED_PREFIX}$normalized",
                value = "true",
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun getCachedStoreConfig(expectedTenantId: String? = null): CachedStoreConfig {
        val expected = expectedTenantId?.trim().orEmpty()
        if (expected.isNotEmpty()) {
            val storedTenant = appSettingDao.getValue(AppSettingKeys.ACTIVE_TENANT_ID)?.trim().orEmpty()
            if (storedTenant.isNotEmpty() && !storedTenant.equals(expected, ignoreCase = true)) {
                return CachedStoreConfig()
            }
        }
        return mapToCachedStoreConfig { key -> appSettingDao.getValue(key) }
    }

    fun observeCachedStoreConfig(expectedTenantId: String? = null): Flow<CachedStoreConfig> {
        val expected = expectedTenantId?.trim().orEmpty()
        return appSettingDao.observeSettings()
            .map { settings ->
                val byKey = settings.associate { it.key to it.value }
                if (expected.isNotEmpty()) {
                    val storedTenant = byKey[AppSettingKeys.ACTIVE_TENANT_ID]?.trim().orEmpty()
                    if (storedTenant.isNotEmpty() && !storedTenant.equals(expected, ignoreCase = true)) {
                        return@map CachedStoreConfig()
                    }
                }
                mapToCachedStoreConfig { key -> byKey[key] }
            }
            .distinctUntilChanged()
    }

    private inline fun mapToCachedStoreConfig(lookup: (String) -> String?): CachedStoreConfig {
        return CachedStoreConfig(
            storeName = lookup(AppSettingKeys.CACHED_STORE_NAME)?.trim().orEmpty(),
            branchLabel = lookup(AppSettingKeys.CACHED_STORE_BRANCH_LABEL)?.trim()?.takeIf(String::isNotBlank),
            address = lookup(AppSettingKeys.CACHED_STORE_ADDRESS)?.trim()?.takeIf(String::isNotBlank),
            phone = lookup(AppSettingKeys.CACHED_STORE_PHONE)?.trim()?.takeIf(String::isNotBlank),
            receiptHeader = lookup(AppSettingKeys.CACHED_STORE_RECEIPT_HEADER)?.trim()?.takeIf(String::isNotBlank),
            receiptFooter = lookup(AppSettingKeys.CACHED_STORE_RECEIPT_FOOTER)?.trim()?.takeIf(String::isNotBlank),
            storeNpwp = lookup(AppSettingKeys.CACHED_STORE_NPWP)?.trim()?.takeIf(String::isNotBlank),
            taxEnabled = lookup(AppSettingKeys.CACHED_TAX_ENABLED)?.toBooleanStrictOrNull() ?: false,
            taxRate = lookup(AppSettingKeys.CACHED_TAX_RATE)?.toBigDecimalOrNull() ?: BigDecimal("11.00"),
            taxMode = lookup(AppSettingKeys.CACHED_TAX_MODE)?.takeIf { it == "EXCLUDE" || it == "INCLUDE" } ?: "EXCLUDE",
            taxLabel = lookup(AppSettingKeys.CACHED_TAX_LABEL)?.takeIf(String::isNotBlank) ?: "PPN",
            cashRoundingUnit = lookup(AppSettingKeys.CACHED_CASH_ROUNDING_UNIT)?.toIntOrNull()?.takeIf { it in setOf(0, 100, 500, 1000) } ?: 0,
            cashRoundingRule = lookup(AppSettingKeys.CACHED_CASH_ROUNDING_RULE)?.takeIf { it in setOf("NEAREST", "DOWN", "UP") } ?: "NEAREST",
        )
    }

    suspend fun setCachedStoreConfig(settings: StoreSettings) {
        val now = System.currentTimeMillis()
        appSettingDao.upsertAll(
            listOf(
                AppSettingEntity(AppSettingKeys.CACHED_STORE_NAME, settings.storeName.trim(), now),
                AppSettingEntity(AppSettingKeys.CACHED_STORE_BRANCH_LABEL, settings.branchLabel?.trim().orEmpty(), now),
                AppSettingEntity(AppSettingKeys.CACHED_STORE_ADDRESS, settings.address?.trim().orEmpty(), now),
                AppSettingEntity(AppSettingKeys.CACHED_STORE_PHONE, settings.phone?.trim().orEmpty(), now),
                AppSettingEntity(AppSettingKeys.CACHED_STORE_RECEIPT_HEADER, settings.receiptHeader?.trim().orEmpty(), now),
                AppSettingEntity(AppSettingKeys.CACHED_STORE_RECEIPT_FOOTER, settings.receiptFooter?.trim().orEmpty(), now),
                AppSettingEntity(AppSettingKeys.CACHED_STORE_NPWP, settings.storeNpwp?.trim().orEmpty(), now),
                AppSettingEntity(AppSettingKeys.CACHED_TAX_ENABLED, settings.taxEnabled.toString(), now),
                AppSettingEntity(AppSettingKeys.CACHED_TAX_RATE, settings.taxRate.toPlainString(), now),
                AppSettingEntity(AppSettingKeys.CACHED_TAX_MODE, settings.taxMode, now),
                AppSettingEntity(AppSettingKeys.CACHED_TAX_LABEL, settings.taxLabel, now),
                AppSettingEntity(AppSettingKeys.CACHED_CASH_ROUNDING_UNIT, settings.cashRoundingUnit.toString(), now),
                AppSettingEntity(AppSettingKeys.CACHED_CASH_ROUNDING_RULE, settings.cashRoundingRule, now)
            )
        )
    }

    suspend fun setLastSuccessfulSyncAt(ownerUserId: String, timestampMillis: Long) {
        val normalizedOwner = ownerUserId.trim().takeIf(String::isNotBlank) ?: return
        appSettingDao.upsert(
            AppSettingEntity(
                key = lastSuccessSettingKey(normalizedOwner),
                value = timestampMillis.toString(),
                updatedAt = timestampMillis,
            )
        )
    }

    suspend fun getLastSuccessfulSyncAt(ownerUserId: String): Long? {
        val normalizedOwner = ownerUserId.trim().takeIf(String::isNotBlank) ?: return null
        return appSettingDao.getValue(lastSuccessSettingKey(normalizedOwner))?.toLongOrNull()
    }

    fun observeLastSuccessfulSyncAt(ownerUserId: String): Flow<Long?> {
        val normalizedOwner = ownerUserId.trim()
        val key = lastSuccessSettingKey(normalizedOwner)
        return appSettingDao.observeSettings()
            .map { settings ->
                if (normalizedOwner.isBlank()) {
                    null
                } else {
                    settings.firstOrNull { it.key == key }?.value?.toLongOrNull()
                }
            }
            .distinctUntilChanged()
    }

    private fun lastSuccessSettingKey(normalizedOwner: String): String {
        return "${AppSettingKeys.SYNC_LAST_SUCCESS_PREFIX}$normalizedOwner"
    }

    suspend fun getTrustedClockAnchor(): TrustedClockAnchor? {
        val serverAnchor = appSettingDao.getValue(AppSettingKeys.TRUSTED_CLOCK_SERVER_ANCHOR_MILLIS)
            ?.toLongOrNull() ?: return null
        val elapsedAnchor = appSettingDao.getValue(AppSettingKeys.TRUSTED_CLOCK_ELAPSED_ANCHOR_MILLIS)
            ?.toLongOrNull() ?: return null
        val bootCount = appSettingDao.getValue(AppSettingKeys.TRUSTED_CLOCK_BOOT_COUNT)
            ?.toLongOrNull()
        val lastTrusted = appSettingDao.getValue(AppSettingKeys.TRUSTED_CLOCK_LAST_TRUSTED_MILLIS)
            ?.toLongOrNull() ?: serverAnchor
        return TrustedClockAnchor(
            serverAnchorMillis = serverAnchor,
            elapsedAnchorMillis = elapsedAnchor,
            bootCount = bootCount,
            lastTrustedMillis = maxOf(lastTrusted, serverAnchor),
        )
    }

    suspend fun setTrustedClockAnchor(anchor: TrustedClockAnchor) {
        val entries = buildList {
            add(
                AppSettingEntity(
                    key = AppSettingKeys.TRUSTED_CLOCK_SERVER_ANCHOR_MILLIS,
                    value = anchor.serverAnchorMillis.toString(),
                    updatedAt = anchor.serverAnchorMillis,
                )
            )
            add(
                AppSettingEntity(
                    key = AppSettingKeys.TRUSTED_CLOCK_ELAPSED_ANCHOR_MILLIS,
                    value = anchor.elapsedAnchorMillis.toString(),
                    updatedAt = anchor.serverAnchorMillis,
                )
            )
            add(
                AppSettingEntity(
                    key = AppSettingKeys.TRUSTED_CLOCK_BOOT_COUNT,
                    value = anchor.bootCount?.toString().orEmpty(),
                    updatedAt = anchor.serverAnchorMillis,
                )
            )
            add(
                AppSettingEntity(
                    key = AppSettingKeys.TRUSTED_CLOCK_LAST_TRUSTED_MILLIS,
                    value = anchor.lastTrustedMillis.toString(),
                    updatedAt = anchor.serverAnchorMillis,
                )
            )
        }
        appSettingDao.upsertAll(entries)
    }

    suspend fun updateLastTrustedClockMillis(timestampMillis: Long) {
        val current = appSettingDao.getValue(AppSettingKeys.TRUSTED_CLOCK_LAST_TRUSTED_MILLIS)
            ?.toLongOrNull() ?: 0L
        if (timestampMillis <= current) return
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.TRUSTED_CLOCK_LAST_TRUSTED_MILLIS,
                value = timestampMillis.toString(),
                updatedAt = timestampMillis,
            )
        )
    }

    suspend fun isTimeConflictAlreadyRecovered(entityType: String, clientGeneratedId: String): Boolean {
        val key = timeConflictRecoveredKey(entityType, clientGeneratedId)
        return appSettingDao.getValue(key)?.isNotBlank() == true
    }

    suspend fun markTimeConflictRecovered(
        entityType: String,
        clientGeneratedId: String,
        recoveredAtMillis: Long,
    ) {
        val key = timeConflictRecoveredKey(entityType, clientGeneratedId)
        appSettingDao.upsert(
            AppSettingEntity(
                key = key,
                value = recoveredAtMillis.toString(),
                updatedAt = recoveredAtMillis,
            )
        )
    }

    private fun timeConflictRecoveredKey(entityType: String, clientGeneratedId: String): String {
        return "${AppSettingKeys.SYNC_TIME_CONFLICT_RECOVERED_PREFIX}${entityType.trim().uppercase()}_${clientGeneratedId.trim()}"
    }

    suspend fun getHistoryCacheLastRetentionAt(): Long? {
        return appSettingDao.getValue(AppSettingKeys.HISTORY_CACHE_LAST_RETENTION_MILLIS)?.toLongOrNull()
    }

    suspend fun setHistoryCacheLastRetentionAt(timestampMillis: Long) {
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.HISTORY_CACHE_LAST_RETENTION_MILLIS,
                value = timestampMillis.toString(),
                updatedAt = timestampMillis,
            )
        )
    }

    suspend fun getLocalDataLastRetentionAt(): Long? {
        return appSettingDao.getValue(AppSettingKeys.LOCAL_DATA_LAST_RETENTION_MILLIS)?.toLongOrNull()
    }

    suspend fun setLocalDataLastRetentionAt(timestampMillis: Long) {
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.LOCAL_DATA_LAST_RETENTION_MILLIS,
                value = timestampMillis.toString(),
                updatedAt = timestampMillis,
            )
        )
    }

    suspend fun getTerminalConfig(): CachedTerminalConfig {
        val code = appSettingDao.getValue(AppSettingKeys.TERMINAL_CODE)?.trim()?.takeIf(String::isNotBlank)
        val label = appSettingDao.getValue(AppSettingKeys.TERMINAL_LABEL)?.trim()?.takeIf(String::isNotBlank)
        val syncedAt = appSettingDao.getValue(AppSettingKeys.TERMINAL_SYNCED_AT)?.toLongOrNull()
        return CachedTerminalConfig(
            terminalCode = code,
            label = label,
            syncedAtMillis = syncedAt,
        )
    }

    fun observeTerminalConfig(): Flow<CachedTerminalConfig> {
        return appSettingDao.observeSettings()
            .map { settings ->
                val byKey = settings.associate { it.key to it.value }
                CachedTerminalConfig(
                    terminalCode = byKey[AppSettingKeys.TERMINAL_CODE]?.trim()?.takeIf(String::isNotBlank),
                    label = byKey[AppSettingKeys.TERMINAL_LABEL]?.trim()?.takeIf(String::isNotBlank),
                    syncedAtMillis = byKey[AppSettingKeys.TERMINAL_SYNCED_AT]?.toLongOrNull(),
                )
            }
            .distinctUntilChanged()
    }

    suspend fun getTerminalCode(): String? {
        return appSettingDao.getValue(AppSettingKeys.TERMINAL_CODE)?.trim()?.takeIf(String::isNotBlank)
    }

    suspend fun setTerminalConfig(
        terminalCode: String,
        label: String?,
        syncedAtMillis: Long,
    ) {
        appSettingDao.upsertAll(
            listOf(
                AppSettingEntity(AppSettingKeys.TERMINAL_CODE, terminalCode.trim(), syncedAtMillis),
                AppSettingEntity(AppSettingKeys.TERMINAL_LABEL, label?.trim().orEmpty(), syncedAtMillis),
                AppSettingEntity(AppSettingKeys.TERMINAL_SYNCED_AT, syncedAtMillis.toString(), syncedAtMillis),
            )
        )
    }

    suspend fun clearTerminalConfig(syncedAtMillis: Long) {
        appSettingDao.upsertAll(
            listOf(
                AppSettingEntity(AppSettingKeys.TERMINAL_CODE, "", syncedAtMillis),
                AppSettingEntity(AppSettingKeys.TERMINAL_LABEL, "", syncedAtMillis),
                AppSettingEntity(AppSettingKeys.TERMINAL_SYNCED_AT, syncedAtMillis.toString(), syncedAtMillis),
            )
        )
    }

    suspend fun getOwnerBalanceHidden(): Boolean {
        return appSettingDao.getValue(AppSettingKeys.OWNER_BALANCE_HIDDEN)
            ?.toBooleanStrictOrNull() ?: false
    }

    fun observeOwnerBalanceHidden(): Flow<Boolean> {
        return appSettingDao.observeSettings()
            .map { settings ->
                settings.firstOrNull { it.key == AppSettingKeys.OWNER_BALANCE_HIDDEN }
                    ?.value?.toBooleanStrictOrNull() ?: false
            }
            .distinctUntilChanged()
    }

    suspend fun setOwnerBalanceHidden(hidden: Boolean) {
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.OWNER_BALANCE_HIDDEN,
                value = hidden.toString(),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun getOwnerSidebarCollapsed(): Boolean {
        return appSettingDao.getValue(AppSettingKeys.OWNER_SIDEBAR_COLLAPSED)
            ?.toBooleanStrictOrNull() ?: false
    }

    fun observeOwnerSidebarCollapsed(): Flow<Boolean> {
        return appSettingDao.observeSettings()
            .map { settings ->
                settings.firstOrNull { it.key == AppSettingKeys.OWNER_SIDEBAR_COLLAPSED }
                    ?.value?.toBooleanStrictOrNull() ?: false
            }
            .distinctUntilChanged()
    }

    suspend fun setOwnerSidebarCollapsed(collapsed: Boolean) {
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.OWNER_SIDEBAR_COLLAPSED,
                value = collapsed.toString(),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    /** Tab terakhir halaman Kategori & satuan; `null` bila belum pernah dibuka. */
    suspend fun getKategoriSatuanLastTab(): String? {
        return appSettingDao.getValue(AppSettingKeys.KATEGORI_SATUAN_LAST_TAB)?.takeIf(String::isNotBlank)
    }

    suspend fun setKategoriSatuanLastTab(tab: String) {
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.KATEGORI_SATUAN_LAST_TAB,
                value = tab,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    fun observeOwnerNotificationReadFingerprints(tenantId: String): Flow<Map<String, String>> {
        val cleaned = tenantId.trim()
        if (cleaned.isEmpty()) return kotlinx.coroutines.flow.flowOf(emptyMap())
        val key = AppSettingKeys.OWNER_NOTIF_READ_PREFIX + cleaned
        return appSettingDao.observeSettings()
            .map { settings ->
                decodeFingerprintMap(settings.firstOrNull { it.key == key }?.value)
            }
            .distinctUntilChanged()
    }

    suspend fun getOwnerNotificationReadFingerprints(tenantId: String): Map<String, String> {
        val cleaned = tenantId.trim()
        if (cleaned.isEmpty()) return emptyMap()
        return decodeFingerprintMap(
            appSettingDao.getValue(AppSettingKeys.OWNER_NOTIF_READ_PREFIX + cleaned)
        )
    }

    suspend fun setOwnerNotificationReadFingerprints(tenantId: String, map: Map<String, String>) {
        val cleaned = tenantId.trim()
        if (cleaned.isEmpty()) return
        val jsonObj = kotlinx.serialization.json.JsonObject(
            map.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) }
        )
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.OWNER_NOTIF_READ_PREFIX + cleaned,
                value = jsonObj.toString(),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    private fun decodeFingerprintMap(raw: String?): Map<String, String> {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return emptyMap()
        return runCatching {
            val obj = kotlinx.serialization.json.Json.parseToJsonElement(trimmed)
            if (obj !is kotlinx.serialization.json.JsonObject) {
                emptyMap()
            } else {
                obj.mapValues { (_, v) ->
                    (v as? kotlinx.serialization.json.JsonPrimitive)?.content ?: v.toString()
                }
            }
        }.getOrDefault(emptyMap())
    }

    suspend fun getActiveTenantId(): String? {
        return appSettingDao.getValue(AppSettingKeys.ACTIVE_TENANT_ID)?.trim()?.takeIf(String::isNotBlank)
    }

    suspend fun getActiveTenantCode(): String? {
        return appSettingDao.getValue(AppSettingKeys.ACTIVE_TENANT_CODE)?.trim()?.takeIf(String::isNotBlank)
    }

    suspend fun getActiveTenantName(): String? {
        return appSettingDao.getValue(AppSettingKeys.ACTIVE_TENANT_NAME)?.trim()?.takeIf(String::isNotBlank)
    }

    suspend fun setActiveTenant(tenantId: String, tenantCode: String, tenantName: String) {
        val now = System.currentTimeMillis()
        appSettingDao.upsertAll(
            listOf(
                AppSettingEntity(AppSettingKeys.ACTIVE_TENANT_ID, tenantId.trim(), now),
                AppSettingEntity(AppSettingKeys.ACTIVE_TENANT_CODE, tenantCode.trim(), now),
                AppSettingEntity(AppSettingKeys.ACTIVE_TENANT_NAME, tenantName.trim(), now),
            )
        )
    }

    suspend fun getOfflinePinValidDays(): Int {
        val raw = appSettingDao.getValue(AppSettingKeys.OFFLINE_PIN_VALID_DAYS)?.toIntOrNull()
        return (raw ?: DEFAULT_OFFLINE_PIN_VALID_DAYS).coerceIn(MIN_OFFLINE_PIN_VALID_DAYS, MAX_OFFLINE_PIN_VALID_DAYS)
    }

    suspend fun setOfflinePinValidDays(days: Int) {
        val clamped = days.coerceIn(MIN_OFFLINE_PIN_VALID_DAYS, MAX_OFFLINE_PIN_VALID_DAYS)
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.OFFLINE_PIN_VALID_DAYS,
                value = clamped.toString(),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun getLastCashierTenantCode(): String? {
        return appSettingDao.getValue(AppSettingKeys.LAST_CASHIER_TENANT_CODE)?.trim()?.takeIf(String::isNotBlank)
    }

    suspend fun setLastCashierTenantCode(tenantCode: String) {
        val normalized = tenantCode.trim()
        if (normalized.isEmpty()) return
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.LAST_CASHIER_TENANT_CODE,
                value = normalized,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun getLastLoginMode(): String? {
        return appSettingDao.getValue(AppSettingKeys.LAST_LOGIN_MODE)?.trim()?.takeIf(String::isNotBlank)
    }

    suspend fun setLastLoginMode(mode: String) {
        val normalized = mode.trim().uppercase()
        if (normalized.isEmpty()) return
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.LAST_LOGIN_MODE,
                value = normalized,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    // region Fase 11b-1: delta sync & identitas struk

    /** `meta.serverTime` sinkron delta terakhir yang berhasil untuk [resource] (products, units, ...). */
    suspend fun getDeltaCursor(resource: String): String? =
        appSettingDao.getValue(AppSettingKeys.DELTA_CURSOR_PREFIX + resource)?.trim()?.takeIf(String::isNotBlank)

    suspend fun setDeltaCursor(resource: String, serverTime: String) {
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.DELTA_CURSOR_PREFIX + resource,
                value = serverTime.trim(),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun clearDeltaCursor(resource: String) {
        appSettingDao.deleteByKeys(listOf(AppSettingKeys.DELTA_CURSOR_PREFIX + resource))
    }

    suspend fun arePurchasePricesCleared(): Boolean =
        appSettingDao.getValue(AppSettingKeys.PURCHASE_PRICES_CLEARED)?.toBooleanStrictOrNull() ?: false

    suspend fun setPurchasePricesCleared(cleared: Boolean) {
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.PURCHASE_PRICES_CLEARED,
                value = cleared.toString(),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun clearDeltaCursors() {
        appSettingDao.deleteByKeyPrefix(AppSettingKeys.DELTA_CURSOR_PREFIX)
    }

    suspend fun getReceiptIdentityExtras(expectedTenantId: String? = null): ReceiptIdentityExtras {
        val expected = expectedTenantId?.trim().orEmpty()
        if (expected.isNotEmpty()) {
            val storedTenant = appSettingDao.getValue(AppSettingKeys.ACTIVE_TENANT_ID)?.trim().orEmpty()
            if (storedTenant.isNotEmpty() && !storedTenant.equals(expected, ignoreCase = true)) {
                return ReceiptIdentityExtras()
            }
        }
        return mapToReceiptIdentityExtras { key -> appSettingDao.getValue(key) }
    }

    fun observeReceiptIdentityExtras(expectedTenantId: String? = null): Flow<ReceiptIdentityExtras> {
        val expected = expectedTenantId?.trim().orEmpty()
        return appSettingDao.observeSettings()
            .map { settings ->
                val byKey = settings.associate { it.key to it.value }
                if (expected.isNotEmpty()) {
                    val storedTenant = byKey[AppSettingKeys.ACTIVE_TENANT_ID]?.trim().orEmpty()
                    if (storedTenant.isNotEmpty() && !storedTenant.equals(expected, ignoreCase = true)) {
                        return@map ReceiptIdentityExtras()
                    }
                }
                mapToReceiptIdentityExtras { key -> byKey[key] }
            }
            .distinctUntilChanged()
    }

    private inline fun mapToReceiptIdentityExtras(lookup: (String) -> String?): ReceiptIdentityExtras {
        return ReceiptIdentityExtras(
            outletId = lookup(AppSettingKeys.CACHED_OUTLET_ID)?.takeIf(String::isNotBlank),
            cashierDiscountLimitPct = lookup(AppSettingKeys.CACHED_CASHIER_DISCOUNT_LIMIT_PCT)
                ?.toBigDecimalOrNull(),
            showLogoOnReceipt = lookup(AppSettingKeys.CACHED_SHOW_LOGO_ON_RECEIPT)?.toBooleanStrictOrNull() ?: false,
            receiptLogoUrl = lookup(AppSettingKeys.CACHED_RECEIPT_LOGO_URL)?.takeIf(String::isNotBlank),
            qrisUrl = lookup(AppSettingKeys.CACHED_QRIS_URL)?.takeIf(String::isNotBlank),
            bankAccountsJson = lookup(AppSettingKeys.CACHED_RECEIPT_BANK_ACCOUNTS_JSON)?.takeIf(String::isNotBlank),
        )
    }

    suspend fun updateReceiptMediaState(
        outletId: String? = null,
        showLogoOnReceipt: Boolean? = null,
        receiptLogoUrl: String? = null,
        clearLogoUrl: Boolean = false,
        qrisUrl: String? = null,
        clearQrisUrl: Boolean = false,
        bankAccountsJson: String? = null,
        updateBankAccounts: Boolean = false,
    ) {
        val current = getReceiptIdentityExtras()
        setReceiptIdentityExtras(
            current.copy(
                outletId = outletId?.takeIf(String::isNotBlank) ?: current.outletId,
                showLogoOnReceipt = showLogoOnReceipt ?: current.showLogoOnReceipt,
                receiptLogoUrl = if (clearLogoUrl) null else (receiptLogoUrl ?: current.receiptLogoUrl),
                qrisUrl = if (clearQrisUrl) null else (qrisUrl ?: current.qrisUrl),
                bankAccountsJson = if (updateBankAccounts) bankAccountsJson else current.bankAccountsJson,
            )
        )
    }

    suspend fun setReceiptIdentityExtras(extras: ReceiptIdentityExtras) {
        val now = System.currentTimeMillis()
        appSettingDao.upsertAll(
            listOf(
                AppSettingEntity(AppSettingKeys.CACHED_OUTLET_ID, extras.outletId.orEmpty(), now),
                AppSettingEntity(
                    AppSettingKeys.CACHED_CASHIER_DISCOUNT_LIMIT_PCT,
                    extras.cashierDiscountLimitPct?.toPlainString().orEmpty(),
                    now,
                ),
                AppSettingEntity(AppSettingKeys.CACHED_SHOW_LOGO_ON_RECEIPT, extras.showLogoOnReceipt.toString(), now),
                AppSettingEntity(AppSettingKeys.CACHED_RECEIPT_LOGO_URL, extras.receiptLogoUrl.orEmpty(), now),
                AppSettingEntity(AppSettingKeys.CACHED_QRIS_URL, extras.qrisUrl.orEmpty(), now),
                AppSettingEntity(AppSettingKeys.CACHED_RECEIPT_BANK_ACCOUNTS_JSON, extras.bankAccountsJson.orEmpty(), now),
            )
        )
    }

    // endregion

    suspend fun getCachedDocumentSettings(expectedTenantId: String?): DocumentSettings? {
        val cleanedExpected = expectedTenantId?.trim().orEmpty()
        if (cleanedExpected.isEmpty()) return null
        val storedTenant = appSettingDao.getValue(AppSettingKeys.CACHED_DOCUMENT_SETTINGS_TENANT_ID)?.trim().orEmpty()
        if (!storedTenant.equals(cleanedExpected, ignoreCase = true)) return null
        return decodeDocumentSettings(appSettingDao.getValue(AppSettingKeys.CACHED_DOCUMENT_SETTINGS_JSON))
    }

    fun observeCachedDocumentSettings(expectedTenantId: String?): Flow<DocumentSettings?> {
        val cleanedExpected = expectedTenantId?.trim().orEmpty()
        if (cleanedExpected.isEmpty()) return kotlinx.coroutines.flow.flowOf(null)
        return appSettingDao.observeSettings()
            .map { settings ->
                val byKey = settings.associate { it.key to it.value }
                val storedTenant = byKey[AppSettingKeys.CACHED_DOCUMENT_SETTINGS_TENANT_ID]?.trim().orEmpty()
                if (!storedTenant.equals(cleanedExpected, ignoreCase = true)) {
                    null
                } else {
                    decodeDocumentSettings(byKey[AppSettingKeys.CACHED_DOCUMENT_SETTINGS_JSON])
                }
            }
            .distinctUntilChanged()
    }

    suspend fun setCachedDocumentSettings(tenantId: String, settings: DocumentSettings) {
        val cleanedTenant = tenantId.trim()
        if (cleanedTenant.isEmpty()) return
        val now = System.currentTimeMillis()
        val encoded = DOCUMENT_JSON.encodeToString(settings)
        appSettingDao.upsertAll(
            listOf(
                AppSettingEntity(AppSettingKeys.CACHED_DOCUMENT_SETTINGS_TENANT_ID, cleanedTenant, now),
                AppSettingEntity(AppSettingKeys.CACHED_DOCUMENT_SETTINGS_JSON, encoded, now),
            )
        )
    }

    suspend fun clearCachedDocumentSettings() {
        appSettingDao.deleteByKeys(
            listOf(
                AppSettingKeys.CACHED_DOCUMENT_SETTINGS_TENANT_ID,
                AppSettingKeys.CACHED_DOCUMENT_SETTINGS_JSON,
            )
        )
    }

    private fun decodeDocumentSettings(raw: String?): DocumentSettings? {
        val trimmed = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return runCatching { DOCUMENT_JSON.decodeFromString<DocumentSettings>(trimmed) }.getOrNull()
    }

    suspend fun clearTenantScopedSettings() {
        appSettingDao.deleteByKeys(
            listOf(
                AppSettingKeys.ACTIVE_TENANT_ID,
                AppSettingKeys.ACTIVE_TENANT_CODE,
                AppSettingKeys.ACTIVE_TENANT_NAME,
                AppSettingKeys.OFFLINE_PIN_VALID_DAYS,
                AppSettingKeys.CACHED_STORE_NAME,
                AppSettingKeys.CACHED_STORE_BRANCH_LABEL,
                AppSettingKeys.CACHED_STORE_ADDRESS,
                AppSettingKeys.CACHED_STORE_PHONE,
                AppSettingKeys.CACHED_STORE_RECEIPT_HEADER,
                AppSettingKeys.CACHED_STORE_RECEIPT_FOOTER,
                AppSettingKeys.CACHED_STORE_NPWP,
                AppSettingKeys.CACHED_TAX_ENABLED,
                AppSettingKeys.CACHED_TAX_RATE,
                AppSettingKeys.CACHED_TAX_MODE,
                AppSettingKeys.CACHED_TAX_LABEL,
                AppSettingKeys.CACHED_CASH_ROUNDING_UNIT,
                AppSettingKeys.CACHED_CASH_ROUNDING_RULE,
                AppSettingKeys.TERMINAL_CODE,
                AppSettingKeys.TERMINAL_LABEL,
                AppSettingKeys.TERMINAL_SYNCED_AT,
                AppSettingKeys.TRUSTED_CLOCK_SERVER_ANCHOR_MILLIS,
                AppSettingKeys.TRUSTED_CLOCK_ELAPSED_ANCHOR_MILLIS,
                AppSettingKeys.TRUSTED_CLOCK_BOOT_COUNT,
                AppSettingKeys.TRUSTED_CLOCK_LAST_TRUSTED_MILLIS,
                AppSettingKeys.HISTORY_CACHE_LAST_RETENTION_MILLIS,
                AppSettingKeys.LOCAL_DATA_LAST_RETENTION_MILLIS,
                AppSettingKeys.OWNER_BALANCE_HIDDEN,
                AppSettingKeys.IDLE_LAST_ACTIVITY_ELAPSED,
                AppSettingKeys.IDLE_LAST_ACTIVITY_BOOT_COUNT,
                AppSettingKeys.CACHED_OUTLET_ID,
                AppSettingKeys.CACHED_CASHIER_DISCOUNT_LIMIT_PCT,
                AppSettingKeys.CACHED_SHOW_LOGO_ON_RECEIPT,
                AppSettingKeys.CACHED_RECEIPT_LOGO_URL,
                AppSettingKeys.CACHED_QRIS_URL,
                AppSettingKeys.CACHED_RECEIPT_BANK_ACCOUNTS_JSON,
                AppSettingKeys.CACHED_DOCUMENT_SETTINGS_TENANT_ID,
                AppSettingKeys.CACHED_DOCUMENT_SETTINGS_JSON,
                AppSettingKeys.PURCHASE_PRICES_CLEARED,
            )
        )
        appSettingDao.deleteByKeyPrefix(AppSettingKeys.DELTA_CURSOR_PREFIX)
        appSettingDao.deleteByKeyPrefix(AppSettingKeys.PIN_CONFIRMED_PREFIX)
        appSettingDao.deleteByKeyPrefix(AppSettingKeys.SYNC_LAST_SUCCESS_PREFIX)
        appSettingDao.deleteByKeyPrefix(AppSettingKeys.SYNC_TIME_CONFLICT_RECOVERED_PREFIX)
        appSettingDao.deleteByKeyPrefix(AppSettingKeys.PURCHASE_VOID_REMINDER_PREFIX)
        appSettingDao.deleteByKeyPrefix(AppSettingKeys.DEVICE_USER_NAME_PREFIX)
        appSettingDao.deleteByKeyPrefix(AppSettingKeys.BUSINESS_HOURS_PREFIX)
    }

    /**
     * Sekali per tenant per perangkat: menandai onboarding layar penuh sudah pernah tampil.
     * Sengaja tidak dihapus di [clearTenantScopedSettings].
     */
    suspend fun hasSeenOnboardingFullScreen(tenantId: String): Boolean {
        val cleaned = tenantId.trim()
        if (cleaned.isEmpty()) return false
        return appSettingDao.getValue(AppSettingKeys.ONBOARDING_FULLSCREEN_SEEN_PREFIX + cleaned)
            ?.equals("true", ignoreCase = true) == true
    }

    suspend fun markOnboardingFullScreenSeen(tenantId: String) {
        val cleaned = tenantId.trim()
        if (cleaned.isEmpty()) return
        appSettingDao.upsert(
            AppSettingEntity(
                key = AppSettingKeys.ONBOARDING_FULLSCREEN_SEEN_PREFIX + cleaned,
                value = "true",
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    companion object {
        const val DEFAULT_OFFLINE_PIN_VALID_DAYS = 7
        const val MIN_OFFLINE_PIN_VALID_DAYS = 1
        const val MAX_OFFLINE_PIN_VALID_DAYS = 30
        private val DOCUMENT_JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
