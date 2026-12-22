package id.dagara.app.ui.laporan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.KeuanganDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.HeaderIconButton
import id.dagara.app.ui.keuangan.shared.KeuanganTabItem
import id.dagara.app.ui.laporan.components.LaporanPenjualanTab
import id.dagara.app.ui.laporan.components.LaporanPeriodeSheet
import id.dagara.app.ui.laporan.components.LaporanProdukTab
import id.dagara.app.ui.laporan.components.LaporanShiftTab
import id.dagara.app.ui.laporan.components.LaporanStokTab
import id.dagara.app.ui.laporan.components.LaporanTagihanTab
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import id.dagara.app.ui.theme.rememberDagaraColors
import java.time.LocalDate

@Composable
fun LaporanScreen(
    uiState: LaporanUiState,
    onBack: () -> Unit,
    onSelectTab: (LaporanTab) -> Unit,
    onApplyPeriod: (LaporanPeriodOption, LocalDate, LocalDate) -> Unit,
    onRetryActiveTab: () -> Unit,
    onToggleExpandDaily: () -> Unit,
    onToggleExpandProducts: () -> Unit,
    onStockQueryChange: (String) -> Unit,
    onToggleShowZeroStock: () -> Unit,
    onToggleExpandStock: () -> Unit,
    onSelectTagihanKind: (LaporanTagihanKind) -> Unit,
    onOpenKasHarian: () -> Unit,
    onOpenCustomerDetail: (String) -> Unit,
    onOpenSupplierDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    val colors = rememberDagaraColors()
    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )
    var showPeriodSheet by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .testTag("laporan-screen"),
    ) {
        val isTablet = maxWidth >= 600.dp
        val gutter = if (isTablet) KeuanganDimens.tepiTablet else KeuanganDimens.tepiHP
        val scrollState = rememberScrollState()
        val hasScrolled = scrollState.value > 0

        Column(modifier = Modifier.fillMaxSize()) {
            LaporanHeader(
                periodLabel = uiState.periodButtonLabel,
                periodDisabled = uiState.isPeriodDisabled,
                activeTab = uiState.activeTab,
                isTablet = isTablet,
                gutter = gutter,
                hasScrolled = hasScrolled,
                reduceMotion = reduceMotion,
                colors = colors,
                onBack = onBack,
                onOpenPeriod = { if (!uiState.isPeriodDisabled) showPeriodSheet = true },
                onSelectTab = onSelectTab,
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = KeuanganDimens.lebarIsiMaks)
                        .padding(
                            top = if (isTablet) 24.dp else 16.dp,
                            bottom = if (isTablet) 48.dp else 32.dp,
                        ),
                ) {
                    val showThisMonth: () -> Unit = {
                        onApplyPeriod(
                            LaporanPeriodOption.BULAN_INI,
                            uiState.today.withDayOfMonth(1),
                            uiState.today,
                        )
                    }
                    when (uiState.activeTab) {
                        LaporanTab.PENJUALAN -> LaporanPenjualanTab(
                            state = uiState,
                            isTablet = isTablet,
                            gutter = gutter,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onRetry = onRetryActiveTab,
                            onShowThisMonth = showThisMonth,
                            onToggleExpandDaily = onToggleExpandDaily,
                        )
                        LaporanTab.PRODUK -> LaporanProdukTab(
                            state = uiState,
                            isTablet = isTablet,
                            gutter = gutter,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onRetry = onRetryActiveTab,
                            onShowThisMonth = showThisMonth,
                            onToggleExpandProducts = onToggleExpandProducts,
                        )
                        LaporanTab.SHIFT -> LaporanShiftTab(
                            state = uiState,
                            isTablet = isTablet,
                            gutter = gutter,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onRetry = onRetryActiveTab,
                            onShowThisMonth = showThisMonth,
                            onOpenKasHarian = onOpenKasHarian,
                        )
                        LaporanTab.STOK -> LaporanStokTab(
                            state = uiState,
                            isTablet = isTablet,
                            gutter = gutter,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onQueryChange = onStockQueryChange,
                            onToggleShowZero = onToggleShowZeroStock,
                            onToggleExpandStock = onToggleExpandStock,
                            onRetry = onRetryActiveTab,
                        )
                        LaporanTab.TAGIHAN -> LaporanTagihanTab(
                            state = uiState,
                            isTablet = isTablet,
                            gutter = gutter,
                            reduceMotion = reduceMotion,
                            colors = colors,
                            onSelectKind = onSelectTagihanKind,
                            onOpenCustomerDetail = onOpenCustomerDetail,
                            onOpenSupplierDetail = onOpenSupplierDetail,
                            onRetry = onRetryActiveTab,
                        )
                    }
                }
            }
        }

        if (showPeriodSheet) {
            LaporanPeriodeSheet(
                initialPeriod = uiState.period,
                initialStart = uiState.customStart,
                initialEnd = uiState.customEnd,
                today = uiState.today,
                isTablet = isTablet,
                colors = colors,
                onApply = { period, start, end ->
                    showPeriodSheet = false
                    onApplyPeriod(period, start, end)
                },
                onDismiss = { showPeriodSheet = false },
            )
        }
    }
}

@Composable
private fun LaporanHeader(
    periodLabel: String,
    periodDisabled: Boolean,
    activeTab: LaporanTab,
    isTablet: Boolean,
    gutter: Dp,
    hasScrolled: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    onOpenPeriod: () -> Unit,
    onSelectTab: (LaporanTab) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (hasScrolled) 3.dp else 0.dp)
            .background(colors.headerSidebarBilahBawah)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
                .padding(
                    start = if (isTablet) gutter - 10.dp else 6.dp,
                    end = gutter,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderIconButton(
                icon = KeuanganIcons.ChevronLeft,
                description = "Kembali ke Keuangan",
                tint = colors.teks,
                colors = colors,
                onClick = onBack,
                testTag = "laporan-back-button",
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Laporan",
                style = keuanganTextStyle(
                    fontSize = if (isTablet) 20.sp else 17.sp,
                    lineHeight = if (isTablet) 28.sp else 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            PeriodHeaderButton(
                label = periodLabel,
                disabled = periodDisabled,
                colors = colors,
                onClick = onOpenPeriod,
            )
        }

        Box(modifier = Modifier.fillMaxWidth().height(49.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.garisHeader),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = gutter),
                horizontalArrangement = Arrangement.spacedBy(if (isTablet) 28.dp else 22.dp),
            ) {
                val tabs = LaporanTab.entries
                tabs.forEachIndexed { index, tab ->
                    val next = tabs[(index + 1) % tabs.size]
                    KeuanganTabItem(
                        label = tab.label,
                        selected = activeTab == tab,
                        reduceMotion = reduceMotion,
                        colors = colors,
                        onSelect = { onSelectTab(tab) },
                        onSwitch = { onSelectTab(next) },
                        testTag = "laporan-tab-${tab.key}",
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodHeaderButton(
    label: String,
    disabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .alpha(if (disabled) 0.45f else 1f)
            .height(36.dp)
            .clip(shape)
            .background(if (pressed && !disabled) colors.disentuh else Color.Transparent)
            .border(1.dp, colors.garisHeader, shape)
            .let {
                if (!disabled) {
                    it.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else it
            }
            .semantics {
                contentDescription = if (disabled) {
                    "Periode tidak berlaku untuk posisi hari ini"
                } else {
                    "Periode: $label. Ketuk untuk mengubah."
                }
            }
            .padding(start = 12.dp, end = 10.dp)
            .testTag("laporan-period-button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = KeuanganIcons.Calendar,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = keuanganTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
            maxLines = 1,
        )
        Icon(
            imageVector = KeuanganIcons.ChevronDown,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun LaporanPhoneLightPreview() {
    androidx.compose.runtime.CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
        DagaraTheme(darkTheme = false) {
            LaporanScreen(
                uiState = sampleLaporanUiState(LaporanTab.PENJUALAN),
                onBack = {},
                onSelectTab = {},
                onApplyPeriod = { _, _, _ -> },
                onRetryActiveTab = {},
                onToggleExpandDaily = {},
                onToggleExpandProducts = {},
                onStockQueryChange = {},
                onToggleShowZeroStock = {},
                onToggleExpandStock = {},
                onSelectTagihanKind = {},
                onOpenKasHarian = {},
                onOpenCustomerDetail = {},
                onOpenSupplierDetail = {},
                reduceMotion = true,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 820, heightDp = 1180)
@Composable
private fun LaporanTabletDarkPreview() {
    androidx.compose.runtime.CompositionLocalProvider(LocalDagaraColors provides DarkDagaraColors) {
        DagaraTheme(darkTheme = true) {
            LaporanScreen(
                uiState = sampleLaporanUiState(LaporanTab.SHIFT),
                onBack = {},
                onSelectTab = {},
                onApplyPeriod = { _, _, _ -> },
                onRetryActiveTab = {},
                onToggleExpandDaily = {},
                onToggleExpandProducts = {},
                onStockQueryChange = {},
                onToggleShowZeroStock = {},
                onToggleExpandStock = {},
                onSelectTagihanKind = {},
                onOpenKasHarian = {},
                onOpenCustomerDetail = {},
                onOpenSupplierDetail = {},
                reduceMotion = true,
            )
        }
    }
}
