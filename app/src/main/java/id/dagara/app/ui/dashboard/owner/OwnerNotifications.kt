package id.dagara.app.ui.dashboard.owner

import androidx.compose.runtime.Immutable
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.navigation.AppAccessPolicy
import id.dagara.app.navigation.AppCapability
import kotlin.math.abs

enum class OwnerNotificationSeverity(val label: String) {
    URGENT("Mendesak"),
    OVERDUE("Jatuh tempo"),
    INFO("Info"),
    SETTINGS("Pengaturan"),
}

enum class OwnerNotificationDestination {
    LOW_STOCK,
    RECEIVABLES_OVERDUE,
    PAYABLES_OVERDUE,
    CASH_SESSIONS,
    DEVICE_SETTINGS,
}

@Immutable
data class OwnerNotificationItem(
    val id: String,
    val severity: OwnerNotificationSeverity,
    val title: String,
    val subtitle: String,
    val fingerprint: String,
    val destination: OwnerNotificationDestination,
    val isRead: Boolean,
)

internal object OwnerNotificationsBuilder {
    const val ID_STOCK_CRITICAL = "stock_critical"
    const val ID_RECEIVABLE_OVERDUE = "receivable_overdue"
    const val ID_PAYABLE_OVERDUE = "payable_overdue"
    const val ID_OPEN_CASH_SESSION = "open_cash_session"
    const val ID_PRINTER_UNCONFIGURED = "printer_unconfigured"

    fun build(
        dashboard: DashboardReport?,
        isPrinterConfigured: Boolean,
        role: String?,
        readFingerprints: Map<String, String>,
    ): List<OwnerNotificationItem> {
        val items = mutableListOf<OwnerNotificationItem>()

        if (dashboard != null) {
            if (dashboard.lowStockProductCount > 0L &&
                AppAccessPolicy.can(role, AppCapability.STOCK)
            ) {
                val count = dashboard.lowStockProductCount
                val fp = "low:$count"
                items += OwnerNotificationItem(
                    id = ID_STOCK_CRITICAL,
                    severity = OwnerNotificationSeverity.URGENT,
                    title = "$count produk di bawah stok minimum",
                    subtitle = "Stok · hari ini",
                    fingerprint = fp,
                    destination = OwnerNotificationDestination.LOW_STOCK,
                    isRead = readFingerprints[ID_STOCK_CRITICAL] == fp,
                )
            }

            if (dashboard.receivables.overdueCount > 0L &&
                AppAccessPolicy.can(role, AppCapability.RECEIVABLES)
            ) {
                val overdueCount = dashboard.receivables.overdueCount
                val overdueAmount = dashboard.receivables.overdueAmount
                val fp = "cnt:$overdueCount:amt:$overdueAmount"
                items += OwnerNotificationItem(
                    id = ID_RECEIVABLE_OVERDUE,
                    severity = OwnerNotificationSeverity.OVERDUE,
                    title = "$overdueCount nota piutang jatuh tempo",
                    subtitle = "${formatRupiahJuta(overdueAmount.toDouble())} · hari ini",
                    fingerprint = fp,
                    destination = OwnerNotificationDestination.RECEIVABLES_OVERDUE,
                    isRead = readFingerprints[ID_RECEIVABLE_OVERDUE] == fp,
                )
            }

            if (dashboard.payables.overdueCount > 0L &&
                AppAccessPolicy.can(role, AppCapability.PAYABLES)
            ) {
                val overdueCount = dashboard.payables.overdueCount
                val overdueAmount = dashboard.payables.overdueAmount
                val fp = "cnt:$overdueCount:amt:$overdueAmount"
                items += OwnerNotificationItem(
                    id = ID_PAYABLE_OVERDUE,
                    severity = OwnerNotificationSeverity.OVERDUE,
                    title = "$overdueCount nota hutang jatuh tempo",
                    subtitle = "${formatRupiahJuta(overdueAmount.toDouble())} · hari ini",
                    fingerprint = fp,
                    destination = OwnerNotificationDestination.PAYABLES_OVERDUE,
                    isRead = readFingerprints[ID_PAYABLE_OVERDUE] == fp,
                )
            }

            if (dashboard.openCashSessionCount > 0L &&
                AppAccessPolicy.can(role, AppCapability.CASH_SESSIONS)
            ) {
                val count = dashboard.openCashSessionCount
                val fp = "cnt:$count"
                items += OwnerNotificationItem(
                    id = ID_OPEN_CASH_SESSION,
                    severity = OwnerNotificationSeverity.INFO,
                    title = "$count shift kasir masih terbuka",
                    subtitle = "Sesi kas · sedang berjalan",
                    fingerprint = fp,
                    destination = OwnerNotificationDestination.CASH_SESSIONS,
                    isRead = readFingerprints[ID_OPEN_CASH_SESSION] == fp,
                )
            }
        }

        if (!isPrinterConfigured && AppAccessPolicy.can(role, AppCapability.DEVICE_SETTINGS)) {
            val fp = "unconfigured"
            items += OwnerNotificationItem(
                id = ID_PRINTER_UNCONFIGURED,
                severity = OwnerNotificationSeverity.SETTINGS,
                title = "Printer belum diatur",
                subtitle = "Perangkat & printer",
                fingerprint = fp,
                destination = OwnerNotificationDestination.DEVICE_SETTINGS,
                isRead = readFingerprints[ID_PRINTER_UNCONFIGURED] == fp,
            )
        }

        return items
    }

    fun fingerprintMapForAll(items: List<OwnerNotificationItem>): Map<String, String> =
        items.associate { it.id to it.fingerprint }
}

internal fun formatRupiahJuta(amount: Double): String {
    val absVal = abs(amount)
    if (absVal < 1_000_000.0) {
        return formatRupiahSpaced(amount)
    }
    val jutaan = absVal / 1_000_000.0
    val roundedTwoDecimals = kotlin.math.round(jutaan * 100.0) / 100.0
    val raw = String.format(java.util.Locale.US, "%.2f", roundedTwoDecimals)
        .trimEnd('0')
        .trimEnd('.')
        .replace('.', ',')
    val sign = if (amount < 0) "-" else ""
    return "${sign}Rp $raw juta"
}
