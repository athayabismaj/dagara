package id.dagara.app.ui.kasir.keranjang

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CheckoutDiscount
import id.dagara.app.ui.barcode.withoutScannedCodes
import id.dagara.app.data.validation.charCount
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.DiscountSheet
import id.dagara.app.ui.checkout.DiscountTarget
import id.dagara.app.ui.checkout.discountOf
import id.dagara.app.ui.checkout.needsApproval
import id.dagara.app.ui.checkout.productKindCount
import id.dagara.app.ui.checkout.toQuantityText
import id.dagara.app.ui.dashboard.owner.ThousandSeparatorVisualTransformation
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shared.KasirFieldNote
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shared.KasirQuickPicks
import id.dagara.app.ui.kasir.shared.KasirSheet
import id.dagara.app.ui.kasir.shared.KasirSummaryCard
import id.dagara.app.ui.kasir.shared.KasirTextField
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

private val QuickPercents = listOf("5", "10", "15", "20")
private val QuickAmounts = listOf("5000", "10000", "15000", "20000")

/** Panjang catatan yang muat di struk; catatan lama yang lebih panjang tidak dipotong. */
private const val NOTE_LIMIT = 80

private val DiskonInputSaver = listSaver<DiskonInput, Any>(save = { listOf(it.isPercent, it.text) }, restore = { DiskonInput(it[0] as Boolean, it[1] as String) })

/** Diskon dan catatan satu barang, atau Diskon nota. */
@Composable
internal fun DiskonSheet(
    sheet: DiscountSheet,
    state: CheckoutUiState,
    onSave: (discount: CheckoutDiscount?, note: String?) -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    val target = sheet.target
    val item = (target as? DiscountTarget.Item)?.let { wanted -> state.cartItems.firstOrNull { it.cartItemId == wanted.cartItemId } }
    if (target is DiscountTarget.Item && item == null) return
    val isOffline = state.isOfflineMode
    val saved = state.discountOf(target)
    var input by rememberSaveable(sheet.target, sheet.initial, stateSaver = DiskonInputSaver) {
        mutableStateOf(DiskonInput.of(if (isOffline) saved else sheet.initial))
    }
    var note by rememberSaveable(sheet.target) { mutableStateOf(item?.note.orEmpty()) }
    val noteLimit = maxOf(NOTE_LIMIT, item?.note?.charCount() ?: 0)
    val preview = state.previewDiscount(target, input, System.currentTimeMillis())
    val isBusy = state.isApprovalLoading

    KasirSheet(
        title = if (item != null) "Diskon dan catatan" else "Diskon nota",
        testTag = "diskon",
        onDismiss = onDismiss,
        colors = colors,
        footer = {
            PrimarySheetButton(
                label = when {
                    preview.problem != null -> preview.problem
                    isBusy -> "Memeriksa…"
                    preview.needsApproval && !isOffline -> "Minta persetujuan pemilik"
                    else -> "Simpan"
                },
                enabled = preview.problem == null && !isBusy,
                colors = colors,
                onClick = { onSave(input.toDiscount(), note.trim().takeIf(String::isNotEmpty)) },
                testTag = "diskon-simpan",
                modifier = Modifier.weight(1f),
            )
        },
    ) {
        if (item != null) {
            val amount = "${item.quantity.toQuantityText()} ${item.unitName.lowercase()}".trim()
            KasirSummaryCard(item.productName, "$amount · ${preview.base}", preview.result, colors)
        } else {
            KasirSummaryCard("${state.cartItems.productKindCount()} barang", "Subtotal ${preview.base}", preview.result, colors)
        }
        DiscountField(input, enabled = !isOffline && !isBusy, isError = preview.problem != null, onChange = { input = it }, colors = colors)
        input.meaning?.let { KasirFieldNote(it, "diskon-arti", colors) }
        when {
            isOffline -> {
                KasirFieldNote("Diskon butuh internet karena batasnya diperiksa server.", "diskon-offline", colors)
                if (input.toDiscount() != null) {
                    KasirOutlineButton("Hapus diskon", { input = DiskonInput() }, "diskon-hapus", colors)
                }
            }
            else -> {
                val picks = if (input.isPercent) QuickPercents else QuickAmounts
                KasirQuickPicks(
                    labels = picks.map { if (input.isPercent) "$it%" else "${it.dropLast(3)} rb" },
                    testTag = "diskon-cepat",
                    colors = colors,
                    onPick = { index -> if (!isBusy) input = input.copy(text = picks[index]) },
                    selectedIndex = picks.indexOf(input.text).takeIf { it >= 0 },
                )
            }
        }
        if (item != null) {
            KasirTextField(
                value = note,
                onValueChange = { note = it.limitChars(noteLimit) },
                placeholder = "Catatan, contoh: potong 3 meter",
                label = "Catatan ${item.productName}",
                testTag = "diskon-catatan",
                colors = colors,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
        }
        sheet.error?.let { KasirFieldNote(it, "diskon-galat", colors, isError = true) }
        if (!isOffline) KasirFieldNote(preview.limit, "diskon-batas", colors)
    }
}

@Composable
private fun DiscountField(input: DiskonInput, enabled: Boolean, isError: Boolean, onChange: (DiskonInput) -> Unit, colors: DagaraColorTokens) {
    KasirTextField(
        value = input.text,
        onValueChange = { onChange(input.typed(it)) },
        placeholder = if (input.isPercent) "Besar diskon" else "Potongan harga",
        label = if (input.isPercent) "Besar diskon dalam persen" else "Potongan harga dalam rupiah",
        testTag = "diskon-besar",
        colors = colors,
        modifier = Modifier.withoutScannedCodes(input.text) { _, before -> onChange(input.copy(text = before)) },
        enabled = enabled,
        isError = isError,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (input.isPercent) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        visualTransformation = if (input.isPercent || input.hasRupiahComma) VisualTransformation.None else ThousandSeparatorVisualTransformation,
        trailing = {
            Row {
                TypeChoice("%", "Diskon persen", input.isPercent, enabled, "diskon-persen", colors) { onChange(DiskonInput(isPercent = true)) }
                TypeChoice("Rp", "Potongan rupiah", !input.isPercent, enabled, "diskon-rupiah", colors) { onChange(DiskonInput(isPercent = false)) }
            }
        },
    )
}

@Composable
private fun TypeChoice(label: String, description: String, isSelected: Boolean, enabled: Boolean, testTag: String, colors: DagaraColorTokens, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { if (!isSelected) onClick() }
            .semantics { contentDescription = description }
            .testTag(testTag)
            .padding(4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected && enabled) colors.tombolHijau else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = berandaTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected && enabled) colors.teksTombolHijau else colors.teksKedua,
            ),
        )
    }
}
