package id.dagara.app.ui.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

/** WhatsApp biasa dan WhatsApp Business. Keduanya juga terdaftar di `<queries>` manifest supaya terlihat oleh aplikasi. */
private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/**
 * Membuka WhatsApp yang terpasang dengan [message]; bila keduanya terpasang, pengguna yang memilih. [phoneDigits] berawalan kode
 * negara; tanpa nomor, kontaknya dipilih di WhatsApp. Tanpa WhatsApp, pesannya ditawarkan ke aplikasi lain. `false` bila tidak ada
 * yang bisa dibuka.
 */
internal fun openWhatsApp(context: Context, phoneDigits: String?, message: String): Boolean {
    val base = if (phoneDigits.isNullOrBlank()) shareIntent(message) else chatIntent(phoneDigits, message)
    val installed = WHATSAPP_PACKAGES
        .map { Intent(base).setPackage(it) }
        .filter { it.resolveActivity(context.packageManager) != null }
    val attempts = listOfNotNull(
        when (installed.size) {
            0 -> null
            1 -> installed.single()
            else -> chooser(installed.first(), "Buka dengan").putExtra(Intent.EXTRA_INITIAL_INTENTS, installed.drop(1).toTypedArray())
        },
        base.takeIf { installed.isEmpty() && !phoneDigits.isNullOrBlank() },
        chooser(shareIntent(message), "Kirim pesan lewat"),
    )
    return attempts.any { intent -> runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
}

private fun chatIntent(phoneDigits: String, message: String) =
    Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$phoneDigits&text=${URLEncoder.encode(message, "UTF-8")}"))

private fun shareIntent(message: String) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)

private fun chooser(target: Intent, title: String): Intent = Intent.createChooser(target, title)
