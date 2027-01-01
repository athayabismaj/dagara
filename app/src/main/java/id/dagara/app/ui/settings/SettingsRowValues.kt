package id.dagara.app.ui.settings

import androidx.compose.runtime.Immutable
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.model.DocumentSettings
import id.dagara.app.ui.keuangan.formatRupiahFull
import java.math.BigDecimal

/** Nilai atau status sekarang di kanan baris Pengaturan. Yang belum diketahui tidak punya nilai, bukan ditebak. */
@Immutable
internal data class SettingsRowValue(val text: String, val tone: Tone = Tone.PLAIN) {
    enum class Tone { PLAIN, OK, WARNING, DANGER }
}

/** Pengaturan toko yang tampil di menu, dari salinan terakhir di HP ini. */
@Immutable
internal data class StoreSummary(
    val name: String,
    val isTaxed: Boolean = false,
    val taxLabel: String = "PPN",
    val taxRate: BigDecimal = BigDecimal.ZERO,
    val cashRoundingUnit: Int = 0,
    val cashierDiscountLimit: BigDecimal? = null,
    val hasReceiptLogo: Boolean = false,
    val hasQris: Boolean = false,
)

private const val DAYS_IN_WEEK = 7

internal fun businessHoursValue(hours: BusinessHours): SettingsRowValue {
    if (!hours.isEnabled) return SettingsRowValue("Tidak dibatasi")
    val openDays = hours.days.mapNotNull { day ->
        val open = day.open
        val close = day.close
        if (day.isClosed || open == null || close == null) null else "${open.clockLabel()}–${close.clockLabel()}"
    }
    return SettingsRowValue(
        when {
            openDays.isEmpty() -> "Libur semua"
            openDays.distinct().size > 1 -> "Beda tiap hari"
            openDays.size < DAYS_IN_WEEK -> "${openDays.size} hari, ${openDays.first()}"
            else -> openDays.first()
        },
    )
}

internal fun paymentValue(hasQris: Boolean, activeAccounts: Int): SettingsRowValue = SettingsRowValue(
    listOfNotNull("QRIS".takeIf { hasQris }, "$activeAccounts rekening".takeIf { activeAccounts > 0 })
        .joinToString(", ")
        .ifEmpty { "Belum diatur" },
)

internal fun cashierDiscountValue(limit: BigDecimal): SettingsRowValue =
    SettingsRowValue(if (limit.signum() <= 0) "Selalu perlu izin" else "Maks. ${percentLabel(limit)}")

internal fun cashRoundingValue(unit: Int): SettingsRowValue =
    SettingsRowValue(if (unit <= 0) "Tidak dibulatkan" else "Ke ${formatRupiahFull(unit.toLong())}")

internal fun taxValue(store: StoreSummary): SettingsRowValue =
    SettingsRowValue(if (store.isTaxed) "${store.taxLabel} ${percentLabel(store.taxRate)}" else "Tidak dipakai")

internal fun documentsValue(settings: DocumentSettings): SettingsRowValue {
    val texts = settings.invoiceTerms + settings.fleetOptions + settings.driverInstructions + listOfNotNull(settings.invoiceFooter)
    return SettingsRowValue(if (texts.any(String::isNotBlank)) "Sudah diatur" else "Belum diatur")
}

internal fun printerValue(device: DevicePreferences, isFailing: Boolean): SettingsRowValue = when {
    !device.isPrinterConfigured -> SettingsRowValue("Belum diatur", SettingsRowValue.Tone.WARNING)
    isFailing -> SettingsRowValue("Bermasalah", SettingsRowValue.Tone.WARNING)
    device.printerConnectionType == "USB" -> SettingsRowValue("Kabel USB")
    device.printerConnectionType == "SYSTEM" -> SettingsRowValue("Printer Android")
    else -> SettingsRowValue(device.printerBluetoothName.ifBlank { "Bluetooth" })
}

/** Sidik jari hanya untuk pemilik dan hanya berarti bila kunci otomatis menyala. */
internal fun screenLockValue(device: DevicePreferences, isOwner: Boolean): SettingsRowValue = SettingsRowValue(
    when {
        device.autoLockMinutes <= 0 -> "Mati"
        isOwner && device.ownerBiometricUnlock -> "${device.autoLockMinutes} menit, sidik jari"
        else -> "${device.autoLockMinutes} menit"
    },
)

/**
 * Yang perlu ditinjau didahulukan karena menunggu keputusan pemilik. Belum terkirim biasa tidak ditandai karena
 * terkirim sendiri; kuning hanya bila ada yang gagal.
 */
internal fun dataDeliveryValue(unsentCount: Int, reviewCount: Int?, failedCount: Int = 0): SettingsRowValue = when {
    reviewCount != null && reviewCount > 0 -> SettingsRowValue("$reviewCount perlu ditinjau", SettingsRowValue.Tone.WARNING)
    failedCount > 0 -> SettingsRowValue("$unsentCount belum terkirim", SettingsRowValue.Tone.WARNING)
    unsentCount > 0 -> SettingsRowValue("$unsentCount belum terkirim")
    else -> SettingsRowValue("Terkirim", SettingsRowValue.Tone.OK)
}

private fun percentLabel(value: BigDecimal): String = "${value.stripTrailingZeros().toPlainString().replace('.', ',')}%"
