package id.dagara.app.data.local.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.entity.PendingSubmissionEntity
import id.dagara.app.data.local.entity.SyncQueueEntity
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.ui.checkout.CheckoutCartDraftCodec
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.cement
import id.dagara.app.ui.kasir.shift.ShiftPhone
import java.io.File
import kotlinx.coroutines.test.TestScope
import org.junit.Assert.assertEquals

internal val testContext: Context get() = ApplicationProvider.getApplicationContext()

/** Penyimpanan di berkas sungguhan yang bekerja di jam test. */
internal fun fileDatabase(file: File): TbTerminalDatabase =
    Room.databaseBuilder(testContext, TbTerminalDatabase::class.java, file.path)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .build()

/**
 * Hari biasa di toko sampai internetnya putus: shift terbuka, satu penjualan yang jawabannya hilang lalu diparkir, satu pesanan
 * diparkir untuk Bu Ani, dan di antrean ada penjualan tunai, kas keluar, serta pelanggan baru.
 */
internal suspend fun TestScope.fillStorePhone(database: TbTerminalDatabase): ShiftPhone {
    val phone = ShiftPhone(this, database).also { it.open() }
    phone.openShift("300000")
    val app = phone.kasir.app
    app.refreshCashSessionOnResume()
    phone.settle()

    phone.kasir.server.losesNextAnswer = true
    phone.kasir.sell(PaymentMethod.TUNAI, amount = "100000")
    app.holdCurrentCart("Belum pasti")
    phone.settle()

    phone.loseConnection()
    phone.sellCash()
    app.startNewSale()
    phone.cashOut("40000", note = "Bensin")
    phone.kasir.addUnsentCustomer()

    app.addProduct(cement())
    app.holdCurrentCart("Bu Ani")
    phone.settle()
    return phone
}

/** Yang tidak boleh hilang dari HP toko, dibaca langsung dari penyimpanannya. */
internal data class StoreContent(
    val queue: List<SyncQueueEntity>,
    val parkedNotes: List<String>,
    val uncertain: List<PendingSubmissionEntity>,
    val openShifts: List<String>,
    val sales: Int,
) {
    fun assertComplete() {
        assertEquals(
            setOf(SyncEntityType.TRANSACTION, SyncEntityType.CASH_EXPENSE, SyncEntityType.CUSTOMER),
            queue.map { it.entityType }.toSet(),
        )
        assertEquals(listOf("Belum pasti", "Bu Ani"), parkedNotes.sorted())
        assertEquals(1, uncertain.size)
        assertEquals(1, openShifts.size)
        assertEquals(1, sales)
    }
}

internal suspend fun TbTerminalDatabase.storeContent() = StoreContent(
    queue = syncQueueDao().getAllNonSynced(),
    parkedNotes = checkoutDraftDao().getAll().flatMap { CheckoutCartDraftCodec.decodeHeldCarts(it.heldCartsJson).orEmpty() }.map { it.note },
    uncertain = pendingSubmissionDao().getAll().filter { PendingSubmissionScopes.isCheckout(it.scope) },
    openShifts = cashSessionDao().getUnsyncedOrOpenSessions().filter { it.status == "OPEN" }.map { it.clientGeneratedId },
    sales = transactionDao().getNonDeletedForCashier("kasir-1").size,
)
