package id.dagara.app.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifGateTest {
    @Test
    fun `halaman PIN dan Lupa PIN selalu diblokir`() {
        assertTrue(isNotifBlocked(requiresPinUnlock = false, AppRoute.Pin.route))
        assertTrue(isNotifBlocked(requiresPinUnlock = false, AppRoute.ResetPin.route))
    }

    @Test
    fun `layar terkunci di atas halaman kerja diblokir`() {
        assertTrue(isNotifBlocked(requiresPinUnlock = true, AppRoute.CashierPos.route))
        assertTrue(isNotifBlocked(requiresPinUnlock = true, AppRoute.Dashboard.route))
        assertTrue(isNotifBlocked(requiresPinUnlock = true, currentRoute = null))
    }

    @Test
    fun `login dan halaman kerja yang tidak terkunci tampil`() {
        assertFalse(isNotifBlocked(requiresPinUnlock = false, AppRoute.Login.route))
        assertFalse(isNotifBlocked(requiresPinUnlock = true, AppRoute.Login.route))
        assertFalse(isNotifBlocked(requiresPinUnlock = false, AppRoute.CashierPos.route))
    }

    @Test
    fun `wajib ganti kata sandi dan akun ditangguhkan juga diblokir`() {
        assertTrue(isNotifBlocked(requiresPinUnlock = false, AppRoute.ForceChangePassword.route))
        assertTrue(isNotifBlocked(requiresPinUnlock = false, AppRoute.AccountSuspended.route))
    }
}
