package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.checkout.DiscountApprovalRequest
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirSummaryCard
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.keuangan.components.KeuanganIcons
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
        factory = PersetujuanPemilikViewModel.factory(request.attemptId, repository),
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
        onSubmit = viewModel::submit,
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
            state.isUnreachable -> ApprovalNotice("Butuh internet", "PIN pemilik diperiksa oleh server. Diskonnya belum dipasang.", colors)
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
                OwnerPin(state, onSelectOwner, onPinChanged, onSubmit, colors)
            }
        }
    }
}

@Composable
private fun OwnerPin(
    state: PersetujuanPemilikUiState,
    onSelectOwner: (String) -> Unit,
    onPinChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    colors: DagaraColorTokens,
) {
    val owners = state.owners
    if (owners == null) {
        Box(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("persetujuan-memuat"), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.hijau, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
        return
    }
    if (owners.size > 1) OwnerChoices(owners, state.ownerId, onSelectOwner, colors)
    val owner = owners.firstOrNull { it.membershipId == state.ownerId } ?: return
    val label = "PIN ${owner.name} (pemilik)"
    val focus = remember { FocusRequester() }
    LaunchedEffect(owner.membershipId) { runCatching { focus.requestFocus() } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua))
        KasirTextField(
            value = state.pin,
            onValueChange = onPinChanged,
            placeholder = "4 sampai 6 angka",
            label = label,
            testTag = "persetujuan-pin",
            colors = colors,
            enabled = !state.isSubmitting && state.lockedSeconds == 0L,
            isError = state.error != null || state.lockedSeconds > 0,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            modifier = Modifier.focusRequester(focus),
        )
        if (state.lockedSeconds > 0) {
            KasirFieldNote("Terlalu banyak percobaan. Coba lagi dalam ${countdownText(state.lockedSeconds)}.", "persetujuan-salah", colors, isError = true)
        } else {
            state.error?.let { KasirFieldNote(it, "persetujuan-salah", colors, isError = true) }
        }
    }
}

/** Hanya nama; email dan nomor HP pemilik tidak pernah ditampilkan ke kasir. */
@Composable
private fun OwnerChoices(owners: List<ApproverOption>, selectedId: String?, onSelect: (String) -> Unit, colors: DagaraColorTokens) {
    Text("Pilih pemilik", style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua))
    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        owners.forEach { owner ->
            val isSelected = owner.membershipId == selectedId
            val shape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) colors.fokus else colors.garis, shape)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(owner.membershipId) }
                    .padding(horizontal = 14.dp)
                    .testTag("persetujuan-pemilik-${owner.membershipId}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    owner.name,
                    modifier = Modifier.weight(1f),
                    style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                )
                if (isSelected) Icon(KeuanganIcons.Check, contentDescription = null, tint = colors.tautan, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun ApprovalNotice(title: String, message: String, colors: DagaraColorTokens) {
    Column(modifier = Modifier.fillMaxWidth().testTag("persetujuan-kabar")) {
        Text(title, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
        Text(message, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua))
    }
}

/** 299 detik menjadi "4:59". */
internal fun countdownText(seconds: Long): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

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
