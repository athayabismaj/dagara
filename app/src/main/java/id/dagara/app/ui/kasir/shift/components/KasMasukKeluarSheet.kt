package id.dagara.app.ui.kasir.shift.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.label
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirQuickPicks
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirSummaryCard
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.kasir.shift.EntryForm
import id.dagara.app.ui.kasir.shift.KasShiftAction
import id.dagara.app.ui.kasir.shift.KasShiftUiState
import id.dagara.app.ui.kasir.shift.RunningShift
import id.dagara.app.ui.kasir.shift.amountText
import id.dagara.app.ui.kasir.shift.asRupiah
import id.dagara.app.ui.kasir.shift.categoriesOf
import id.dagara.app.ui.kasir.shift.problem
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

private val ENTRY_PICKS = listOf(10_000L, 20_000L, 50_000L, 100_000L)

/** Mencatat uang yang masuk ke laci atau keluar dari laci di luar penjualan. */
@Composable
internal fun KasMasukKeluarSheet(
    form: EntryForm, state: KasShiftUiState, shift: RunningShift, onAction: (KasShiftAction) -> Unit, colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val isHidden = state.areAmountsHidden
    val isOut = form.type == CashMovementType.CASH_OUT
    val problem = form.problem(shift.drawerLimit, isHidden)
    KasirSheet(
        title = "Kas masuk / keluar",
        testTag = "kas-catat",
        onDismiss = { onAction(KasShiftAction.DismissSheet) },
        colors = colors,
        footer = {
            PrimarySheetButton(
                label = when {
                    state.isBusy -> "Menyimpan…"
                    problem.isNullOrEmpty() -> "Simpan ${form.type.label.lowercase()}" + if (form.value > 0) " · ${form.value.asRupiah()}" else ""
                    else -> problem
                },
                enabled = problem == null && !state.isBusy,
                colors = colors,
                onClick = { onAction(KasShiftAction.SaveEntry) },
                testTag = "kas-catat-simpan",
                modifier = Modifier.weight(1f),
            )
        },
    ) {
        val inDrawer = shift.session.expectedCash
        val after = inDrawer?.let { if (isOut) it - form.value.toBigDecimal() else it + form.value.toBigDecimal() }?.takeIf { it.signum() >= 0 }
        KasirSummaryCard(
            title = "Kas di laci",
            subtitle = when {
                inDrawer == null || after == null || isHidden || form.value <= 0 -> "Saat ini"
                else -> "${amountText(inDrawer, false)} ${if (isOut) "−" else "+"} ${form.value.asRupiah()}"
            },
            amount = after?.let { amountText(it, isHidden) } ?: shift.session.expectedText(isHidden),
            colors = colors,
        )
        RupiahField(
            value = form.amount, onValueChange = { onAction(KasShiftAction.EditEntry(form.copy(amount = it))) }, placeholder = "Jumlah", label = "Jumlah",
            testTag = "kas-catat-jumlah", colors = colors, enabled = !state.isBusy, isError = !problem.isNullOrEmpty(), imeAction = ImeAction.Next,
            trailing = {
                Row {
                    DirectionChoice("Keluar", CashMovementType.CASH_OUT, form, !state.isBusy, colors, onAction)
                    DirectionChoice("Masuk", CashMovementType.CASH_IN, form, !state.isBusy, colors, onAction)
                }
            },
        )
        KasirQuickPicks(ENTRY_PICKS.map { "+${it / 1_000} rb" }, "kas-catat-cepat", colors, onPick = { index ->
            onAction(KasShiftAction.EditEntry(form.copy(amount = (form.value + ENTRY_PICKS[index]).toString())))
        })
        Text("Kategori", style = smallStyle(colors))
        val categories = categoriesOf(form.type)
        KasirQuickPicks(
            categories, "kas-catat-kategori", colors,
            onPick = { onAction(KasShiftAction.EditEntry(form.copy(category = categories[it]))) },
            selectedIndex = categories.indexOf(form.category).takeIf { it >= 0 },
        )
        KasirTextField(
            value = form.note,
            onValueChange = { onAction(KasShiftAction.EditEntry(form.copy(note = it))) },
            placeholder = "Catatan, contoh: galon 2 buah",
            label = "Catatan",
            testTag = "kas-catat-catatan",
            colors = colors,
            enabled = !state.isBusy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        state.error?.let { KasirFieldNote(it, "kas-catat-galat", colors, isError = true) }
    }
}

@Composable
private fun DirectionChoice(label: String, type: CashMovementType, form: EntryForm, enabled: Boolean, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    val isSelected = form.type == type
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onAction(KasShiftAction.EditEntry(form.withType(type))) }
            .semantics { contentDescription = type.label }
            .testTag("kas-catat-${label.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isSelected) colors.tombolHijau else Color.Transparent)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = titleStyle(colors).copy(fontSize = 14.sp, lineHeight = 20.sp, color = if (isSelected) colors.teksTombolHijau else colors.teksKedua))
        }
    }
}
