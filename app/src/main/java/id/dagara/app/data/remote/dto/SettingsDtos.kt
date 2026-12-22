package id.dagara.app.data.remote.dto

import kotlinx.serialization.Serializable

@Serializable
data class AppVersionInfoDto(
    val minSupportedVersion: String? = null,
    val latestVersion: String? = null,
)

@Serializable
data class AppConfigDataDto(
    val dagara: AppVersionInfoDto? = null,
    val kasir: AppVersionInfoDto? = null,
    val owner: AppVersionInfoDto? = null,
    val serverTime: String? = null,
)

@Serializable
data class ReadinessDataDto(
    val status: String? = null,
    val service: String? = null,
    val database: String? = null,
    val serverTime: String? = null,
)

@Serializable
data class ReceiptBankAccountDto(
    val id: String,
    val bankName: String,
    val accountNumber: String,
    val accountHolder: String,
    val sortOrder: Int = 0,
)

@Serializable
data class SettingsOutletDto(
    val id: String,
    val code: String,
    val name: String,
    val address: String? = null,
    val phone: String? = null,
    val branchLabel: String? = null,
    val receiptHeader: String? = null,
    val receiptFooter: String? = null,
    val showLogoOnReceipt: Boolean = false,
    val receiptLogoUrl: String? = null,
    val qrisUrl: String? = null,
    val bankAccounts: List<ReceiptBankAccountDto> = emptyList(),
)

@Serializable
data class SettingsDataDto(
    val tenantId: String,
    val cashierDiscountLimitPct: Double = 0.0,
    val taxEnabled: Boolean = false,
    val taxRate: Double = 0.0,
    val taxMode: String = "EXCLUDE",
    val taxLabel: String = "PPN",
    val npwp: String? = null,
    val cashRoundingUnit: Int = 0,
    val cashRoundingRule: String = "NEAREST",
    val offlinePinValidDays: Int = 7,
    val managerApprovalTtlMinutes: Int? = null,
    val taxSettingsUpdatedAt: String? = null,
    val roundingSettingsUpdatedAt: String? = null,
    val updatedAt: String = "",
    val outlet: SettingsOutletDto,
)

@Serializable
data class UpdateSettingsV1RequestDto(
    val cashierDiscountLimitPct: Double,
    val taxEnabled: Boolean,
    val taxRate: Double,
    val taxMode: String,
    val taxLabel: String,
    val npwp: String? = null,
    val cashRoundingUnit: Int,
    val cashRoundingRule: String,
    val offlinePinValidDays: Int,
    val managerApprovalTtlMinutes: Int? = null,
)

@Serializable
data class TerminalV1Dto(
    val id: String = "",
    val outletId: String = "",
    val terminalCode: String = "",
    val deviceId: String = "",
    val label: String = "",
    val isActive: Boolean = true,
    val lastSeenAt: String? = null,
    val appVersion: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)
