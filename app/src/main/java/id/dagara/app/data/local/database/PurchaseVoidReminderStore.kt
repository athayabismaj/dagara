package id.dagara.app.data.local.database

import id.dagara.app.data.local.dao.AppSettingDao
import id.dagara.app.data.local.entity.AppSettingEntity
import id.dagara.app.data.local.model.AppSettingKeys

/**
 * Nota pembelian salah yang gantinya sudah dicatat. Pengingatnya bertahan sampai nota itu dibatalkan atau
 * pengguna menutupnya sendiri, jadi disimpan di perangkat dan bukan hanya selama layar terbuka.
 */
interface PurchaseVoidReminders {
    /** Nomor nota penggantinya, atau `null` bila tidak ada pengingat. */
    suspend fun get(purchaseId: String): String?
    suspend fun set(purchaseId: String, replacementNumber: String)
    suspend fun clear(purchaseId: String)
}

class PurchaseVoidReminderStore(
    private val dao: AppSettingDao,
    tenantId: String?,
    userId: String?,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : PurchaseVoidReminders {

    private val prefix = "${AppSettingKeys.PURCHASE_VOID_REMINDER_PREFIX}${tenantId.orEmpty()}:${userId.orEmpty()}:"

    override suspend fun get(purchaseId: String): String? = dao.getValue(prefix + purchaseId)

    override suspend fun set(purchaseId: String, replacementNumber: String) =
        dao.upsert(AppSettingEntity(key = prefix + purchaseId, value = replacementNumber, updatedAt = clockMillis()))

    override suspend fun clear(purchaseId: String) {
        dao.deleteByKeys(listOf(prefix + purchaseId))
    }
}
