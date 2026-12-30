package id.dagara.app.ui.auth.pin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import id.dagara.app.R
import id.dagara.app.ui.auth.AuthBrandPanel
import id.dagara.app.ui.auth.LoginDimens
import id.dagara.app.ui.auth.rememberAuthReduceMotion
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Ketukan di halaman PIN. [onBiometric] `null` bila sidik jari tidak bisa dipakai. */
@Immutable
internal data class PinPageActions(
    val onDigit: (Char) -> Unit = {},
    val onDelete: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onForgotPin: () -> Unit = {},
    val onSwitchAccount: () -> Unit = {},
    val onLogout: () -> Unit = {},
    val onMenuOpened: () -> Unit = {},
    val onBiometric: (() -> Unit)? = null,
)

/**
 * Halaman Masukkan PIN dan PIN terkunci untuk pemilik dan kasir, HP dan tablet. Menunya digambar di dalam halaman, bukan jendela
 * sendiri, supaya layar kunci kasir tidak kehilangan fokus. [systemBars] menerima apakah ikon status bar harus gelap.
 */
@Composable
internal fun PinPage(
    state: PinPageState,
    actions: PinPageActions,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
    reduceMotion: Boolean = rememberAuthReduceMotion(),
    isMenuInitiallyOpen: Boolean = false,
    systemBars: @Composable (hasDarkStatusIcons: Boolean) -> Unit = {},
    notice: @Composable BoxScope.(isTablet: Boolean) -> Unit = {},
) {
    var isMenuOpen by remember { mutableStateOf(isMenuInitiallyOpen) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler(enabled = isMenuOpen) { isMenuOpen = false }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event -> handleKey(event, state, isMenuOpen, actions, onCloseMenu = { isMenuOpen = false }) }
            .testTag("pin-screen-root"),
    ) {
        val layout = rememberPinPageLayout(maxWidth, maxHeight)
        systemBars(!colors.isDark && layout.kind != PinPageKind.TABLET_PORTRAIT)
        val parts = PinPageParts(state, actions, layout, colors, reduceMotion, isMenuOpen) {
            if (!isMenuOpen) actions.onMenuOpened()
            isMenuOpen = !isMenuOpen
        }
        Box(modifier = if (isMenuOpen) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
            when (layout.kind) {
                PinPageKind.PHONE -> PhonePage(parts)
                PinPageKind.PHONE_LANDSCAPE -> PhoneLandscapePage(parts)
                PinPageKind.TABLET_PORTRAIT -> TabletPortraitPage(parts)
                PinPageKind.TABLET_LANDSCAPE -> TabletLandscapePage(parts)
            }
        }
        if (isMenuOpen) PinMenuScrim(onDismiss = { isMenuOpen = false }, modifier = Modifier.matchParentSize())
        Box(modifier = Modifier.pinContentSide(layout)) {
            notice(layout.isTablet)
            if (isMenuOpen) {
                PinUserMenu(
                    userName = state.userName,
                    roleLabel = state.roleLabel,
                    colors = colors,
                    onStay = {
                        isMenuOpen = false
                        actions.onClear()
                    },
                    onSwitchAccount = {
                        isMenuOpen = false
                        actions.onSwitchAccount()
                    },
                    onLogout = {
                        isMenuOpen = false
                        actions.onLogout()
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(topAndSides())
                        .padding(top = layout.headerTop + HEADER_HEIGHT, end = layout.sidePadding),
                )
            }
        }
    }
}

internal enum class PinPageKind { PHONE, PHONE_LANDSCAPE, TABLET_PORTRAIT, TABLET_LANDSCAPE }

/** Ukuran yang dipilih sebelum digambar. [fits] salah hanya di jendela yang sangat pendek; di sana halamannya bisa digulir. */
@Immutable
internal data class PinPageLayout(
    val kind: PinPageKind,
    val pad: PinPadSize,
    val padTop: Dp,
    val padBottom: Dp,
    val status: PinStatusSize,
    val panelHeight: Dp,
    val panelWidth: Dp,
    val fits: Boolean,
) {
    val isTablet: Boolean get() = kind == PinPageKind.TABLET_PORTRAIT || kind == PinPageKind.TABLET_LANDSCAPE
    val sidePadding: Dp get() = if (isTablet) 32.dp else 16.dp
    val headerTop: Dp get() = if (isTablet) 20.dp else 0.dp
}

@Composable
private fun rememberPinPageLayout(width: Dp, height: Dp): PinPageLayout {
    val top = WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().coerceAtLeast(MIN_BOTTOM_INSET)
    val roomy = rememberPinStatusSize(isCompact = false)
    val compact = rememberPinStatusSize(isCompact = true)
    val kind = when {
        height < LANDSCAPE_PHONE_HEIGHT && width >= LANDSCAPE_PHONE_WIDTH -> PinPageKind.PHONE_LANDSCAPE
        width < LoginDimens.batasTablet -> PinPageKind.PHONE
        width > height -> PinPageKind.TABLET_LANDSCAPE
        else -> PinPageKind.TABLET_PORTRAIT
    }
    val panelHeight = if (kind == PinPageKind.TABLET_PORTRAIT) height * LoginDimens.PITA_MEREK_TEGAK_FRACTION else 0.dp
    val panelWidth = if (kind == PinPageKind.TABLET_LANDSCAPE) width * LoginDimens.PANEL_MEREK_MENDATAR_FRACTION else 0.dp

    fun layout(pad: PinPadSize, padTop: Dp, padBottom: Dp, status: PinStatusSize, isAllowed: Boolean = true): PinPageLayout {
        val headerTop = if (kind == PinPageKind.TABLET_PORTRAIT) 20.dp else if (panelWidth > 0.dp) top + 20.dp else top
        val statusNeeds = headerTop + HEADER_HEIGHT + status.totalHeight + STATUS_BOTTOM
        val padNeeds = padTop + pad.height + bottom + padBottom
        val available = height - panelHeight
        val fits = if (kind == PinPageKind.PHONE_LANDSCAPE) maxOf(statusNeeds, top + padNeeds) <= available else statusNeeds + padNeeds <= available
        return PinPageLayout(kind, pad, padTop, padBottom, status, panelHeight, panelWidth, fits && isAllowed)
    }

    val choices = when (kind) {
        PinPageKind.PHONE -> listOf(
            layout(PinPadSize(70.dp, 10.dp), 16.dp, 14.dp, roomy, isAllowed = height >= SHORT_PHONE_HEIGHT),
            layout(SHORT_PAD, 12.dp, 6.dp, compact),
            layout(SMALLEST_PAD, 12.dp, 6.dp, compact),
        )
        PinPageKind.PHONE_LANDSCAPE -> listOf(layout(SHORT_PAD, 12.dp, 6.dp, compact), layout(SMALLEST_PAD, 8.dp, 0.dp, compact))
        PinPageKind.TABLET_PORTRAIT, PinPageKind.TABLET_LANDSCAPE -> {
            val padBottom = if (kind == PinPageKind.TABLET_PORTRAIT) 16.dp else 12.dp
            listOf(
                layout(PinPadSize(68.dp, 12.dp), 0.dp, padBottom, roomy),
                layout(SHORT_PAD, 0.dp, padBottom, roomy),
                layout(SMALLEST_PAD, 0.dp, padBottom, compact),
            )
        }
    }
    return choices.firstOrNull { it.fits } ?: choices.last()
}

private class PinPageParts(
    val state: PinPageState,
    val actions: PinPageActions,
    val layout: PinPageLayout,
    val colors: DagaraColorTokens,
    val reduceMotion: Boolean,
    val isMenuOpen: Boolean,
    val onToggleMenu: () -> Unit,
)

@Composable
private fun PhonePage(parts: PinPageParts) {
    val layout = parts.layout
    Column(modifier = if (layout.fits) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(modifier = if (layout.fits) Modifier.weight(1f).pinHeaderSurface(parts.colors) else Modifier.pinHeaderSurface(parts.colors)) {
            Column(modifier = Modifier.fillMaxWidth().windowInsetsPadding(topAndSides()).then(if (layout.fits) Modifier.weight(1f) else Modifier)) {
                PinHeader(parts)
                CenteredStatus(parts, isFilling = layout.fits)
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(parts.colors.garisHeader))
        }
        Pad(parts, Modifier.windowInsetsPadding(sides()).padding(horizontal = 16.dp))
    }
}

/** HP yang diputar: judul dan titik di kiri, papan angka di kanan, tanpa panel merek. */
@Composable
private fun PhoneLandscapePage(parts: PinPageParts) {
    Row(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight().pinHeaderSurface(parts.colors).windowInsetsPadding(topAndSides(WindowInsetsSides.Start))) {
            PinHeader(parts)
            CenteredStatus(parts)
        }
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(parts.colors.garisHeader))
        Box(modifier = Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(topAndSides(WindowInsetsSides.End)), contentAlignment = Alignment.Center) {
            Pad(parts, Modifier.widthIn(max = 420.dp).padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun TabletPortraitPage(parts: PinPageParts) {
    Column(modifier = Modifier.fillMaxSize()) {
        AuthBrandPanel(PIN_BRAND_HEADLINE, isPortraitBand = true, parts.colors, Modifier.fillMaxWidth().height(parts.layout.panelHeight))
        TabletSide(parts, Modifier.weight(1f).fillMaxWidth())
    }
}

@Composable
private fun TabletLandscapePage(parts: PinPageParts) {
    Row(modifier = Modifier.fillMaxSize()) {
        AuthBrandPanel(PIN_BRAND_HEADLINE, isPortraitBand = false, parts.colors, Modifier.fillMaxHeight().width(parts.layout.panelWidth))
        TabletSide(parts, Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(topAndSides(WindowInsetsSides.End)))
    }
}

@Composable
private fun TabletSide(parts: PinPageParts, modifier: Modifier) {
    val fits = parts.layout.fits
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.then(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(top = parts.layout.headerTop),
    ) {
        PinHeader(parts)
        CenteredStatus(parts, isFilling = fits)
        Pad(parts, Modifier.padding(horizontal = 16.dp).widthIn(max = 372.dp))
    }
}

@Composable
private fun PinHeader(parts: PinPageParts) {
    val isTablet = parts.layout.isTablet
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(HEADER_HEIGHT).padding(start = if (isTablet) 32.dp else 20.dp, end = parts.layout.sidePadding),
    ) {
        if (!isTablet) PinHeaderLogo(parts.colors)
        Box(modifier = Modifier.weight(1f).padding(start = 16.dp), contentAlignment = Alignment.CenterEnd) {
            PinUserButton(
                userName = parts.state.userName,
                isMenuOpen = parts.isMenuOpen,
                colors = parts.colors,
                reduceMotion = parts.reduceMotion,
                onClick = parts.onToggleMenu,
                modifier = Modifier.widthIn(max = 320.dp),
            )
        }
    }
}

/** Logo di kiri atas, dipakai juga di halaman Lupa PIN. */
@Composable
internal fun PinHeaderLogo(colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.dagara_logo_putih),
        contentDescription = AppBranding.PRODUCT_NAME,
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(if (colors.isDark) colors.teks else colors.hijau),
        modifier = modifier.height(24.dp).aspectRatio(LOGO_RATIO).testTag("pin-logo"),
    )
}

@Composable
private fun ColumnScope.CenteredStatus(parts: PinPageParts, isFilling: Boolean = true) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth().then(if (isFilling) Modifier.weight(1f) else Modifier).padding(horizontal = 24.dp).padding(bottom = STATUS_BOTTOM),
    ) {
        PinStatus(
            state = parts.state,
            size = parts.layout.status,
            colors = parts.colors,
            reduceMotion = parts.reduceMotion,
            onForgotPin = parts.actions.onForgotPin,
            modifier = Modifier.widthIn(max = 360.dp),
        )
    }
}

@Composable
private fun Pad(parts: PinPageParts, modifier: Modifier) {
    val bottom = WindowInsets.navigationBars.union(WindowInsets(bottom = MIN_BOTTOM_INSET)).only(WindowInsetsSides.Bottom)
    PinPad(
        state = parts.state,
        size = parts.layout.pad,
        colors = parts.colors,
        reduceMotion = parts.reduceMotion,
        onDigit = parts.actions.onDigit,
        onDelete = parts.actions.onDelete,
        onClear = parts.actions.onClear,
        onBiometric = parts.actions.onBiometric,
        modifier = modifier.windowInsetsPadding(bottom).padding(top = parts.layout.padTop, bottom = parts.layout.padBottom),
    )
}

internal fun Modifier.pinHeaderSurface(colors: DagaraColorTokens): Modifier = fillMaxWidth().background(colors.headerSidebarBilahBawah)

/** Sisi isi: seluruh layar di HP, di bawah atau di kanan panel merek di tablet, separuh kiri di HP yang diputar. */
@Composable
private fun Modifier.pinContentSide(layout: PinPageLayout): Modifier = when (layout.kind) {
    PinPageKind.PHONE -> fillMaxSize()
    PinPageKind.PHONE_LANDSCAPE -> fillMaxHeight().fillMaxWidth(0.5f)
    PinPageKind.TABLET_PORTRAIT -> fillMaxSize().padding(top = layout.panelHeight).consumeWindowInsets(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
    PinPageKind.TABLET_LANDSCAPE -> fillMaxSize().padding(start = layout.panelWidth)
}

@Composable
private fun topAndSides(side: WindowInsetsSides = WindowInsetsSides.Horizontal): WindowInsets =
    WindowInsets.statusBars.union(WindowInsets.navigationBars).union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + side)

@Composable
private fun sides(): WindowInsets =
    WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)

private fun handleKey(
    event: KeyEvent,
    state: PinPageState,
    isMenuOpen: Boolean,
    actions: PinPageActions,
    onCloseMenu: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (isMenuOpen) {
        if (event.key == Key.Escape) onCloseMenu()
        return event.key == Key.Escape
    }
    if (!state.canType) return false
    val digit = event.key.pinDigit()
    when {
        digit != null -> if (event.nativeKeyEvent.repeatCount == 0) actions.onDigit(digit)
        event.key == Key.Backspace -> actions.onDelete()
        event.key == Key.C || event.key == Key.Delete -> actions.onClear()
        else -> return false
    }
    return true
}

private fun Key.pinDigit(): Char? = when (this) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}

private const val PIN_BRAND_HEADLINE = "Catatan dagang tokomu, rapi setiap hari."
private const val LOGO_RATIO = 456.02f / 103.38f
internal val HEADER_HEIGHT = 56.dp
private val STATUS_BOTTOM = 4.dp
private val SHORT_PAD = PinPadSize(54.dp, 8.dp)
private val SMALLEST_PAD = PinPadSize(48.dp, 6.dp)
private val SHORT_PHONE_HEIGHT = 740.dp
private val LANDSCAPE_PHONE_HEIGHT = 480.dp
private val LANDSCAPE_PHONE_WIDTH = 560.dp

/** Jarak bawah desain (38 dan 30) sudah termasuk garis gestur setinggi 24; tombol navigasi yang lebih tinggi menambahnya. */
private val MIN_BOTTOM_INSET = 24.dp

@Preview(name = "HP", widthDp = 390, heightDp = 844)
@Preview(name = "HP pendek", widthDp = 360, heightDp = 640)
@Preview(name = "HP diputar", widthDp = 844, heightDp = 390)
@Preview(name = "Tablet tegak", widthDp = 820, heightDp = 1180)
@Preview(name = "Tablet mendatar", widthDp = 1180, heightDp = 820)
@Composable
private fun PinPagePreview() {
    DagaraTheme { PinPage(PinPageState("Budi Santoso", "Kasir", filled = 3), PinPageActions()) }
}

@Preview(name = "Terkunci, gelap", widthDp = 390, heightDp = 844)
@Composable
private fun PinPageLockedPreview() {
    DagaraTheme(darkTheme = true) { PinPage(PinPageState("Budi Santoso", "Kasir", lockedSeconds = 58), PinPageActions()) }
}
