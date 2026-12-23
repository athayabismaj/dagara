package id.dagara.app.data.worker

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.entity.LocalProductEntity
import id.dagara.app.data.local.model.ScaledDecimal2
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RestockAlertTest {
    private fun product(
        name: String,
        stock: String,
        minimum: String,
        active: Boolean = true,
        stockKnown: Boolean = true,
    ) = LocalProductEntity(
        serverId = name,
        clientGeneratedId = name,
        name = name,
        unitName = "sak",
        stock = ScaledDecimal2.ofExact(BigDecimal(stock)),
        minimumStock = ScaledDecimal2.ofExact(BigDecimal(minimum)),
        isActive = active,
        stockUpdatedAt = "2026-12-23T00:00:00Z".takeIf { stockKnown },
    )

    @Test
    fun `alert uses the server rule for products that need restock`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java).allowMainThreadQueries().build()
        try {
            listOf(
                product("Sama dengan minimum", "10", "10"),
                product("Di atas minimum", "11", "10"),
                product("Tanpa minimum tersisa 3", "3", "0"),
                product("Tanpa minimum habis", "0", "0"),
                product("Nonaktif", "0", "10", active = false),
                product("Stok belum diketahui", "0", "10", stockKnown = false),
            ).forEach { db.productDao().upsert(it) }
            assertEquals(
                listOf("Tanpa minimum habis", "Sama dengan minimum"),
                db.productDao().getLowStockProducts().map { it.name },
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `alert text names the most urgent product`() {
        val low = product("Semen", "2.5", "10")
        assertEquals(RestockAlertText("1 produk perlu restok", "Stok Semen tinggal 2,5 sak."), restockAlertText(listOf(low)))
        assertEquals(
            RestockAlertText("3 produk perlu restok", "Pasir habis, dan 2 produk lain perlu restok."),
            restockAlertText(listOf(product("Pasir", "0", "1"), low, low)),
        )
    }
}
