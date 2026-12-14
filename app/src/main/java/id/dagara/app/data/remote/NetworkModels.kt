package id.dagara.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal

@Serializable
data class ApiErrorResponse(
    val code: String = "",
    val message: String = "",
    val error: String? = null,
    val details: String? = null
)

@Serializable
data class LoginRequest(
    val username: String,
    val password: String
)

@Serializable
data class UnlockRequest(
    val pin: String,
    val deviceId: String? = null
)

@Serializable
data class PinUnlockResponse(
    val valid: Boolean,
    @SerialName("attempts_left") val attemptsLeft: Int,
    @SerialName("locked_until") val lockedUntil: String? = null,
    @SerialName("force_logout") val forceLogout: Boolean = false
)

@Serializable
data class LoginResponse(
    val token: String,
    val refreshToken: String,
    val user: UserDto
)

@Serializable
data class RefreshTokenRequest(val refreshToken: String)

@Serializable
data class RefreshTokenResponse(
    val token: String,
    val refreshToken: String
)

@Serializable
data class UserDto(
    val id: String,
    val username: String,
    val name: String,
    val role: String,
    val isActive: Boolean,
    val email: String? = null,
    val joinedAt: String,
    val lastLoginAt: String? = null
)

@Serializable
data class CurrentUserDto(
    val username: String,
    val role: String
)

@Serializable
data class ChangePasswordRequestDto(
    val oldPassword: String,
    val newPassword: String
)

@Serializable
data class ChangePinRequestDto(
    val oldPin: String,
    val newPin: String
)

@Serializable
data class ResetPinRequestDto(
    val currentPassword: String,
    val newPin: String,
    val deviceId: String? = null
)

@Serializable
data class ApiResponse<T>(
    val success: Boolean,
    val data: T? = null,
    val message: String? = null,
    val error: String? = null,
    val code: String? = null
)

@Serializable
data class StockLowSummaryDto(
    val productId: String,
    val sku: String,
    val productName: String,
    @Serializable(with = BigDecimalStringSerializer::class) val quantity: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val minStock: BigDecimal
)

@Serializable
data class DashboardMetricsDto(
    @Serializable(with = BigDecimalStringSerializer::class) val totalRevenueToday: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val totalRevenueThisMonth: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val totalActiveReceivables: BigDecimal,
    val activeReceivableCount: Long,
    val lowStockCount: Long,
    val lowStockItems: List<StockLowSummaryDto>
)

@Serializable
data class DailySalesSummaryDto(
    val date: String,
    val transactionCount: Long,
    @Serializable(with = BigDecimalStringSerializer::class) val totalRevenue: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val totalDp: BigDecimal,
    val voidedTransactionCount: Long = 0,
    @Serializable(with = BigDecimalStringSerializer::class) val voidedAmount: BigDecimal = BigDecimal.ZERO
)

@Serializable
data class SalesReportResponseDto(
    val range: SalesReportRangeDto,
    val totals: SalesReportTotalsDto,
    val paymentMethods: List<PaymentMethodSummaryDto> = emptyList(),
    val transactionStatuses: List<TransactionStatusSummaryDto> = emptyList(),
    val topProducts: List<TopProductSalesDto> = emptyList(),
    val cashiers: List<CashierSalesSummaryDto> = emptyList(),
    val receivables: SalesReceivableSummaryDto,
    val voided: VoidedSalesSummaryDto = VoidedSalesSummaryDto()
)

@Serializable
data class VoidedSalesSummaryDto(
    val transactionCount: Long = 0,
    @Serializable(with = BigDecimalStringSerializer::class) val amount: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val paidAmount: BigDecimal = BigDecimal.ZERO
)

@Serializable
data class SalesReportRangeDto(
    val startDate: String,
    val endDate: String
)

@Serializable
data class SalesReportTotalsDto(
    val transactionCount: Long,
    @Serializable(with = BigDecimalStringSerializer::class) val grossRevenue: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val discountAmount: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val paidAmount: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val outstandingAmount: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val grossProfit: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val refundAmount: BigDecimal = BigDecimal.ZERO,
    @Serializable(with = BigDecimalStringSerializer::class) val netRevenue: BigDecimal =
        grossRevenue.subtract(discountAmount).subtract(refundAmount),
)

@Serializable
data class PaymentMethodSummaryDto(
    val method: String,
    val paymentCount: Long,
    @Serializable(with = BigDecimalStringSerializer::class) val amount: BigDecimal
)

@Serializable
data class TransactionStatusSummaryDto(
    val status: String,
    val transactionCount: Long,
    @Serializable(with = BigDecimalStringSerializer::class) val revenue: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val paidAmount: BigDecimal
)

@Serializable
data class TopProductSalesDto(
    val productId: String,
    val productName: String,
    @Serializable(with = BigDecimalStringSerializer::class) val qtySold: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val revenue: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val grossProfit: BigDecimal
)

@Serializable
data class CashierSalesSummaryDto(
    val userId: String,
    val cashierName: String,
    val transactionCount: Long,
    @Serializable(with = BigDecimalStringSerializer::class) val revenue: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val grossProfit: BigDecimal
)

@Serializable
data class SalesReceivableSummaryDto(
    @Serializable(with = BigDecimalStringSerializer::class) val createdReceivableAmount: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val paidAmount: BigDecimal,
    @Serializable(with = BigDecimalStringSerializer::class) val remainingAmount: BigDecimal,
    val receivableCount: Long
)
