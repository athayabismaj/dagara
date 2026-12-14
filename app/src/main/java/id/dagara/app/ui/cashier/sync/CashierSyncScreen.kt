package id.dagara.app.ui.cashier.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import id.dagara.app.ui.components.AppAlertDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.CashierSyncItemKind
import id.dagara.app.data.repository.CashierSyncItemStatus
import id.dagara.app.data.repository.CashierSyncItemUi
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.ui.cashier.sync.components.CashierClockWarningBanner
import id.dagara.app.ui.cashier.sync.components.CashierSyncEmptyCard
import id.dagara.app.ui.cashier.sync.components.CashierSyncItemRow
import id.dagara.app.ui.cashier.sync.components.CashierSyncStatusCard
import id.dagara.app.ui.cashier.sync.components.CashierSyncSummarySection
import id.dagara.app.ui.components.OfflineSessionAgeBanner
import id.dagara.app.ui.components.SkeletonCard
import id.dagara.app.ui.components.SkeletonList
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme

@Composable
fun CashierSyncScreen(
    uiState: CashierSyncUiState,
    onSyncNowClick: () -> Unit,
    onRefreshServerStatus: () -> Unit,
    onDismissFeedback: () -> Unit,
    modifier: Modifier = Modifier,
    onShareData: (CashierSyncItemUi) -> Unit = {},
    onDeleteItem: (CashierSyncItemUi) -> Unit = {},
) {
    var pendingDelete by remember { mutableStateOf<CashierSyncItemUi?>(null) }
    pendingDelete?.let { target ->
        AppAlertDialog(
            title = "Hapus data dari antrean?",
            message = "\"${target.title}\" tidak akan dikirim ke server dan tidak bisa dikembalikan. " +
                "Simpan/bagikan datanya terlebih dahulu bila masih diperlukan.",
            confirmText = "Hapus",
            isDestructive = true,
            onConfirm = {
                pendingDelete = null
                onDeleteItem(target)
            },
            onDismiss = { pendingDelete = null },
        )
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(OwnerPageBg),
    ) {
        val compact = maxWidth < 700.dp

        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .fillMaxHeight(),
            contentPadding = PaddingValues(
                horizontal = if (compact) 16.dp else 24.dp,
                vertical = if (compact) 16.dp else 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.isInitialLoading) {
                item { SkeletonCard() }
                item { SkeletonList(modifier = Modifier.fillMaxWidth(), itemCount = 3) }
            } else {
                uiState.offlineSessionAgeAlert?.let { alert ->
                    item {
                        OfflineSessionAgeBanner(
                            alert = alert,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                uiState.clockWarning?.let { warning ->
                    item {
                        CashierClockWarningBanner(
                            warning = warning,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                item {
                    CashierSyncStatusCard(
                        uiState = uiState,
                        onSyncNowClick = onSyncNowClick,
                        onRefreshServerStatus = onRefreshServerStatus,
                        onDismissFeedback = onDismissFeedback,
                    )
                }

                item {
                    CashierSyncSummarySection(
                        pendingCount = uiState.pendingCount,
                        sendingCount = uiState.sendingCount,
                        failedCount = uiState.failedCount,
                        needsCheckCount = uiState.needsCheckCount,
                        compact = compact,
                    )
                }

                item {
                    Text(
                        text = "Antrean sinkronisasi (${uiState.items.size})",
                        style = ownerTextStyle(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ink,
                            tabularNumbers = true,
                        ),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (uiState.items.isEmpty()) {
                    item {
                        CashierSyncEmptyCard()
                    }
                } else {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceWhite,
                            border = androidx.compose.foundation.BorderStroke(1.dp, OwnerBorder),
                        ) {
                            androidx.compose.foundation.layout.Column(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                uiState.items.forEachIndexed { index, item ->
                                    CashierSyncItemRow(
                                        item = item,
                                        onShareData = onShareData,
                                        onDeleteRequest = { pendingDelete = it },
                                    )
                                    if (index < uiState.items.lastIndex) {
                                        HorizontalDivider(
                                            color = OwnerLine,
                                            thickness = 1.dp,
                                            modifier = Modifier.padding(start = 64.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CashierSyncScreenPreview() {
    TbterminalappTheme {
        CashierSyncScreen(
            uiState = CashierSyncUiState(
                isInitialLoading = false,
                isServerOnline = true,
                isInternetOnline = true,
                backendStatus = BackendStatus.CONNECTED,
                lastSuccessfulSyncAtMillis = 1_795_000_000_000L,
                pendingCount = 1,
                sendingCount = 0,
                failedCount = 1,
                needsCheckCount = 1,
                items = listOf(
                    CashierSyncItemUi(
                        id = "queue-1",
                        kind = CashierSyncItemKind.TRANSACTION,
                        title = "Transaksi Offline",
                        summary = "TRX-20261128-A1B2 · Rp 125.000 (Lunas)",
                        createdAtMillis = 1_795_000_000_000L,
                        status = CashierSyncItemStatus.FAILED,
                        failureReason = "Harga produk di server berubah. Minta owner meninjau transaksi ini.",
                    ),
                ),
            ),
            onSyncNowClick = {},
            onRefreshServerStatus = {},
            onDismissFeedback = {},
        )
    }
}
