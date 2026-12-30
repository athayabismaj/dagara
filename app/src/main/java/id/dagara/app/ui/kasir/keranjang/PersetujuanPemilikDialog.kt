package id.dagara.app.ui.kasir.keranjang

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.DiscountApprovalRequest
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.kasir.shared.ApprovalNotice
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirSummaryCard
import id.dagara.app.ui.kasir.shared.OwnerPin
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import java.math.BigDecimal

/** Meminta PIN pemilik untuk diskon di atas batas kasir. Menyetujui tidak mengirim transaksi. */
@Composable
internal fun PersetujuanPemilikDialog(
    request: DiscountApprovalRequest,
    repository: ManagerApprovalRepository,
    onApproved: (ManagerApprovalGrant) -> Unit,
    onChangeDiscount: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: PersetujuanPemilikViewModel = viewModel(
        key = "persetujuan-${request.attemptId}",
        factory = PersetujuanPemilikViewModel.factory(ManagerApprovalContext(ManagerApprovalAction.DISCOUNT_OVERRIDE, request.attemptId), repository),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var isRejected by rememberSaveable(request.attemptId) { mutableStateOf(false) }
    val currentOnApproved by rememberUpdatedState(onApproved)
    LaunchedEffect(state.grant) { state.grant?.let { currentOnApproved(it) } }
    DisposableEffect(viewModel) { onDispose(viewModel::clearPin) }
    PersetujuanPemilikSheet(
        request = request,
        state = state,
        isRejected = isRejected,
        onSelectOwner = viewModel::selectOwner,
        onPinChanged = viewModel::onPinChanged,
        onSubmit = { viewModel.submit() },
        onRetry = viewModel::loadOwners,
        onReject = {
            viewModel.clearPin()
            isRejected = true
        },
        onChangeDiscount = onChangeDiscount,
        onDismiss = { if (!state.isSubmitting) onDismiss() },
    )
}

@Composable
internal fun PersetujuanPemilikSheet(
    request: DiscountApprovalRequest,
    state: PersetujuanPemilikUiState,
    isRejected: Boolean,
    onSelectOwner: (String) -> Unit,
    onPinChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onRetry: () -> Unit,
    onReject: () -> Unit,
    onChangeDiscount: () -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val hasNoOwner = state.owners?.isEmpty() == true
    KasirSheet(
        title = "Persetujuan pemilik",
        testTag = "persetujuan",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            when {
                isRejected || hasNoOwner ->
                    PrimarySheetButton("Ubah diskon", enabled = true, colors, onChangeDiscount, "persetujuan-ubah", modifier = Modifier.weight(1f))
                state.isUnreachable -> {
                    KasirOutlineButton("Ubah diskon", onChangeDiscount, "persetujuan-ubah", colors, Modifier.weight(1f))
                    PrimarySheetButton("Coba lagi", enabled = true, colors, onRetry, "persetujuan-coba", modifier = Modifier.weight(1f))
                }
                else -> {
                    KasirOutlineButton("Tolak", onReject, "persetujuan-tolak", colors, enabled = !state.isSubmitting, contentColor = colors.tautan)
                    PrimarySheetButton(
                        label = if (state.isSubmitting) "Memeriksa…" else "Setujui",
                        enabled = state.canSubmit,
                        colors = colors,
                        onClick = onSubmit,
                        testTag = "persetujuan-setujui",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
    ) {
        KasirSummaryCard(request.title, request.subject, "−${request.amount.toRupiahText()}", colors)
        when {
            isRejected -> ApprovalNotice("Pemilik menolak diskon ini", "Diskonnya tidak dipasang.", colors)
            state.isUnreachable -> ApprovalNotice("Butuh internet", "PIN pemilik hanya bisa diperiksa saat ada internet. Diskonnya belum dipasang.", colors)
            hasNoOwner -> ApprovalNotice("Belum ada pemilik aktif", "Tidak ada yang bisa menyetujui diskon ini.", colors)
            else -> {
                KasirFieldNote(
                    if (request.limitPct.signum() > 0) {
                        "Diskon di atas ${request.limitPct.toQuantityText()}% dari seluruh nota perlu disetujui pemilik."
                    } else {
                        "Setiap diskon perlu disetujui pemilik."
                    },
                    "persetujuan-batas",
                    colors,
                )
                OwnerPin(state, onSelectOwner, onPinChanged, colors, onSubmit)
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 700)
@Composable
private fun PersetujuanPemilikPreview() {
    PersetujuanPemilikSheet(
        request = DiscountApprovalRequest(
            attemptId = "a", attemptExpiresAt = "", fingerprint = "", change = null, opensPayment = false,
            title = "Diskon 15%", subject = "Baja Ringan Kanal C75", amount = 15_750, limitPct = BigDecimal.TEN,
        ),
        state = PersetujuanPemilikUiState(owners = listOf(ApproverOption("1", "Hendra Wijaya")), ownerId = "1"),
        isRejected = false,
        onSelectOwner = {}, onPinChanged = {}, onSubmit = {}, onRetry = {}, onReject = {}, onChangeDiscount = {}, onDismiss = {},
    )
}
