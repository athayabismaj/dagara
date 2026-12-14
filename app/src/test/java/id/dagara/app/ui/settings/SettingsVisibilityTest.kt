package id.dagara.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsVisibilityTest {
    @Test
    fun ownerSeesStoreReceiptAndDeviceSettings() {
        assertEquals(
            listOf(SettingsPage.STORE, SettingsPage.DEVICE, SettingsPage.RECEIPT),
            visibleSettingsPages("OWNER"),
        )
    }

    @Test
    fun adminHasNoSettingsPages() {
        assertEquals(
            emptyList<SettingsPage>(),
            visibleSettingsPages("admin"),
        )
    }

    @Test
    fun cashierOnlySeesLocalDeviceSettings() {
        assertEquals(listOf(SettingsPage.DEVICE), visibleSettingsPages("kasir"))
    }

    @Test
    fun terminalManagementIsAllowedOnlyForOwner() {
        assertTrue(canManageTerminalsForRole("OWNER"))
        assertTrue(canManageTerminalsForRole(" owner "))
        assertFalse(canManageTerminalsForRole("KASIR"))
        assertFalse(canManageTerminalsForRole("ADMIN"))
        assertFalse(canManageTerminalsForRole("guest"))
    }
}
