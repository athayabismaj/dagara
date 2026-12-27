package id.dagara.app.ui.kasir.kalkulator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirPrimaryButton
import id.dagara.app.ui.kasir.shared.KasirOutlineButton
import id.dagara.app.ui.kasir.shell.KasirMenu
import id.dagara.app.ui.kasir.shell.KasirPageHeader
import id.dagara.app.ui.kasir.shell.KasirShell
import id.dagara.app.ui.piutang.copyTextToClipboard
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.delay

@Composable
internal fun KalkulatorRoute(
    userName: String,
    role: String,
    onBack: () -> Unit,
    /** Membuka Kasir dengan pencarian bahan ini; keranjang tidak berubah. */
    onSearch: (String) -> Unit,
    onLogout: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf(KalkulatorInput()) }
    val context = LocalContext.current
    var isCopied by remember { mutableStateOf(false) }
    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(COPIED_MILLIS)
            isCopied = false
        }
    }
    KasirShell(userName = userName, role = role, activeMenu = KasirMenu.KASIR, onLogout = onLogout) {
        KalkulatorScreen(
            input = input,
            isCopied = isCopied,
            onInputChange = { input = it },
            onBack = onBack,
            onCopy = { hasil ->
                copyTextToClipboard(context, "Kalkulator bahan", hasil.teksSalin(input.tab))
                isCopied = true
            },
            onSearch = { onSearch(input.kataCari) },
        )
    }
}

@Composable
internal fun KalkulatorScreen(
    input: KalkulatorInput,
    isCopied: Boolean,
    onInputChange: (KalkulatorInput) -> Unit,
    onBack: () -> Unit,
    onCopy: (HasilKalkulator) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    val hasil = remember(input) { hitungBahan(input) }
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val hasSidePane = maxWidth >= SIDE_PANE_MIN_WIDTH
        val gutter = if (isTablet) 32.dp else 16.dp
        Column(modifier = Modifier.fillMaxSize()) {
            KasirPageHeader(title = "Kalkulator bahan", isTablet = isTablet, onBack = onBack, colors = colors)
            KalkulatorTabs(input.tab, isTablet, gutter, colors) { onInputChange(input.copy(tab = it)) }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = gutter, vertical = if (isTablet) 24.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(modifier = Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    KalkulatorIsian(input, colors, onInputChange)
                    if (!hasSidePane) Hasil(hasil, colors)
                }
                if (hasSidePane) Box(modifier = Modifier.weight(1f)) { Hasil(hasil, colors) }
            }
            if (hasil != null) {
                Column(modifier = Modifier.background(colors.headerSidebarBilahBawah).syncButtonObstacle(SyncObstacleKind.BOTTOM_BAR)) {
                    HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
                    Row(
                        modifier = Modifier.navigationBarsPadding().padding(horizontal = gutter, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        KasirOutlineButton(
                            label = if (isCopied) "Tersalin" else "Salin hasil",
                            onClick = { onCopy(hasil) },
                            testTag = "kalkulator-salin",
                            colors = colors,
                            icon = OwnerIcons.Copy,
                            modifier = Modifier.weight(0.8f).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        KasirPrimaryButton(
                            "Cari di Kasir", onSearch, colors, Modifier.weight(1f).testTag("kalkulator-cari"), icon = OwnerIcons.Search,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Hasil(hasil: HasilKalkulator?, colors: DagaraColorTokens) {
    if (hasil == null) {
        Text(
            "Isi ukuran untuk melihat bahan yang dibutuhkan.",
            textAlign = TextAlign.Center,
            style = berandaTextStyle(15.sp, 22.sp, color = colors.teksKedua),
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp).testTag("kalkulator-kosong"),
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.permukaan,
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier.fillMaxWidth().testTag("kalkulator-hasil"),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Perkiraan kebutuhan", style = berandaTextStyle(13.sp, 20.sp, color = colors.teksKedua))
                        Text(hasil.ringkasan, style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
                    }
                    Text(
                        hasil.jumlah,
                        style = berandaTextStyle(26.sp, 34.sp, FontWeight.Bold, colors.teks, tabularNumbers = true),
                        modifier = Modifier.testTag("kalkulator-jumlah"),
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = colors.garis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    hasil.rincian.forEach { (label, nilai) ->
                        Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                            Text(label, style = berandaTextStyle(13.sp, 18.sp, color = colors.teksKedua))
                            Text(nilai, style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true))
                        }
                    }
                }
            }
        }
        Text(
            CATATAN_PERKIRAAN,
            style = berandaTextStyle(13.sp, 18.sp, color = colors.teksKedua),
            modifier = Modifier.padding(horizontal = 2.dp).testTag("kalkulator-catatan"),
        )
    }
}

private val SIDE_PANE_MIN_WIDTH = 840.dp
private const val COPIED_MILLIS = 2_000L

@Preview(widthDp = 390, heightDp = 780)
@Composable
private fun KalkulatorPreview() {
    DagaraTheme { KalkulatorScreen(KalkulatorInput(), isCopied = false, onInputChange = {}, onBack = {}, onCopy = {}, onSearch = {}) }
}
