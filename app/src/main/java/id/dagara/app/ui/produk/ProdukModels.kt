package id.dagara.app.ui.produk

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.transaksi.formatCountId

/** Aksi yang bisa dipicu dari halaman Produk. */
enum class ProdukActionId {
    ADD_PRODUCT,
    PRODUCTS,
    PRICES,
    CATEGORIES_AND_UNITS,
    /** Daftar produk yang sudah tersaring produk aktif perlu restok. */
    PRODUCTS_RESTOCK,
    STOCK_CARD,
    ADJUST_STOCK,
}

@Immutable
internal data class ProdukUiState(
    val userName: String = "Pemilik",
    val role: String = "OWNER",
    val storeName: String = "",
    val isPrinterConfigured: Boolean = true,
    val summary: ProdukSummaryState = ProdukSummaryState(),
)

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

/** Kotak Perlu restok: ada isinya -> Daftar tersaring, selain itu Daftar biasa. */
internal fun restockBoxTarget(restockCount: Long?): ProdukActionId =
    if ((restockCount ?: 0L) > 0L) ProdukActionId.PRODUCTS_RESTOCK else ProdukActionId.PRODUCTS

internal fun restockCaption(summary: ProdukSummaryState): String = when {
    summary.showSkeleton -> "Memuat…"
    summary.restockCount == null -> unknownCaption(summary)
    summary.restockCount > 0L -> "Di bawah stok minimum"
    else -> "Semua stok aman"
}

internal fun activeCaption(summary: ProdukSummaryState): String = when {
    summary.showSkeleton -> "Memuat…"
    summary.activeCount == null -> unknownCaption(summary)
    summary.totalCount == null -> "Tampil di kasir"
    else -> "Dari ${formatCountId(summary.totalCount)} produk di katalog"
}

private fun unknownCaption(summary: ProdukSummaryState): String =
    if (summary.neverLoaded || summary.dataAsOf != null) "Belum pernah dimuat" else "Gagal dimuat"

/** Teks pembaca layar sel ringkasan, mis. "Perlu restok, 6 produk, di bawah stok minimum". */
internal fun summaryCellDescription(label: String, count: Long?, caption: String): String =
    if (count == null) {
        "$label, ${caption.replaceFirstChar { it.lowercase() }}"
    } else {
        "$label, ${formatCountId(count)} produk, ${caption.replaceFirstChar { it.lowercase() }}"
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

    val tinggiBarisHP = 64.dp
    val tinggiBarisTablet = 68.dp
    val ikonBaris = 20.dp
    val titikStatus = 8.dp
    val kerangkaLebar = 56.dp
    val kerangkaTinggi = 28.dp

    val fab = 56.dp
}

/** Contoh data untuk preview dan screenshot (angka contoh dari desain). */
internal fun sampleProdukUiState(): ProdukUiState = ProdukUiState(
    userName = "Hendra Wijaya",
    role = "OWNER",
    storeName = "Toko Bahan Maju",
    isPrinterConfigured = false,
    summary = ProdukSummaryState(activeCount = 57, totalCount = 60, restockCount = 7, loading = false),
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
