package com.tbterminal.app.data.media

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Cache persisten di internal storage untuk gambar logo struk & QRIS statis outlet
 * agar struk cetak (ESC/POS), PDF, maupun digital tetap menampilkan media saat perangkat OFFLINE.
 */
class ReceiptMediaLocalCache(
    private val rootDir: File,
) {
    private val _revisionFlow = MutableStateFlow(0)
    val revisionFlow: StateFlow<Int> = _revisionFlow.asStateFlow()

    private val lock = Any()

    fun save(
        tenantId: String?,
        outletId: String?,
        kind: ReceiptMediaKind,
        bytes: ByteArray,
        etag: String? = null,
    ): File? {
        if (bytes.isEmpty()) return null
        val normalizedOutlet = sanitizeSegment(outletId)
        val normalizedTenant = sanitizeSegment(tenantId)
        synchronized(lock) {
            val dir = File(File(rootDir, normalizedTenant), normalizedOutlet)
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val target = imageFile(dir, kind)
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (target.exists()) {
                target.delete()
            }
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            val etagTarget = etagFile(dir, kind)
            val cleanEtag = etag?.trim()?.takeIf(String::isNotEmpty)
            if (cleanEtag != null) {
                etagTarget.writeText(cleanEtag)
            } else if (etagTarget.exists()) {
                etagTarget.delete()
            }
            _revisionFlow.update { it + 1 }
            return target
        }
    }

    fun getFile(
        tenantId: String?,
        outletId: String?,
        kind: ReceiptMediaKind,
    ): File? {
        val dir = resolveOutletDir(tenantId, outletId)
        val file = imageFile(dir, kind)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    fun readEtag(
        tenantId: String?,
        outletId: String?,
        kind: ReceiptMediaKind,
    ): String? {
        val dir = resolveOutletDir(tenantId, outletId)
        val file = etagFile(dir, kind)
        if (!file.isFile) return null
        return runCatching { file.readText().trim().takeIf(String::isNotEmpty) }.getOrNull()
    }

    fun delete(
        tenantId: String?,
        outletId: String?,
        kind: ReceiptMediaKind,
    ) {
        synchronized(lock) {
            val dir = resolveOutletDir(tenantId, outletId)
            val img = imageFile(dir, kind)
            val etag = etagFile(dir, kind)
            var changed = false
            if (img.exists()) {
                changed = img.delete() || changed
            }
            if (etag.exists()) {
                changed = etag.delete() || changed
            }
            if (changed) {
                _revisionFlow.update { it + 1 }
            }
        }
    }

    fun clearTenant(tenantId: String?) {
        val dir = File(rootDir, sanitizeSegment(tenantId))
        synchronized(lock) {
            if (dir.exists()) {
                runCatching { dir.deleteRecursively() }
                _revisionFlow.update { it + 1 }
            }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            if (rootDir.exists()) {
                runCatching { rootDir.deleteRecursively() }
                _revisionFlow.update { it + 1 }
            }
        }
    }

    private fun resolveOutletDir(tenantId: String?, outletId: String?): File =
        File(File(rootDir, sanitizeSegment(tenantId)), sanitizeSegment(outletId))

    private fun imageFile(dir: File, kind: ReceiptMediaKind): File =
        File(dir, when (kind) {
            ReceiptMediaKind.LOGO -> "logo.img"
            ReceiptMediaKind.QRIS -> "qris.img"
        })

    private fun etagFile(dir: File, kind: ReceiptMediaKind): File =
        File(dir, when (kind) {
            ReceiptMediaKind.LOGO -> "logo.etag"
            ReceiptMediaKind.QRIS -> "qris.etag"
        })

    private fun sanitizeSegment(raw: String?): String =
        raw?.trim()
            ?.takeIf(String::isNotEmpty)
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?: DEFAULT_SEGMENT

    companion object {
        const val DIR_NAME = "receipt_media"
        private const val DEFAULT_SEGMENT = "default"
    }
}
