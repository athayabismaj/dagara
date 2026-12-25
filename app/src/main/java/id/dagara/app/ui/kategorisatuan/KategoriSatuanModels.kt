package id.dagara.app.ui.kategorisatuan

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.validation.charCount
import id.dagara.app.ui.settings.ProfileToastState
import java.text.Collator
import java.util.Locale

/** Tab halaman Kategori & satuan. [key] disimpan sebagai tab terakhir dan dipakai di argumen route. */
internal enum class KategoriSatuanTab(val key: String, val one: String, val cap: String) {
    KATEGORI(key = "kategori", one = "kategori", cap = "Kategori"),
    SATUAN(key = "satuan", one = "satuan", cap = "Satuan");

    val other: KategoriSatuanTab get() = if (this == KATEGORI) SATUAN else KATEGORI

    companion object {
        fun fromKey(key: String?): KategoriSatuanTab? {
            val cleaned = key?.trim()?.lowercase(Locale.ROOT) ?: return null
            return entries.firstOrNull { it.key == cleaned }
        }
    }
}

/**
 * Satu baris daftar. [symbol] hanya untuk satuan (singkatan), `null` untuk kategori.
 * [productCount] dari server (`productCount`); `null` bila server lama belum mengirimnya: angka tidak ditulis.
 */
@Immutable
internal data class KategoriSatuanItem(
    val id: String,
    val name: String,
    val symbol: String? = null,
    val productCount: Long? = null,
)

internal fun ProductCategory.toKategoriSatuanItem() =
    KategoriSatuanItem(id = id, name = name, productCount = productCount)

internal fun ProductUnit.toKategoriSatuanItem() =
    KategoriSatuanItem(id = id, name = name, symbol = symbol, productCount = productCount)

/** Teks pemakaian di baris/kolom "Dipakai di": "24 produk", "Belum dipakai", atau `null` bila tidak diketahui. */
internal fun kategoriSatuanUsageText(productCount: Long?): String? = when {
    productCount == null -> null
    productCount > 0 -> "$productCount produk"
    else -> "Belum dipakai"
}

/** Kolom "Dipakai di" tablet tampil bila server mengirim jumlah produk untuk tab ini. */
internal fun kategoriSatuanHasUsage(items: List<KategoriSatuanItem>): Boolean = items.any { it.productCount != null }

internal enum class KategoriSatuanLoadStatus { LOADING, LOADED, FAILED }

/** Isi satu tab: daftar lengkap dari server dan jumlah `meta.total`. */
@Immutable
internal data class KategoriSatuanTabData(
    val items: List<KategoriSatuanItem> = emptyList(),
    val total: Long = 0,
    val status: KategoriSatuanLoadStatus = KategoriSatuanLoadStatus.LOADING,
    /** Kalimat keadaan gagal memuat (dari pemetaan `error.code`). */
    val loadErrorMessage: String? = null,
)

/** Batas dari validasi server (`inventory_validation.go`); desain 40/30/5 tidak dipakai (keputusan P1). */
internal object KategoriSatuanLimits {
    const val CATEGORY_NAME_MAX = 100
    const val UNIT_NAME_MAX = 50
    const val UNIT_SYMBOL_MAX = 20

    fun nameMax(tab: KategoriSatuanTab) = if (tab == KategoriSatuanTab.KATEGORI) CATEGORY_NAME_MAX else UNIT_NAME_MAX
}

@Immutable
internal data class KategoriSatuanFormState(
    val tab: KategoriSatuanTab,
    val editing: KategoriSatuanItem? = null,
    val name: String = "",
    val symbol: String = "",
    val nameError: String? = null,
    val symbolError: String? = null,
    /** Baris merah di atas tombol simpan. */
    val alert: String? = null,
    val saving: Boolean = false,
    /** Jawaban simpan hilang dan daftar belum bisa diperiksa: isian terkunci, tombol jadi "Periksa lagi". */
    val unverified: Boolean = false,
    /** Isian ini pernah dikirim tanpa jawaban. */
    val sentBefore: Boolean = false,
) {
    val locked: Boolean get() = saving || unverified

    val isEdit: Boolean get() = editing != null

    /** Desain: ubah dianggap berubah bila isi tanpa spasi ujung berbeda dari yang tersimpan. */
    val hasChanges: Boolean
        get() {
            val current = editing ?: return true
            if (name.trim() != current.name) return true
            return tab == KategoriSatuanTab.SATUAN && symbol.trim() != current.symbol.orEmpty()
        }

    /** Tambah selalu aktif; ubah aktif setelah ada perubahan; "Periksa lagi" selalu aktif. */
    val canSubmit: Boolean get() = !saving && (unverified || !isEdit || hasChanges)
}

/**
 * Dialog hapus. [InUse] hanya dari `409 RESOURCE_IN_USE` (mis. satuan tercatat di riwayat transaksi);
 * yang jumlah produknya sudah diketahui tidak sampai ke sini karena tombol Hapus di lembar mati.
 */
internal sealed interface KategoriSatuanDeleteDialog {
    val tab: KategoriSatuanTab
    val item: KategoriSatuanItem

    data class Confirm(
        override val tab: KategoriSatuanTab,
        override val item: KategoriSatuanItem,
        val busy: Boolean = false,
        val error: String? = null,
        /** Jawaban hapus hilang dan daftar belum bisa diperiksa: tombol jadi "Periksa lagi". */
        val unverified: Boolean = false,
    ) : KategoriSatuanDeleteDialog

    data class InUse(
        override val tab: KategoriSatuanTab,
        override val item: KategoriSatuanItem,
    ) : KategoriSatuanDeleteDialog
}

/** Baris yang baru ditambah/diubah: menyala, digulir ke tampilan, lalu menerima fokus. */
@Immutable
internal data class KategoriSatuanRowHighlight(val tab: KategoriSatuanTab, val id: String, val nonce: Long)

@Immutable
internal data class KategoriSatuanUiState(
    val activeTab: KategoriSatuanTab = KategoriSatuanTab.KATEGORI,
    val categories: KategoriSatuanTabData = KategoriSatuanTabData(),
    val units: KategoriSatuanTabData = KategoriSatuanTabData(),
    val searchOpen: Boolean = false,
    val query: String = "",
    val form: KategoriSatuanFormState? = null,
    val deleteDialog: KategoriSatuanDeleteDialog? = null,
    val toast: ProfileToastState? = null,
    val highlight: KategoriSatuanRowHighlight? = null,
) {
    fun data(tab: KategoriSatuanTab): KategoriSatuanTabData =
        if (tab == KategoriSatuanTab.KATEGORI) categories else units

    val active: KategoriSatuanTabData get() = data(activeTab)

    /** Baris yang tampil di tab aktif setelah disaring kata cari. */
    val visibleItems: List<KategoriSatuanItem> get() = filterKategoriSatuan(active.items, query)

    val isSearching: Boolean get() = normalizeKategoriSatuanText(query).isNotEmpty()

    /** Jumlah produk terbaru yang memakai data di lembar ubah; `null` bila tidak dipakai atau tidak diketahui. */
    val formUsedByProducts: Long?
        get() {
            val form = form ?: return null
            val editing = form.editing ?: return null
            // Daftar bisa sudah dimuat ulang sejak lembar dibuka.
            val latest = data(form.tab).items.firstOrNull { it.id == editing.id } ?: editing
            return latest.productCount?.takeIf { it > 0 }
        }

    /** Kata cari dipakai sebagai nama awal lembar tambah hanya saat tidak ada yang cocok. */
    val addPrefill: String
        get() = if (isSearching && active.status == KategoriSatuanLoadStatus.LOADED && visibleItems.isEmpty()) {
            query.trim()
        } else {
            ""
        }
}

private val IdLocale = Locale.forLanguageTag("id-ID")

/** Spasi di ujung dibuang dan spasi ganda jadi satu (aturan desain). */
internal fun normalizeKategoriSatuanText(raw: String): String = raw.trim().replace(WhitespaceRun, " ")

private val WhitespaceRun = Regex("\\s+")

/** Kunci pembanding: huruf besar kecil diabaikan (server memakai citext). */
internal fun kategoriSatuanCompareKey(raw: String): String = normalizeKategoriSatuanText(raw).lowercase(IdLocale)

/** Urut A–Z seperti daftar kontak (Collator id, abaikan huruf besar kecil dan aksen). */
internal fun sortKategoriSatuan(items: List<KategoriSatuanItem>): List<KategoriSatuanItem> {
    val collator = Collator.getInstance(IdLocale).apply { strength = Collator.PRIMARY }
    return items.sortedWith { a, b ->
        val byName = collator.compare(a.name, b.name)
        if (byName != 0) byName else a.id.compareTo(b.id)
    }
}

/** Cocok bila nama, atau singkatan satuan, memuat kata cari (sama dengan `search` server). */
internal fun filterKategoriSatuan(items: List<KategoriSatuanItem>, query: String): List<KategoriSatuanItem> {
    val key = kategoriSatuanCompareKey(query)
    if (key.isEmpty()) return items
    return items.filter { item ->
        item.name.lowercase(IdLocale).contains(key) || item.symbol?.lowercase(IdLocale)?.contains(key) == true
    }
}

/** Rentang bagian [text] yang cocok dengan kata cari untuk digarisbawahi; `null` bila tidak cocok. */
internal fun kategoriSatuanMatchRange(text: String, query: String): IntRange? {
    val key = kategoriSatuanCompareKey(query)
    if (key.isEmpty()) return null
    val index = text.lowercase(IdLocale).indexOf(key)
    if (index < 0) return null
    return index until (index + key.length).coerceAtMost(text.length)
}

/** Hasil pemeriksaan lembar sebelum dikirim. Pesan akhir tetap dari kode error server. */
internal data class KategoriSatuanValidation(val nameError: String?, val symbolError: String?) {
    val isValid: Boolean get() = nameError == null && symbolError == null
}

internal fun validateKategoriSatuanForm(
    form: KategoriSatuanFormState,
    existing: List<KategoriSatuanItem>,
): KategoriSatuanValidation {
    val others = existing.filter { it.id != form.editing?.id }
    val name = normalizeKategoriSatuanText(form.name)
    val nameMax = KategoriSatuanLimits.nameMax(form.tab)
    val nameError = when {
        name.isEmpty() -> "Wajib diisi."
        name.charCount() > nameMax -> "Paling banyak $nameMax karakter."
        others.any { kategoriSatuanCompareKey(it.name) == kategoriSatuanCompareKey(name) } ->
            "${form.tab.cap} ini sudah ada."
        else -> null
    }
    if (form.tab == KategoriSatuanTab.KATEGORI) return KategoriSatuanValidation(nameError, null)

    val symbol = normalizeKategoriSatuanText(form.symbol)
    val symbolOwner = others.firstOrNull { other ->
        other.symbol != null && kategoriSatuanCompareKey(other.symbol) == kategoriSatuanCompareKey(symbol)
    }
    val symbolError = when {
        symbol.isEmpty() -> "Wajib diisi."
        symbol.charCount() > KategoriSatuanLimits.UNIT_SYMBOL_MAX ->
            "Paling banyak ${KategoriSatuanLimits.UNIT_SYMBOL_MAX} karakter."
        symbolOwner != null -> "Singkatan ini sudah dipakai ${symbolOwner.name}."
        else -> null
    }
    return KategoriSatuanValidation(nameError, symbolError)
}

/** Alasan tombol Hapus mati, ditulis di lembar ubah. */
internal fun kategoriSatuanDeleteBlockedText(tab: KategoriSatuanTab, productCount: Long): String =
    "Dipakai $productCount produk. ${tab.cap} hanya bisa dihapus setelah produknya dipindah."

/** Contoh harga di bawah kolom singkatan: "Rp 62.000/kg". */
internal fun kategoriSatuanPricePreview(symbol: String): String {
    val shown = symbol.trim().ifEmpty { "kg" }
    return "Rp 62.000/$shown"
}

/** Penghitung di kanan label Singkatan: "2/20" (dihitung per karakter, sama dengan batas server). */
internal fun kategoriSatuanSymbolCounter(symbol: String): String =
    "${symbol.charCount()}/${KategoriSatuanLimits.UNIT_SYMBOL_MAX}"

/** Label pembaca layar baris: "Ubah Sak, singkatan sak, 18 produk" (tanpa jumlah bila server tidak mengirimnya). */
internal fun kategoriSatuanRowLabel(item: KategoriSatuanItem): String = buildString {
    append("Ubah ").append(item.name)
    if (!item.symbol.isNullOrBlank()) append(", singkatan ").append(item.symbol)
    kategoriSatuanUsageText(item.productCount)?.let { append(", ").append(it.replaceFirstChar(Char::lowercase)) }
}
