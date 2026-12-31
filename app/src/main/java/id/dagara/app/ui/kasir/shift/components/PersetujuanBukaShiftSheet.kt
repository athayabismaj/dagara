package id.dagara.app.ui.kasir.shift.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikUiState
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikViewModel
import id.dagara.app.ui.kasir.shared.ApprovalNotice
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirSummaryCard
import id.dagara.app.ui.kasir.shared.OwnerPin
import id.dagara.app.ui.kasir.shift.KasShiftUiState
import id.dagara.app.ui.kasir.shift.amountText
import id.dagara.app.ui.kasir.shift.nextOpenText
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal

internal fun openShiftApproval(outletId: String) = ManagerApprovalContext(
    action = ManagerApprovalAction.OPEN_SHIFT_OUTSIDE_HOURS,
    resourceId = outletId,
    resourceType = ManagerApprovalResourceType.OUTLET,
)

/** PIN pemilik untuk membuka shift selagi toko tutup. */
@Composable
internal fun PersetujuanBukaShiftDialog(
    outletId: String,
    shift: KasShiftUiState,
    repository: ManagerApprovalRepository,
    onApproved: (approvalId: String) -> Unit,
    onDismiss: () -> Unit,
    viewModel: PersetujuanPemilikViewModel = viewModel(
        key = "buka-shift-$outletId",
        factory = PersetujuanPemilikViewModel.factory(openShiftApproval(outletId), repository),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnApproved by rememberUpdatedState(onApproved)
    LaunchedEffect(state.grant) { state.grant?.let { currentOnApproved(it.approvalId) } }
    // Persetujuannya sekali pakai; membuka lembar ini lagi berarti meminta yang baru.
    DisposableEffect(viewModel) { onDispose(viewModel::reset) }
    PersetujuanBukaShiftSheet(
        shift = shift,
        state = state,
        onSelectOwner = viewModel::selectOwner,
        onPinChanged = viewModel::onPinChanged,
        onSubmit = { viewModel.submit() },
        onRetry = viewModel::loadOwners,
        onDismiss = { if (!state.isSubmitting) onDismiss() },
    )
}

@Composable
internal fun PersetujuanBukaShiftSheet(
    shift: KasShiftUiState,
    state: PersetujuanPemilikUiState,
    onSelectOwner: (String) -> Unit,
    onPinChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val hasNoOwner = state.owners?.isEmpty() == true
    KasirSheet(
        title = "Persetujuan pemilik",
        testTag = "persetujuan-buka-shift",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            KasirOutlineButton("Batal", onDismiss, "persetujuan-batal", colors, if (hasNoOwner) Modifier.weight(1f) else Modifier, enabled = !state.isSubmitting)
            when {
                hasNoOwner -> Unit
                state.isUnreachable -> PrimarySheetButton("Coba lagi", enabled = true, colors, onRetry, "persetujuan-coba", modifier = Modifier.weight(1f))
                else -> PrimarySheetButton(
                    label = if (state.isSubmitting) "Memeriksa…" else "Setujui dan buka shift",
                    enabled = state.canSubmit,
                    colors = colors,
                    onClick = onSubmit,
                    testTag = "persetujuan-setujui",
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        KasirSummaryCard(
            "Buka shift di luar jam buka",
            nextOpenText(shift.shopClosed?.nextOpenAt, shift.zone),
            amountText(shift.openingCash.toBigDecimalOrNull() ?: BigDecimal.ZERO, isHidden = false),
            colors,
        )
        when {
            state.isUnreachable -> ApprovalNotice("Butuh internet", "PIN pemilik hanya bisa diperiksa saat ada internet. Shift belum dibuka.", colors)
            hasNoOwner -> ApprovalNotice("Belum ada pemilik aktif", "Tidak ada yang bisa menyetujui shift ini.", colors)
            else -> {
                KasirFieldNote("Toko sedang tutup, jadi shift ini perlu disetujui pemilik.", "persetujuan-sebab", colors)
                OwnerPin(state, onSelectOwner, onPinChanged, colors, onSubmit)
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 700)
@Composable
private fun PersetujuanBukaShiftPreview() {
    DagaraTheme {
        PersetujuanBukaShiftSheet(
            shift = KasShiftUiState(openingCash = "300000"),
            state = PersetujuanPemilikUiState(owners = listOf(ApproverOption("1", "Hendra Wijaya")), ownerId = "1"),
            onSelectOwner = {}, onPinChanged = {}, onSubmit = {}, onRetry = {}, onDismiss = {},
        )
    }
}
