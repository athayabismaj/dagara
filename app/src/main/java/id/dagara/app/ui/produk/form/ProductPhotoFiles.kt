package id.dagara.app.ui.produk.form

import android.content.Context
import android.net.Uri
import id.dagara.app.data.media.AndroidProductImageCompressor
import id.dagara.app.data.media.ImageCompressor
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Foto yang sudah dikecilkan, disimpan di berkas sementara supaya tidak hilang saat aplikasi ditutup sistem. */
internal interface ProductPhotoFiles {
    /** Mengecilkan foto dari [source]; `null` bila tidak bisa dibaca. */
    suspend fun prepare(source: String): String?
    suspend fun read(path: String): ByteArray?
    suspend fun delete(path: String)
}

/** Foldernya sama dengan hasil kamera, jadi ikut dibersihkan pembersih berkas sementara dan saat ganti usaha. */
internal class CachedProductPhotoFiles(
    private val directory: File,
    private val compressor: ImageCompressor,
) : ProductPhotoFiles {
    constructor(context: Context) : this(
        cameraDirectory(context),
        AndroidProductImageCompressor(context.applicationContext.contentResolver),
    )

    override suspend fun prepare(source: String): String? = withContext(Dispatchers.IO) {
        val image = compressor.compressForUpload(Uri.parse(source)).getOrNull() ?: return@withContext null
        try {
            directory.mkdirs()
            File.createTempFile("product_ready_", ".jpg", directory).apply { writeBytes(image.bytes) }.absolutePath
        } catch (_: IOException) {
            null
        }
    }

    override suspend fun read(path: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            File(path).takeIf(File::isFile)?.readBytes()
        } catch (_: IOException) {
            null
        }
    }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) { File(path).delete() }
    }

    companion object {
        fun cameraDirectory(context: Context) = File(context.cacheDir, "camera")
    }
}
