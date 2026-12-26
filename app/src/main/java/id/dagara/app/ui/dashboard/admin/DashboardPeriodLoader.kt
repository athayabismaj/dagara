package id.dagara.app.ui.dashboard.admin

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.CashSessionReportFilter
import id.dagara.app.data.repository.v1.DailySalesMetrics
import id.dagara.app.data.repository.v1.DashboardReport
import id.dagara.app.data.repository.v1.ReportsRepository
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import id.dagara.app.data.repository.v1.SalesReport
import id.dagara.app.data.repository.v1.SalesReportFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Hasil pemuatan kartu "Penjualan bersih" untuk satu periode.
 *
 * @property report laporan `/reports/sales` periode (rincian); `null` bila gagal.
 * @property summary angka kartu; `null` bila tidak berhasil dimuat (jangan diganti angka periode lain).
 * @property previousNetSales penjualan bersih pembanding; `null` bila tidak ada atau gagal.
 * @property previousUnavailable `true` bila panggilan pembanding gagal: perbandingan tampil "—".
 * @property trend seri grafik tren; `null` bila gagal.
 */
internal data class DashboardPeriodLoad(
    val report: SalesReport?,
    val summary: SalesPeriodMetrics?,
    val previousNetSales: Double?,
    val previousUnavailable: Boolean,
    val trend: List<DailySalesMetrics>?,
    val openCashSessionsCashIn: Long?,
    val errorMessage: String?,
)

/**
 * Menjalankan [DashboardFetchPlan] dengan panggilan `/reports/sales` periode, pembanding, dan tren
 * secara PARALEL. Kegagalan satu panggilan tidak membatalkan yang lain.
 */
internal class DashboardPeriodLoader(
    private val reportsRepository: ReportsRepository,
) {
    suspend fun load(plan: DashboardFetchPlan, dashboard: DashboardReport): DashboardPeriodLoad = coroutineScope {
        val reportCall = async { fetchSales(plan.reportRange, topProductsLimit = 10) }
        val previousCall = plan.previousRange?.let { range ->
            async { fetchSales(range, topProductsLimit = 1) }
        }
        val trendCall = plan.trendRange?.let { range ->
            async { fetchSales(range, topProductsLimit = 1) }
        }
        val cashInCall = async { loadOpenCashSessionsCashIn(dashboard) }

        val reportResult = reportCall.await()
        val previousResult = previousCall?.await()
        val trendResult = trendCall?.await()
        val report = (reportResult as? RepositoryResult.Success)?.data

        val summary = when (plan.kind) {
            // Angka Hari & Bulan memakai sumber yang sama dengan kartu Ringkasan (/reports/dashboard).
            DashboardPeriodKind.DAY -> dashboard.today
            DashboardPeriodKind.MONTH -> dashboard.thisMonth
            DashboardPeriodKind.WEEK, DashboardPeriodKind.CUSTOM -> report?.summary
        }

        val previousNetSales: Double?
        val previousUnavailable: Boolean
        if (previousResult == null) {
            // Hari: pembanding = kemarin dari seri harian laporan 7 hari.
            val yesterday = plan.ranges.previous.start.toString()
            previousUnavailable = report == null
            previousNetSales = report?.daily
                ?.firstOrNull { it.date.take(10) == yesterday }
                ?.metrics
                ?.netSales
                ?.toDouble()
        } else {
            val previousReport = (previousResult as? RepositoryResult.Success)?.data
            previousUnavailable = previousReport == null
            previousNetSales = previousReport?.summary?.netSales?.toDouble()
        }

        val trend = if (trendResult == null) {
            report?.daily
        } else {
            (trendResult as? RepositoryResult.Success)?.data?.daily
        }

        DashboardPeriodLoad(
            report = report,
            summary = summary,
            previousNetSales = previousNetSales,
            previousUnavailable = previousUnavailable,
            trend = trend,
            openCashSessionsCashIn = cashInCall.await(),
            errorMessage = listOfNotNull(reportResult, previousResult, trendResult)
                .firstNotNullOfOrNull { it.errorMessage() },
        )
    }

    private suspend fun fetchSales(
        range: BusinessDateRange,
        topProductsLimit: Int,
    ): RepositoryResult<SalesReport> = try {
        reportsRepository.getSalesReport(
            SalesReportFilter(
                startDate = range.start.toString(),
                endDate = range.end.toString(),
                topProductsLimit = topProductsLimit,
            )
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        RepositoryResult.Exception(error)
    }

    private suspend fun loadOpenCashSessionsCashIn(dashboard: DashboardReport): Long? {
        if (dashboard.openCashSessionCount == 0L) return 0L
        val result = try {
            reportsRepository.getCashSessionsReport(CashSessionReportFilter(status = "OPEN"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return null
        }
        val report = (result as? RepositoryResult.Success)?.data ?: return null
        val openSessions = report.sessions.filter { it.status.equals("OPEN", ignoreCase = true) }
        return when {
            report.summary.openCount >= dashboard.openCashSessionCount &&
                report.summary.closedCount == 0L ->
                report.summary.totalCashSales + report.summary.totalCashInReceivable
            openSessions.size.toLong() >= dashboard.openCashSessionCount ->
                openSessions.sumOf { it.totalCashSales.toLong() + it.totalReceivableCash.toLong() }
            else -> null
        }
    }
}

private fun RepositoryResult<*>.errorMessage(): String? = when (this) {
    is RepositoryResult.Success -> null
    is RepositoryResult.Error -> message
    is RepositoryResult.Exception -> throwable.message ?: "Gagal terhubung ke server."
}
