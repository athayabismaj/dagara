package id.dagara.app.data.local.retention

import android.content.Context
import java.io.File

data class TempFileCleanupResult(
    val deletedFileCount: Int = 0,
    val reclaimedBytes: Long = 0L,
)

/**
 * Cleans expired temporary local files (camera captures, staged backup temp files,
 * and temporary PDF/receipt exports) without touching Coil image_cache.
 */
class LocalTempFileCleaner(
    private val cacheDirProvider: () -> File?,
    private val externalCacheDirProvider: () -> File? = { null },
    private val tempFileRetentionMillis: Long = LocalRetentionPolicy.TEMP_FILE_RETENTION_MILLIS,
) {
    constructor(
        context: Context,
        tempFileRetentionMillis: Long = LocalRetentionPolicy.TEMP_FILE_RETENTION_MILLIS,
    ) : this(
        cacheDirProvider = { context.cacheDir },
        externalCacheDirProvider = { context.externalCacheDir },
        tempFileRetentionMillis = tempFileRetentionMillis,
    )

    fun cleanExpiredTempFiles(nowMillis: Long): TempFileCleanupResult {
        val cutoffMillis = nowMillis - tempFileRetentionMillis
        if (cutoffMillis <= 0L) return TempFileCleanupResult()

        var deletedCount = 0
        var reclaimedBytes = 0L

        val roots = listOfNotNull(cacheDirProvider(), externalCacheDirProvider()).distinctBy { it.absolutePath }
        for (root in roots) {
            if (!root.exists() || !root.isDirectory) continue

            for (subDirName in TEMP_SUBDIRECTORIES) {
                val dir = File(root, subDirName)
                if (dir.exists() && dir.isDirectory) {
                    val result = cleanDirectoryRecursively(dir, cutoffMillis)
                    deletedCount += result.deletedFileCount
                    reclaimedBytes += result.reclaimedBytes
                }
            }

            val rootChildren = root.listFiles().orEmpty()
            for (child in rootChildren) {
                if (!child.isFile) continue
                if (isManagedRootTempFile(child.name)) {
                    val modified = child.lastModified()
                    if (modified > 0L && modified < cutoffMillis) {
                        val size = child.length().coerceAtLeast(0L)
                        if (child.delete()) {
                            deletedCount += 1
                            reclaimedBytes += size
                        }
                    }
                }
            }
        }

        return TempFileCleanupResult(
            deletedFileCount = deletedCount,
            reclaimedBytes = reclaimedBytes,
        )
    }

    private fun cleanDirectoryRecursively(
        directory: File,
        cutoffMillis: Long,
    ): TempFileCleanupResult {
        var deletedCount = 0
        var reclaimedBytes = 0L

        val children = directory.listFiles().orEmpty()
        for (child in children) {
            if (child.name in PROTECTED_DIR_NAMES) continue
            if (child.isDirectory) {
                val nested = cleanDirectoryRecursively(child, cutoffMillis)
                deletedCount += nested.deletedFileCount
                reclaimedBytes += nested.reclaimedBytes
                if (child.listFiles()?.isEmpty() == true) {
                    child.delete()
                }
            } else if (child.isFile) {
                val modified = child.lastModified()
                if (modified > 0L && modified < cutoffMillis) {
                    val size = child.length().coerceAtLeast(0L)
                    if (child.delete()) {
                        deletedCount += 1
                        reclaimedBytes += size
                    }
                }
            }
        }

        return TempFileCleanupResult(
            deletedFileCount = deletedCount,
            reclaimedBytes = reclaimedBytes,
        )
    }

    private fun isManagedRootTempFile(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.startsWith("backup-staging-") ||
            lower.endsWith(".pdf") ||
            lower.endsWith(".tmp")
    }

    companion object {
        private val TEMP_SUBDIRECTORIES = listOf("camera", "pdf", "receipts", "struk", "exports", "temp")
        private val PROTECTED_DIR_NAMES = setOf("image_cache")
        private const val PENDING_RESTORE_DIR_NAME = "pending_local_restore"
        private const val BACKUP_STAGING_PREFIX = "backup-staging-"

        fun cleanLegacyBackupArtifacts(context: Context) {
            cleanLegacyBackupArtifacts(
                filesDir = context.filesDir,
                cacheDir = context.cacheDir,
            )
        }

        fun cleanLegacyBackupArtifacts(filesDir: File?, cacheDir: File?) {
            runCatching {
                if (filesDir != null) {
                    val pendingDir = File(filesDir, PENDING_RESTORE_DIR_NAME)
                    if (pendingDir.exists()) {
                        pendingDir.deleteRecursively()
                    }
                }
            }
            runCatching {
                if (cacheDir != null && cacheDir.exists() && cacheDir.isDirectory) {
                    cacheDir.listFiles().orEmpty().forEach { child ->
                        if (child.name.lowercase().startsWith(BACKUP_STAGING_PREFIX)) {
                            runCatching {
                                if (child.isDirectory) child.deleteRecursively() else child.delete()
                            }
                        }
                    }
                }
            }
        }
    }
}
