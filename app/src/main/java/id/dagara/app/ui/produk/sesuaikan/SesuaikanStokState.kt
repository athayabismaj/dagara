package id.dagara.app.ui.produk.sesuaikan

import androidx.compose.runtime.Immutable
import id.dagara.app.data.model.OutletSummary
import id.dagara.app.data.model.StockMutation
import id.dagara.app.data.model.StockPosition
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UnsentSales
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.formatDateWithYear
import id.dagara.app.ui.produk.mutasi.mutationChangeText
import id.dagara.app.ui.produk.mutasi.mutationLabel
import id.dagara.app.ui.produk.mutasi.mutationTime
import id.dagara.app.ui.produk.shared.formatProdukQty
import id.dagara.app.ui.produk.shared.formatProdukQtyUnit
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.serialization.Serializable

/** Barang yang disesuaikan. [outletId] kosong = outlet bawaan. */
@Serializable
@Immutable
internal data class AdjustTarget(val productId: String, val outletId: String? = null)

internal enum class AdjustPhase {
    EDITING,
    SAVING,

    /** Tidak diketahui apakah server sudah menyimpan; isian dikunci sampai dipastikan. */
    UNCONFIRMED,
    CHECKING,

    /** Server memastikan belum mencatatnya; isi yang sama bisa dikirim lagi. */
    NOT_RECORDED,
}

@Immutable
internal data class AdjustNotice(
    val title: String,
    val message: String,
    val isWarning: Boolean = false,
    /** Menawarkan pindah ke jenis Opname. */
    val offersOpname: Boolean = false,
)

/** Stok berubah selagi mengisi. [previous] = stok yang tadi dilihat pengguna. */
@Immutable
internal data class StockChange(
    val previous: StockBasis,
    val current: BigDecimal,
    /** Yang terjadi sejak itu, terbaru lebih dulu. */
    val lines: List<String>,
    val hiddenCount: Long,
    /** Pengguna sudah memutuskan hitungannya masih berlaku atau dihitung ulang. */
    val isAnswered: Boolean = false,
) {
    val headline: String
        get() = if (previous.stock.compareTo(current) == 0) {
            "Stok tetap ${formatProdukQtyUnit(current, previous.unit)}, tetapi ada mutasi baru"
        } else {
            "Stok berubah dari ${formatProdukQty(previous.stock)} menjadi ${formatProdukQtyUnit(current, previous.unit)}"
        }
}

internal enum class OtherStatus { SENDING, UNCONFIRMED, CHECKING, NOT_SAVED, SAVED }

/** Kiriman barang lain yang tetap terlihat selagi barang ini diisi. */
@Immutable
internal data class OtherAdjustment(
    val id: String,
    val target: AdjustTarget,
    val name: String,
    val status: OtherStatus,
    val number: String = "",
)

internal fun PendingAdjustment.toOther(status: OtherStatus, number: String = "") =
    OtherAdjustment(id, AdjustTarget(content.productId, content.outletId), stock.name, status, number)

@Immutable
internal sealed interface LastCount {
    data object Unknown : LastCount
    data object Never : LastCount
    data class On(val date: LocalDate) : LastCount
}

@Immutable
internal data class SesuaikanStokUiState(
    val today: LocalDate,
    val canSeeCost: Boolean = true,
    /** `null` = barang belum dipilih. */
    val target: AdjustTarget? = null,
    /** Outlet yang dipakai, juga untuk memilih barang; `null` = outlet bawaan. */
    val outletId: String? = null,
    /** `null` selama dimuat atau bila gagal dimuat. */
    val stock: StockBasis? = null,
    val form: AdjustForm = AdjustForm(),
    val lastCount: LastCount = LastCount.Unknown,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val phase: AdjustPhase = AdjustPhase.EDITING,
    val notice: AdjustNotice? = null,
    val change: StockChange? = null,
    val unsent: UnsentSales = UnsentSales(),
    val isSyncing: Boolean = false,
    /** Simpan tanpa sinkron menunggu konfirmasi. */
    val asksUnsent: Boolean = false,
    /** Barang yang dipilih atau dipindai selagi ada isian; menunggu keputusan membuang isian. */
    val pendingTarget: AdjustTarget? = null,
    val others: List<OtherAdjustment> = emptyList(),
    val outlets: List<OutletSummary> = emptyList(),
    val isFinding: Boolean = false,
    val isOnline: Boolean = true,
    val message: String? = null,
    val saved: String? = null,
    /** Naik setiap barang baru dibuka, supaya kolom jumlahnya langsung aktif. */
    val openCount: Int = 0,
) {
    val result: AdjustResult? by lazy { stock?.let(form::result) }
    val check: AdjustCheck by lazy { stock?.let { checkAdjustment(form, it, today) } ?: AdjustCheck() }
    val warning: AdjustWarning? by lazy { stock?.takeIf { check.quantity == null }?.let { adjustmentWarning(form, it) } }

    val isEditable: Boolean get() = stock != null && phase == AdjustPhase.EDITING && saved == null
    val isBusy: Boolean get() = phase == AdjustPhase.SAVING || phase == AdjustPhase.CHECKING

    /** Hasil hitung lama belum tentu berlaku untuk stok yang baru. */
    val mustAnswerChange: Boolean
        get() = change?.isAnswered == false && form.quantity.isNotEmpty() &&
            (form.type == AdjustType.OPNAME || form.type == AdjustType.CORRECTION)

    /** Menetapkan stok sebelum penjualan offline masuk akan mengurangi barang yang sama dua kali. */
    val mustSyncFirst: Boolean
        get() = !unsent.isEmpty && (form.type == AdjustType.OPNAME || form.type == AdjustType.CORRECTION)

    val canSave: Boolean get() = isEditable && !isSyncing && !mustAnswerChange && check.isValid
    val hasUnsavedInput: Boolean get() = isEditable && form.hasInput
    val offersNext: Boolean get() = form.type == AdjustType.OPNAME
}

// ---------- teks ----------

internal fun typeExplanation(type: AdjustType): String = when (type) {
    AdjustType.OPNAME -> "Hitung semua barang ini, lalu isi jumlah yang ada. Stok diganti menjadi angka ini."
    AdjustType.CORRECTION ->
        "Untuk membetulkan catatan yang salah. Stok diganti menjadi angka ini. Tidak dihitung sebagai opname."
    AdjustType.DAMAGE -> "Untuk barang pecah, hilang, atau kembali ke supplier. Isi jumlah yang rusak saja, bukan sisanya."
    AdjustType.OPENING -> "Stok saat pertama kali memakai Dagara. Hanya bisa sekali per produk."
}

/** Akibat memilih jenis ini; salah pilih memengaruhi pembatalan Barang masuk. */
internal fun typeConsequence(type: AdjustType): String? = when (type) {
    AdjustType.OPNAME, AdjustType.CORRECTION ->
        "Barang pecah atau hilang? Pilih Rusak / retur. Kalau dicatat sebagai Opname atau Koreksi, stoknya tidak ikut " +
            "ditarik saat Barang masuk dibatalkan."
    AdjustType.DAMAGE ->
        "Contoh: stok 20, barang masuk 10, pecah 2, sisa 28. Kalau pembelian itu dibatalkan, stok menjadi 18.\n" +
            "Retur ke supplier: stok berkurang, tetapi hutang ke supplier tidak ikut berkurang."
    AdjustType.OPENING -> null
}

internal fun warningText(warning: AdjustWarning, result: AdjustResult): String = when (warning) {
    AdjustWarning.WRONG_UNIT -> "Mungkin salah satuan atau kelebihan nol. Cek lagi jumlahnya."
    AdjustWarning.LARGE_DIFFERENCE -> "Selisihnya besar, cek hitungan lagi."
    AdjustWarning.LARGE_VALUE -> "Selisih ini bernilai ${formatRupiahFull(kotlin.math.abs(result.value ?: 0L))}."
    AdjustWarning.MOSTLY_DAMAGED -> "Lebih dari separuh stok dicatat rusak."
}

/** "Penjualan −2 lembar pada 10.41"; tanggal ditulis bila bukan hari ini. */
internal fun mutationLine(mutation: StockMutation, unit: String, zone: ZoneId, today: LocalDate): String {
    val time = mutationTime(mutation.occurredAt, zone)
    val at = time?.let { " pada " + if (it.toLocalDate() == today) clock(it) else "${formatDateWithYear(it.toLocalDate())}, ${clock(it)}" }
    return "${mutationLabel(mutation.type)} ${mutationChangeText(mutation, unit).replaceFirstChar(Char::lowercase)}${at.orEmpty()}"
}

internal fun clock(time: LocalDateTime): String = "%02d.%02d".format(time.hour, time.minute)

/** Mutasi sesudah [previous]. Nomor urut mutasi sama dengan versi stok sesudahnya, jadi tidak ada yang tertebak. */
internal fun stockChange(previous: StockBasis, position: StockPosition, zone: ZoneId, today: LocalDate): StockChange {
    val since = position.mutations.filter { it.seq > previous.version }.sortedByDescending { it.seq }
    val shown = since.take(MAX_CHANGE_LINES)
    return StockChange(
        previous = previous,
        current = position.quantity,
        lines = shown.map { mutationLine(it, previous.unit, zone, today) },
        hiddenCount = (position.version - previous.version - shown.size).coerceAtLeast(0),
    )
}

private const val MAX_CHANGE_LINES = 5

/** Akibat menyimpan sebelum penjualan offline terkirim, dengan angka barang ini. */
internal fun unsentConsequence(stock: StockBasis, result: AdjustResult, unsent: UnsentSales): String {
    fun text(quantity: BigDecimal) = formatProdukQty(quantity)
    val later = result.after - unsent.quantity
    val ending = if (later.signum() < 0) {
        "Setelah penjualan itu terkirim, stoknya kurang ${text(later.abs())} ${stock.unit}"
    } else {
        "Setelah penjualan itu terkirim, stok menjadi ${formatProdukQtyUnit(later, stock.unit)}"
    }
    return "Stok sistem ${text(result.before)}, terjual offline ${text(unsent.quantity)}, kamu hitung ${text(result.after)}. " +
        "$ending, karena penjualannya dikurangi lagi. Sinkronkan dulu supaya hasil hitungmu yang dipakai."
}

internal fun unsentHeadline(unsent: UnsentSales, unit: String): String =
    "${unsent.saleCount} penjualan barang ini belum terkirim (${formatProdukQtyUnit(unsent.quantity, unit)})"

/** Ke mana pengguna harus pergi supaya penjualannya terkirim; `null` bila cukup menekan Sinkronkan dulu. */
internal fun unsentGuide(unsent: UnsentSales): String? = listOfNotNull(
    "Penjualan itu milik akun kasir, jadi hanya terkirim dari akun itu. Masuk sebagai kasirnya di HP ini, sinkronkan, lalu buka lagi form ini."
        .takeIf { unsent.otherAccountCount > 0 },
    "${unsent.reviewCount} penjualan menunggu keputusanmu di Perlu ditinjau.".takeIf { unsent.reviewCount > 0 },
).joinToString("\n").ifEmpty { null }

internal fun savedMessage(number: String): String =
    if (number.isBlank()) "Penyesuaian tersimpan" else "Penyesuaian tersimpan ($number)"

internal fun loadErrorText(result: RepositoryResult<*>): String = when {
    ServerUnavailabilityClassifier.isServerUnavailable(result) ->
        "Stok butuh internet supaya angkanya pasti. Periksa koneksi, lalu coba lagi."
    result is RepositoryResult.Error -> when (result.code) {
        ApiErrorCodes.PRODUCT_NOT_FOUND, ApiErrorCodes.OUTLET_NOT_FOUND, ApiErrorCodes.NOT_FOUND ->
            "Produk atau outlet tidak ditemukan. Kembali ke Stok, lalu pilih lagi."
        ApiErrorCodes.FORBIDDEN -> "Kamu tidak punya akses untuk menyesuaikan stok."
        else -> waitText(result) ?: result.message.ifBlank { "Stok gagal dimuat. Coba lagi." }
    }
    else -> "Stok gagal dimuat. Coba lagi."
}

internal fun waitText(error: RepositoryResult.Error?): String? = when {
    error?.httpStatus != 429 -> null
    error.retryAfterSeconds != null -> "Terlalu banyak percobaan. Tunggu ${error.retryAfterSeconds} detik, lalu coba lagi."
    else -> "Terlalu banyak percobaan. Tunggu sebentar, lalu coba lagi."
}

/** Penolakan yang tidak ada hubungannya dengan stok yang berubah; dipilih dari kode error. */
internal fun rejectionNotice(error: RepositoryResult.Error): AdjustNotice = AdjustNotice(
    title = "Belum tersimpan",
    message = when (error.code) {
        ApiErrorCodes.STOCK_INSUFFICIENT -> "Stok tidak cukup. Stok terbaru sudah dimuat, periksa lagi jumlahnya."
        ApiErrorCodes.PRODUCT_NOT_FOUND, ApiErrorCodes.OUTLET_NOT_FOUND, ApiErrorCodes.NOT_FOUND ->
            "Produk atau outlet tidak ditemukan. Kembali ke Stok, lalu pilih lagi."
        ApiErrorCodes.FORBIDDEN -> "Kamu tidak punya akses untuk menyesuaikan stok."
        ApiErrorCodes.VALIDATION_ERROR, ApiErrorCodes.INVALID_REQUEST ->
            "Server menolak isiannya. Periksa jumlah, harga beli, tanggal, dan catatan." +
                error.message.takeIf(String::isNotBlank)?.let { " Keterangan server: $it." }.orEmpty()
        else -> waitText(error) ?: error.message.ifBlank { "Coba lagi." }
    },
)
