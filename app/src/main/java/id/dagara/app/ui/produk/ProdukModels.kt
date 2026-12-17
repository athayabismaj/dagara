package id.dagara.app.ui.produk

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle

/** Aksi yang bisa dipicu dari halaman Produk. */
enum class ProdukActionId {
    ADD_PRODUCT,
    PRODUCTS,
    PRICES,
    CATEGORIES_AND_UNITS,
    CATEGORIES,
    UNITS,
    STOCK_CARD,
    STOCK_CARD_BELOW_MIN,
    ADJUST_STOCK,
}

@Immutable
data class ProdukUiState(
    val userName: String = "Pemilik",
    val role: String = "OWNER",
    val storeName: String = "",
    val isPrinterConfigured: Boolean = true,
    /** Null = belum pernah berhasil dimuat. */
    val activeProductsCount: Int? = null,
    val lowStockCount: Int? = null,
    val loading: Boolean = false,
    val error: String? = null,
) {
    /** Kerangka hanya saat angka belum ada; muat ulang di belakang tetap menampilkan angka lama. */
    val summaryLoading: Boolean get() = loading && activeProductsCount == null
}

@Immutable
internal data class ProdukMenuRowModel(
    val id: ProdukActionId,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

@Immutable
internal data class ProdukMenuGroupModel(
    val key: String,
    val title: String,
    val rows: List<ProdukMenuRowModel>,
)

/** Dua grup menu. Teks tetap dan tidak menunggu data (spesifikasi Produk). */
internal fun buildProdukMenuGroups(): List<ProdukMenuGroupModel> = listOf(
    ProdukMenuGroupModel(
        key = "katalog",
        title = "Katalog",
        rows = listOf(
            ProdukMenuRowModel(
                id = ProdukActionId.PRODUCTS,
                title = "Daftar produk",
                subtitle = "Cari, tambah, dan ubah produk",
                icon = ProdukIcons.Package,
            ),
            ProdukMenuRowModel(
                id = ProdukActionId.PRICES,
                title = "Harga & margin",
                subtitle = "Atur harga jual, modal, dan untung",
                icon = ProdukIcons.PriceTag,
            ),
            ProdukMenuRowModel(
                id = ProdukActionId.CATEGORIES_AND_UNITS,
                title = "Kategori & satuan",
                subtitle = "Atur kelompok dan satuan produk",
                icon = ProdukIcons.Folder,
            ),
        ),
    ),
    ProdukMenuGroupModel(
        key = "kontrol-stok",
        title = "Kontrol stok",
        rows = listOf(
            ProdukMenuRowModel(
                id = ProdukActionId.STOCK_CARD,
                title = "Kartu stok",
                subtitle = "Lihat sisa dan riwayat stok",
                icon = ProdukIcons.Clipboard,
            ),
            ProdukMenuRowModel(
                id = ProdukActionId.ADJUST_STOCK,
                title = "Sesuaikan stok",
                subtitle = "Catat opname, koreksi, dan retur",
                icon = ProdukIcons.Sliders,
            ),
        ),
    ),
)

/** Baris di lembar Kategori & satuan (menuju route Kategori dan Satuan yang sudah ada). */
internal fun buildKategoriSatuanRows(): List<ProdukMenuRowModel> = listOf(
    ProdukMenuRowModel(
        id = ProdukActionId.CATEGORIES,
        title = "Kategori",
        subtitle = "Atur kelompok produk",
        icon = OwnerIcons.CategoryShapes,
    ),
    ProdukMenuRowModel(
        id = ProdukActionId.UNITS,
        title = "Satuan",
        subtitle = "Atur satuan jual produk",
        icon = OwnerIcons.RulerUnits,
    ),
)

/** Sel Perlu restok: ada produk di bawah minimum -> Kartu stok tersaring, selain itu Kartu stok biasa. */
internal fun restockCellTarget(lowStockCount: Int?): ProdukActionId =
    if ((lowStockCount ?: 0) > 0) ProdukActionId.STOCK_CARD_BELOW_MIN else ProdukActionId.STOCK_CARD

internal fun restockCaption(state: ProdukUiState): String = when {
    state.summaryLoading -> "Memuat…"
    state.lowStockCount == null -> "Gagal dimuat"
    state.lowStockCount > 0 -> "Di bawah stok minimum"
    else -> "Semua di atas minimum"
}

internal fun activeCaption(state: ProdukUiState): String = when {
    state.summaryLoading -> "Memuat…"
    state.activeProductsCount == null -> "Gagal dimuat"
    else -> "Di katalog"
}

/** Teks pembaca layar sel ringkasan, mis. "Perlu restok, 6 produk, di bawah stok minimum". */
internal fun summaryCellDescription(label: String, count: Int?, caption: String): String =
    if (count == null) {
        "$label, ${caption.replaceFirstChar { it.lowercase() }}"
    } else {
        "$label, $count produk, ${caption.replaceFirstChar { it.lowercase() }}"
    }

/** Ukuran halaman Produk dari `docs/design/produk` (px = dp). */
internal object ProdukDimens {
    val tepiHP = 16.dp
    val tepiTablet = 32.dp
    val jarakBagianHP = 24.dp
    val jarakBagianTablet = 28.dp
    val ruangBawahHP = 96.dp
    val isiAtasTablet = 24.dp
    val isiBawahTablet = 48.dp
    val lebarIsiMaks = 880.dp
    val jarakKolomMendatar = 20.dp
    val sudutKartu = 12.dp

    val tinggiSelHP = 88.dp
    val tinggiSelTablet = 104.dp
    val tinggiBarisHP = 64.dp
    val tinggiBarisTablet = 68.dp
    val ikonBaris = 20.dp
    val titikStatus = 8.dp
    val kerangkaLebar = 56.dp
    val kerangkaTinggi = 28.dp

    val fab = 56.dp
    val tombolTambahTablet = 44.dp
}

/** Contoh data untuk preview dan screenshot (angka contoh dari desain). */
internal fun sampleProdukUiState(): ProdukUiState = ProdukUiState(
    userName = "Hendra Wijaya",
    role = "OWNER",
    storeName = "Toko Bahan Maju",
    isPrinterConfigured = false,
    activeProductsCount = 60,
    lowStockCount = 6,
    loading = false,
    error = null,
)

/**
 * Gaya teks Produk: Plus Jakarta Sans dengan kotak baris penuh seperti CSS `line-height`
 * (tanpa pemangkasan ruang atas/bawah), jadi 28/36 benar-benar setinggi 36.
 */
internal fun produkTextStyle(
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    tabularNumbers: Boolean = false,
): TextStyle = berandaTextStyle(
    fontSize = fontSize,
    lineHeight = lineHeight,
    fontWeight = fontWeight,
    color = color,
    letterSpacing = letterSpacing,
    tabularNumbers = tabularNumbers,
).copy(
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    ),
)
