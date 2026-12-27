package id.dagara.app.data.sync.catalog

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.dagara.app.BuildConfig
import id.dagara.app.DagaraApplication
import java.util.concurrent.TimeUnit

/**
 * Delta sync katalog di latar belakang. Hanya berjalan saat ada jaringan (constraint CONNECTED)
 * dan ada sesi login yang tidak sedang terkunci PIN. Tidak pernah memanggil `/auth/refresh`
 * sendiri: 401 ditangani RefreshTokenAuthenticator bersama di OkHttp.
 */
class CatalogSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? DagaraApplication ?: return Result.failure()
        val container = app.appContainer
        if (!container.databaseGate.open()) return Result.success()
        val session = container.sessionManager
        val hasUser = session.readSessionUser() != null
        val requiresPin = session.pinUnlockRequiredFlow.value
        if (!hasUser || requiresPin) {
            if (hasUser && requiresPin) {
                if (BuildConfig.DEBUG) {
                    runCatching {
                        android.util.Log.i("CatalogSyncWorker", "Catalog sync skipped: reason=PIN_REQUIRED hasUser=true")
                    }
                }
            }
            return Result.success()
        }
        val report = container.catalogSyncRepository.syncAll()
        return decideCatalogWorkResult(report, runAttemptCount)
    }

    companion object {
        const val PERIODIC_WORK_NAME = "dagara_catalog_delta_sync_periodic"
        const val NOW_WORK_NAME = "dagara_catalog_delta_sync_now"
        internal const val MAX_ATTEMPTS = 3
    }
}

/** Gagal jaringan sementara → retry terbatas; selain itu selesai (dicoba lagi di siklus berikutnya). */
internal fun decideCatalogWorkResult(report: CatalogSyncReport, runAttemptCount: Int): androidx.work.ListenableWorker.Result {
    if (report.isSuccess) return androidx.work.ListenableWorker.Result.success()
    val transient = report.firstFailure?.code in TRANSIENT_CODES || (!report.settingsSynced && report.firstFailure == null)
    return if (transient && runAttemptCount < CatalogSyncWorker.MAX_ATTEMPTS) {
        androidx.work.ListenableWorker.Result.retry()
    } else {
        androidx.work.ListenableWorker.Result.success()
    }
}

private val TRANSIENT_CODES = setOf(
    "NETWORK_UNAVAILABLE",
    "NETWORK_TIMEOUT",
    "CONNECT_TIMEOUT",
    "CONNECTION_FAILED",
    "CONNECTION_INTERRUPTED",
)

class CatalogSyncScheduler(context: Context) {
    private val appContext = context.applicationContext

    private val connected = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedulePeriodic(intervalHours: Long = PERIODIC_HOURS) {
        val request = PeriodicWorkRequestBuilder<CatalogSyncWorker>(intervalHours, TimeUnit.HOURS)
            .setConstraints(connected)
            .build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            CatalogSyncWorker.PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    /** Sekali jalan (setelah login / saat app dibuka). KEEP → pemicu beruntun tidak menumpuk. */
    fun syncNow() {
        val request = OneTimeWorkRequestBuilder<CatalogSyncWorker>()
            .setConstraints(connected)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            CatalogSyncWorker.NOW_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun cancelAll() {
        val wm = WorkManager.getInstance(appContext)
        wm.cancelUniqueWork(CatalogSyncWorker.PERIODIC_WORK_NAME)
        wm.cancelUniqueWork(CatalogSyncWorker.NOW_WORK_NAME)
    }

    companion object {
        const val PERIODIC_HOURS = 1L
    }
}
