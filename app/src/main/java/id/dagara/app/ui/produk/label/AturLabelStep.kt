package id.dagara.app.ui.produk.label

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukTextLink
import id.dagara.app.ui.produk.shared.cardSegment
import id.dagara.app.ui.produk.shared.formatProdukCount
import id.dagara.app.ui.theme.DagaraColorTokens

/** Langkah 2: isi label, pratinjau, dan jumlahnya. */
internal fun LazyListScope.arrangeItems(
    state: LabelMassalState,
    printing: LabelPrintState,
    actions: LabelMassalActions,
    colors: DagaraColorTokens,
) {
    val enabled = !printing.isPreparing
    item(key = "isi") {
        Column(modifier = Modifier.widthIn(max = 420.dp)) {
            LabelCaption("Isi label", colors)
            LabelContentChoice(state.withPrice, enabled, colors, actions.onWithPrice)
        }
    }
    item(key = "pratinjau") {
        val preview = state.previewItem()
        if (preview != null) {
            Column(modifier = Modifier.padding(top = 28.dp)) {
                LabelCaption("Pratinjau", colors)
                LabelPreview(preview, state.store!!.name, printing.paper, colors)
            }
        }
    }
    item(key = "jumlah") {
        Column(modifier = Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CountRow("Label per produk", colors) {
                CountStepper(
                    value = state.copies,
                    max = LabelMassalState.MAX_COPIES,
                    description = "label per produk",
                    colors = colors,
                    testTag = "label-massal-salinan",
                    onChange = actions.onCopies,
                    enabled = enabled,
                )
            }
            if (printing.job == null) PrintStyleNote(printing.asImage, enabled, colors, actions.printing.onAsImageChange)
        }
    }
    item(key = "terpilih") {
        Column(modifier = Modifier.padding(top = 28.dp, start = 2.dp, end = 2.dp)) {
            LabelCaption("${formatProdukCount(state.selected.size.toLong())} dipilih", colors)
            Text(
                text = "Ketuk produk untuk melihat labelnya atau membedakan jumlahnya.",
                style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
    itemsIndexed(state.selected, key = { _, product -> product.id }, contentType = { _, _ -> "terpilih" }) { index, product ->
        SelectedRow(product, state, index, enabled, colors, actions)
    }
}

@Composable
private fun SelectedRow(
    product: LabelProduct,
    state: LabelMassalState,
    index: Int,
    enabled: Boolean,
    colors: DagaraColorTokens,
    actions: LabelMassalActions,
) {
    val isOpen = product.id == state.previewId
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardSegment(index == 0, index == state.selected.lastIndex, if (isOpen) colors.pilihanTerpilih else colors.permukaan, colors.garis),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "lihat label") { actions.onPreview(product.id) }
                .semantics { selected = isOpen }
                .heightIn(min = 60.dp)
                .padding(start = 16.dp, end = 8.dp, top = 9.dp, bottom = 9.dp)
                .testTag("label-massal-terpilih-${product.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProductText(product, state.store?.let(product::labelPrice)?.amount, colors, Modifier.weight(1f))
            state.specialCopies[product.id]?.takeIf { !isOpen }?.let {
                Text(
                    text = formatLabelCount(it),
                    style = produkTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                    maxLines = 1,
                )
            }
            SheetIconButton(
                icon = KeuanganIcons.Close,
                description = "Hapus ${product.name}",
                tint = if (enabled) colors.teksKedua else colors.garisHeader,
                colors = colors,
                onClick = { if (enabled) actions.onToggle(product.id) },
                testTag = "label-massal-buang-${product.id}",
            )
        }
        if (isOpen) SpecialCopies(state, product, enabled, colors, actions)
    }
}

/** Jumlah khusus untuk produk yang diketuk. */
@Composable
private fun SpecialCopies(
    state: LabelMassalState,
    product: LabelProduct,
    enabled: Boolean,
    colors: DagaraColorTokens,
    actions: LabelMassalActions,
) = Column(modifier = Modifier.padding(start = 16.dp, end = 12.dp, bottom = 12.dp)) {
    CountRow("Label produk ini", colors) {
        CountStepper(
            value = state.copiesOf(product.id),
            max = LabelMassalState.MAX_COPIES,
            description = "label ${product.name}",
            colors = colors,
            testTag = "label-massal-khusus",
            onChange = { actions.onSpecialCopies(product.id, it) },
            enabled = enabled,
        )
    }
    if (product.id in state.specialCopies) {
        ProdukTextLink("Samakan dengan produk lain", enabled, colors, "label-massal-samakan") { actions.onClearSpecialCopies(product.id) }
    }
}
