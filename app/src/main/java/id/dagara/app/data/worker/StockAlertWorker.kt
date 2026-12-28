package id.dagara.app.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.dagara.app.DagaraApplication
import id.dagara.app.MainActivity
import id.dagara.app.R
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.session.SessionUser
import java.math.BigDecimal
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Background Worker (WorkManager) yang bertugas memeriksa stok produk di database lokal
 * dan memancarkan notifikasi sistem Android saat ada barang yang menipis atau habis.
 */
class StockAlertWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    companion object {
        const val CHANNEL_ID = "dagara_stock_alerts"
        const val CHANNEL_NAME = "Produk perlu restok"
        const val NOTIFICATION_ID = 2001
        const val UNIQUE_WORK_NAME = "dagara_stock_alert_worker"

        /** Penanda intent: buka Daftar produk yang sudah tersaring Perlu restok. */
        const val EXTRA_OPEN_RESTOCK = "id.dagara.app.OPEN_RESTOCK"
    }

    override suspend fun doWork(): Result {
        // Pekerjaan yang terjadwal dari versi lama masih bisa berjalan di HP kasir sebelum aplikasinya dibuka lagi.
        val container = (context.applicationContext as? DagaraApplication)?.appContainer ?: return Result.success()
        if (!StockAlertScheduler.isFor(container.sessionManager.readSessionUser())) return Result.success()
        if (!container.databaseGate.open()) return Result.success()
        return try {
            val database = container.localDatabase
            val lowStockProducts = database.productDao().getLowStockProducts()

            if (lowStockProducts.isNotEmpty()) {
                createNotificationChannel()
                sendStockNotification(restockAlertText(lowStockProducts))
            }

            Result.success()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Pemberitahuan saat ada produk yang habis atau di bawah stok minimum"
                enableVibration(true)
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun sendStockNotification(text: RestockAlertText) {
        val intent = Intent(context, MainActivity::class.java).apply {
            // Memakai jendela yang sudah terbuka, supaya halaman yang sedang dikerjakan tidak ditutup.
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_RESTOCK, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_dagara)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Pengguna menolak izin notifikasi di Android 13+
        }
    }
}

internal data class RestockAlertText(val title: String, val body: String)

/** [products] tidak kosong dan berurutan dari stok paling sedikit. */
internal fun restockAlertText(products: List<LocalProductEntity>): RestockAlertText {
    val first = products.first()
    val stock = first.stock.toBigDecimal()
    val condition = if (stock.signum() <= 0) "${first.name} habis" else {
        val unit = first.unitName?.trim().orEmpty()
        "Stok ${first.name} tinggal ${formatStock(stock)}${if (unit.isEmpty()) "" else " $unit"}"
    }
    val others = products.size - 1
    return RestockAlertText(
        title = "${products.size} produk perlu restok",
        body = if (others == 0) "$condition." else "$condition, dan $others produk lain perlu restok.",
    )
}

private fun formatStock(stock: BigDecimal): String = stock.stripTrailingZeros().toPlainString().replace('.', ',')

/**
 * Utilitas untuk mengaktifkan dan mengelola penjadwalan StockAlertWorker.
 */
object StockAlertScheduler {
    /** Hanya pemilik yang sedang masuk; kasir melihat stok menipis di halaman Notifikasi. */
    internal fun isFor(user: SessionUser?): Boolean = user?.role?.trim().equals("OWNER", ignoreCase = true)

    /** Menjadwalkan untuk pemilik, dan membatalkan jadwal (juga dari versi lama) untuk kasir atau setelah keluar akun. */
    internal suspend fun followSession(context: Context, sessions: Flow<SessionUser?>) {
        sessions.map(::isFor).distinctUntilChanged().collect { isOwner ->
            if (isOwner) schedulePeriodic(context) else cancel(context)
        }
    }

    private fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(StockAlertWorker.UNIQUE_WORK_NAME)
        NotificationManagerCompat.from(context).cancel(StockAlertWorker.NOTIFICATION_ID)
    }

    /**
     * Menjadwalkan pemeriksaan stok berkala setiap [intervalHours] jam.
     */
    fun schedulePeriodic(context: Context, intervalHours: Long = 4) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(false)
            .build()

        val periodicWork = PeriodicWorkRequestBuilder<StockAlertWorker>(intervalHours, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            StockAlertWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicWork
        )
    }

    /**
     * Memeriksa stok kritis secara instan satu kali.
     */
    fun checkImmediately(context: Context) {
        val oneTimeWork = OneTimeWorkRequestBuilder<StockAlertWorker>().build()
        WorkManager.getInstance(context).enqueue(oneTimeWork)
    }
}
