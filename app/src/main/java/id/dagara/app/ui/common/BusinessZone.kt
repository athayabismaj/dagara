package id.dagara.app.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import java.time.LocalDate
import java.time.ZoneId

/** Zona waktu usaha, bukan zona waktu HP. Di luar aplikasi yang berjalan (pratinjau, test layar) dipakai zona perangkat. */
internal val LocalBusinessZone = staticCompositionLocalOf<ZoneId> { ZoneId.systemDefault() }

internal fun ZoneId.today(): LocalDate = LocalDate.now(this)

private val DEFAULT_BUSINESS_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

/** Zona waktu usaha dari teks profil; kosong atau tidak dikenal berarti Asia/Jakarta. */
internal fun resolveBusinessZoneId(rawTimezone: String?): ZoneId {
    val trimmed = rawTimezone?.trim()?.takeIf { it.isNotEmpty() } ?: return DEFAULT_BUSINESS_ZONE
    return runCatching { ZoneId.of(trimmed) }.getOrElse { DEFAULT_BUSINESS_ZONE }
}
