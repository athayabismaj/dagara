package id.dagara.app.ui.syncreviews

import id.dagara.app.data.repository.v1.OwnerSyncReviewActionResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem

data class OwnerSyncReviewCashierOption(
    val id: String,
    val name: String,
)

data class OwnerSyncReviewFilter(
    val kind: String = "",
    val cashierId: String = "",
    val startDate: String = "",
    val endDate: String = "",
) {
    val isActive: Boolean get() = this != OwnerSyncReviewFilter()
}

enum class SyncReviewStep { DETAIL, ACCEPT, DISMISS }

data class SyncReviewCustomerChoice(val id: String, val name: String)

/** Satu tinjauan yang sedang dibuka. Catatan disimpan di sini supaya tidak hilang saat server meminta data tambahan. */
data class SyncReviewDetailState(
    val review: OwnerSyncReviewItem,
    val isLoading: Boolean = true,
    /** Detail terbaru gagal dimuat; keputusan ditahan sampai berhasil. */
    val loadError: String? = null,
    val step: SyncReviewStep = SyncReviewStep.DETAIL,
    val note: String = "",
    val reason: String = "",
    /** Hanya `true` setelah server memintanya; server menolak pelanggan yang tidak diminta. */
    val needsCustomer: Boolean = false,
    val customer: SyncReviewCustomerChoice? = null,
    val stockCheck: SyncReviewStockCheck = SyncReviewStockCheck.NotNeeded,
    val adjustedProductIds: Set<String> = emptySet(),
    val issue: SyncReviewIssue? = null,
    val canAccept: Boolean = true,
    val isSending: Boolean = false,
    val isChecking: Boolean = false,
    val result: OwnerSyncReviewActionResult? = null,
) {
    val isUncertain: Boolean get() = issue?.kind == SyncReviewIssueKind.UNCERTAIN
    val isBusy: Boolean get() = isSending || isChecking
    val canDecide: Boolean
        get() = review.isPending && !isLoading && loadError == null &&
            issue?.kind != SyncReviewIssueKind.ALREADY_DECIDED && issue?.kind != SyncReviewIssueKind.NOT_FOUND
    val canEdit: Boolean get() = canDecide && !isBusy && !isUncertain
    val canConfirmAccept: Boolean
        get() = canEdit && canAccept && canSendAccept(note) && (!needsCustomer || customer != null) &&
            stockCheck != SyncReviewStockCheck.Loading
    val canConfirmDismiss: Boolean get() = canEdit && canSendDismiss(reason)
}

data class OwnerSyncReviewUiState(
    val reviews: List<OwnerSyncReviewItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val page: Int = 1,
    val totalPages: Int = 1,
    val total: Long = 0L,
    val selectedStatus: String = "PENDING",
    val filter: OwnerSyncReviewFilter = OwnerSyncReviewFilter(),
    val availableCashiers: List<OwnerSyncReviewCashierOption> = emptyList(),
    val detail: SyncReviewDetailState? = null,
    val message: String? = null,
)
