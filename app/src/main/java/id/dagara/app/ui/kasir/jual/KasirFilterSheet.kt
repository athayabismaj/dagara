package id.dagara.app.ui.kasir.jual

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.PosCatalogSort
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.produk.shared.ProdukSwitchRow
import id.dagara.app.ui.theme.DagaraColorTokens

private val PosCatalogSort.label: String
    get() = when (this) {
        PosCatalogSort.NAME -> "Nama A–Z"
        PosCatalogSort.PRICE_LOW -> "Harga terendah"
        PosCatalogSort.PRICE_HIGH -> "Harga tertinggi"
        PosCatalogSort.STOCK_HIGH -> "Stok terbanyak"
    }

/** Judul pop up di kiri dan X di kanan, sama untuk semua lembar Kasir. */
@Composable
internal fun KasirSheetTitle(title: String, testTag: String, onDismiss: () -> Unit, colors: DagaraColorTokens, action: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = berandaTextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = colors.teks),
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        action()
        SheetIconButton(OwnerIcons.CloseX, "Tutup", colors.teks, colors, onDismiss, "$testTag-close")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KasirFilterSheet(
    catalog: PosCatalogUiState,
    isTablet: Boolean,
    onApply: (onlyInStock: Boolean, sort: PosCatalogSort) -> Unit,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens,
) {
    var onlyInStock by rememberSaveable { mutableStateOf(catalog.onlyInStock) }
    var sort by rememberSaveable { mutableStateOf(catalog.sort) }
    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    AdaptiveSheetContainer(isTablet = isTablet, fillHeight = false, colors = colors, onDismiss = onDismiss, testTag = "kasir-filter") {
        KasirSheetTitle("Filter produk", "kasir-filter", onDismiss, colors) {
            if (onlyInStock || sort != PosCatalogSort.NAME) {
                TextButton(
                    onClick = {
                        onlyInStock = false
                        sort = PosCatalogSort.NAME
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("kasir-filter-reset"),
                ) {
                    Text(
                        "Reset",
                        style = berandaTextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.tautan),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = colors.permukaan, border = BorderStroke(1.dp, colors.garis)) {
                ProdukSwitchRow(
                    label = "Hanya stok tersedia",
                    hint = "${catalog.inStockCount} dari ${catalog.matchCount} produk",
                    checked = onlyInStock,
                    enabled = true,
                    reduceMotion = reduceMotion,
                    colors = colors,
                    testTag = "kasir-filter-in-stock",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    onChange = { onlyInStock = it },
                )
            }
            Text(
                "Urutkan",
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua),
                modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
            )
            // Tiap pil sudah punya area sentuh 48 dp, jadi antarbaris tidak ditambah jarak.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PosCatalogSort.entries.forEach { option ->
                    SortPill(option.label, sort == option, colors, "kasir-filter-sort-${option.name}") { sort = option }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(top = 12.dp))
        Box(modifier = Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
            val count = if (onlyInStock) catalog.inStockCount else catalog.matchCount
            PrimarySheetButton(
                label = if (count == 0) "Terapkan" else "Tampilkan $count produk",
                enabled = true,
                colors = colors,
                onClick = {
                    onApply(onlyInStock, sort)
                    onDismiss()
                },
                testTag = "kasir-filter-apply",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SortPill(label: String, isSelected: Boolean, colors: DagaraColorTokens, testTag: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(36.dp)
                .clip(shape)
                .background(if (isSelected) colors.tombolHijau else colors.permukaan)
                .border(1.dp, if (isSelected) Color.Transparent else colors.garisKolom, shape)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) colors.teksTombolHijau else colors.teks,
                ),
            )
        }
    }
}
