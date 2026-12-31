package id.dagara.app.ui.kasir.shift.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.cash.ShiftActivity
import id.dagara.app.data.cash.ShiftActivityStatus
import id.dagara.app.data.cash.UncertainCashEntry
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.isEstimate
import id.dagara.app.data.model.isMatching
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.components.OfflineSessionAgeBanner
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.shortTimeText
import id.dagara.app.ui.kasir.shift.KasShiftAction
import id.dagara.app.ui.kasir.shift.KasShiftUiState
import id.dagara.app.ui.kasir.shift.PAST_CLOSING_TEXT
import id.dagara.app.ui.kasir.shift.RunningShift
import id.dagara.app.ui.kasir.shift.amountText
import id.dagara.app.ui.kasir.shift.staleDate
import id.dagara.app.ui.kasir.shift.startedText
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.Instant

/** Kiri di tablet, atas di HP: pengingat, kas di laci, dan dua tombolnya. */
@Composable
internal fun ShiftSummary(state: KasShiftUiState, shift: RunningShift, isTablet: Boolean, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    val session = shift.session
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ShiftWarnings(state, colors, onAction)
        val staleDate = session.staleDate(state.now, state.zone)
        staleDate?.let {
            ShiftNotice(KeuanganIcons.Alert, "Shift $it belum ditutup", "Hitung uang di laci, lalu tutup shift ini supaya penjualan hari ini masuk shift baru.", "kas-shift-lama", colors)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(6.dp).background(colors.hijau, CircleShape))
                    Text("Shift berjalan", maxLines = 1, style = smallStyle(colors).copy(color = colors.hijau, fontWeight = FontWeight.SemiBold))
                }
                Text(
                    session.startedText(state.now, state.zone),
                    textAlign = TextAlign.End,
                    style = smallStyle(colors).copy(fontSize = 12.sp),
                    modifier = Modifier.weight(1f).testTag("kas-shift-nomor"),
                )
            }
            // Pengingat "Shift 18 Des belum ditutup" sudah menyuruh hal yang sama.
            if (state.isPastClosing && staleDate == null) {
                Text(PAST_CLOSING_TEXT, style = smallStyle(colors), modifier = Modifier.padding(horizontal = 4.dp).testTag("kas-shift-lewat-tutup"))
            }
        }
        DrawerHero(state, shift, colors, onAction)
        EstimateNotice(session, shift.hasMatchingFailed, state.zone, isTablet, colors) { onAction(KasShiftAction.Reload) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShiftButton(KasShiftIcons.UpDown, "Kas masuk/keluar", "kas-shift-catat", colors, Modifier.weight(1.35f)) { onAction(KasShiftAction.ShowEntry) }
            ShiftButton(KeuanganIcons.Printer, "Cetak slip", "kas-shift-cetak", colors, Modifier.weight(1f), isBusy = state.isPrinting) { onAction(KasShiftAction.PrintSlip) }
        }
    }
}

/** Yang tetap harus terlihat juga saat shift belum dibuka. */
@Composable
internal fun ShiftWarnings(state: KasShiftUiState, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    state.ageAlert?.let { OfflineSessionAgeBanner(it) }
    state.uncertain?.let { UncertainEntryNotice(it, state, colors) { onAction(KasShiftAction.CheckUncertain) } }
}

@Composable
private fun UncertainEntryNotice(entry: UncertainCashEntry, state: KasShiftUiState, colors: DagaraColorTokens, onCheck: () -> Unit) {
    val details = listOf(amountText(entry.amount.toBigDecimal(), state.areAmountsHidden), entry.category, Instant.ofEpochMilli(entry.sentAt).shortTimeText(state.now, state.zone))
    ShiftNotice(
        KeuanganIcons.Alert,
        "${entry.title} belum pasti",
        details.joinToString(" · ") + "\nPeriksa lagi, jangan dicatat ulang.",
        "kas-shift-belum-pasti",
        colors,
        actionLabel = if (state.isBusy) "Memeriksa…" else "Periksa lagi",
        isActionEnabled = !state.isBusy,
        onAction = onCheck,
    )
}

@Composable
private fun DrawerHero(state: KasShiftUiState, shift: RunningShift, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    val session = shift.session
    val isHidden = state.areAmountsHidden
    Column(modifier = Modifier.padding(horizontal = 4.dp)) {
        // Nominalnya turun ke baris sendiri bila tidak muat; angka kas tidak boleh terpotong.
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (session.isEstimate) "Perkiraan kas" else "Estimasi kas di laci", style = titleStyle(colors))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Switch) { onAction(KasShiftAction.ToggleAmounts) }
                        .semantics { contentDescription = "Sembunyikan angka"; stateDescription = if (isHidden) "Aktif" else "Tidak aktif" }
                        .testTag("kas-shift-mata"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (isHidden) OwnerIcons.EyeOff else OwnerIcons.Eye, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(18.dp))
                }
            }
            val size = if (session.isMatching) 17.sp else 22.sp
            Text(
                session.expectedText(isHidden),
                style = berandaTextStyle(fontSize = size, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
                modifier = Modifier.align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite }.testTag("kas-shift-angka"),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOfNotNull(
                    session.totalSales?.let { "Omzet ${amountText(it, isHidden)}" } ?: "Omzet belum termuat",
                    session.transactionCount?.let { "$it transaksi" },
                ).joinToString(" · "),
                style = smallStyle(colors),
                modifier = Modifier.weight(1f).testTag("kas-shift-omzet"),
            )
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { onAction(KasShiftAction.ShowDetails) }
                    .padding(start = 8.dp)
                    .testTag("kas-shift-rincian"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Rincian", style = smallStyle(colors).copy(fontWeight = FontWeight.SemiBold))
                Icon(OwnerIcons.ChevronRight, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun ShiftButton(
    icon: ImageVector, label: String, testTag: String, colors: DagaraColorTokens, modifier: Modifier, isBusy: Boolean = false, onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = !isBusy,
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.heightIn(min = 48.dp).testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            if (isBusy) CircularProgressIndicator(color = colors.teksKedua, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            else Icon(icon, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp))
            Text(label, style = titleStyle(colors), textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun ShiftActivities(state: KasShiftUiState, shift: RunningShift, colors: DagaraColorTokens, onAction: (KasShiftAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Aktivitas kas shift ini", colors)
        if (shift.isActivityStale) {
            ShiftNotice(
                KeuanganIcons.Alert, "Aktivitas belum bisa dimuat", "Yang tampil adalah catatan terakhir di perangkat ini.", "kas-shift-aktivitas-gagal", colors,
                actionLabel = "Coba lagi", onAction = { onAction(KasShiftAction.Reload) },
            )
        }
        if (shift.activities.isEmpty() && !shift.isActivityStale) {
            ShiftCard(colors, Modifier.testTag("kas-shift-aktivitas-kosong")) {
                Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircleIcon(KasShiftIcons.UpDown, 44, colors)
                    Text("Belum ada kas masuk atau kas keluar", textAlign = TextAlign.Center, style = titleStyle(colors), modifier = Modifier.padding(top = 12.dp))
                    Text("Catat lewat tombol Kas masuk/keluar.", textAlign = TextAlign.Center, style = smallStyle(colors), modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        shift.activities.forEach { ActivityCard(it, state, colors) { onAction(KasShiftAction.ShowActivity(it.key)) } }
    }
}

@Composable
internal fun SectionTitle(text: String, colors: DagaraColorTokens) {
    Text(
        text,
        style = smallStyle(colors).copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
    )
}

@Composable
private fun CircleIcon(icon: ImageVector, size: Int, colors: DagaraColorTokens, isGreen: Boolean = false) {
    Box(modifier = Modifier.size(size.dp).border(1.dp, colors.garisKolom, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = if (isGreen) colors.hijau else colors.teksKedua, modifier = Modifier.size((size / 2).coerceAtMost(20).dp))
    }
}

/** "+Rp 100.000" atau "−Rp 22.000". */
internal fun ShiftActivity.signedText(isHidden: Boolean): String {
    val sign = if (entry.type == CashMovementType.CASH_IN) "+" else "−"
    return if (isHidden) amountText(entry.amount.toBigDecimal(), true) else sign + entry.amount.toBigDecimal().toRupiahText()
}

internal val ShiftActivityStatus.label: String?
    get() = when (this) {
        ShiftActivityStatus.ON_SERVER -> null
        ShiftActivityStatus.NOT_SENT -> "Belum terkirim"
        ShiftActivityStatus.IN_REVIEW -> "Menunggu pemilik"
        ShiftActivityStatus.CANCELLED -> "Dibatalkan"
    }

@Composable
private fun ActivityCard(activity: ShiftActivity, state: KasShiftUiState, colors: DagaraColorTokens, onClick: () -> Unit) {
    val entry = activity.entry
    val isIn = entry.type == CashMovementType.CASH_IN
    val isCancelled = activity.status == ShiftActivityStatus.CANCELLED
    val time = Instant.ofEpochMilli(entry.occurredAt).shortTimeText(state.now, state.zone)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("kas-shift-catatan-${activity.key}"),
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircleIcon(if (isIn) KasShiftIcons.CashIn else KasShiftIcons.CashOut, 32, colors, isGreen = isIn && !isCancelled)
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.category, style = titleStyle(colors).copy(color = if (isCancelled) colors.teksKedua else colors.teks))
                Text(listOf(time, entry.note).filter(String::isNotEmpty).joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis, style = smallStyle(colors))
                activity.status.label?.let {
                    Text(it, style = smallStyle(colors).copy(color = if (isCancelled) colors.teksKedua else colors.teksPeringatan, fontWeight = FontWeight.SemiBold))
                }
            }
            Text(
                activity.signedText(state.areAmountsHidden),
                style = titleStyle(colors).copy(
                    color = if (isCancelled) colors.teksKedua else if (isIn) colors.hijau else colors.teks,
                    textDecoration = TextDecoration.LineThrough.takeIf { isCancelled },
                ),
            )
        }
    }
}

@Composable
internal fun ShiftHistoryLink(colors: DagaraColorTokens, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("kas-shift-riwayat"),
    ) {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(OwnerIcons.Receipt, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Riwayat transaksi shift", style = titleStyle(colors))
                Text("Cari struk, cetak ulang, batalkan, atau refund", style = smallStyle(colors))
            }
            Icon(OwnerIcons.ChevronRight, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(16.dp))
        }
    }
}
