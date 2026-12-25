package id.dagara.app.data.local.database

import id.dagara.app.data.local.dao.CheckoutDraftDao
import id.dagara.app.data.local.entity.CheckoutDraftEntity
import id.dagara.app.data.sync.runSuspendCatching

data class CheckoutDraftRecord(
    val activeCartJson: String?,
    val heldCartsJson: String?,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val updatedAt: Long
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

interface CheckoutDraftStore {
    suspend fun load(): CheckoutDraftRecord?
    /** `false` bila gagal tersimpan. */
    suspend fun save(activeCartJson: String?, heldCartsJson: String?): Boolean
    suspend fun saveForOwner(ownerUserId: String, activeCartJson: String?, heldCartsJson: String?): Boolean =
        save(activeCartJson, heldCartsJson)
    suspend fun clearAll()
}

class RoomCheckoutDraftStore(
    private val dao: CheckoutDraftDao,
    private val ownerUserIdProvider: () -> String,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val skipWhenOwnerBlank: Boolean = false,
) : CheckoutDraftStore {

    override suspend fun load(): CheckoutDraftRecord? {
        val ownerUserId = resolveOwnerUserIdOrNull() ?: return null
        val entity = runSuspendCatching { dao.get(ownerUserId) }.getOrElse { return null }
            ?: return null

        if (entity.schemaVersion != CheckoutDraftRecord.CURRENT_SCHEMA_VERSION) {
            runSuspendCatching { dao.delete(ownerUserId) }
            return null
        }

        return CheckoutDraftRecord(
            activeCartJson = entity.activeCartJson,
            heldCartsJson = entity.heldCartsJson,
            schemaVersion = entity.schemaVersion,
            updatedAt = entity.updatedAt
        )
    }

    override suspend fun save(activeCartJson: String?, heldCartsJson: String?): Boolean {
        val ownerUserId = resolveOwnerUserIdOrNull() ?: return false
        return saveForOwner(ownerUserId, activeCartJson, heldCartsJson)
    }

    override suspend fun saveForOwner(
        ownerUserId: String,
        activeCartJson: String?,
        heldCartsJson: String?
    ): Boolean {
        val resolvedOwner = ownerUserId.trim().takeIf(String::isNotBlank) ?: return false
        if (activeCartJson == null && heldCartsJson == null) {
            return runSuspendCatching { dao.delete(resolvedOwner) }.isSuccess
        }
        val entity = CheckoutDraftEntity(
            ownerUserId = resolvedOwner,
            activeCartJson = activeCartJson,
            heldCartsJson = heldCartsJson,
            schemaVersion = CheckoutDraftRecord.CURRENT_SCHEMA_VERSION,
            updatedAt = clockMillis()
        )
        return runSuspendCatching { dao.upsert(entity) }.isSuccess
    }

    override suspend fun clearAll() {
        val ownerUserId = resolveOwnerUserIdOrNull() ?: return
        runSuspendCatching { dao.delete(ownerUserId) }
    }

    private fun resolveOwnerUserIdOrNull(): String? {
        val trimmed = ownerUserIdProvider().trim()
        if (trimmed.isNotBlank()) return trimmed
        return if (skipWhenOwnerBlank) null else DEFAULT_OWNER_USER_ID
    }

    companion object {
        const val DEFAULT_OWNER_USER_ID: String = "anonymous"
    }
}
