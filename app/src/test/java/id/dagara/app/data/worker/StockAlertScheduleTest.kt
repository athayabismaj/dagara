package id.dagara.app.data.worker

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import id.dagara.app.data.session.SessionUser
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Notifikasi stok dari sistem Android hanya untuk pemilik; jadwal dari versi lama ikut dibatalkan. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class StockAlertScheduleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val owner = SessionUser(name = "Pemilik", role = "OWNER", isActive = true)
    private val cashier = SessionUser(name = "Kasir", role = "KASIR", isActive = true)

    @Suppress("DEPRECATION")
    private val previous: WorkManagerImpl? = WorkManagerImpl.getInstance()
    private lateinit var workManager: WorkManager

    @Before
    fun setUp() {
        val own = WorkManagerImpl(context, Configuration.Builder().setExecutor(Executors.newSingleThreadExecutor()).build())
        WorkManagerImpl.setDelegate(own)
        workManager = own
    }

    @After
    fun tearDown() {
        workManager.cancelAllWork().result.get()
        WorkManagerImpl.setDelegate(previous)
    }

    private fun isScheduled() = workManager.getWorkInfosForUniqueWork(StockAlertWorker.UNIQUE_WORK_NAME).get()
        .any { it.state != WorkInfo.State.CANCELLED }

    private fun follow(vararg users: SessionUser?) = runBlocking { StockAlertScheduler.followSession(context, flowOf(*users)) }

    @Test
    fun `work scheduled by an older version is cancelled for a cashier`() {
        StockAlertScheduler.schedulePeriodic(context)
        assertEquals(true, isScheduled())
        follow(cashier)
        assertEquals(false, isScheduled())
    }

    @Test
    fun `work is cancelled when nobody is signed in`() {
        StockAlertScheduler.schedulePeriodic(context)
        follow(null)
        assertEquals(false, isScheduled())
    }

    @Test
    fun `owner keeps the alert, and a cashier signing in on the same phone turns it off`() {
        follow(owner)
        assertEquals(true, isScheduled())
        follow(owner, null, cashier)
        assertEquals(false, isScheduled())
        follow(cashier, null, owner)
        assertEquals(true, isScheduled())
    }
}
