package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.repository.v1.OwnerSyncReviewItem
import com.tbterminal.app.ui.components.HistoryDatePickerDialog
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.syncreviews.OwnerSyncReviewUiState
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerAmberBg
import com.tbterminal.app.ui.theme.OwnerAmberInk
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerOnGreenMuted
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.util.Locale

private val REVIEW_STATUS_FILTERS = listOf(
    "PENDING" to "Menunggu",
    "ACCEPTED" to "Diterima",
    "DISMISSED" to "Diabaikan",
    "" to "Semua",
)

private val REVIEW_KIND_FILTERS = listOf(
    "" to "Semua jenis",
    "CHECKOUT" to "Transaksi",
    "CASH_SESSION_OPEN" to "Buka shift",
    "CASH_SESSION_CLOSE" to "Tutup shift",
    "CASH_EXPENSE" to "Pengeluaran",
)

@Composable
internal fun OwnerSyncReviewScreen(
    uiState: OwnerSyncReviewUiState,
    onSelectStatus: (String) -> Unit,
    onSelectKind: (String) -> Unit,
    onSelectCashier: (String) -> Unit,
    onDateRangeSelected: (String, String) -> Unit,
    onResetFilters: () -> Unit,
    onRefresh: () -> Unit,
    onLoadNextPage: () -> Unit,
    onOpenReview: (OwnerSyncReviewItem) -> Unit,
    onCloseDetail: () -> Unit,
    onRetryReview: () -> Unit,
    onAcceptClientValues: (String) -> Unit,
    onAcceptAdjustedTime: (String) -> Unit,
    onDismissReview: (String) -> Unit,
    onClearMessages: () -> Unit,
    onBack: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    var showDatePicker by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        OwnerSecondaryLazyDetailScaffold(
            title = "Perlu ditinjau",
            listTestTag = "sync-review-list",
            topBar = {
                OwnerSecondaryBackTopBar(
                    title = "Perlu ditinjau",
                    onBack = onBack,
                    backTestTag = "sync-review-back-btn",
                    trailingContent = {
                        TextButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("sync-review-refresh-btn"),
                        ) {
                            Text(
                                text = "Muat ulang",
                                style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, OnBrand),
                            )
                        }
                    },
                )
            },
            summaryContent = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${uiState.total} item",
                        style = ownerTextStyle(20.sp, 26.sp, FontWeight.Bold, OnBrand),
                    )
                    Text(
                        text = "Konflik & item sinkronisasi offline kasir yang perlu keputusan owner.",
                        style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, OwnerOnGreenMuted),
                    )
                }
            },
            onNavSelect = onNavSelect,
            activeNavDestination = DashboardNavDestination.MENU,
            modifier = Modifier.testTag("owner-sync-review-screen"),
        ) {
            item(key = "status-filter") {
                SectionTitle(text = "Status tinjauan")
                SyncReviewFilterChipStrip(
                    options = REVIEW_STATUS_FILTERS,
                    selectedId = uiState.selectedStatus,
                    testTagPrefix = "sync-review-status",
                    onSelect = onSelectStatus,
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            item(key = "kind-filter") {
                SectionTitle(text = "Jenis aktivitas")
                SyncReviewFilterChipStrip(
                    options = REVIEW_KIND_FILTERS,
                    selectedId = uiState.selectedKind,
                    testTagPrefix = "sync-review-kind",
                    onSelect = onSelectKind,
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (uiState.availableCashiers.isNotEmpty() || uiState.selectedCashierId.isNotBlank()) {
                item(key = "cashier-filter") {
                    SectionTitle(text = "Kasir")
                    val cashierOptions = buildList {
                        add("" to "Semua kasir")
                        uiState.availableCashiers.forEach { add(it.id to it.name) }
                    }
                    SyncReviewFilterChipStrip(
                        options = cashierOptions,
                        selectedId = uiState.selectedCashierId,
                        testTagPrefix = "sync-review-cashier",
                        onSelect = onSelectCashier,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            item(key = "date-filter-row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val dateLabel = if (uiState.startDate.isNotBlank() && uiState.endDate.isNotBlank()) {
                        "${uiState.startDate} s/d ${uiState.endDate}"
                    } else {
                        "Semua tanggal"
                    }
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.testTag("sync-review-date-btn"),
                    ) {
                        Text("Tanggal: $dateLabel", color = Ink)
                    }
                    if (
                        uiState.startDate.isNotBlank() ||
                        uiState.selectedKind.isNotBlank() ||
                        uiState.selectedCashierId.isNotBlank() ||
                        uiState.selectedStatus != "PENDING"
                    ) {
                        TextButton(
                            onClick = onResetFilters,
                            modifier = Modifier.testTag("sync-review-reset-filter-btn"),
                        ) {
                            Text("Reset", color = Brand)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (uiState.isLoading) {
                item(key = "loading") {
                    Text(
                        text = "Memuat antrean tinjauan...",
                        style = ownerTextStyle(14.sp, 20.sp, FontWeight.Normal, Muted),
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else if (!uiState.error.isNullOrBlank() && uiState.reviews.isEmpty()) {
                item(key = "error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = uiState.error,
                            style = ownerTextStyle(14.sp, 20.sp, FontWeight.Medium, FieldErrorColor),
                        )
                        OutlinedButton(onClick = onRefresh) {
                            Text("Coba lagi")
                        }
                    }
                }
            } else if (uiState.reviews.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(OwnerPageBg)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Tidak ada item yang cocok",
                            style = ownerTextStyle(15.sp, 21.sp, FontWeight.SemiBold, Ink),
                        )
                        Text(
                            text = "Belum ada konflik atau antrean sinkronisasi pada filter saat ini.",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Normal, Muted),
                        )
                    }
                }
            } else {
                items(
                    items = uiState.reviews,
                    key = { it.id },
                ) { review ->
                    SyncReviewListCard(
                        review = review,
                        onClick = { onOpenReview(review) },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (uiState.page < uiState.totalPages) {
                    item(key = "load-more") {
                        OutlinedButton(
                            onClick = onLoadNextPage,
                            enabled = !uiState.isLoadingMore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync-review-load-more-btn"),
                        ) {
                            Text(if (uiState.isLoadingMore) "Memuat..." else "Muat lebih banyak")
                        }
                    }
                }
            }
        }

        val bannerMessage = uiState.actionMessage
        if (!bannerMessage.isNullOrBlank()) {
            TopFloatingCapsule(
                message = bannerMessage,
                isError = false,
                onDismiss = onClearMessages,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .zIndex(99f),
            )
        }
    }

    uiState.selectedReview?.let { detailReview ->
        OwnerSyncReviewDetailDialog(
            review = detailReview,
            isDetailLoading = uiState.isDetailLoading,
            isActionRunning = uiState.isActionRunning,
            actionError = uiState.actionError,
            lastCashImpact = uiState.lastCashImpact,
            onDismissDialog = onCloseDetail,
            onRetry = onRetryReview,
            onAcceptClientValues = onAcceptClientValues,
            onAcceptAdjustedTime = onAcceptAdjustedTime,
            onDismissReview = onDismissReview,
        )
    }

    if (showDatePicker) {
        HistoryDatePickerDialog(
            currentDate = uiState.startDate.takeIf { it.isNotBlank() },
            onDismiss = { showDatePicker = false },
            onConfirm = { dateStr: String ->
                onDateRangeSelected(dateStr, dateStr)
                showDatePicker = false
            },
            onConfirmRange = { start: String, end: String, _: String ->
                onDateRangeSelected(start, end)
                showDatePicker = false
            },
        )
    }
}

@Composable
private fun SyncReviewFilterChipStrip(
    options: List<Pair<String, String>>,
    selectedId: String,
    testTagPrefix: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (id, label) ->
            val active = selectedId == id
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) BrandTint else SurfaceWhite)
                    .border(1.dp, if (active) Brand else OwnerBorder, RoundedCornerShape(999.dp))
                    .clickable(role = Role.Tab) { onSelect(id) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("$testTagPrefix-${id.ifBlank { "all" }}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = ownerTextStyle(
                        13.sp,
                        18.sp,
                        if (active) FontWeight.SemiBold else FontWeight.Normal,
                        if (active) Brand else Ink,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SyncReviewListCard(
    review: OwnerSyncReviewItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp)
            .testTag("sync-review-card-${review.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatSyncReviewKindLabel(review.kind),
                style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, Ink),
            )
            SyncReviewStatusPill(status = review.status)
        }
        Text(
            text = review.summary.reasonLabel,
            style = ownerTextStyle(13.sp, 18.sp, FontWeight.Medium, OwnerAmberInk),
        )
        Text(
            text = "Kasir: ${review.cashierName.ifBlank { "Kasir" }} · ${formatAuditFullDateTime(review.createdAt)}",
            style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, Muted),
        )
        if (review.summary.priceDiffs.isNotEmpty()) {
            Text(
                text = "${review.summary.priceDiffs.size} item memiliki selisih harga/nilai",
                style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, OwnerAmberInk),
            )
        }
    }
}

@Composable
internal fun SyncReviewStatusPill(status: String) {
    val normalized = status.trim().uppercase(Locale.ROOT)
    val (bg, fg, label) = when (normalized) {
        "PENDING" -> Triple(OwnerAmberBg, OwnerAmberInk, "Menunggu")
        "ACCEPTED" -> Triple(BrandTint, Brand, "Diterima")
        "DISMISSED" -> Triple(OwnerPageBg, Muted, "Diabaikan")
        else -> Triple(OwnerPageBg, Ink, normalized)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = ownerTextStyle(11.sp, 15.sp, FontWeight.SemiBold, fg),
        )
    }
}

internal fun formatSyncReviewKindLabel(kind: String): String = when (kind.trim().uppercase(Locale.ROOT)) {
    "CHECKOUT" -> "Transaksi Kasir"
    "CASH_SESSION_OPEN" -> "Buka Shift Kas"
    "CASH_SESSION_CLOSE" -> "Tutup Shift Kas"
    "CASH_EXPENSE" -> "Pengeluaran Kas"
    else -> kind.ifBlank { "Aktivitas Sinkronisasi" }
}
