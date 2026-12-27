package id.dagara.app.ui.dashboard

import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.isBackofficeRootDestination
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellProfileVisibilityTest {

    @Test
    fun `backoffice root destinations show profile icon only on 4 main tabs`() {
        val roots = listOf(
            AdminDestination.Dashboard,
            AdminDestination.TransactionsHub,
            AdminDestination.FinanceHub,
            AdminDestination.StockHub,
        )
        roots.forEach { destination ->
            assertTrue("Expected root $destination", destination.isBackofficeRootDestination())
        }

        val secondary = AdminDestination.entries.filterNot { it in roots }
        secondary.forEach { destination ->
            assertFalse("Expected secondary $destination", destination.isBackofficeRootDestination())
        }
    }
}
