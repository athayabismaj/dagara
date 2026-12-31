package id.dagara.app.ui.kasir.shift

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NEXT_OPEN = DateTimeFormatter.ofPattern("EEEE, HH.mm", Locale.forLanguageTag("id-ID"))

internal const val SHOP_CLOSED_TITLE = "Toko sedang tutup."

/** "Buka lagi Jumat, 08.00." */
internal fun nextOpenText(nextOpenAt: Instant?, zone: ZoneId): String =
    nextOpenAt?.let { "Buka lagi ${it.atZone(zone).format(NEXT_OPEN)}." } ?: "Belum ada jadwal buka."

internal fun shopClosedText(nextOpenAt: Instant?, zone: ZoneId): String = "$SHOP_CLOSED_TITLE ${nextOpenText(nextOpenAt, zone)}"
