package id.dagara.app.ui.common

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val WHATSAPP = "com.whatsapp"
private const val BUSINESS = "com.whatsapp.w4b"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WhatsAppLauncherTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun install(vararg packages: String) = packages.forEach { name ->
        val activity = ComponentName(name, "$name.Main")
        shadowOf(app.packageManager).run {
            addActivityIfNotPresent(activity)
            addIntentFilterForActivity(activity, IntentFilter(Intent.ACTION_VIEW).apply { addDataScheme("https"); addDataAuthority("api.whatsapp.com", null); addCategory(Intent.CATEGORY_DEFAULT) })
            addIntentFilterForActivity(activity, IntentFilter(Intent.ACTION_SEND).apply { addDataType("text/plain"); addCategory(Intent.CATEGORY_DEFAULT) })
        }
    }

    private fun send(phone: String? = "62812"): Intent {
        assertTrue(openWhatsApp(app, phone, "Halo & salam"))
        return shadowOf(app).nextStartedActivity
    }

    @Test fun `hanya WhatsApp Business yang terpasang`() {
        install(BUSINESS)
        val chat = send()
        assertEquals(BUSINESS, chat.`package`)
        assertEquals("62812", chat.data?.getQueryParameter("phone"))
        assertEquals("Halo & salam", chat.data?.getQueryParameter("text"))
        val share = send(phone = null)
        assertEquals(BUSINESS to "Halo & salam", share.`package` to share.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test fun `hanya WhatsApp biasa`() {
        install(WHATSAPP)
        assertEquals(WHATSAPP, send().`package`)
    }

    @Test fun `keduanya terpasang, pengguna memilih`() {
        install(WHATSAPP, BUSINESS)
        val chooser = send()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val offered = listOf(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!.`package`) +
            chooser.getParcelableArrayExtra(Intent.EXTRA_INITIAL_INTENTS)!!.map { (it as Intent).`package` }
        assertEquals(listOf(WHATSAPP, BUSINESS), offered)
    }

    @Test fun `tanpa WhatsApp, tautan atau pilihan aplikasi lain yang dibuka`() {
        assertEquals("api.whatsapp.com", send().data?.host)
        assertEquals(Intent.ACTION_CHOOSER, send(phone = null).action)
    }
}
