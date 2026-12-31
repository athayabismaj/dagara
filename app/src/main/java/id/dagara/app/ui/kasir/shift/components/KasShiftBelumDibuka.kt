package id.dagara.app.ui.kasir.shift.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.cash.LastShift
import id.dagara.app.data.model.differenceText
import id.dagara.app.data.printer.ShiftSlipFormatter
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.ThousandSeparatorVisualTransformation
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirQuickPicks
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.kasir.shift.KasShiftAction
import id.dagara.app.ui.kasir.shift.KasShiftUiState
import id.dagara.app.ui.kasir.shift.amountText
import id.dagara.app.ui.kasir.shift.dayTimeText
import id.dagara.app.ui.kasir.shift.text
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.Instant

private val OPENING_PICKS = listOf(100_000, 200_000, 300_000, 500_000)

@Composable
internal fun ShiftOpening(state: KasShiftUiState, last: LastShift?, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ShiftWarnings(state, colors, onAction)
        state.shopClosed?.takeIf { state.canOpenShift }?.let { TokoTutupCard(it, state.zone, state.isBusy, colors, onAction) }
        if (state.canOpenShift && state.isOffline && state.isOutsideHours && state.shopClosed == null) {
            ShiftNotice(
                OwnerIcons.ActivityClock, "Di luar jam buka toko.", "Shift tetap bisa dibuka, dan ini dicatat untuk pemilik.", "kas-shift-di-luar-jam", colors,
            )
        }
        last?.closedByOther?.let {
            ShiftNotice(KeuanganIcons.Alert, "Shift kamu sudah ditutup", "${it.text(state.now, state.zone)} Buka shift baru untuk berjualan lagi.", "kas-shift-ditutup-orang-lain", colors)
        }
        ShiftCard(colors) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text("Uang awal di laci", style = titleStyle(colors))
                    Text(
                        if (state.canOpenShift) "Hitung uang tunai di laci sebelum membuka shift." else "Hanya kasir yang bisa membuka shift.",
                        style = smallStyle(colors),
                    )
                }
                RupiahField(
                    value = state.openingCash, onValueChange = { onAction(KasShiftAction.OpeningCash(it)) }, placeholder = "Uang awal", label = "Uang awal di laci",
                    testTag = "kas-shift-uang-awal", colors = colors, enabled = state.canOpenShift && !state.isBusy, isError = state.error != null && state.sheet == null,
                )
                KasirQuickPicks(
                    labels = OPENING_PICKS.map { "${it / 1_000} rb" },
                    testTag = "kas-shift-uang-awal-cepat",
                    colors = colors,
                    onPick = { onAction(KasShiftAction.OpeningCash(OPENING_PICKS[it].toString())) },
                    selectedIndex = OPENING_PICKS.indexOfFirst { it.toString() == state.openingCash }.takeIf { it >= 0 },
                )
                if (state.sheet == null) state.error?.let { KasirFieldNote(it, "kas-shift-galat", colors, isError = true) }
            }
        }
        if (last != null) LastShiftCard(last, state, colors)
    }
}

@Composable
private fun LastShiftCard(last: LastShift, state: KasShiftUiState, colors: DagaraColorTokens) {
    Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Shift terakhir", colors)
        ShiftCard(colors, Modifier.testTag("kas-shift-terakhir")) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val counted = last.countedCash?.toBigDecimal()
                Column(modifier = Modifier.weight(1f)) {
                    Text(counted?.let { amountText(it, state.areAmountsHidden) } ?: ShiftSlipFormatter.NOT_COUNTED, style = titleStyle(colors))
                    Text("Ditutup ${Instant.ofEpochMilli(last.closedAt).dayTimeText(state.now, state.zone)}", style = smallStyle(colors))
                }
                if (counted != null) {
                    val difference = last.difference?.toBigDecimal()
                    val text = when {
                        difference == null -> ShiftSlipFormatter.UNCERTAIN
                        state.areAmountsHidden && difference.signum() != 0 -> if (difference.signum() < 0) "Kurang" else "Lebih"
                        else -> differenceText(difference)
                    }
                    Text(text, style = titleStyle(colors).copy(fontSize = 14.sp, lineHeight = 20.sp, color = colors.ofDifference(difference?.signum(), matched = colors.hijau)))
                }
            }
        }
    }
}

/** Kurang merah, Lebih kuning. */
internal fun DagaraColorTokens.ofDifference(sign: Int?, matched: androidx.compose.ui.graphics.Color = teks) = when {
    sign == null -> teksKedua
    sign < 0 -> merah
    sign > 0 -> teksPeringatan
    else -> matched
}

/** Kolom rupiah dengan "Rp" di depannya. */
@Composable
internal fun RupiahField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    label: String,
    testTag: String,
    colors: DagaraColorTokens,
    enabled: Boolean = true,
    isError: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    trailing: (@Composable () -> Unit)? = null,
) {
    KasirTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        label = label,
        testTag = testTag,
        colors = colors,
        enabled = enabled,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        visualTransformation = ThousandSeparatorVisualTransformation,
        leading = { Text("Rp", style = titleStyle(colors).copy(fontWeight = FontWeight.Medium, color = colors.teksKedua)) },
        trailing = trailing,
    )
}

/** Kerangka selama belum diketahui ada shift atau tidak. */
@Composable
internal fun ShiftLoading(colors: DagaraColorTokens) {
    Column(modifier = Modifier.testTag("kas-shift-memuat"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(modifier = Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Kas di laci", style = titleStyle(colors))
                Text("Memuat…", style = smallStyle(colors))
            }
            Skeleton(54, 26, colors)
        }
        ShiftCard(colors) {
            repeat(4) { index ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                Row(modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Skeleton(180, 13, colors)
                        Skeleton(120, 11, colors)
                    }
                    Skeleton(68, 13, colors)
                }
            }
        }
    }
}

@Composable
private fun Skeleton(width: Int, height: Int, colors: DagaraColorTokens) =
    Box(Modifier.width(width.dp).height(height.dp).background(colors.kerangkaMemuat, RoundedCornerShape(6.dp)))
