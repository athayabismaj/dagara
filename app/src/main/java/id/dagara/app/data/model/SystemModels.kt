package id.dagara.app.data.model

import id.dagara.app.data.remote.BigDecimalStringSerializer
import kotlinx.serialization.Serializable
import java.math.BigDecimal

@Serializable
data class AuditLogPage(
    val data: List<AuditLogItem>,
    val total: Long,
    val page: Int,
    val limit: Int,
    val totalPages: Int
)

@Serializable
data class AuditLogItem(
    val id: String,
    val actorUserId: String?,
    val actorName: String?,
    val actorRole: String?,
    val action: String,
    val schemaName: String,
    val tableName: String,
    val recordId: String?,
    val ipAddress: String?,
    val oldData: String?,
    val newData: String?,
    val activityLabel: String,
    val createdAt: String
)

@Serializable
data class StoreSettings(
    val id: String = "",
    val storeName: String,
    val address: String? = null,
    val phone: String? = null,
    val branchLabel: String? = null,
    val receiptHeader: String? = null,
    val receiptFooter: String? = null,
    val printerSize: String = "58mm",
    @Serializable(with = BigDecimalStringSerializer::class)
    val cashierDiscountLimitPercent: BigDecimal = BigDecimal("10.00"),
    val taxEnabled: Boolean = false,
    @Serializable(with = BigDecimalStringSerializer::class)
    val taxRate: BigDecimal = BigDecimal("11.00"),
    val taxMode: String = "EXCLUDE",
    val taxLabel: String = "PPN",
    val storeNpwp: String? = null,
    val cashRoundingUnit: Int = 0,
    val cashRoundingRule: String = "NEAREST",
    val updatedAt: String = "",
    val outletId: String? = null,
    val outletCode: String = "",
    val showLogoOnReceipt: Boolean = false,
    val offlinePinValidDays: Int = 7,
    val managerApprovalTtlMinutes: Int? = null,
    val tenantName: String = "",
    val tenantCode: String = "",
    val timezone: String = "Asia/Jakarta",
)

/**
 * Perubahan pengaturan toko. `null` = kolom tidak diubah, `""` = kolom dikosongkan.
 * Tiap halaman hanya mengisi kolom miliknya supaya tidak menimpa perubahan dari halaman atau HP lain.
 */
data class UpdateStoreSettingsCommand(
    val storeName: String? = null,
    val branchLabel: String? = null,
    val address: String? = null,
    val phone: String? = null,
    val receiptHeader: String? = null,
    val receiptFooter: String? = null,
    val showLogoOnReceipt: Boolean? = null,
    val cashierDiscountLimitPercent: BigDecimal? = null,
    val taxEnabled: Boolean? = null,
    val taxRate: BigDecimal? = null,
    val taxMode: String? = null,
    val taxLabel: String? = null,
    val storeNpwp: String? = null,
    val cashRoundingUnit: Int? = null,
    val cashRoundingRule: String? = null,
    val offlinePinValidDays: Int? = null,
    val managerApprovalTtlMinutes: Int? = null,
) {
    /** Kolom milik outlet (`PUT /outlets/{id}`). */
    val changesOutlet: Boolean
        get() = listOf(
            storeName, branchLabel, address, phone, receiptHeader, receiptFooter, showLogoOnReceipt,
        ).any { it != null }

    /** Kolom milik usaha (`PUT /settings`). */
    val changesBusiness: Boolean
        get() = listOf(
            cashierDiscountLimitPercent, taxEnabled, taxRate, taxMode, taxLabel, storeNpwp,
            cashRoundingUnit, cashRoundingRule, offlinePinValidDays, managerApprovalTtlMinutes,
        ).any { it != null }
}
