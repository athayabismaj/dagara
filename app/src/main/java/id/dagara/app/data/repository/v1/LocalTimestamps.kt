package id.dagara.app.data.repository.v1

import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Backend Go mengirim waktu RFC3339 dalam UTC (`...Z`), sedangkan formatter UI lama menampilkan jam
 * sesuai offset string. Konversi ke offset zona perangkat (instant sama) agar jam tampil lokal.
 * String yang tidak bisa di-parse dikembalikan apa adanya.
 */
internal fun String.toDeviceOffsetIso(zone: ZoneId = ZoneId.systemDefault()): String {
    if (isBlank()) return this
    return runCatching {
        OffsetDateTime.parse(this).atZoneSameInstant(zone).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
    }.getOrDefault(this)
}
