package id.dagara.app.ui.piutang.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import id.dagara.app.data.model.CustomerReceivableSummary
import id.dagara.app.data.model.ReceivablePaymentHistory
import id.dagara.app.ui.keuangan.shared.TagihanFilterSheet
import id.dagara.app.ui.keuangan.shared.TagihanPaymentFilterSheet
import id.dagara.app.ui.piutang.PiutangPaymentFilterState
import id.dagara.app.ui.piutang.PiutangReceiverOption
import id.dagara.app.ui.piutang.PiutangTagihanFilterState
import id.dagara.app.ui.piutang.filterPayments
import id.dagara.app.ui.piutang.filterTagihanCustomers
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun PiutangTagihanFilterSheet(
    isTablet: Boolean,
    today: LocalDate,
    initialFilter: PiutangTagihanFilterState,
    customers: List<CustomerReceivableSummary>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApply: (PiutangTagihanFilterState) -> Unit,
) {
    TagihanFilterSheet(
        title = "Filter piutang",
        partyUnit = "pelanggan",
        sheetTestTag = "piutang-filter-sheet",
        isTablet = isTablet,
        initialStatus = initialFilter.status,
        initialDue = initialFilter.due,
        initialSort = initialFilter.sort,
        countFor = { status, due ->
            filterTagihanCustomers(
                customers = customers,
                filter = PiutangTagihanFilterState(status = status, due = due, sort = initialFilter.sort),
                query = "",
                today = today,
            ).size
        },
        colors = colors,
        onDismiss = onDismiss,
        onApply = { status, due, sort ->
            onApply(PiutangTagihanFilterState(status = status, due = due, sort = sort))
        },
    )
}

@Composable
internal fun PiutangPaymentFilterSheet(
    isTablet: Boolean,
    today: LocalDate,
    initialFilter: PiutangPaymentFilterState,
    allPayments: List<ReceivablePaymentHistory>,
    paymentsFullyLoaded: Boolean,
    receivers: List<PiutangReceiverOption>,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onApply: (PiutangPaymentFilterState) -> Unit,
) {
    val effectiveReceivers = remember(receivers, allPayments) {
        val byId = LinkedHashMap<String, PiutangReceiverOption>()
        receivers.forEach { byId[it.userId] = it }
        allPayments.forEach { p ->
            if (p.receivedBy.isNotBlank() && !byId.containsKey(p.receivedBy)) {
                byId[p.receivedBy] = PiutangReceiverOption(
                    userId = p.receivedBy,
                    name = p.receivedByName.ifBlank { p.receivedBy.take(8) },
                    isActive = true,
                )
            }
        }
        byId.values.sortedBy { it.name.lowercase() }
    }

    TagihanPaymentFilterSheet(
        actorSectionTitle = "Diterima oleh",
        sheetTestTag = "piutang-payment-filter-sheet",
        isTablet = isTablet,
        today = today,
        initialPeriod = initialFilter.period,
        initialStartDate = initialFilter.startDate,
        initialEndDate = initialFilter.endDate,
        initialMethod = initialFilter.method,
        initialStatus = initialFilter.status,
        initialActorId = initialFilter.receiverUserId,
        initialActorName = initialFilter.receiverName,
        initialSort = initialFilter.sort,
        paymentsFullyLoaded = paymentsFullyLoaded,
        actorOptions = effectiveReceivers,
        countFor = { method, status, actorId ->
            filterPayments(
                payments = allPayments,
                filter = PiutangPaymentFilterState(
                    period = initialFilter.period,
                    startDate = initialFilter.startDate,
                    endDate = initialFilter.endDate,
                    method = method,
                    status = status,
                    receiverUserId = actorId,
                    sort = initialFilter.sort,
                ),
                query = "",
            ).size
        },
        actorCountsFor = { method, status ->
            filterPayments(
                payments = allPayments,
                filter = PiutangPaymentFilterState(
                    period = initialFilter.period,
                    startDate = initialFilter.startDate,
                    endDate = initialFilter.endDate,
                    method = method,
                    status = status,
                    receiverUserId = null,
                    sort = initialFilter.sort,
                ),
                query = "",
            ).groupingBy { it.receivedBy }.eachCount()
        },
        colors = colors,
        onDismiss = onDismiss,
        onApply = { period, startDate, endDate, method, status, actorId, actorName, sort ->
            onApply(
                PiutangPaymentFilterState(
                    period = period,
                    startDate = startDate,
                    endDate = endDate,
                    method = method,
                    status = status,
                    receiverUserId = actorId,
                    receiverName = actorName,
                    sort = sort,
                )
            )
        },
    )
}
