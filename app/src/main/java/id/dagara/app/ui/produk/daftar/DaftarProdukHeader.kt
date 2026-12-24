package id.dagara.app.ui.produk.daftar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.shared.ProdukHeaderIconButton
import id.dagara.app.ui.statussinkron.SyncObstacleKind
import id.dagara.app.ui.statussinkron.syncButtonObstacle
import id.dagara.app.ui.theme.DagaraColorTokens

private const val SEARCH_PLACEHOLDER = "Cari nama atau SKU"

@Composable
internal fun DaftarProdukHeader(
    isTablet: Boolean,
    isScrolled: Boolean,
    hasActiveFilter: Boolean,
    filterEnabled: Boolean,
    searchState: ProdukSearchState,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    onOpenFilter: () -> Unit,
    onLabelMassal: () -> Unit,
    onAdd: () -> Unit,
    tabs: @Composable () -> Unit = {},
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .syncButtonObstacle(SyncObstacleKind.HEADER)
            .testTag("daftar-produk-header"),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            val rowModifier = Modifier
                .fillMaxWidth()
                .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
            if (searchState.isOpen) {
                Row(
                    modifier = rowModifier.padding(horizontal = if (isTablet) 32.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProdukSearchField(searchState = searchState, colors = colors)
                }
            } else {
                Row(
                    modifier = rowModifier.padding(
                        start = if (isTablet) 20.dp else 4.dp,
                        end = if (isTablet) 20.dp else 4.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProdukHeaderIconButton(
                        icon = KeuanganIcons.ChevronLeft,
                        description = "Kembali",
                        colors = colors,
                        onClick = onBack,
                        testTag = "daftar-produk-kembali",
                    )
                    Text(
                        text = "Daftar produk",
                        style = produkTextStyle(
                            fontSize = if (isTablet) 20.sp else 17.sp,
                            lineHeight = if (isTablet) 28.sp else 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
                    )
                    ProdukHeaderIconButton(
                        icon = KeuanganIcons.Search,
                        description = "Cari produk",
                        colors = colors,
                        onClick = searchState::open,
                        testTag = "daftar-produk-cari",
                    )
                    ProdukHeaderIconButton(
                        icon = KeuanganIcons.Sliders,
                        description = when {
                            !filterEnabled -> "Filter, butuh internet"
                            hasActiveFilter -> "Filter, ada filter aktif"
                            else -> "Filter"
                        },
                        colors = colors,
                        enabled = filterEnabled,
                        showDot = hasActiveFilter && filterEnabled,
                        onClick = onOpenFilter,
                        testTag = "daftar-produk-filter",
                    )
                    ProdukHeaderIconButton(
                        icon = ProdukIcons.Barcode,
                        description = "Cetak label banyak produk",
                        colors = colors,
                        onClick = onLabelMassal,
                        testTag = "daftar-produk-label-massal",
                    )
                    if (isTablet) {
                        ProdukHeaderIconButton(
                            icon = ProdukIcons.Plus,
                            description = "Tambah produk",
                            colors = colors,
                            onClick = onAdd,
                            testTag = "daftar-produk-tambah",
                        )
                    }
                }
            }
            // Garis bawah digambar lebih dulu; garis penanda tab aktif menutupinya.
            Box {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    thickness = 1.dp,
                    color = colors.garisHeader,
                )
                Box(modifier = Modifier.padding(bottom = 1.dp)) { tabs() }
            }
        }
    }
}

@Composable
private fun ProdukSearchField(searchState: ProdukSearchState, colors: DagaraColorTokens) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(10.dp)
    LaunchedEffect(searchState.focusOnOpen) {
        if (searchState.focusOnOpen) runCatching { focusRequester.requestFocus() }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(colors.disentuh)
            .border(
                width = if (searchState.isFieldFocused) 2.dp else 0.dp,
                color = if (searchState.isFieldFocused) colors.fokus else Color.Transparent,
                shape = shape,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = KeuanganIcons.Search,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.padding(start = 12.dp).size(20.dp),
        )
        BasicTextField(
            value = searchState.value,
            onValueChange = searchState::onFieldValueChange,
            singleLine = true,
            textStyle = produkTextStyle(16.sp, 24.sp, FontWeight.Medium, colors.teks),
            cursorBrush = SolidColor(colors.fokus),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboard?.hide()
                    searchState.submit()
                },
            ),
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, end = 4.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { searchState.onFieldFocusChanged(it.isFocused) }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        searchState.close()
                        true
                    } else {
                        false
                    }
                }
                .testTag("daftar-produk-kolom-cari"),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (searchState.value.text.isEmpty()) {
                        Text(
                            text = SEARCH_PLACEHOLDER,
                            style = produkTextStyle(16.sp, 24.sp, color = colors.teksContoh),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(role = Role.Button, onClick = searchState::close)
                .semantics { contentDescription = "Tutup pencarian" }
                .testTag("daftar-produk-tutup-cari"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = KeuanganIcons.Close,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
