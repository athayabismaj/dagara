package id.dagara.app.data.local.document

import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Penyimpanan draf dokumen di memori yang terikat tenant.
 * Dibersihkan saat pindah usaha, keluar, atau hapus data lokal melalui [TenantLocalIsolationManager].
 */
object DocumentSessionStore {
    const val TEMP_DOCUMENTS_DIR = "documents"

    private val drafts = ConcurrentHashMap<String, Any>()

    fun putDraft(tenantId: String?, key: String, value: Any) {
        val scopedKey = scopedKey(tenantId, key) ?: return
        drafts[scopedKey] = value
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getDraft(tenantId: String?, key: String): T? {
        val scopedKey = scopedKey(tenantId, key) ?: return null
        return drafts[scopedKey] as? T
    }

    fun removeDraft(tenantId: String?, key: String) {
        val scopedKey = scopedKey(tenantId, key) ?: return
        drafts.remove(scopedKey)
    }

    fun clearAllDrafts() {
        drafts.clear()
    }

    fun clearTempDocumentFiles(cacheDir: File?) {
        val dir = cacheDir?.let { File(it, TEMP_DOCUMENTS_DIR) } ?: return
        if (dir.exists()) {
            runCatching { dir.deleteRecursively() }
        }
    }

    private fun scopedKey(tenantId: String?, key: String): String? {
        val cleanTenant = tenantId?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val cleanKey = key.trim().takeIf(String::isNotEmpty) ?: return null
        return "$cleanTenant::$cleanKey"
    }
}
