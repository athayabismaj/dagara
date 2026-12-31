package id.dagara.app.ui.kasir.shift

import id.dagara.app.ui.components.notifications.Notif
import androidx.compose.runtime.Immutable
import id.dagara.app.data.cash.CashEntryCategories
import id.dagara.app.data.cash.LastShift
import id.dagara.app.data.cash.ShiftActivity
import id.dagara.app.data.cash.ShiftActivityStatus
import id.dagara.app.data.cash.ShiftClosedByOther
import id.dagara.app.data.cash.UncertainCashEntry
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.UnsentShiftData
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import id.dagara.app.data.validation.charCount
import id.dagara.app.ui.common.parseWholeRupiahInput
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.kasir.jual.shortTimeText
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val ENTRY_NOTE_LIMIT = 80
internal const val CLOSE_NOTE_LIMIT = 120
internal const val CANCEL_REASON_LIMIT = 1_000
internal const val CANCEL_REASON_MINIMUM = 5

/** Shift yang sedang berjalan dengan semua yang ditampilkan halamannya. */
@Immutable
internal data class RunningShift(
    val localId: Long,
    val session: CashSession,
    val activities: List<ShiftActivity>,
    /** Kas keluar paling banyak sebesar ini; `null` bila server yang memeriksanya. */
    val drawerLimit: Long?,
    val unsent: UnsentShiftData = UnsentShiftData(),
    val inReview: UnsentShiftData = UnsentShiftData(),
    /** Daftar aktivitas dari server gagal dimuat; yang tampil adalah yang terakhir tersimpan. */
    val isActivityStale: Boolean = false,
    /** Sudah dicoba dicocokkan dan belum berhasil. */
    val hasMatchingFailed: Boolean = false,
)

@Immutable
internal sealed interface KasShiftPage {
    data object Loading : KasShiftPage

    /** Belum tentu tidak ada shift, jadi Buka shift tidak ditawarkan. */
    data class Failed(val message: String) : KasShiftPage
    data class Closed(val last: LastShift?) : KasShiftPage
    data class Running(val shift: RunningShift) : KasShiftPage
}

@Immutable
internal data class EntryForm(
    val type: CashMovementType = CashMovementType.CASH_OUT,
    val amount: String = "",
    val category: String = CashEntryCategories.CASH_OUT.first(),
    val note: String = "",
) {
    val value: Long get() = amount.toLongOrNull() ?: 0L

    fun withType(type: CashMovementType) = if (type == this.type) this else copy(type = type, category = categoriesOf(type).first())
}

internal fun categoriesOf(type: CashMovementType): List<String> =
    if (type == CashMovementType.CASH_IN) CashEntryCategories.CASH_IN else CashEntryCategories.CASH_OUT

@Immutable
internal data class CloseForm(val counted: String = "", val note: String = "") {
    /** Kosong bukan 0. */
    val value: Long? get() = counted.toLongOrNull()
}

/** Satu hal yang belum beres sebelum shift ditutup. */
@Immutable
internal data class UnfinishedItem(val kind: Kind, val title: String, val message: String) {
    enum class Kind { CASH_ENTRY, SALE, INSTALLMENT, NOT_SENT, IN_REVIEW }
}

@Immutable
internal sealed interface KasShiftSheet {
    data object Details : KasShiftSheet
    data class Entry(val form: EntryForm = EntryForm()) : KasShiftSheet
    data class Activity(val key: String) : KasShiftSheet
    data class CancelActivity(val key: String, val reason: String = "") : KasShiftSheet
    data class Unfinished(val items: List<UnfinishedItem>) : KasShiftSheet
    data class Close(val form: CloseForm = CloseForm()) : KasShiftSheet

    /** Shift baru saja ditutup dari layar ini. */
    data class Result(val localId: Long, val session: CashSession) : KasShiftSheet

    /** Kasir menekan Tutup shift, ternyata sudah ditutup orang lain. */
    data class ClosedByOther(val notice: ShiftClosedByOther) : KasShiftSheet

    /** PIN pemilik untuk membuka shift di luar jam buka [outletId]. */
    data class OwnerApproval(val outletId: String) : KasShiftSheet
}

/** Server menolak membuka shift karena toko sedang tutup. [nextOpenAt] `null`: belum ada jadwal buka. */
@Immutable
internal data class ShopClosed(val nextOpenAt: Instant?)

/** Pertanyaan pendek di atas layar. */
internal enum class KasShiftQuestion { OPEN_WITHOUT_CASH, COUNTED_ZERO, PRINTER_NOT_SET }

@Immutable
internal data class KasShiftUiState(
    val page: KasShiftPage = KasShiftPage.Loading,
    val canOpenShift: Boolean = true,
    val isOffline: Boolean = false,
    val isBusy: Boolean = false,
    val isPrinting: Boolean = false,
    val areAmountsHidden: Boolean = false,
    val openingCash: String = "",
    val shopClosed: ShopClosed? = null,
    /** Di luar jam buka menurut data terakhir di HP ini. */
    val isOutsideHours: Boolean = false,
    val isPastClosing: Boolean = false,
    /** Kiriman kas yang jawabannya hilang. */
    val uncertain: UncertainCashEntry? = null,
    val uncertainSaleCount: Int = 0,
    val uncertainInstallmentCount: Int = 0,
    val ageAlert: OfflineSessionAgeAlert? = null,
    val sheet: KasShiftSheet? = null,
    val question: KasShiftQuestion? = null,
    /** Galat isian di lembar yang terbuka, atau di Buka shift bila tidak ada lembar. */
    val error: String? = null,
    /** Pop up notif yang belum dikirim ke layar. */
    val notice: Notif? = null,
    /** Kegagalan yang menetap di halaman sampai ditutup atau dicoba lagi. */
    val failure: String? = null,
    val now: Instant = Instant.EPOCH,
    val zone: ZoneId = ZoneId.of("Asia/Jakarta"),
) {
    val running: RunningShift? get() = (page as? KasShiftPage.Running)?.shift

    fun activity(key: String): ShiftActivity? = running?.activities?.firstOrNull { it.key == key }
}

internal sealed interface KasShiftAction {
    data object Back : KasShiftAction
    data object Reload : KasShiftAction
    data class OpeningCash(val text: String) : KasShiftAction
    data object OpenShift : KasShiftAction
    data object AskOwnerPin : KasShiftAction

    /** PIN pemilik benar; shift langsung dibuka dengan persetujuan ini. */
    data class OwnerApproved(val approvalId: String) : KasShiftAction
    data object ToggleAmounts : KasShiftAction
    data object ShowDetails : KasShiftAction
    data object ShowEntry : KasShiftAction
    data class EditEntry(val form: EntryForm) : KasShiftAction
    data object SaveEntry : KasShiftAction
    data object CheckUncertain : KasShiftAction
    data class ShowActivity(val key: String) : KasShiftAction
    data class ShowCancel(val key: String) : KasShiftAction
    data class CancelReason(val text: String) : KasShiftAction
    data object CancelActivity : KasShiftAction
    data object PrintSlip : KasShiftAction
    data object SetUpPrinter : KasShiftAction
    data object ShowHistory : KasShiftAction
    data object CloseShift : KasShiftAction
    data object CloseAnyway : KasShiftAction
    data object CheckFirst : KasShiftAction
    data class EditClose(val form: CloseForm) : KasShiftAction
    data object ConfirmClose : KasShiftAction
    data object SendWhatsApp : KasShiftAction
    data object Answer : KasShiftAction
    data object DismissQuestion : KasShiftAction
    data object DismissSheet : KasShiftAction
    data object DismissNotice : KasShiftAction
    data object DismissFailure : KasShiftAction
}

/** "Rp 1.506.000", atau "Rp •••••" selama ikon mata tertutup. */
internal fun amountText(amount: BigDecimal, isHidden: Boolean): String = if (isHidden) HIDDEN_AMOUNT else amount.toRupiahText()

internal const val HIDDEN_AMOUNT = "Rp •••••"

/** Isian rupiah tanpa titik. Yang ditempel seperti "20.000" atau "20.000,00" tetap terbaca 20000, bukan 2000000. */
internal fun rupiahDigits(text: String): String =
    (parseWholeRupiahInput(text)?.toBigInteger()?.toString() ?: text.substringBefore(',').filter(Char::isDigit)).take(RUPIAH_DIGIT_LIMIT)

private const val RUPIAH_DIGIT_LIMIT = 12

internal fun Long.asRupiah(): String = toBigDecimal().toRupiahText()

internal fun String.toInstantOrNull(): Instant? = runCatching { OffsetDateTime.parse(this).toInstant() }.getOrNull()

/** "SHF-… · Mulai 07.30", dengan tanggal bila bukan hari ini. */
internal fun CashSession.startedText(now: Instant, zone: ZoneId): String = listOfNotNull(
    sessionNumber?.takeIf(String::isNotBlank) ?: "Belum terkirim",
    openedAt.toInstantOrNull()?.let { "Mulai ${it.shortTimeText(now, zone)}" },
).joinToString(" · ")

/** "18 Des" bila shiftnya dibuka sebelum hari ini. */
internal fun CashSession.staleDate(now: Instant, zone: ZoneId): String? {
    val opened = openedAt.toInstantOrNull()?.atZone(zone)?.toLocalDate() ?: return null
    return opened.takeIf { it < now.atZone(zone).toLocalDate() }?.format(DAY)
}

/** "hari ini, 09.42", "kemarin, 21.05", atau "18 Des, 09.42". */
internal fun Instant.dayTimeText(now: Instant, zone: ZoneId): String {
    val time = atZone(zone)
    val today: LocalDate = now.atZone(zone).toLocalDate()
    val day = when (time.toLocalDate()) {
        today -> "hari ini"
        today.minusDays(1) -> "kemarin"
        else -> time.format(DAY)
    }
    return "$day, ${time.format(TIME)}"
}

private val INDONESIAN: Locale = Locale.forLanguageTag("id-ID")
private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", INDONESIAN)
private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH.mm", INDONESIAN)

/** "Ditutup Budi hari ini, 21.05." */
internal fun ShiftClosedByOther.closedText(now: Instant, zone: ZoneId): String =
    "Ditutup ${closedBy ?: "orang lain"}" + closedAt?.let { " ${Instant.ofEpochMilli(it).dayTimeText(now, zone)}" }.orEmpty() + "."

internal fun ShiftClosedByOther.text(now: Instant, zone: ZoneId): String =
    closedText(now, zone) + if (isCashUncounted) " Uang di laci belum dihitung." else ""

/** Yang harus dilihat kasir sebelum menutup shift; kosong bila semuanya beres. */
internal fun KasShiftUiState.unfinishedItems(): List<UnfinishedItem> {
    val shift = running ?: return emptyList()
    return listOfNotNull(
        uncertain?.let {
            UnfinishedItem(UnfinishedItem.Kind.CASH_ENTRY, "${it.title} belum pasti", listOf(it.category, amountText(it.amount.toBigDecimal(), areAmountsHidden)).joinToString(" · "))
        },
        uncertainSaleCount.takeIf { it > 0 }?.let {
            UnfinishedItem(UnfinishedItem.Kind.SALE, "$it penjualan belum pasti", "Bila ternyata belum tersimpan, pesanannya tetap ada di Transaksi diparkir.")
        },
        uncertainInstallmentCount.takeIf { it > 0 }?.let {
            UnfinishedItem(UnfinishedItem.Kind.INSTALLMENT, "$it cicilan piutang tunai belum pasti", "Uangnya masuk shift ini hanya bila dipastikan sebelum shift ditutup.")
        },
        shift.unsent.text()?.let { UnfinishedItem(UnfinishedItem.Kind.NOT_SENT, "$it belum terkirim", "Terkirim sendiri setelah online dan tetap masuk shift ini.") },
        shift.inReview.text()?.let { UnfinishedItem(UnfinishedItem.Kind.IN_REVIEW, "$it menunggu pemilik", "Masuk shift ini setelah pemilik menerimanya.") },
    )
}

/** Sebab tombol Simpan di Kas masuk/keluar mati; tulisan kosong berarti belum diisi. */
internal fun EntryForm.problem(limit: Long?, isHidden: Boolean): String? = when {
    value <= 0 -> ""
    type == CashMovementType.CASH_OUT && limit != null && value > limit -> if (isHidden) "Melebihi kas di laci" else "Kas di laci hanya ${limit.asRupiah()}"
    else -> null
}

/** `null` selama kas dihitung kosong atau kas seharusnya belum pasti. */
internal fun CloseForm.difference(expected: BigDecimal?): BigDecimal? = value?.let { counted -> expected?.let { counted.toBigDecimal() - it } }

internal fun CloseForm.needsReason(expected: BigDecimal?): Boolean = difference(expected)?.let { it.signum() != 0 } == true

internal fun CloseForm.isReady(session: CashSession): Boolean = value != null && (!needsReason(session.expectedCash) || note.isNotBlank())

internal val String.isCancelReason: Boolean get() = trim().charCount() >= CANCEL_REASON_MINIMUM

/** Sebab catatan ini belum bisa dibatalkan; `null` bila bisa. */
internal fun ShiftActivity.cancelProblem(isOffline: Boolean, isChecking: Boolean): String? = when {
    status == ShiftActivityStatus.NOT_SENT -> "Bisa dibatalkan setelah terkirim."
    status == ShiftActivityStatus.IN_REVIEW -> "Menunggu diperiksa pemilik."
    isOffline -> "Sambungkan internet untuk membatalkan."
    isChecking -> "Periksa dulu catatan yang belum pasti."
    else -> null
}
