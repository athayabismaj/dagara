package id.dagara.app.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import java.time.LocalDate
import java.time.ZoneId

/** Zona waktu usaha, bukan zona waktu HP. Di luar aplikasi yang berjalan (pratinjau, test layar) dipakai zona perangkat. */
internal val LocalBusinessZone = staticCompositionLocalOf<ZoneId> { ZoneId.systemDefault() }

internal fun ZoneId.today(): LocalDate = LocalDate.now(this)
