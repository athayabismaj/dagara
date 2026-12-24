package id.dagara.app.ui.produk.daftar

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.testTag
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.shared.ProdukHeaderIconButton
import id.dagara.app.ui.produk.shared.ProdukListHeader
import id.dagara.app.ui.produk.shared.ProdukSearchState
import id.dagara.app.ui.theme.DagaraColorTokens

/** Header Daftar produk: header daftar bersama ditambah tombol label massal dan tambah. */
@Composable
internal fun DaftarProdukHeader(
    isTablet: Boolean,
    isScrolled: Boolean,
    hasActiveFilter: Boolean,
    filterEnabled: Boolean,
    searchState: ProdukSearchState,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    onOpenFilter: () -> Unit,
    onLabelMassal: () -> Unit,
    onAdd: () -> Unit,
    tabs: @Composable () -> Unit = {},
) = ProdukListHeader(
    title = "Daftar produk",
    tagPrefix = "daftar-produk",
    isTablet = isTablet,
    isScrolled = isScrolled,
    hasActiveFilter = hasActiveFilter,
    filterEnabled = filterEnabled,
    searchState = searchState,
    colors = colors,
    onBack = onBack,
    onOpenFilter = onOpenFilter,
    tabs = tabs,
    extraActions = {
        ProdukHeaderIconButton(
            icon = ProdukIcons.Barcode,
            description = "Cetak label banyak produk",
            colors = colors,
            onClick = onLabelMassal,
            testTag = "daftar-produk-label-massal",
        )
        if (isTablet) {
            ProdukHeaderIconButton(
                icon = ProdukIcons.Plus,
                description = "Tambah produk",
                colors = colors,
                onClick = onAdd,
                testTag = "daftar-produk-tambah",
            )
        }
    },
)
