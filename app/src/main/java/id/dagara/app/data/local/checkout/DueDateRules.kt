package id.dagara.app.data.local.checkout

import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal const val DUE_DATE_IN_PAST_MESSAGE = "Jatuh tempo harus setelah hari ini"
internal const val MAX_TERM_DAYS = 3650L

/** `false`: server pasti menolaknya, jadi tidak boleh dikirim. */
internal fun isDueDateAllowed(dueDate: LocalDate, issuedOn: LocalDate): Boolean =
    ChronoUnit.DAYS.between(issuedOn, dueDate) in 1..MAX_TERM_DAYS

/** Server menyimpan tanggal nota (menurut zona usaha) ditambah angka ini. */
internal fun dueDays(dueDate: LocalDate, issuedOn: LocalDate): Int = ChronoUnit.DAYS.between(issuedOn, dueDate).toInt()
