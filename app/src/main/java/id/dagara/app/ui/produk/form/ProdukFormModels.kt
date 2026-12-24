package id.dagara.app.ui.produk.form

import androidx.compose.runtime.Immutable
import id.dagara.app.ui.produk.harga.ServerIssue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

internal enum class FormPhase {
    EDITING,
    SAVING,

    /** Jawaban server tidak pernah diterima: isian terkunci sampai statusnya pasti. */
    UNCONFIRMED,
    CHECKING,

    /** Produk baru sudah tersimpan, tetapi masih ada langkah yang belum. */
    PARTIAL,
}

/** Urutan simpan; tiap langkah satu permintaan. [label] dipakai di "… belum tersimpan". */
@Serializable
internal enum class SaveStep(val label: String) {
    PRODUCT("Produk"),
    TIERS("Harga grosir"),
    STOCK("Stok awal"),
    ACTIVE("Tampil di kasir"),
    PHOTO("Foto"),
}

internal enum class NoticeAction(val label: String) {
    RELOAD("Muat data terbaru"),
    EDIT_PRICE("Buka Edit harga"),
    ADJUST_STOCK("Sesuaikan stok"),
}

@Immutable
@Serializable
internal data class FormNotice(
    val title: String,
    val message: String,
    val isWarning: Boolean = false,
    val action: NoticeAction? = null,
)

@Immutable
internal data class InactiveProduct(val id: String, val name: String)

/** Kesalahan yang ditunjukkan server pada kolom tertentu. */
@Immutable
internal data class ServerIssues(
    val fields: Map<FormField, String> = emptyMap(),
    val price: ServerIssue? = null,
    /** SKU milik produk nonaktif ini. */
    val inactiveProduct: InactiveProduct? = null,
) {
    val isEmpty: Boolean get() = fields.isEmpty() && price == null
}

/**
 * Satu kali tekan Simpan. Disimpan di perangkat sebelum permintaan pertama dan setelah tiap langkah, jadi aplikasi yang
 * ditutup sistem bisa meneruskan tanpa membuat produk kedua.
 */
@Serializable
internal data class SavePlan(
    /** Langkah yang belum selesai, berurutan. */
    val steps: List<SaveStep>,
    val content: JsonObject,
    val key: String,
    /** `null` selama produk baru belum dipastikan tersimpan. */
    val productId: String? = null,
    val updatedAt: String = "",
    val sku: String = "",
    val tierContent: JsonObject? = null,
    val tierKey: String = "",
    val stockDate: String = "",
    /** Langkah yang tidak mungkin berhasil lagi beserta sebabnya. */
    val skipped: List<String> = emptyList(),
    val offersAdjustStock: Boolean = false,
    /** `true` bila langkah pertama di [steps] pasti belum tersimpan, jadi tidak perlu diperiksa dulu. */
    val isStopped: Boolean = false,
    /** Ada langkah yang sudah tersimpan pada kali simpan ini. */
    val hasProgress: Boolean = false,
)

@Serializable
internal data class PendingProdukSave(
    val base: ProdukBase?,
    val form: ProdukForm,
    val plan: SavePlan,
    val notice: FormNotice? = null,
)

@Immutable
internal data class FinishedSave(val productId: String, val message: String)

@Immutable
internal data class ProdukFormUiState(
    val isNew: Boolean,
    val base: ProdukBase? = null,
    val form: ProdukForm? = null,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val isOnline: Boolean = true,
    val phase: FormPhase = FormPhase.EDITING,
    val notice: FormNotice? = null,
    val issues: ServerIssues = ServerIssues(),
    /** Harga beli di server bergeser saat sedang diubah; ditulis di bawah kolomnya. */
    val costNote: String? = null,
    /** Data terbaru belum berhasil dimuat setelah bentrok; menyimpan pasti ditolak lagi. */
    val needsReload: Boolean = false,
    val isPreparingPhoto: Boolean = false,
    val photoError: String? = null,
    /** "Simpan tanpa harga beli?" sedang ditanyakan. */
    val asksAboutCost: Boolean = false,
    /** Terisi setelah produk baru dipastikan tersimpan, walau langkah lain belum. */
    val savedProductId: String? = null,
    val remaining: List<SaveStep> = emptyList(),
    val finished: FinishedSave? = null,
) {
    val check: ProdukFormCheck by lazy(LazyThreadSafetyMode.NONE) { form?.let { checkProdukForm(it, base) } ?: ProdukFormCheck() }
    val hasChanges: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        form != null && (isNew || base != null && changedParts(form, base).isNotEmpty())
    }
    val isEditable: Boolean get() = phase == FormPhase.EDITING
    val canSave: Boolean
        get() = isEditable && isOnline && !needsReload && !isPreparingPhoto && issues.isEmpty && hasChanges && check.isValid

    /** Status yang belum pasti tersimpan di perangkat, jadi layar boleh ditinggalkan. */
    val asksBeforeLeaving: Boolean
        get() = isEditable && finished == null && form != null && hasUnsavedInput(form, base)
}
