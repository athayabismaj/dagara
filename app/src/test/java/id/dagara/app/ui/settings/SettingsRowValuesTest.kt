package id.dagara.app.ui.settings

import id.dagara.app.data.hours.BusinessDay
import id.dagara.app.data.hours.BusinessHours
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.model.DocumentSettings
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsRowValuesTest {
    private val daily = BusinessHoursForm().days
    private val warning = SettingsRowValue.Tone.WARNING

    private fun hours(days: List<BusinessDay>, isEnabled: Boolean = true) =
        businessHoursValue(BusinessHours("outlet", isEnabled, ZoneId.of("Asia/Jakarta"), days)).text

    private fun closed(vararg days: DayOfWeek) = daily.map { if (it.day in days) BusinessDay(it.day, isClosed = true) else it }

    @Test
    fun `jam buka diringkas menjadi satu nilai`() {
        assertEquals("Tidak dibatasi", hours(daily, isEnabled = false))
        assertEquals("08.00–21.00", hours(daily))
        assertEquals("6 hari, 08.00–21.00", hours(closed(DayOfWeek.SUNDAY)))
        assertEquals("Beda tiap hari", hours(daily.map { if (it.day == DayOfWeek.SATURDAY) it.copy(close = LocalTime.of(15, 0)) else it }))
        assertEquals("Libur semua", hours(closed(*DayOfWeek.entries.toTypedArray())))
    }

    @Test
    fun `cara bayar menyebut yang sudah diatur saja`() {
        assertEquals("QRIS, 2 rekening", paymentValue(hasQris = true, activeAccounts = 2).text)
        assertEquals("QRIS", paymentValue(hasQris = true, activeAccounts = 0).text)
        assertEquals("1 rekening", paymentValue(hasQris = false, activeAccounts = 1).text)
        assertEquals("Belum diatur", paymentValue(hasQris = false, activeAccounts = 0).text)
    }

    @Test
    fun `diskon, pembulatan, dan pajak memakai angka yang tersimpan`() {
        assertEquals("Maks. 10%", cashierDiscountValue(BigDecimal("10.00")).text)
        assertEquals("Maks. 7,5%", cashierDiscountValue(BigDecimal("7.50")).text)
        assertEquals("Selalu perlu izin", cashierDiscountValue(BigDecimal("0.00")).text)
        assertEquals("Ke Rp 500", cashRoundingValue(500).text)
        assertEquals("Ke Rp 1.000", cashRoundingValue(1000).text)
        assertEquals("Tidak dibulatkan", cashRoundingValue(0).text)
        assertEquals("PPN 11%", taxValue(StoreSummary("Toko", isTaxed = true, taxRate = BigDecimal("11.00"))).text)
        assertEquals("Tidak dipakai", taxValue(StoreSummary("Toko", isTaxed = false, taxRate = BigDecimal("11.00"))).text)
    }

    @Test
    fun `faktur belum diatur bila semua isiannya kosong`() {
        assertEquals("Belum diatur", documentsValue(DocumentSettings(invoiceTerms = listOf(" "), invoiceFooter = "")).text)
        assertEquals("Sudah diatur", documentsValue(DocumentSettings(fleetOptions = listOf("Pikap"))).text)
    }

    @Test
    fun `printer menampilkan namanya dan hanya ditandai bila perlu ditindak`() {
        val bluetooth = DevicePreferences(printerBluetoothAddress = "AA:BB", printerBluetoothName = "RPP02N")

        assertEquals(SettingsRowValue("Belum diatur", warning), printerValue(DevicePreferences(), isFailing = false))
        assertEquals(SettingsRowValue("RPP02N"), printerValue(bluetooth, isFailing = false))
        assertEquals(SettingsRowValue("Bermasalah", warning), printerValue(bluetooth, isFailing = true))
        assertEquals("Kabel USB", printerValue(DevicePreferences(printerConnectionType = "USB"), isFailing = false).text)
        assertEquals("Printer Android", printerValue(DevicePreferences(printerConnectionType = "SYSTEM"), isFailing = false).text)
    }

    @Test
    fun `sidik jari hanya disebut untuk pemilik yang kuncinya menyala`() {
        val biometric = DevicePreferences(autoLockMinutes = 5, ownerBiometricUnlock = true)

        assertEquals("5 menit, sidik jari", screenLockValue(biometric, isOwner = true).text)
        assertEquals("5 menit", screenLockValue(biometric, isOwner = false).text)
        assertEquals("5 menit", screenLockValue(biometric.copy(ownerBiometricUnlock = false), isOwner = true).text)
        assertEquals("Mati", screenLockValue(biometric.copy(autoLockMinutes = 0), isOwner = true).text)
    }

    @Test
    fun `yang perlu ditinjau didahulukan dari yang belum terkirim`() {
        assertEquals(SettingsRowValue("2 perlu ditinjau", warning), dataDeliveryValue(unsentCount = 3, reviewCount = 2))
        // Terkirim sendiri, jadi tidak ditandai kecuali ada yang gagal.
        assertEquals(SettingsRowValue("3 belum terkirim"), dataDeliveryValue(unsentCount = 3, reviewCount = 0))
        assertEquals(SettingsRowValue("3 belum terkirim"), dataDeliveryValue(unsentCount = 3, reviewCount = null))
        assertEquals(SettingsRowValue("3 belum terkirim", warning), dataDeliveryValue(unsentCount = 3, reviewCount = null, failedCount = 1))
        assertEquals(SettingsRowValue("Terkirim", SettingsRowValue.Tone.OK), dataDeliveryValue(unsentCount = 0, reviewCount = null))
    }
}
