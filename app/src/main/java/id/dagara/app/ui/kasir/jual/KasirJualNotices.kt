package id.dagara.app.ui.kasir.jual

import id.dagara.app.ui.kasir.shift.PAST_CLOSING_TEXT
import androidx.compose.material3.IconButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.common.toRupiahText
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.statussinkron.StatusSinkronIcons
import id.dagara.app.ui.theme.DagaraColorTokens

/** Kartu pemberitahuan di atas daftar dengan satu tindakan. */
@Composable
internal fun KasirNoticeCard(
    title: String,
    message: String,
    /** `null` bila tidak ada yang bisa dilakukan dari kartu ini. */
    actionLabel: String?,
    onAction: () -> Unit,
    testTag: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth().testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                KeuanganIcons.Alert,
                contentDescription = null,
                tint = colors.teksPeringatan,
                modifier = Modifier.padding(top = 2.dp).size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
                Text(message, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua))
            }
            if (actionLabel != null) {
                TextButton(
                    onClick = onAction,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.tautan),
                    modifier = Modifier.align(Alignment.CenterVertically).heightIn(min = 48.dp).testTag("$testTag-action"),
                ) {
                    Text(
                        actionLabel,
                        style = berandaTextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = colors.tautan),
                    )
                }
            }
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.align(Alignment.Top).size(48.dp).testTag("$testTag-close")) {
                    Icon(KeuanganIcons.Close, contentDescription = "Tutup", tint = colors.teksKedua, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** "Harga dan stok per 10.32": penanda bahwa angkanya belum tentu yang terbaru. */
@Composable
internal fun KasirFreshness(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(horizontal = 4.dp).testTag("kasir-freshness"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(StatusSinkronIcons.CloudOff, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(16.dp))
        Text(text, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua, tabularNumbers = true))
    }
}

@Composable
internal fun KasirPastClosing(colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(horizontal = 4.dp).testTag("kasir-lewat-jam-tutup"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(OwnerIcons.ActivityClock, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(16.dp))
        Text(PAST_CLOSING_TEXT, style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua))
    }
}

/** Daftar kosong atau gagal dimuat. Tetap bisa digulir supaya tarik untuk menyegarkan berfungsi. */
@Composable
internal fun KasirEmptyState(
    title: String,
    message: String,
    colors: DagaraColorTokens,
    testTag: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    notices: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        notices()
        Icon(OwnerIcons.Box, contentDescription = null, tint = colors.teksContoh, modifier = Modifier.padding(top = 56.dp).size(40.dp))
        Text(title, style = berandaTextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = colors.teks))
        Text(
            message,
            textAlign = TextAlign.Center,
            style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua),
        )
        if (actionLabel != null) {
            KasirSecondaryButton(actionLabel, onAction, "$testTag-action", colors)
        }
    }
}

@Composable
private fun KasirSecondaryButton(label: String, onClick: () -> Unit, testTag: String, colors: DagaraColorTokens) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garisKolom),
        modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp).testTag(testTag),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
            style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
        )
    }
}

/** Bilah bawah HP: keranjang dengan totalnya, dan Bayar yang langsung ke Pembayaran. */
@Composable
internal fun KasirPhonePayBar(bar: KasirPayBar, actions: KasirJualActions, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    if (bar == KasirPayBar.Hidden) return
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
        Surface(color = colors.headerSidebarBilahBawah, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                when (bar) {
                    KasirPayBar.Hidden -> Unit
                    is KasirPayBar.NeedShift -> KasirShiftNeeded(bar, actions.onOpenShift, colors)
                    is KasirPayBar.Pay -> {
                        PayBarNote(bar, colors, Modifier.padding(bottom = 10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CartSummaryButton(bar, actions.onCartClick, colors, Modifier.weight(1f))
                            KasirPayButton(bar, actions, colors, label = "Bayar")
                        }
                    }
                }
            }
        }
    }
}

/** Sebab tombol Bayar tidak bisa dipakai, atau bahwa pesanan ini harus diperiksa dulu. */
@Composable
internal fun PayBarNote(bar: KasirPayBar.Pay, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    val text = bar.problem ?: "Pesanan ini belum pasti tersimpan. Periksa dulu sebelum melanjutkan.".takeIf { bar.isUncertain } ?: return
    Text(
        text = text,
        style = berandaTextStyle(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = if (bar.problem != null) colors.merah else colors.teksPeringatan,
        ),
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("kasir-pay-problem"),
    )
}

@Composable
internal fun KasirShiftNeeded(bar: KasirPayBar.NeedShift, onOpenShift: () -> Unit, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("kasir-shift-needed"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (bar.closedText == null) "Shift belum dibuka" else "Shift sudah ditutup",
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks),
            )
            Text(
                when {
                    !bar.canOpen -> "Hanya kasir yang bisa membuka shift."
                    bar.closedText == null -> "Buka shift dulu untuk mulai berjualan."
                    bar.hasCart -> "${bar.closedText} Keranjang tidak hilang."
                    else -> "${bar.closedText} Buka shift baru untuk berjualan lagi."
                },
                style = berandaTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = colors.teksKedua),
            )
        }
        if (bar.canOpen) {
            KasirPrimaryButton("Buka shift", onOpenShift, colors, Modifier.testTag("kasir-open-shift"))
        }
    }
}

@Composable
private fun CartSummaryButton(bar: KasirPayBar.Pay, onClick: () -> Unit, colors: DagaraColorTokens, modifier: Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garisKolom),
        modifier = modifier.heightIn(min = 52.dp).testTag("kasir-cart-button"),
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = buildAnnotatedString {
                    append("${bar.kindCount} barang · ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bar.total.toRupiahText()) }
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.teks,
                    tabularNumbers = true,
                ),
                modifier = Modifier.weight(1f),
            )
            Icon(OwnerIcons.ChevronRight, contentDescription = "Buka keranjang", tint = colors.teksKedua, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun KasirPayButton(
    bar: KasirPayBar.Pay,
    actions: KasirJualActions,
    colors: DagaraColorTokens,
    label: String,
    modifier: Modifier = Modifier,
) {
    KasirPrimaryButton(
        label = if (bar.isUncertain) "Periksa lagi" else label,
        onClick = if (bar.isUncertain) actions.onRecheckClick else actions.onPayClick,
        colors = colors,
        enabled = bar.isPayEnabled,
        isBusy = bar.isBusy,
        modifier = modifier.widthIn(min = 116.dp).testTag("kasir-pay-button"),
    )
}

@Composable
internal fun KasirPrimaryButton(
    label: String,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isBusy: Boolean = false,
    /** Tulisan di samping putaran selama menunggu. */
    busyLabel: String? = null,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.tombolHijau,
            contentColor = colors.teksTombolHijau,
            disabledContainerColor = colors.garis,
            disabledContentColor = colors.teksKedua,
        ),
        elevation = null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 52.dp),
    ) {
        val content = if (enabled) colors.teksTombolHijau else colors.teksKedua
        val shown = if (isBusy) busyLabel else label
        if (isBusy) {
            CircularProgressIndicator(color = content, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        }
        if (shown != null) {
            if (isBusy || icon != null) Spacer(Modifier.width(8.dp))
            Text(shown, maxLines = 1, style = berandaTextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = content))
        }
    }
}
