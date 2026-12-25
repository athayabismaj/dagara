package id.dagara.app.ui.barcode

/**
 * Kamera membaca barcode yang sama berkali-kali selama masih terlihat. Kode yang sama baru diterima lagi setelah
 * [quietMillis] tidak terlihat; kode lain langsung diterima.
 */
class RepeatedScanFilter(private val quietMillis: Long = 1_500L) {
    private var lastCode: String? = null
    private var lastSeenAt = 0L

    fun accept(code: String, nowMillis: Long): Boolean {
        val isRepeat = code == lastCode && nowMillis - lastSeenAt < quietMillis
        lastCode = code
        lastSeenAt = nowMillis
        return !isRepeat
    }
}
