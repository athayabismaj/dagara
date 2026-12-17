package id.dagara.app.ui.produk

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors

/**
 * Pilihan Kategori atau Satuan dari baris "Kategori & satuan".
 * HP: bottom sheet gaya Dagara. Tablet: dialog kecil. Keduanya menuju route Kategori dan Satuan yang ada.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProdukKategoriSatuanSheet(
    visible: Boolean,
    isPhone: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onSelect: (ProdukActionId) -> Unit,
) {
    if (!visible) return
    val select: (ProdukActionId) -> Unit = { id ->
        onDismiss()
        onSelect(id)
    }
    if (isPhone) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = colors.latar,
            contentColor = colors.teks,
            scrimColor = colors.lapisanGelap,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.garisKolom),
                )
            },
        ) {
            ProdukKategoriSatuanContent(
                isTablet = false,
                colors = colors,
                onSelect = select,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            )
        }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                color = colors.latar,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, colors.garis),
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .testTag("produk-kategori-satuan-dialog"),
            ) {
                ProdukKategoriSatuanContent(
                    isTablet = true,
                    colors = colors,
                    onSelect = select,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun ProdukKategoriSatuanContent(
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onSelect: (ProdukActionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember { buildKategoriSatuanRows() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("produk-kategori-satuan-sheet"),
    ) {
        Text(
            text = "Kategori & satuan",
            style = produkTextStyle(
                fontSize = 18.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
            ),
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(12.dp))
        ProdukCard(colors = colors) {
            ProdukMenuRows(
                rows = rows,
                isTablet = isTablet,
                colors = colors,
                onRowClick = onSelect,
            )
        }
    }
}

@Preview(name = "Kategori & satuan - terang", widthDp = 390)
@Composable
internal fun ProdukKategoriSatuanLightPreview() {
    ProdukKategoriSatuanContent(
        isTablet = false,
        colors = LightDagaraColors,
        onSelect = {},
        modifier = Modifier.background(LightDagaraColors.latar).padding(16.dp),
    )
}

@Preview(name = "Kategori & satuan - gelap", widthDp = 390)
@Composable
internal fun ProdukKategoriSatuanDarkPreview() {
    ProdukKategoriSatuanContent(
        isTablet = false,
        colors = DarkDagaraColors,
        onSelect = {},
        modifier = Modifier.background(DarkDagaraColors.latar).padding(16.dp),
    )
}
