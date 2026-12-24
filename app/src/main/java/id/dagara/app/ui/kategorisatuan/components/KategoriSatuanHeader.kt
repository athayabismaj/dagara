package id.dagara.app.ui.kategorisatuan.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.kategorisatuan.KategoriSatuanDimens
import id.dagara.app.ui.kategorisatuan.KategoriSatuanIcons
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Data header: judul, cari, tombol Tambah (tablet), dan tab. */
internal data class KategoriSatuanHeaderModel(
    val isTablet: Boolean,
    /** Tepi kiri/kanan kolom (HP 16, tablet `max(32, (lebar − 960)/2)`). */
    val gutter: Dp,
    val activeTab: KategoriSatuanTab,
    val searchOpen: Boolean,
    val query: String,
    val showSearchIcon: Boolean,
    val showAddButton: Boolean,
    val isScrolled: Boolean,
    val reduceMotion: Boolean,
)

@Composable
internal fun KategoriSatuanHeader(
    model: KategoriSatuanHeaderModel,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchEscape: () -> Unit,
    onAdd: () -> Unit,
    onSelectTab: (KategoriSatuanTab) -> Unit,
    searchIconFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (model.isScrolled) 4.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("kategori-satuan-header"),
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            if (model.searchOpen) {
                KategoriSatuanSearchRow(
                    model = model,
                    colors = colors,
                    onQueryChange = onQueryChange,
                    onClose = onCloseSearch,
                    onEscape = onSearchEscape,
                    onAdd = onAdd,
                )
            } else {
                KategoriSatuanTitleRow(
                    model = model,
                    colors = colors,
                    onBack = onBack,
                    onOpenSearch = onOpenSearch,
                    onAdd = onAdd,
                    searchIconFocusRequester = searchIconFocusRequester,
                )
            }
            KategoriSatuanTabs(model = model, colors = colors, onSelectTab = onSelectTab)
        }
    }
}

@Composable
private fun KategoriSatuanTitleRow(
    model: KategoriSatuanHeaderModel,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onAdd: () -> Unit,
    searchIconFocusRequester: FocusRequester,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (model.isTablet) KategoriSatuanDimens.headerTablet else KategoriSatuanDimens.headerPhone)
            // Tablet: panah kembali lurus dengan tepi kiri daftar (ikon 24 di tengah tombol 44).
            .padding(
                start = if (model.isTablet) model.gutter - 10.dp else 6.dp,
                end = if (model.isTablet) model.gutter else 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        KategoriSatuanIconButton(
            icon = KategoriSatuanIcons.Back,
            description = "Kembali",
            tint = colors.teks,
            colors = colors,
            onClick = onBack,
            testTag = "kategori-satuan-back",
        )
        Text(
            text = "Kategori & satuan",
            style = profileTextStyle(
                fontSize = if (model.isTablet) 20.sp else 17.sp,
                lineHeight = if (model.isTablet) 28.sp else 24.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .semantics { heading() }
                .testTag("kategori-satuan-title"),
        )
        if (model.showSearchIcon) {
            KategoriSatuanIconButton(
                icon = KategoriSatuanIcons.Search,
                description = "Cari",
                tint = colors.teksKedua,
                colors = colors,
                onClick = onOpenSearch,
                testTag = "kategori-satuan-search-open",
                modifier = Modifier.focusRequester(searchIconFocusRequester),
            )
        }
        if (model.isTablet && model.showAddButton) {
            Spacer(modifier = Modifier.width(4.dp))
            KategoriSatuanTabletAddButton(label = "Tambah ${model.activeTab.one}", colors = colors, onClick = onAdd)
        }
    }
}

@Composable
private fun KategoriSatuanSearchRow(
    model: KategoriSatuanHeaderModel,
    colors: DagaraColorTokens,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onEscape: () -> Unit,
    onAdd: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (model.isTablet) KategoriSatuanDimens.headerTablet else KategoriSatuanDimens.headerPhone)
            .padding(horizontal = model.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(KategoriSatuanDimens.searchField)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.disentuh)
                .border(1.dp, if (focused) colors.fokus else Color.Transparent, RoundedCornerShape(10.dp))
                .testTag("kategori-satuan-search-field"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = KategoriSatuanIcons.Search,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(20.dp),
            )
            BasicTextField(
                value = model.query,
                onValueChange = onQueryChange,
                singleLine = true,
                interactionSource = interactionSource,
                textStyle = profileTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.teks,
                ),
                cursorBrush = SolidColor(colors.fokus),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier
                    .weight(1f)
                    // Teks mulai 42 dari tepi kolom: 12 + ikon 20 + 10.
                    .padding(start = 10.dp, end = 4.dp)
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            onEscape()
                            true
                        } else {
                            false
                        }
                    }
                    .semantics { contentDescription = "Cari" }
                    .testTag("kategori-satuan-search-input"),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (model.query.isEmpty()) {
                            Text(
                                text = "Cari kategori atau satuan",
                                style = profileTextStyle(
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.teksContoh,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            val closeSource = remember { MutableInteractionSource() }
            val closePressed by closeSource.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(KategoriSatuanDimens.searchClose)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (closePressed) colors.garis else Color.Transparent)
                    .clickable(
                        interactionSource = closeSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClose,
                    )
                    .semantics { contentDescription = "Tutup pencarian" }
                    .testTag("kategori-satuan-search-close"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = KategoriSatuanIcons.Close,
                    contentDescription = null,
                    tint = if (closePressed) colors.teks else colors.teksKedua,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        // Tablet: tombol Tambah tetap tampil saat mencari (spesifikasi "Tidak ketemu"), 8 dari kolom cari.
        if (model.isTablet && model.showAddButton) {
            Spacer(modifier = Modifier.width(8.dp))
            KategoriSatuanTabletAddButton(label = "Tambah ${model.activeTab.one}", colors = colors, onClick = onAdd)
        }
    }
}

@Composable
private fun KategoriSatuanTabs(
    model: KategoriSatuanHeaderModel,
    colors: DagaraColorTokens,
    onSelectTab: (KategoriSatuanTab) -> Unit,
) {
    // Garis bawah header digambar dulu; garis penanda tab aktif menutupinya.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(KategoriSatuanDimens.tabHeight + 1.dp),
    ) {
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
                .height(KategoriSatuanDimens.tabHeight)
                .padding(horizontal = model.gutter)
                .semantics { contentDescription = "Jenis data" },
            horizontalArrangement = if (model.isTablet) {
                Arrangement.spacedBy(KategoriSatuanDimens.tabGapTablet)
            } else {
                Arrangement.Start
            },
        ) {
            KategoriSatuanTab.entries.forEach { tab ->
                KategoriSatuanTabItem(
                    tab = tab,
                    selected = tab == model.activeTab,
                    isTablet = model.isTablet,
                    reduceMotion = model.reduceMotion,
                    colors = colors,
                    onSelect = { onSelectTab(tab) },
                    onSwitch = { onSelectTab(tab.other) },
                    modifier = if (model.isTablet) Modifier else Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun KategoriSatuanTabItem(
    tab: KategoriSatuanTab,
    selected: Boolean,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onSelect: () -> Unit,
    onSwitch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val indicatorScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 200),
        label = "kategori_satuan_tab_indicator",
    )
    val textColor = if (selected || pressed) colors.teks else colors.teksKedua
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onSelect,
            )
            .onPreviewKeyEvent { event ->
                val arrow = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                if (event.type == KeyEventType.KeyDown && arrow) {
                    onSwitch()
                    true
                } else {
                    false
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
            }
            .padding(horizontal = 2.dp)
            .testTag("kategori-satuan-tab-${tab.key}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tab.cap,
            style = profileTextStyle(
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
            ),
            maxLines = 1,
        )
        // Garis penanda: tebal 3, sudut atas 3, muncul dari tengah, menutupi garis bawah header.
        // matchParentSize: garis tidak ikut menentukan lebar tab (tablet: tab selebar isinya).
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 1.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(KategoriSatuanDimens.tabIndicator)
                    .graphicsLayer {
                        scaleX = indicatorScale
                        transformOrigin = TransformOrigin.Center
                    }
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .background(colors.tautan),
            )
        }
    }
}

@Composable
internal fun KategoriSatuanIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(KategoriSatuanDimens.iconButton)
            .clip(RoundedCornerShape(KategoriSatuanDimens.iconButtonCorner))
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/** Tablet: tinggi 44, sudut 10, isi 12/16, ikon 20 jarak 6, 15/22 tebal 600, latar tombol hijau. */
@Composable
internal fun KategoriSatuanTabletAddButton(
    label: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = modifier
            .height(KategoriSatuanDimens.addButtonTablet)
            .clip(RoundedCornerShape(KategoriSatuanDimens.buttonCorner))
            .background(if (pressed) colors.tombolHijauTekan else colors.tombolHijau)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = 12.dp, end = 16.dp)
            .testTag("kategori-satuan-add-header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = KategoriSatuanIcons.Plus,
            contentDescription = null,
            tint = colors.teksTombolHijau,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = profileTextStyle(
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.teksTombolHijau,
            ),
            maxLines = 1,
        )
    }
}

/** HP: tombol "+ Tambah kategori" mengambang di kanan bawah (tinggi 52, sudut 16). */
@Composable
internal fun KategoriSatuanAddFab(
    label: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(KategoriSatuanDimens.fabCorner)
    Row(
        modifier = modifier
            .shadow(elevation = 6.dp, shape = shape)
            .heightIn(min = KategoriSatuanDimens.fab)
            .clip(shape)
            .background(if (pressed) colors.tombolHijauTekan else colors.tombolHijau)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = 16.dp, end = 20.dp)
            .testTag("kategori-satuan-fab"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = KategoriSatuanIcons.Plus,
            contentDescription = null,
            tint = colors.teksTombolHijau,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = profileTextStyle(
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.teksTombolHijau,
            ),
            maxLines = 1,
        )
    }
}
