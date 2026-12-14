package com.tbterminal.app.data.media

import com.tbterminal.app.data.remote.v1.OutletV1Api
import kotlinx.coroutines.CancellationException

/**
 * Menyelaraskan cache lokal logo struk & QRIS statis dengan URL terbaru dari `/settings`
 * memakai `If-None-Match` (ETag) agar unduhan tidak diulang bila file tidak berubah.
 */
internal object ReceiptMediaSyncHelper {
    suspend fun syncOutletMediaBestEffort(
        cache: ReceiptMediaLocalCache?,
        outletApi: OutletV1Api?,
        tenantId: String?,
        outletId: String?,
        receiptLogoUrl: String?,
        qrisUrl: String?,
    ) {
        if (cache == null || outletApi == null) return
        val cleanOutletId = outletId?.trim()?.takeIf(String::isNotEmpty) ?: return
        syncSingle(
            cache = cache,
            tenantId = tenantId,
            outletId = cleanOutletId,
            kind = ReceiptMediaKind.LOGO,
            remoteUrl = receiptLogoUrl,
            downloader = { etag -> outletApi.downloadReceiptLogo(cleanOutletId, etag) },
        )
        syncSingle(
            cache = cache,
            tenantId = tenantId,
            outletId = cleanOutletId,
            kind = ReceiptMediaKind.QRIS,
            remoteUrl = qrisUrl,
            downloader = { etag -> outletApi.downloadQris(cleanOutletId, etag) },
        )
    }

    private suspend fun syncSingle(
        cache: ReceiptMediaLocalCache,
        tenantId: String?,
        outletId: String,
        kind: ReceiptMediaKind,
        remoteUrl: String?,
        downloader: suspend (etag: String?) -> retrofit2.Response<okhttp3.ResponseBody>,
    ) {
        if (remoteUrl.isNullOrBlank()) {
            cache.delete(tenantId, outletId, kind)
            return
        }
        try {
            val existingFile = cache.getFile(tenantId, outletId, kind)
            val etag = if (existingFile != null) cache.readEtag(tenantId, outletId, kind) else null
            val response = downloader(etag)
            when (response.code()) {
                304 -> Unit
                in 200..299 -> {
                    val bytes = response.body()?.use { it.bytes() } ?: return
                    if (bytes.isNotEmpty()) {
                        cache.save(
                            tenantId = tenantId,
                            outletId = outletId,
                            kind = kind,
                            bytes = bytes,
                            etag = response.headers()["ETag"],
                        )
                    }
                }
                404 -> cache.delete(tenantId, outletId, kind)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Sinkronisasi gambar bersifat best-effort; cache lama tetap dipakai saat offline.
        }
    }
}
