package id.dagara.app.ui.kasir.shift

import java.math.BigDecimal
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.notifications.NotifKind
import id.dagara.app.ui.components.notifications.Notif
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.cash.CashEntryResult
import id.dagara.app.data.cash.CloseShiftResult
import id.dagara.app.data.cash.OpenShiftResult
import id.dagara.app.data.cash.UncertainCashEntry
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.expectedCash
import id.dagara.app.data.model.isEstimate
import id.dagara.app.data.model.label
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.data.validation.limitChars
import id.dagara.app.ui.kasir.shared.printProblemText
import id.dagara.app.ui.managerapproval.managerApprovalErrorMessage
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Kabar dari luar halaman yang membuat angkanya perlu dibaca ulang. */
internal class KasShiftSignals(
    val offlineStatus: Flow<OfflineStatus>,
    /** Jumlah data di antrean; berubah saat ada yang terkirim. */
    val queuedCount: Flow<Int>,
    val uncertainSaleCount: Flow<Int>,
    /** Cicilan piutang tunai. */
    val uncertainInstallmentCount: Flow<Int>,
)

internal class KasShiftViewModel(
    private val sources: KasShiftSources,
    signals: KasShiftSignals,
    canOpenShift: Boolean,
    /** Satu pilihan untuk semua halaman Kas shift selama aplikasi terbuka. */
    private val areAmountsHidden: MutableStateFlow<Boolean>,
    private val zone: () -> ZoneId,
    private val clockMillis: () -> Long,
    /** Kas masuk atau keluar sudah tercatat; uangnya lewat laci. */
    private val onCashMoved: () -> Unit,
    /** Ada yang baru ditulis ke antrean. */
    private val onQueued: suspend () -> Unit,
    private val printSlip: suspend (CashSession) -> PrinterResult,
) : ViewModel() {
    private val loader = KasShiftLoader(sources)
    private val state = MutableStateFlow(
        KasShiftUiState(canOpenShift = canOpenShift, areAmountsHidden = areAmountsHidden.value, now = Instant.ofEpochMilli(clockMillis()), zone = zone())
    )
    val uiState: StateFlow<KasShiftUiState> = state.asStateFlow()
    private var loadJob: Job? = null

    /** Persetujuan pemilik yang belum terpakai, untuk Coba lagi setelah internet putus. Hanya di memori. */
    private var approvalId: String? = null

    init {
        viewModelScope.launch { areAmountsHidden.collect { hidden -> state.update { it.copy(areAmountsHidden = hidden) } } }
        viewModelScope.launch { signals.uncertainSaleCount.collect { count -> state.update { it.copy(uncertainSaleCount = count) } } }
        viewModelScope.launch { signals.uncertainInstallmentCount.collect { count -> state.update { it.copy(uncertainInstallmentCount = count) } } }
        viewModelScope.launch { signals.offlineStatus.collect(sources.connection::onStatusChanged) }
        viewModelScope.launch {
            combine(signals.queuedCount, signals.offlineStatus) { count, status -> count to status.isServerReachable }
                .distinctUntilChanged().drop(1).collect { if (!state.value.isBusy) load(isQuiet = true) }
        }
        load(isQuiet = false)
    }

    /** Kembali ke halaman ini; shiftnya bisa berubah selama kasir di halaman lain. */
    fun onResume() {
        if (loadJob?.isActive != true && !state.value.isBusy) load(isQuiet = true)
    }

    fun onAction(action: KasShiftAction) {
        when (action) {
            KasShiftAction.Reload -> load(isQuiet = state.value.page !is KasShiftPage.Failed, isAsked = true)
            is KasShiftAction.OpeningCash -> state.update { it.copy(openingCash = rupiahDigits(action.text), error = null) }
            KasShiftAction.OpenShift -> askToOpen()
            KasShiftAction.AskOwnerPin -> askOwnerPin()
            is KasShiftAction.OwnerApproved -> openWithApproval(action.approvalId)
            KasShiftAction.ToggleAmounts -> areAmountsHidden.update { !it }
            KasShiftAction.ShowDetails -> show(KasShiftSheet.Details)
            KasShiftAction.ShowEntry -> showEntry()
            is KasShiftAction.EditEntry -> editSheet<KasShiftSheet.Entry> { copy(form = action.form.cleaned()) }
            KasShiftAction.SaveEntry -> saveEntry()
            KasShiftAction.CheckUncertain -> checkUncertain()
            is KasShiftAction.ShowActivity -> show(KasShiftSheet.Activity(action.key))
            is KasShiftAction.ShowCancel -> show(KasShiftSheet.CancelActivity(action.key))
            is KasShiftAction.CancelReason -> editSheet<KasShiftSheet.CancelActivity> { copy(reason = action.text.limitChars(CANCEL_REASON_LIMIT)) }
            KasShiftAction.CancelActivity -> cancelActivity()
            KasShiftAction.PrintSlip -> print()
            KasShiftAction.CloseShift -> askToClose()
            KasShiftAction.CloseAnyway -> show(KasShiftSheet.Close())
            is KasShiftAction.EditClose -> editSheet<KasShiftSheet.Close> { copy(form = action.form.cleaned()) }
            KasShiftAction.ConfirmClose -> confirmClose()
            KasShiftAction.Answer -> answer()
            KasShiftAction.DismissQuestion -> state.update { it.copy(question = null) }
            KasShiftAction.DismissSheet -> if (!state.value.isBusy) state.update { it.copy(sheet = null, error = null) }
            KasShiftAction.DismissNotice -> state.update { it.copy(notice = null) }
            KasShiftAction.DismissFailure -> state.update { it.copy(failure = null) }
            // Dikerjakan halamannya.
            KasShiftAction.Back, KasShiftAction.CheckFirst, KasShiftAction.SendWhatsApp, KasShiftAction.SetUpPrinter, KasShiftAction.ShowHistory -> Unit
        }
    }

    // region Memuat

    private fun load(isQuiet: Boolean, isAsked: Boolean = false) {
        loadJob?.cancel()
        if (!isQuiet && state.value.running == null) state.update { it.copy(page = KasShiftPage.Loading) }
        loadJob = viewModelScope.launch {
            if (isAsked) sources.connection.checkNow()
            loadNow(isQuiet)
        }
    }

    private suspend fun loadNow(isQuiet: Boolean) {
        val uncertain = sources.recorder.uncertain()
        state.update { it.copy(uncertain = uncertain, now = Instant.ofEpochMilli(clockMillis()), zone = zone()) }
        val refusal = sources.hours?.standingRefusal()
        val isOutsideHours = isOutsideHours()
        state.update { it.copy(shopClosed = refusal?.let { closed -> ShopClosed(closed.nextOpenAt) }, isOutsideHours = isOutsideHours) }
        loader.load(isQuiet).collect { loaded -> show(loaded) }
        val alert = loader.ageAlert(clockMillis())
        state.update { it.copy(ageAlert = alert) }
        refreshResult()
    }

    private fun show(loaded: LoadedPage) = state.update { current ->
        val before = current.running?.localId
        val after = (loaded.page as? KasShiftPage.Running)?.shift?.localId
        // Lembar yang terbuka membahas shift sebelumnya; kasir tidak boleh melanjutkannya ke shift lain.
        val sheet = current.sheet.takeUnless { it.isAboutRunningShift && before != after }
        current.copy(page = loaded.page, isOffline = loaded.isOffline, sheet = sheet, error = current.error.takeIf { sheet == current.sheet })
    }

    /** Selisih yang belum pasti di lembar Shift ditutup menjadi pasti setelah semuanya terkirim. */
    private suspend fun refreshResult() {
        val result = state.value.sheet as? KasShiftSheet.Result ?: return
        if (!result.session.isEstimate) return
        val latest = loader.closedSession(result.localId) ?: return
        state.update { if (it.sheet == result) it.copy(sheet = result.copy(session = latest)) else it }
    }

    // endregion

    // region Buka shift

    private fun askToOpen() {
        val current = state.value
        if (!current.canOpenShift || current.isBusy) return
        val cash = current.openingCash.toLongOrNull() ?: return state.update { it.copy(error = CASH_REQUIRED) }
        if (cash == 0L) state.update { it.copy(question = KasShiftQuestion.OPEN_WITHOUT_CASH) } else openShift(cash)
    }

    private fun askOwnerPin() {
        val current = state.value
        if (!current.canOpenShift || current.isBusy) return
        if (current.openingCash.isEmpty()) return state.update { it.copy(error = CASH_REQUIRED) }
        viewModelScope.launch { sources.hours?.outlet()?.let { show(KasShiftSheet.OwnerApproval(it)) } }
    }

    private fun openWithApproval(id: String) {
        approvalId = id
        state.update { it.copy(sheet = null, error = null) }
        askToOpen()
    }

    private fun openShift(cash: Long) = work {
        val isOffline = sources.connection.isOfflineBeforeSending()
        when (val result = sources.opener.open(sources.cashierId, cash.toBigDecimal(), isOffline, approvalId)) {
            is OpenShiftResult.OnServer -> afterOpening(detail = null)
            is OpenShiftResult.OnPhone -> {
                if (result.isUnreachable) sources.connection.markServerUnreachable()
                onQueued()
                // Kasir harus tahu juga bila internetnya baru putus saat Buka shift ditekan.
                val isOnRecord = result.isUnreachable && isOutsideHours()
                afterOpening(if (isOnRecord) "$OUTSIDE_HOURS_RECORDED. $SENT_LATER" else SENT_LATER)
            }
            is OpenShiftResult.ShopClosed -> state.update { it.copy(shopClosed = ShopClosed(result.nextOpenAt)) }
            is OpenShiftResult.Refused -> {
                val isApprovalRefused = result.code?.startsWith(APPROVAL_CODES, ignoreCase = true) == true
                if (isApprovalRefused) approvalId = null
                val message = if (isApprovalRefused) managerApprovalErrorMessage(result.code.orEmpty(), result.message) else result.message
                state.update { it.copy(error = message) }
            }
        }
    }

    private suspend fun isOutsideHours(): Boolean = sources.hours?.isOutsideHours() == true

    private suspend fun afterOpening(detail: String?) {
        approvalId = null
        state.update { it.copy(openingCash = "", error = null, sheet = null, notice = done("Shift dibuka", detail)) }
        loadNow(isQuiet = false)
    }

    // endregion

    // region Kas masuk, kas keluar, batalkan catatan

    private fun showEntry() {
        if (state.value.uncertain != null) return fail("Periksa dulu catatan yang belum pasti.")
        show(KasShiftSheet.Entry())
    }

    private fun EntryForm.cleaned() = copy(amount = rupiahDigits(amount).trimStart('0'), note = note.limitChars(ENTRY_NOTE_LIMIT))

    private fun saveEntry() {
        val current = state.value
        val form = (current.sheet as? KasShiftSheet.Entry)?.form ?: return
        val shift = current.running ?: return
        if (form.problem(shift.drawerLimit, current.areAmountsHidden) != null) return
        work {
            val isOffline = sources.connection.isOfflineBeforeSending()
            val amount = BigDecimal.valueOf(form.value ?: return@work).toRupiahText()
            val result = sources.recorder.record(shift.localId, form.type, form.value, form.category, form.note.trim(), isOffline)
            val detail = listOf(amount, form.note.trim()).filter(String::isNotEmpty).joinToString(" · ")
            showEntryResult(result, done("${form.type.label} dicatat", detail))
        }
    }

    private fun cancelActivity() {
        val current = state.value
        val sheet = current.sheet as? KasShiftSheet.CancelActivity ?: return
        val activity = current.activity(sheet.key) ?: return
        val shiftId = current.running?.session?.id ?: return
        if (!sheet.reason.isCancelReason || activity.cancelProblem(current.isOffline, current.uncertain != null) != null) return
        work {
            val result = sources.recorder.cancel(shiftId, activity.entry, sheet.reason)
            showEntryResult(result, done("Catatan dibatalkan", sheet.reason.trim()), movesCash = false)
        }
    }

    private fun checkUncertain() {
        val entry = state.value.uncertain ?: return
        work {
            val isCancel = entry.cancels != null
            val done = if (isCancel) done("Catatan dibatalkan", entry.title) else done("Catatan sudah tersimpan", entry.title)
            showEntryResult(sources.recorder.checkAgain(entry), done, movesCash = !isCancel, checked = entry)
        }
    }

    /** Laci dibuka tepat sekali: saat catatannya pasti tersimpan, di server atau di HP. */
    private suspend fun showEntryResult(result: CashEntryResult, done: Notif, movesCash: Boolean = true, checked: UncertainCashEntry? = null) {
        when (result) {
            CashEntryResult.OnServer, is CashEntryResult.OnPhone -> {
                if (movesCash) onCashMoved()
                val isOnPhone = result is CashEntryResult.OnPhone
                if (isOnPhone) {
                    if ((result as CashEntryResult.OnPhone).isUnreachable) sources.connection.markServerUnreachable()
                    onQueued()
                }
                val notice = if (isOnPhone) done.copy(detail = listOfNotNull(done.detail, SENT_LATER).joinToString(" · ")) else done
                state.update { it.copy(sheet = null, error = null, notice = notice) }
            }
            is CashEntryResult.Uncertain -> {
                state.update { it.copy(sheet = null, error = null, uncertain = result.entry) }
                fail(result.message ?: "Belum ada jawaban dari Dagara. Periksa lagi sebelum mencatat ulang.")
            }
            is CashEntryResult.Refused -> {
                val isDrawerShort = result.code == ApiErrorCodes.CASH_DRAWER_INSUFFICIENT
                val reason = if (isDrawerShort && state.value.areAmountsHidden) "Kas di laci tidak cukup." else result.message
                if (checked != null) fail("${checked.title} tidak tersimpan. $reason") else state.update { it.copy(error = reason) }
            }
        }
        loadNow(isQuiet = true)
    }

    // endregion

    // region Tutup shift

    private fun askToClose() {
        val items = state.value.unfinishedItems()
        show(if (items.isEmpty()) KasShiftSheet.Close() else KasShiftSheet.Unfinished(items))
    }

    private fun CloseForm.cleaned() = copy(counted = rupiahDigits(counted), note = note.limitChars(CLOSE_NOTE_LIMIT))

    private fun confirmClose() {
        val form = (state.value.sheet as? KasShiftSheet.Close)?.form ?: return
        val shift = state.value.running ?: return
        if (!form.isReady(shift.session)) return
        if (form.value == 0L) state.update { it.copy(question = KasShiftQuestion.COUNTED_ZERO) } else close(form)
    }

    private fun close(form: CloseForm) = work {
        val before = state.value.running ?: return@work
        val counted = form.value ?: return@work
        val isOffline = sources.connection.isOfflineBeforeSending()
        // Angka yang dilihat kasir saat menghitung harus sama dengan yang ditutup.
        loadNow(isQuiet = true)
        val now = state.value.running?.takeIf { it.localId == before.localId } ?: return@work showClosedElsewhere()
        if (!now.session.hasSameExpectedCash(before.session)) return@work figuresChanged()
        when (val result = sources.closer.close(now.localId, counted.toBigDecimal(), form.note.trim(), isOffline)) {
            is CloseShiftResult.OnServer -> {
                if (result.byOther) {
                    loadNow(isQuiet = true)
                    showClosedElsewhere()
                } else {
                    showResult(now.localId, loader.named(result.session))
                }
            }
            is CloseShiftResult.OnPhone -> {
                if (result.isUnreachable) sources.connection.markServerUnreachable()
                onQueued()
                showResult(now.localId, loader.closedSession(now.localId) ?: now.session)
            }
            is CloseShiftResult.Refused -> state.update { it.copy(error = result.message) }
        }
    }

    private fun figuresChanged() = state.update { it.copy(error = "Kas seharusnya baru saja berubah. Periksa selisihnya, lalu tutup lagi.") }

    private suspend fun showResult(localId: Long, session: CashSession) {
        state.update { it.copy(sheet = KasShiftSheet.Result(localId, session), error = null) }
        loadNow(isQuiet = true)
    }

    /** Pemilik atau HP lain sudah menutupnya; hitungan kasir tidak dipakai. */
    private fun showClosedElsewhere() = state.update {
        val notice = (it.page as? KasShiftPage.Closed)?.last?.closedByOther
        it.copy(
            sheet = notice?.let(KasShiftSheet::ClosedByOther),
            error = null,
            notice = if (notice == null) Notif(NotifKind.TERTAHAN, "Shift sudah ditutup", "Buka shift baru untuk berjualan lagi") else it.notice,
        )
    }

    // endregion

    private fun print() {
        val current = state.value
        val session = (current.sheet as? KasShiftSheet.Result)?.session ?: current.running?.session ?: return
        if (current.isPrinting) return
        state.update { it.copy(isPrinting = true, failure = null) }
        viewModelScope.launch {
            val result = printSlip(session)
            val reason = (result as? PrinterResult.Error)?.reason
            state.update { it.copy(isPrinting = false, question = if (reason == PrinterErrorReason.NOT_CONFIGURED) KasShiftQuestion.PRINTER_NOT_SET else it.question) }
            if (reason != null && reason != PrinterErrorReason.NOT_CONFIGURED) fail(printProblemText(reason))
        }
    }

    private fun answer() {
        val question = state.value.question
        state.update { it.copy(question = null) }
        when (question) {
            KasShiftQuestion.OPEN_WITHOUT_CASH -> openShift(0)
            KasShiftQuestion.COUNTED_ZERO -> (state.value.sheet as? KasShiftSheet.Close)?.let { close(it.form) }
            KasShiftQuestion.PRINTER_NOT_SET, null -> Unit
        }
    }

    /** Ditandai sebelum dijalankan, jadi dua ketukan beruntun hanya bekerja sekali. */
    private fun work(block: suspend () -> Unit) {
        if (state.value.isBusy) return
        state.update { it.copy(isBusy = true, error = null, failure = null) }
        loadJob?.cancel()
        viewModelScope.launch {
            try {
                block()
            } finally {
                state.update { it.copy(isBusy = false) }
            }
        }
    }

    private fun show(sheet: KasShiftSheet) = state.update { if (it.isBusy) it else it.copy(sheet = sheet, error = null) }

    private inline fun <reified T : KasShiftSheet> editSheet(edit: T.() -> KasShiftSheet) = state.update { current ->
        val sheet = current.sheet as? T
        if (sheet == null || current.isBusy) current else current.copy(sheet = sheet.edit(), error = null)
    }

    private fun fail(text: String) = state.update { it.copy(failure = text) }

    private fun done(title: String, detail: String?) = Notif(NotifKind.BERHASIL, title, detail)

    private companion object {
        const val SENT_LATER = "Akan dikirim saat ada internet"
        const val OUTSIDE_HOURS_RECORDED = "Di luar jam buka, dicatat untuk pemilik"
        const val CASH_REQUIRED = "Isi dulu uang awal di laci."
        const val APPROVAL_CODES = "MANAGER_APPROVAL"
    }
}

private fun CashSession.hasSameExpectedCash(other: CashSession): Boolean {
    val mine = expectedCash
    val theirs = other.expectedCash
    return if (mine == null || theirs == null) mine == theirs else mine.compareTo(theirs) == 0
}

private val KasShiftSheet?.isAboutRunningShift: Boolean
    get() = this != null && this !is KasShiftSheet.Result && this !is KasShiftSheet.ClosedByOther
