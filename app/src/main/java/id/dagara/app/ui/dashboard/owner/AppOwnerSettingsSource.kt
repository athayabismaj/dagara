package id.dagara.app.ui.dashboard.owner

import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.di.currentOutletId
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.ReceiptIdentityExtras
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.ui.settings.StoreSummary
import id.dagara.app.ui.settings.pages.ownerOutletId

/** Isi menu Pengaturan pemilik dari penyimpanan HP dan server. */
internal class AppOwnerSettingsSource(private val container: AppContainer) : OwnerSettingsSource {
    private val settings get() = container.localAppSettingsDataSource
    private val user get() = container.sessionManager.readSessionUser()

    override suspend fun savedStore(): StoreSummary? {
        val tenantId = user?.tenantId
        return storeSummaryOf(settings.getCachedStoreConfig(tenantId), settings.getReceiptIdentityExtras(tenantId))
    }

    override suspend fun savedHours(): BusinessHours? = container.currentOutletId()?.let { container.businessHoursStore.read(it) }

    override suspend fun savedDocuments(): DocumentSettings? =
        container.documentSettingsRepository.getCachedDocumentSettings(user?.tenantId)

    override suspend fun device(): DevicePreferences = settings.getDevicePreferences(user?.role)

    /** Repository menyimpan jawaban server ke HP, jadi isinya dibaca dari satu tempat. */
    override suspend fun loadStore(): StoreSummary? =
        container.storeSettingsRepository.getStoreSettings().dataOrNull()?.let { savedStore() }

    override suspend fun loadHours(): BusinessHours? =
        container.ownerOutletId()?.let { container.businessHoursRepository.load(it).dataOrNull() }

    override suspend fun loadDocuments(): DocumentSettings? = container.documentSettingsRepository.getDocumentSettings().dataOrNull()

    override suspend fun loadActiveAccountCount(): Int? =
        container.bankAccountRepository.listBankAccounts().dataOrNull()?.count { it.isActive }

    override suspend fun loadUserCount(): Int? = container.userRepository.getUsers(limit = 1).dataOrNull()?.total?.toInt()

    override suspend fun loadCashierPhoneCount(): Int? =
        container.terminalRepository.getTerminals().dataOrNull()?.count { it.isActive }

    override suspend fun loadReviewCount(): Int? =
        if (AppAccessPolicy.canDecideSyncReviews(user)) container.ownerSyncReviewRepository.getPendingCount().dataOrNull() else null

    override suspend fun loadDashboard(): DashboardReport? = container.reportsRepository.getDashboardReport().dataOrNull()
}

/** Nama toko wajib di server, jadi nama kosong berarti pengaturannya belum pernah sampai di HP ini. */
internal fun storeSummaryOf(config: CachedStoreConfig, extras: ReceiptIdentityExtras): StoreSummary? {
    if (config.storeName.isBlank()) return null
    return StoreSummary(
        name = config.storeName,
        isTaxed = config.taxEnabled,
        taxLabel = config.taxLabel,
        taxRate = config.taxRate,
        cashRoundingUnit = config.cashRoundingUnit,
        cashierDiscountLimit = extras.cashierDiscountLimitPct,
        hasReceiptLogo = extras.showLogoOnReceipt && extras.receiptLogoUrl != null,
        hasQris = extras.qrisUrl != null,
    )
}

private fun <T> RepositoryResult<T>.dataOrNull(): T? = (this as? RepositoryResult.Success)?.data
