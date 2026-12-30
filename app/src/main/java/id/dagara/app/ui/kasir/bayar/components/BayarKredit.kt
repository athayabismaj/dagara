package id.dagara.app.ui.kasir.bayar.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import id.dagara.app.ui.components.window.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.checkout.CheckoutUiState
import id.dagara.app.ui.checkout.CreditStatus
import id.dagara.app.ui.checkout.PaymentMethod
import id.dagara.app.ui.checkout.amountTendered
import id.dagara.app.ui.checkout.dpQuickAmounts
import id.dagara.app.ui.checkout.dueDate
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.bayar.BatasKredit
import id.dagara.app.ui.kasir.bayar.BayarActions
import id.dagara.app.ui.kasir.keranjang.components.KeranjangCustomerCard
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.produk.shared.ProdukSegmented
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Seluruh tagihan menjadi piutang. */
@Composable
internal fun BayarTempo(state: CheckoutUiState, credit: BatasKredit?, enabled: Boolean, actions: BayarActions, colors: DagaraColorTokens) {
    CustomerAndCredit(state, credit, enabled, actions, colors)
    DueDateField("Jatuh tempo", state, enabled, actions.onDueDateChosen, colors)
}

/** Sebagian dibayar sekarang, sisanya menjadi piutang. */
@Composable
internal fun BayarDp(state: CheckoutUiState, credit: BatasKredit?, enabled: Boolean, actions: BayarActions, colors: DagaraColorTokens) {
    CustomerAndCredit(state, credit, enabled, actions, colors)
    BayarField("Jumlah DP", colors) {
        RupiahField(state.amountPaidInput, actions.onAmountChanged, "Jumlah DP", "bayar-dp-jumlah", enabled, colors)
        val amounts = dpQuickAmounts(state.finalTotal.toLong())
        if (amounts.isNotEmpty()) {
            BayarChoices(
                amounts.map { (percent, amount) ->
                    BayarChoice("$percent%", state.amountTendered().compareTo(amount.toBigDecimal()) == 0, "bayar-dp-$percent") {
                        actions.onAmountChanged(amount.toString())
                    }
                },
                enabled,
                colors,
            )
        }
    }
    BayarField("DP diterima lewat", colors) {
        ProdukSegmented(
            options = listOf(PaymentMethod.TUNAI to "Tunai", PaymentMethod.TRANSFER to "Transfer"),
            selected = state.dpMethod,
            enabled = enabled,
            colors = colors,
            testTag = "bayar-dp-lewat",
            onSelect = actions.onDpMethodChosen,
        )
    }
    if (state.dpMethod == PaymentMethod.TRANSFER) BayarTransfer(state, enabled, actions, colors)
    DueDateField("Jatuh tempo sisanya", state, enabled, actions.onDueDateChosen, colors)
}

@Composable
private fun CustomerAndCredit(state: CheckoutUiState, credit: BatasKredit?, enabled: Boolean, actions: BayarActions, colors: DagaraColorTokens) {
    BayarField("Pelanggan", colors) {
        KeranjangCustomerCard(state.selectedCustomer, actions.onPickCustomer, colors, Modifier.testTag("bayar-pelanggan"), isInset = true, enabled = enabled)
    }
    if (credit != null) CreditCard(credit, colors)
}

@Composable
private fun CreditCard(credit: BatasKredit, colors: DagaraColorTokens) {
    val accent = when (credit.status) {
        CreditStatus.FINE -> colors.teks
        CreditStatus.EXCEEDED -> colors.teksPeringatan
        CreditStatus.REFUSED -> colors.merah
    }
    val small = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua, tabularNumbers = true)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (credit.status == CreditStatus.FINE) colors.garis else accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("bayar-batas-kredit"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Sisa batas kredit",
                style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
                modifier = Modifier.weight(1f),
            )
            Text(
                credit.left.toRupiahText(),
                style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = accent, tabularNumbers = true),
            )
        }
        Text(credit.detail, style = small)
        Text(credit.dataTime, style = small, modifier = Modifier.testTag("bayar-batas-kredit-waktu"))
        credit.note?.let { note ->
            Row(
                modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(KeuanganIcons.Info, contentDescription = null, tint = accent, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                Text(note, style = small.copy(color = accent), modifier = Modifier.testTag("bayar-batas-kredit-sebab"))
            }
        }
    }
}

/** Tanggal yang akan tersimpan, dan tiga pilihan cepat yang dihitung dari hari ini. */
@Composable
private fun DueDateField(title: String, state: CheckoutUiState, enabled: Boolean, onChosen: (LocalDate) -> Unit, colors: DagaraColorTokens) {
    val today = state.businessToday ?: return
    val due = state.dueDate ?: return
    var isPicking by rememberSaveable { mutableStateOf(false) }
    BayarField(title, colors) {
        Surface(
            onClick = { isPicking = true },
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            color = colors.disentuh,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$title ${due.longText()}, ubah" }.testTag("bayar-jatuh-tempo"),
        ) {
            Row(modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    due.longText(),
                    style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks, tabularNumbers = true),
                    modifier = Modifier.weight(1f),
                )
                Icon(KeuanganIcons.Calendar, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp))
            }
        }
        BayarChoices(
            listOf(7L, 14L, 30L).map { days ->
                val date = today.plusDays(days)
                BayarChoice("$days hari", due == date, "bayar-tempo-$days") { onChosen(date) }
            },
            enabled,
            colors,
        )
    }
    if (isPicking) {
        DueDateDialog(due, earliest = today.plusDays(1), onDismiss = { isPicking = false }, colors = colors) { date ->
            isPicking = false
            onChosen(date)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DueDateDialog(initial: LocalDate, earliest: LocalDate, onDismiss: () -> Unit, colors: DagaraColorTokens, onChosen: (LocalDate) -> Unit) {
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = initial.toPickerMillis(),
        yearRange = earliest.year..earliest.year + LONGEST_TERM_YEARS,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= earliest.toPickerMillis()
            override fun isSelectableYear(year: Int) = year >= earliest.year
        },
    )
    val picked = picker.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
    val style = DatePickerDefaults.colors(
        containerColor = colors.permukaan,
        titleContentColor = colors.teksKedua,
        headlineContentColor = colors.teks,
        weekdayContentColor = colors.teksKedua,
        navigationContentColor = colors.teks,
        yearContentColor = colors.teks,
        currentYearContentColor = colors.hijau,
        selectedYearContentColor = colors.teksTombolHijau,
        selectedYearContainerColor = colors.tombolHijau,
        dayContentColor = colors.teks,
        disabledDayContentColor = colors.teksContoh,
        selectedDayContentColor = colors.teksTombolHijau,
        selectedDayContainerColor = colors.tombolHijau,
        todayContentColor = colors.hijau,
        todayDateBorderColor = colors.hijau,
        dividerColor = colors.garis,
    )
    val button = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.tautan)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = style,
        confirmButton = {
            TextButton(onClick = { picked?.let(onChosen) }, enabled = picked != null && picked >= earliest) { Text("Pilih", style = button) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", style = button.copy(color = colors.teks)) } },
    ) {
        DatePicker(state = picker, colors = style, showModeToggle = false)
    }
}

private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** "9 Januari 2027". */
private fun LocalDate.longText(): String = format(LongDate)

private val LongDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("id-ID"))

/** Batas server 3.650 hari. */
private const val LONGEST_TERM_YEARS = 9
