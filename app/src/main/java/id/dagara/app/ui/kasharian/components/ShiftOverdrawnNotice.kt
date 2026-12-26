package id.dagara.app.ui.kasharian.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import id.dagara.app.data.model.OverdrawnExpense
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Kas keluar offline yang melebihi uang yang tercatat di laci saat itu. Tidak tampil bila tidak ada. */
@Composable
internal fun ShiftOverdrawnNotice(expenses: List<OverdrawnExpense>, colors: DagaraColorTokens) {
    if (expenses.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.latarKuning)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("detail-shift-overdrawn"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(KeuanganIcons.Alert, contentDescription = null, tint = colors.teksPeringatan, modifier = Modifier.padding(top = 1.dp).size(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Kas keluar melebihi uang di laci", style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teksPeringatan))
            expenses.forEach { Text(overdrawnExpenseText(it), style = keuanganTextStyle(13.sp, 18.sp, color = colors.teks, tabularNumbers = true)) }
            Text(
                "Biasanya ada uang masuk yang belum tercatat. Tanyakan ke kasir.",
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teks),
            )
        }
    }
}

internal fun overdrawnExpenseText(expense: OverdrawnExpense): String =
    "${expense.expenseNumber} · ${formatRupiahFull(expense.amount.toLong())}, lebih ${formatRupiahFull(expense.shortfall.toLong())} dari uang yang tercatat"
