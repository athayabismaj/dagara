package id.dagara.app.ui.sync

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.SyncQueueUiModel
import id.dagara.app.data.sync.SyncErrorCategory
import id.dagara.app.ui.theme.TbterminalappTheme

@Preview(name = "Sinkronisasi - Phone", widthDp = 390, heightDp = 844, showBackground = true)
@Preview(name = "Sinkronisasi - Tablet", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
private fun SyncCenterPreview() {
    TbterminalappTheme {
        SyncCenterScreen(
            uiState = previewState(),
            onRetryItem = {},
            onMarkConflictReviewed = {},
            onRetryAllPending = {},
            onRetryAllFailed = {},
            onDismissMessage = {}
        )
    }
}

@Preview(name = "Sinkronisasi - Kosong", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun SyncCenterEmptyPreview() {
    TbterminalappTheme {
        SyncCenterScreen(
            uiState = SyncCenterUiState(
                totalPending = 0,
                totalSyncing = 0,
                totalFailed = 0,
                totalConflict = 0,
                totalSyncedToday = 14,
                queueItems = emptyList(),
                groupedItems = emptyMap(),
                isInitialLoading = false,
                canRetry = true
            ),
            onRetryItem = {},
            onMarkConflictReviewed = {},
            onRetryAllPending = {},
            onRetryAllFailed = {},
            onDismissMessage = {}
        )
    }
}

private fun previewState(): SyncCenterUiState {
    val txPending = previewItem(
        id = 1L,
        entityType = SyncEntityType.TRANSACTION,
        entityId = 101L,
        status = SyncStatus.PENDING,
        retryCount = 0
    )
    val failedExpense = previewItem(
        id = 2L,
        entityType = SyncEntityType.CASH_EXPENSE,
        entityId = 204L,
        status = SyncStatus.FAILED,
        retryCount = 2,
        lastError = "Koneksi server terputus saat mengunggah pengeluaran kas."
    )
    val conflict = previewItem(
        id = 3L,
        entityType = SyncEntityType.CASH_SESSION,
        entityId = 309L,
        status = SyncStatus.CONFLICT,
        retryCount = 3,
        lastError = "Sesi kas sudah ditutup oleh perangkat lain."
    )

    return SyncCenterUiState(
        totalPending = 1,
        totalSyncing = 0,
        totalFailed = 1,
        totalConflict = 1,
        totalSyncedToday = 8,
        otherUsersPendingSyncCount = 2,
        queueItems = listOf(conflict, failedExpense, txPending),
        groupedItems = mapOf(
            SyncEntityType.TRANSACTION to listOf(txPending),
            SyncEntityType.CASH_EXPENSE to listOf(failedExpense),
            SyncEntityType.CASH_SESSION to listOf(conflict)
        ),
        isInitialLoading = false,
        canRetry = true
    )
}

private fun previewItem(
    id: Long,
    entityType: SyncEntityType,
    entityId: Long,
    status: SyncStatus,
    retryCount: Int,
    lastError: String? = null
): SyncQueueUiModel {
    val baseTs = 1711875600000L
    return SyncQueueUiModel(
        localId = id,
        entityType = entityType,
        entityId = entityId,
        syncStatus = status,
        retryCount = retryCount,
        lastError = lastError,
        lastErrorCode = if (status == SyncStatus.CONFLICT) "CONFLICT" else null,
        errorCategory = if (status == SyncStatus.CONFLICT) SyncErrorCategory.CONFLICT else SyncErrorCategory.NETWORK,
        conflictTitle = if (status == SyncStatus.CONFLICT) "Konflik Versi Data" else null,
        recommendation = "Periksa status sesi kas di perangkat utama sebelum menandai selesai.",
        createdAt = baseTs,
        updatedAt = baseTs + (id * 120_000L)
    )
}
