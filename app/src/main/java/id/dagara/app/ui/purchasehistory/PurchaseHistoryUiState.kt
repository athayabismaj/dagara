package id.dagara.app.ui.purchasehistory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.PurchaseDetail
import id.dagara.app.data.model.PurchaseSummary
import id.dagara.app.data.model.Supplier
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

private val WIB_ZONE = ZoneId.of("Asia/Jakarta")

fun todayPurchaseDateString(): String = LocalDate.now(WIB_ZONE).toString()

enum class PurchaseSortOrder(val label: String) {
    NEWEST("Terbaru"),
    NAME_ASC("Nama (A–Z)"),
    HIGHEST_AMOUNT("Nominal Terbesar"),
    DUE_NEAREST("Tempo Terdekat")
}

data class PurchaseHistoryUiState(
    val purchases: List<PurchaseSummary> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val selectedSupplierId: String? = null,
    val startDate: String? = todayPurchaseDateString(),
    val endDate: String? = todayPurchaseDateString(),
    val selectedPeriodType: String = "Hari Ini",
    val sortOrder: PurchaseSortOrder = PurchaseSortOrder.NEWEST,
    val searchQuery: String = "",
    val selectedPurchase: PurchaseDetail? = null,
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalPurchases: Long = 0,
    val pageSize: Int = 10,
    val isLoading: Boolean = true,
    val isLoadingDetail: Boolean = false,
    val errorMessage: String? = null,
    val unpaidPayableByPurchaseId: Map<String, BigDecimal> = emptyMap()
) {
    val isFiltered: Boolean
        get() {
            val today = todayPurchaseDateString()
            val hasSupplierFilter = selectedSupplierId != null
            val hasDateFilter = when (selectedPeriodType) {
                "Semua" -> true
                "Hari Ini", "Hari" -> startDate != today || endDate != today
                else -> true
            }
            val hasSortFilter = sortOrder != PurchaseSortOrder.NEWEST
            return hasSupplierFilter || hasDateFilter || hasSortFilter
        }

    val visiblePurchases: List<PurchaseSummary>
        get() = filterAndSortPurchases(
            purchases = purchases,
            searchQuery = searchQuery,
            selectedSupplierId = selectedSupplierId,
            selectedPeriodType = selectedPeriodType,
            startDate = startDate,
            endDate = endDate,
            sortOrder = sortOrder
        )

    val effectiveTotalPurchases: Long
        get() {
            if (visiblePurchases.isEmpty() || purchases.isEmpty()) return 0L
            if (visiblePurchases.size < purchases.size) {
                return visiblePurchases.size.toLong()
            }
            return totalPurchases
        }

    val pageTotal: BigDecimal
        get() = visiblePurchases.fold(BigDecimal.ZERO) { total, purchase -> total.add(purchase.total) }

    val pageStartIndex: Long
        get() = if (visiblePurchases.isEmpty() || effectiveTotalPurchases == 0L) 0L else ((page - 1L) * pageSize) + 1L

    val pageEndIndex: Long
        get() = if (visiblePurchases.isEmpty() || effectiveTotalPurchases == 0L) 0L else minOf(page.toLong() * pageSize, effectiveTotalPurchases)
}

internal fun filterAndSortPurchases(
    purchases: List<PurchaseSummary>,
    searchQuery: String,
    selectedSupplierId: String?,
    selectedPeriodType: String,
    startDate: String?,
    endDate: String?,
    sortOrder: PurchaseSortOrder
): List<PurchaseSummary> {
    val query = searchQuery.trim()
    var list = if (query.isBlank()) purchases else {
        purchases.filter { purchase ->
            purchase.invoiceNo.orEmpty().contains(query, ignoreCase = true) ||
                purchase.supplierName.contains(query, ignoreCase = true)
        }
    }

    if (selectedSupplierId != null) {
        list = list.filter { it.supplierId == selectedSupplierId }
    }

    if (selectedPeriodType != "Semua") {
        val start = startDate?.take(10)
        val end = endDate?.take(10)
        if (start != null || end != null) {
            list = list.filter { purchase ->
                val purchaseDate = purchase.receivedAt.take(10)
                val matchesStart = start == null || purchaseDate >= start
                val matchesEnd = end == null || purchaseDate <= end
                matchesStart && matchesEnd
            }
        }
    }

    return when (sortOrder) {
        PurchaseSortOrder.NEWEST -> list.sortedByDescending { it.receivedAt }
        PurchaseSortOrder.NAME_ASC -> list.sortedBy { it.supplierName.lowercase() }
        PurchaseSortOrder.HIGHEST_AMOUNT -> list.sortedByDescending { it.total }
        PurchaseSortOrder.DUE_NEAREST -> list.sortedBy { it.receivedAt }
    }
}

@Composable
internal fun PurchaseError(message: String, onRefresh: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp, horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFEF2F2)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = Color(0xFFDC2626),
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = "Riwayat Pembelian Gagal Dimuat",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A),
            )
            Text(
                text = message,
                fontSize = 13.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 340.dp),
            )
            OutlinedButton(
                onClick = onRefresh,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color(0xFF256B57),
                ),
                border = BorderStroke(1.dp, Color(0xFF256B57).copy(alpha = 0.5f)),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Coba Lagi",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
