package id.dagara.app.ui.kasharian.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionAdjustment
import id.dagara.app.data.model.isCashUncounted
import id.dagara.app.ui.kasharian.formatRelativeDateTime
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.shared.DetailSectionBlock
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import java.math.BigDecimal
import java.time.LocalDate

/** Penjelasan shift susulan dan uang yang belum dihitung; tidak tampil pada shift biasa. */
@Composable
internal fun ShiftRecoveredNotice(session: CashSession, colors: DagaraColorTokens) {
    if (!session.isRecovered && !session.isCashUncounted) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.latarKuning)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("detail-shift-recovered"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(KeuanganIcons.Info, contentDescription = null, tint = colors.teksPeringatan, modifier = Modifier.padding(top = 1.dp).size(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (session.isRecovered) {
                Text("Shift susulan", style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teksPeringatan))
                Text(
                    "Dibuat saat kamu menerima data offline dari shift yang tidak ada di server.",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teks),
                )
            }
            if (session.isCashUncounted) {
                Text(
                    "Uang di shift ini belum dihitung, jadi selisihnya belum diketahui.",
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teks),
                )
            }
        }
    }
}

/** Kas seharusnya bisa berubah setelah tutup shift karena data offline datang terlambat. Uang yang dihitung tidak berubah. */
@Composable
internal fun ShiftChangesSection(
    session: CashSession,
    hasFailed: Boolean,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
) {
    val changes = session.adjustmentsAfterClose.orEmpty()
    if (changes.isEmpty() && !hasFailed) return
    val gutter = if (isTablet) 16.dp else 0.dp
    DetailSectionBlock(title = "Perubahan setelah shift ditutup", isTablet = isTablet, colors = colors) {
        if (changes.isEmpty()) {
            Text(
                "Belum bisa dimuat. Tutup lalu buka lagi shift ini untuk mencoba lagi.",
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                modifier = Modifier.padding(horizontal = gutter, vertical = 11.dp).testTag("detail-shift-changes-failed"),
            )
            return@DetailSectionBlock
        }
        changes.forEachIndexed { index, change ->
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis, modifier = Modifier.padding(horizontal = gutter))
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = 11.dp).testTag("detail-shift-change-$index"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(shiftChangeTitle(change), style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks))
                Text(
                    listOfNotNull(formatRelativeDateTime(change.changedAt, today), change.actorName).joinToString(" · "),
                    style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                )
                shiftChangeLines(change, showDifference = !session.isCashUncounted).forEach {
                    Text(it, style = keuanganTextStyle(13.sp, 18.sp, color = colors.teks, tabularNumbers = true))
                }
            }
        }
    }
}

internal fun shiftChangeTitle(change: CashSessionAdjustment): String = when (change.trigger) {
    "checkout_sync" -> "Penjualan offline masuk"
    "expense_sync" -> "Pengeluaran offline masuk"
    "cash_in_sync" -> "Kas masuk offline masuk"
    "receivable_payment" -> "Cicilan piutang menyusul"
    else -> "Kas seharusnya dihitung ulang"
}

internal fun shiftChangeLines(change: CashSessionAdjustment, showDifference: Boolean): List<String> = buildList {
    add("Kas seharusnya ${formatRupiahFull(change.expectedCashBefore.toLong())} menjadi ${formatRupiahFull(change.expectedCashAfter.toLong())}")
    if (showDifference) add("Selisih ${signed(change.differenceBefore)} menjadi ${signed(change.differenceAfter)}")
}

private fun signed(amount: BigDecimal): String {
    val value = amount.toLong()
    return when {
        value < 0L -> "−${formatRupiahFull(-value)}"
        value > 0L -> "+${formatRupiahFull(value)}"
        else -> formatRupiahFull(0L)
    }
}
