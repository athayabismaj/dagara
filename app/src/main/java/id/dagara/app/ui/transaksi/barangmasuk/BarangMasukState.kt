package id.dagara.app.ui.transaksi.barangmasuk

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.components.notifications.Notif
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.transaksi.purchaseRejectionMessage
import java.math.BigDecimal
import java.time.LocalDate

internal enum class SavePhase {
    EDITING,
    SAVING,

    /** Tidak diketahui apakah server sudah menyimpan; isian dikunci sampai dipastikan. */
    UNCONFIRMED,
    CHECKING,
}

@Immutable
internal data class SaveNotice(
    val title: String,
    val message: String,
    val isWarning: Boolean = false,
    val opensHistory: Boolean = false,
)

/** Nota yang baru tersimpan. */
@Immutable
internal data class SavedPurchase(val id: String, val number: String, val source: FormSource?, val detail: String = "") {
    val notif: Notif get() = Notif(NotifKind.BERHASIL, "Barang masuk tersimpan", detail.ifBlank { null })
}

@Immutable
internal data class BarangMasukUiState(
    val today: LocalDate,
    /** `null` selama dimuat atau bila gagal dimuat. */
    val form: BarangMasukForm? = null,
    val initial: BarangMasukForm? = null,
    val source: FormSource? = null,
    val outlets: List<OutletSummary> = emptyList(),
    val isOutletFailed: Boolean = false,
    /** Jumlah beli sebelumnya per produk; kosong = belum ada atau gagal dimuat. */
    val history: Map<String, List<BigDecimal>> = emptyMap(),
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val phase: SavePhase = SavePhase.EDITING,
    val notice: SaveNotice? = null,
    /** Isinya masih sama dengan nota lama dan menunggu konfirmasi. */
    val asksUnchanged: Boolean = false,
    val isOnline: Boolean = true,
    /** Pop up notif yang belum dikirim; [notice] adalah kartu status simpan yang menetap. */
    val popup: Notif? = null,
    val saved: SavedPurchase? = null,
) {
    /** Dengan satu outlet, tujuannya tidak perlu dipilih. */
    val showsOutlet: Boolean get() = outlets.size > 1

    val check: BarangMasukCheck by lazy {
        form?.let { checkBarangMasuk(it, today, needsOutlet = showsOutlet) } ?: BarangMasukCheck()
    }
    val estimates: Map<Int, ItemEstimate> by lazy { form?.estimates().orEmpty() }
    val warnings: Map<Int, List<String>> by lazy { form?.warnings(history).orEmpty() }

    val isEditable: Boolean get() = form != null && phase == SavePhase.EDITING && saved == null
    val isBusy: Boolean get() = phase == SavePhase.SAVING || phase == SavePhase.CHECKING
    val canSave: Boolean get() = isEditable && check.isValid
    val hasUnsavedInput: Boolean
        get() = isEditable && initial != null && form?.hasInputBeyond(initial) == true
}

/** Yang perlu dibetulkan setelah server menolak, dipilih dari kode error. */
internal enum class RejectionFix { NONE, RELOAD_PRODUCTS, MARK_SUPPLIER, CLEAR_OUTLET, CHECK_HISTORY }

internal data class SaveRejection(val notice: SaveNotice, val fix: RejectionFix = RejectionFix.NONE)

internal fun saveRejection(error: RepositoryResult.Error): SaveRejection = when (error.code) {
    ApiErrorCodes.PRODUCT_INACTIVE, ApiErrorCodes.PRODUCT_NOT_FOUND, ApiErrorCodes.UNIT_NOT_FOUND -> SaveRejection(
        rejected("Ada barang yang datanya sudah berubah. Betulkan barang yang ditandai, lalu simpan lagi."),
        RejectionFix.RELOAD_PRODUCTS,
    )
    ApiErrorCodes.SUPPLIER_INACTIVE, ApiErrorCodes.SUPPLIER_NOT_FOUND ->
        SaveRejection(rejected("Supplier ini sudah tidak aktif. Pilih supplier lain."), RejectionFix.MARK_SUPPLIER)
    ApiErrorCodes.OUTLET_NOT_FOUND ->
        SaveRejection(rejected("Outlet tujuan sudah tidak tersedia. Pilih outlet lain."), RejectionFix.CLEAR_OUTLET)
    ApiErrorCodes.STOCK_VERSION_CONFLICT -> SaveRejection(
        rejected("Stok baru saja berubah. Perkiraannya sudah diperbarui, periksa lagi lalu simpan."),
        RejectionFix.RELOAD_PRODUCTS,
    )
    ApiErrorCodes.IDEMPOTENCY_KEY_REUSED -> SaveRejection(
        SaveNotice(
            title = "Periksa riwayat dulu",
            message = "Nota ini mungkin sudah pernah tersimpan dengan isi berbeda. Cek riwayat pembelian sebelum menyimpan lagi.",
            opensHistory = true,
        ),
        RejectionFix.CHECK_HISTORY,
    )
    ApiErrorCodes.VALIDATION_ERROR -> SaveRejection(rejected(validationMessage(error)))
    else -> SaveRejection(rejected(purchaseRejectionMessage(error, "Coba lagi.")))
}

/** Kolom yang ditolak dikenali dari `details`; server tidak selalu mengirimnya, misalnya untuk `occurredAt`. */
private fun validationMessage(error: RepositoryResult.Error): String {
    val fields = error.details?.keys.orEmpty()
    return when {
        "amountPaid" in fields -> "Jumlah dibayar melebihi total nota. Periksa jumlah dibayar."
        "dueDays" in fields -> "Jatuh tempo itu tidak bisa dipakai. Pilih tanggal lain."
        else -> "Isiannya belum diterima. Periksa tanggal diterima, tanggal dan jam di HP ini, jumlah, serta harga."
    }
}

private fun rejected(message: String) = SaveNotice("Belum tersimpan", message)
