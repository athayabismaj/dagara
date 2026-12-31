package id.dagara.app.ui.help

import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.data.repository.CashierSyncSnapshot
import id.dagara.app.data.session.SessionUser
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Informasi yang boleh disalin untuk bantuan. Daftarnya tertutup: setiap nilai baru harus ditambahkan di sini,
 * sehingga token, sandi, PIN, dan data pelanggan tidak bisa ikut tersalin.
 */
internal data class SupportInfo(
    val appVersion: String,
    val phoneModel: String,
    val androidVersion: String,
    val businessCode: String,
    val outletCode: String,
    val deviceCode: String,
    val deviceNumber: String,
    val role: String,
    val unsentCount: Int,
    val lastSync: String,
    val lastProblemCode: String,
) {
    val rows: List<Pair<String, String>>
        get() = listOf(
            "Versi aplikasi" to appVersion,
            "Tipe HP" to phoneModel,
            "Versi Android" to androidVersion,
            "Kode usaha" to businessCode,
            "Kode toko" to outletCode,
            "Kode perangkat" to deviceCode,
            "Nomor perangkat" to deviceNumber,
            "Peran" to role,
            "Belum terkirim" to unsentCount.toString(),
            "Terakhir terkirim" to lastSync,
            "Kode masalah terakhir" to lastProblemCode,
        ).map { (label, value) -> label to value.trim().ifEmpty { EMPTY_VALUE } }

    fun asText(): String = "Info Dagara\n" + rows.joinToString("\n") { (label, value) -> "$label: $value" }

    companion object {
        private const val EMPTY_VALUE = "-"
        private val SyncTime = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))
        private val ProblemCode = Regex("[A-Z0-9_]{1,64}")

        fun create(
            appVersion: String,
            phoneModel: String,
            androidVersion: String,
            user: SessionUser?,
            deviceCode: String?,
            deviceNumber: String,
            sync: CashierSyncSnapshot,
        ) = SupportInfo(
            appVersion = appVersion,
            phoneModel = phoneModel,
            androidVersion = androidVersion,
            businessCode = user?.tenantCode.orEmpty(),
            outletCode = user?.outletCode.orEmpty(),
            deviceCode = deviceCode.orEmpty(),
            deviceNumber = deviceNumber,
            role = if (user?.role.equals("OWNER", ignoreCase = true)) "Pemilik" else "Kasir",
            unsentCount = sync.items.count(CashierSyncItemUi::isUnsent) + sync.otherUsersPendingSyncCount,
            lastSync = sync.lastSuccessfulSyncAtMillis
                ?.let { Instant.ofEpochMilli(it).atZone(user.zoneId()).format(SyncTime) }
                .orEmpty(),
            lastProblemCode = sync.items
                .filter { it.isUnsent() && it.errorCode?.trim()?.matches(ProblemCode) == true }
                .maxByOrNull(CashierSyncItemUi::createdAtMillis)
                ?.errorCode?.trim().orEmpty(),
        )

        private fun SessionUser?.zoneId(): ZoneId =
            runCatching { ZoneId.of(this?.tenantTimezone.orEmpty()) }.getOrDefault(ZoneId.of("Asia/Jakarta"))
    }
}

private fun CashierSyncItemUi.isUnsent(): Boolean =
    status != CashierSyncItemStatus.SYNCED && status != CashierSyncItemStatus.NOT_RECORDED

/** Nomor WhatsApp bantuan dari konfigurasi build; `null` bila kosong atau tidak sah, jadi tombolnya tidak tampil. */
internal fun supportWhatsAppNumber(configured: String): String? = configured.filter(Char::isDigit)
    .let { if (it.startsWith("0")) "62" + it.drop(1) else it }
    .takeIf { it.length in 10..15 }

/** Merek dan model, misalnya "Samsung SM-A155F". Sebagian merek sudah menulis namanya di model. */
internal fun phoneModelName(brand: String, model: String): String {
    val name = brand.trim().replaceFirstChar(Char::uppercaseChar)
    return if (model.trim().startsWith(name, ignoreCase = true)) model.trim() else "$name ${model.trim()}".trim()
}
