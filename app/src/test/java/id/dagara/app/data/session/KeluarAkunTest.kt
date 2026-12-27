package id.dagara.app.data.session

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.di.DefaultAppContainer
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncOperation
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Kasir yang lupa PIN bisa keluar akun tanpa kehilangan penjualan yang belum sampai ke server. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KeluarAkunTest {
    @Test
    fun `keluar akun menyimpan antrean kirim dan pesanan yang belum pasti`() = runBlocking {
        val container = DefaultAppContainer(ApplicationProvider.getApplicationContext())
        val queue = container.localDatabase.syncQueueDao()
        val pending = container.localDatabase.pendingSubmissionDao()
        val statuses = listOf(SyncStatus.PENDING, SyncStatus.FAILED)
        statuses.forEachIndexed { index, status ->
            queue.enqueue(
                SyncQueueEntity(
                    entityType = SyncEntityType.TRANSACTION, entityLocalId = index + 1L, operation = SyncOperation.CREATE,
                    payloadJson = "{}", status = status, ownerUserId = "k-1",
                ),
            )
        }
        val uncertain = PendingSubmissionScopes.CHECKOUT
        val screenState = PendingSubmissionScopes.productCreate("t-1")
        listOf(uncertain, screenState).forEach {
            pending.upsert(PendingSubmissionEntity(ownerUserId = "k-1", scope = it, idempotencyKey = "kunci-$it", intentJson = "{}", status = "PENDING", createdAt = 1L, updatedAt = 1L))
        }

        container.sessionManager.logout()

        // Catatan layar dihapus di latar; setelah itu selesai, sisanya harus masih utuh.
        withTimeout(10_000) { while (pending.get("k-1", screenState) != null) delay(20) }
        assertEquals("kunci-$uncertain", pending.get("k-1", uncertain)?.idempotencyKey)
        assertEquals(listOf(1, 1), statuses.map { queue.countByStatus(it) })
    }
}
