package id.dagara.app.ui.syncreviews.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.DetailKeyValueList
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.syncreviews.SyncReviewDetailState
import id.dagara.app.ui.syncreviews.SyncReviewIssueKind
import id.dagara.app.ui.syncreviews.SyncReviewKind
import id.dagara.app.ui.syncreviews.SyncReviewStep
import id.dagara.app.ui.syncreviews.SyncReviewStockCheck
import id.dagara.app.ui.syncreviews.acceptConsequences
import id.dagara.app.ui.syncreviews.canSendDismiss
import id.dagara.app.ui.syncreviews.cashierLabel
import id.dagara.app.ui.syncreviews.dismissConsequences
import id.dagara.app.ui.syncreviews.isPending
import id.dagara.app.ui.syncreviews.recordedDateNote
import id.dagara.app.ui.syncreviews.recordedDateText
import id.dagara.app.ui.theme.DagaraColorTokens

internal data class SyncReviewSheetActions(
    val onClose: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onStep: (SyncReviewStep) -> Unit = {},
    val onNoteChange: (String) -> Unit = {},
    val onReasonChange: (String) -> Unit = {},
    val onPickCustomer: () -> Unit = {},
    val onAccept: () -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onCheckDecision: () -> Unit = {},
    val onRecheckStock: () -> Unit = {},
    val onAdjustStock: (productId: String, outletId: String?) -> Unit = { _, _ -> },
)

@Composable
internal fun SyncReviewDetailSheet(
    state: SyncReviewDetailState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: SyncReviewSheetActions,
) {
    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = actions.onClose,
        testTag = "sync-review-sheet",
    ) { SyncReviewSheetBody(state, isTablet, colors, actions) }
}

@Composable
internal fun ColumnScope.SyncReviewSheetBody(
    state: SyncReviewDetailState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    actions: SyncReviewSheetActions,
) {
    val kind = SyncReviewKind.of(state.review.kind)
    val scroll = rememberScrollState()
    LaunchedEffect(state.step, state.issue) { scroll.scrollTo(0) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = when (state.step) {
                SyncReviewStep.DETAIL -> kind.label
                SyncReviewStep.ACCEPT -> "Terima ${kind.phrase}?"
                SyncReviewStep.DISMISS -> "Jangan catat ${kind.phrase}?"
            },
            style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.weight(1f).semantics { heading() }.testTag("sync-review-sheet-title"),
        )
        SheetIconButton(KeuanganIcons.Close, "Tutup", colors.teks, colors, actions.onClose, "sync-review-close")
    }
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(scroll)
            .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
    ) {
        when (state.step) {
            SyncReviewStep.DETAIL ->
                SyncReviewDetailContent(state, isTablet, colors, actions.onAdjustStock, actions.onRecheckStock)
            SyncReviewStep.ACCEPT -> AcceptStep(state, isTablet, colors, actions)
            SyncReviewStep.DISMISS -> DismissStep(state, isTablet, colors, actions)
        }
    }
    HorizontalDivider(thickness = 1.dp, color = colors.garis)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { SheetButtons(state, colors, actions) }
}

@Composable
private fun SheetButtons(state: SyncReviewDetailState, colors: DagaraColorTokens, actions: SyncReviewSheetActions) {
    val closeButton = @Composable {
        ReviewOutlinedButton("Tutup", colors.teks, enabled = !state.isSending, colors, "sync-review-done", actions.onClose)
    }
    when {
        state.isUncertain -> {
            PrimarySheetButton(
                label = if (state.isChecking) "Memeriksa…" else "Periksa lagi",
                enabled = !state.isChecking,
                colors = colors,
                onClick = actions.onCheckDecision,
                testTag = "sync-review-check",
            )
            closeButton()
        }
        state.loadError != null || state.issue?.kind == SyncReviewIssueKind.ALREADY_DECIDED && state.review.isPending -> {
            state.loadError?.let { Text(it, style = keuanganTextStyle(13.sp, 18.sp, color = colors.merah)) }
            PrimarySheetButton("Muat ulang", !state.isLoading, colors, actions.onReload, "sync-review-reload")
        }
        !state.review.isPending -> closeButton()
        state.isLoading -> PrimarySheetButton("Memuat isi terbaru…", false, colors, {}, "sync-review-loading")
        state.step == SyncReviewStep.DETAIL -> {
            if (state.canAccept) {
                PrimarySheetButton("Terima", state.canEdit, colors, { actions.onStep(SyncReviewStep.ACCEPT) }, "sync-review-accept")
            }
            ReviewOutlinedButton("Jangan catat", colors.merah, state.canEdit, colors, "sync-review-dismiss") {
                actions.onStep(SyncReviewStep.DISMISS)
            }
        }
        else -> StepButtons(state, colors, actions)
    }
}

@Composable
private fun StepButtons(state: SyncReviewDetailState, colors: DagaraColorTokens, actions: SyncReviewSheetActions) {
    if (state.step == SyncReviewStep.ACCEPT) {
        val label = when {
            state.isSending -> "Mencatat…"
            state.stockCheck == SyncReviewStockCheck.Loading -> "Memeriksa stok…"
            else -> "Terima"
        }
        PrimarySheetButton(label, state.canConfirmAccept, colors, actions.onAccept, "sync-review-accept-confirm")
    } else {
        ReviewOutlinedButton(
            label = if (state.isSending) "Menyimpan…" else "Jangan catat",
            color = colors.merah,
            enabled = state.canConfirmDismiss,
            colors = colors,
            testTag = "sync-review-dismiss-confirm",
            onClick = actions.onDismiss,
        )
    }
    ReviewOutlinedButton("Kembali", colors.teks, state.canEdit, colors, "sync-review-back") { actions.onStep(SyncReviewStep.DETAIL) }
}

@Composable
private fun AcceptStep(state: SyncReviewDetailState, isTablet: Boolean, colors: DagaraColorTokens, actions: SyncReviewSheetActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.issue?.let { SyncReviewIssueNotice(it, state, colors, actions.onAdjustStock) }
        DecisionFacts(state, isTablet, colors)
        ConsequenceList(acceptConsequences(state.review), colors, "sync-review-accept-consequences")
        SyncReviewStockNotices(state, colors, actions.onAdjustStock, actions.onRecheckStock)
        if (state.needsCustomer) CustomerField(state, colors, actions.onPickCustomer)
        ReviewNoteField(
            label = "Catatan (wajib)",
            value = state.note,
            placeholder = "Misalnya sudah dicek ke kasir",
            enabled = state.canEdit,
            isError = state.issue?.kind == SyncReviewIssueKind.INVALID_NOTE,
            colors = colors,
            testTag = "sync-review-note",
            onValueChange = actions.onNoteChange,
        )
    }
}

@Composable
private fun DismissStep(state: SyncReviewDetailState, isTablet: Boolean, colors: DagaraColorTokens, actions: SyncReviewSheetActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.issue?.let { SyncReviewIssueNotice(it, state, colors, actions.onAdjustStock) }
        DecisionFacts(state, isTablet, colors)
        ConsequenceList(dismissConsequences(state.review), colors, "sync-review-dismiss-consequences")
        Text(
            "Keputusan ini tidak bisa dibatalkan.",
            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.merah),
        )
        ReviewNoteField(
            label = "Alasan (wajib)",
            value = state.reason,
            placeholder = "Misalnya sudah dicatat manual",
            enabled = state.canEdit,
            isError = state.issue?.kind == SyncReviewIssueKind.INVALID_NOTE,
            colors = colors,
            testTag = "sync-review-reason-input",
            onValueChange = actions.onReasonChange,
        )
        if (state.reason.isNotBlank() && !canSendDismiss(state.reason)) {
            Text("Minimal 5 karakter.", style = keuanganTextStyle(12.sp, 16.sp, color = colors.teksKedua))
        }
    }
}

@Composable
private fun DecisionFacts(state: SyncReviewDetailState, isTablet: Boolean, colors: DagaraColorTokens) {
    val summary = state.review.summary
    Column {
        DetailKeyValueList(
            rows = listOf(
                "Nominal" to (summary.amount?.let(::formatRupiahFull) ?: "Tidak terbaca"),
                (if (SyncReviewKind.of(state.review.kind) == SyncReviewKind.CHECKOUT) "Tanggal jual" else "Tanggal") to
                    recordedDateText(summary.recordedTime),
                "Kasir" to state.review.cashierLabel(),
            ),
            isTablet = false,
            colors = colors,
            emphasizedIndices = setOf(0, 1),
        )
        recordedDateNote(summary.recordedTime)?.let {
            Text(
                it,
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksPeringatan),
                modifier = Modifier.testTag("sync-review-confirm-date-note"),
            )
        }
    }
}

@Composable
private fun ConsequenceList(lines: List<String>, colors: DagaraColorTokens, testTag: String) {
    Column(modifier = Modifier.testTag(testTag), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Yang akan terjadi", style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua))
        lines.forEach { Text("• $it".replace("Rp ", "Rp\u00A0"), style = keuanganTextStyle(14.sp, 20.sp, color = colors.teks)) }
    }
}

@Composable
private fun CustomerField(state: SyncReviewDetailState, colors: DagaraColorTokens, onPick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Pelanggan (wajib)", style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = state.canEdit, role = Role.Button, onClick = onPick)
                .testTag("sync-review-customer"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                state.customer?.name ?: "Belum dipilih",
                style = keuanganTextStyle(15.sp, 22.sp, FontWeight.Medium, if (state.customer == null) colors.teksKedua else colors.teks),
                modifier = Modifier.weight(1f),
            )
            Text(
                if (state.customer == null) "Pilih pelanggan" else "Ganti",
                style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.tautan),
            )
        }
    }
}
