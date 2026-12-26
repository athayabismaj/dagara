package id.dagara.app.ui.kasir.jual

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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
import id.dagara.app.data.repository.PosCatalogSort
import id.dagara.app.ui.checkout.PosCatalogUiState
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.produk.ProdukIcons
import id.dagara.app.ui.theme.DagaraColorTokens

/** Isi header yang tidak berasal dari state transaksi. */
@androidx.compose.runtime.Immutable
internal data class KasirHeaderInfo(
    val hasMenuButton: Boolean,
    val hasMenuMark: Boolean = false,
    val isPrinterMissing: Boolean = false,
    /** Sudah diatur, tetapi gagal saat terakhir dipakai. */
    val isPrinterFailing: Boolean = false,
    val heldCartsCount: Int = 0,
    val canHoldCart: Boolean = false,
)

/** Header HP: latar putih, garis bawah, dan baris kategori di dalamnya. Pencarian menggantikan judulnya. */
@Composable
internal fun KasirPhoneHeader(
    info: KasirHeaderInfo,
    searchQuery: String,
    isSearchOpen: Boolean,
    catalog: PosCatalogUiState,
    actions: KasirJualActions,
    onFilterClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    var focusOnOpen by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth().background(colors.headerSidebarBilahBawah).statusBarsPadding()) {
        if (isSearchOpen) {
            Box(modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                KasirSearchField(
                    query = searchQuery,
                    isPhone = true,
                    focusOnOpen = focusOnOpen,
                    actions = actions,
                    colors = colors,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (info.hasMenuButton) {
                    KasirHeaderIcon(
                        icon = OwnerIcons.MenuLines,
                        description = if (info.hasMenuMark) "Buka menu, ada yang perlu dilihat" else "Buka menu",
                        tint = colors.teks,
                        dotColor = colors.titikLonceng.takeIf { info.hasMenuMark },
                        testTag = "kasir-menu-button",
                        onClick = actions.onMenuClick,
                    )
                }
                KasirTitle(colors, Modifier.weight(1f).padding(start = if (info.hasMenuButton) 2.dp else 12.dp))
                Box(contentAlignment = Alignment.Center) {
                    // Wadah setinggi 40, area sentuh tiap ikon tetap 48.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(vertical = 4.dp)
                            .background(colors.hover, RoundedCornerShape(20.dp)),
                    )
                    Row {
                        PrinterIcon(info, actions, colors)
                        KasirHeaderIcon(
                            icon = OwnerIcons.Search,
                            description = "Cari produk",
                            tint = colors.teks,
                            testTag = "kasir-search-open",
                            onClick = {
                                focusOnOpen = true
                                actions.onSearchOpenChange(true)
                            },
                        )
                        KasirToolsMenu(info, actions, colors)
                    }
                }
            }
        }
        KasirCategoryRow(
            catalog = catalog,
            isSearching = searchQuery.isNotBlank(),
            isPhone = true,
            onSelected = actions.onCategorySelected,
            onFilterClick = onFilterClick,
            colors = colors,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, bottom = 6.dp),
        )
        HorizontalDivider(thickness = 1.dp, color = colors.garisHeader)
    }
}

/** Header tablet: menyatu dengan latar halaman; kolom cari selalu tampil. */
@Composable
internal fun KasirTabletHeader(
    info: KasirHeaderInfo,
    searchQuery: String,
    catalog: PosCatalogUiState,
    actions: KasirJualActions,
    onFilterClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            KasirTitle(colors, Modifier.weight(1f))
            PrinterIcon(info, actions, colors)
            KasirToolsMenu(info, actions, colors)
        }
        KasirSearchField(
            query = searchQuery,
            isPhone = false,
            focusOnOpen = false,
            actions = actions,
            colors = colors,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
        )
        KasirCategoryRow(
            catalog = catalog,
            isSearching = searchQuery.isNotBlank(),
            isPhone = false,
            onSelected = actions.onCategorySelected,
            onFilterClick = onFilterClick,
            colors = colors,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
}

@Composable
private fun KasirTitle(colors: DagaraColorTokens, modifier: Modifier) {
    Text(
        text = "Kasir",
        style = berandaTextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = colors.teks),
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun PrinterIcon(info: KasirHeaderInfo, actions: KasirJualActions, colors: DagaraColorTokens) {
    if (!info.isPrinterMissing && !info.isPrinterFailing) return
    KasirHeaderIcon(
        icon = OwnerIcons.PrinterOff,
        description = if (info.isPrinterMissing) "Printer belum diatur. Atur sekarang" else "Printer bermasalah saat terakhir dipakai. Periksa sekarang",
        tint = colors.teksPeringatan,
        testTag = if (info.isPrinterMissing) "kasir-printer-missing" else "kasir-printer-failing",
        onClick = actions.onPrinterClick,
    )
}

@Composable
internal fun KasirHeaderIcon(
    icon: ImageVector,
    description: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
    dotColor: Color? = null,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .offset(x = 11.dp, y = (-11).dp)
                    .size(8.dp)
                    .background(dotColor, CircleShape)
                    .testTag("$testTag-dot"),
            )
        }
    }
}

@Composable
private fun KasirToolsMenu(info: KasirHeaderInfo, actions: KasirJualActions, colors: DagaraColorTokens) {
    var isOpen by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        isOpen = false
        action()
    }
    Box {
        KasirHeaderIcon(
            icon = OwnerIcons.MenuGrid,
            description = if (info.heldCartsCount > 0) "Menu alat, ${info.heldCartsCount} transaksi diparkir" else "Menu alat",
            tint = colors.teks,
            dotColor = colors.hijau.takeIf { info.heldCartsCount > 0 },
            testTag = "kasir-tools",
            onClick = { isOpen = true },
        )
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            containerColor = colors.permukaan,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.garis),
        ) {
            KasirMenuRow("Transaksi diparkir", KasirJualIcons.Parked, "kasir-tools-parked", colors, count = info.heldCartsCount) {
                choose(actions.onOpenHeldCarts)
            }
            KasirMenuRow("Tahan transaksi ini", KasirJualIcons.Hold, "kasir-tools-hold", colors, enabled = info.canHoldCart) {
                choose(actions.onHoldCart)
            }
            KasirMenuRow("Kalkulator bahan", KasirJualIcons.Calculator, "kasir-tools-calculator", colors) {
                choose(actions.onOpenCalculator)
            }
        }
    }
}

@Composable
internal fun KasirMenuRow(
    label: String,
    icon: ImageVector,
    testTag: String,
    colors: DagaraColorTokens,
    enabled: Boolean = true,
    count: Int = 0,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(label, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, color = Color.Unspecified))
        },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (count > 0) {
            {
                Text(
                    count.toString(),
                    style = berandaTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = colors.teksKedua, tabularNumbers = true),
                )
            }
        } else {
            null
        },
        enabled = enabled,
        colors = MenuDefaults.itemColors(
            textColor = colors.teks,
            leadingIconColor = colors.teksKedua,
            disabledTextColor = colors.teksContoh,
            disabledLeadingIconColor = colors.teksContoh,
        ),
        onClick = onClick,
        modifier = Modifier.testTag(testTag),
    )
}

@Composable
private fun KasirSearchField(
    query: String,
    isPhone: Boolean,
    focusOnOpen: Boolean,
    actions: KasirJualActions,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    LaunchedEffect(focusOnOpen) { if (focusOnOpen) runCatching { focusRequester.requestFocus() } }
    val textStyle = berandaTextStyle(fontSize = 16.sp, lineHeight = 24.sp, color = colors.teks)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(if (isPhone) colors.hover else colors.permukaan)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) colors.fokus else if (isPhone) Color.Transparent else colors.garis,
                shape = shape,
            )
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OwnerIcons.Search, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp))
        BasicTextField(
            value = query,
            onValueChange = actions.onSearchChanged,
            singleLine = true,
            textStyle = textStyle,
            cursorBrush = SolidColor(colors.fokus),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                actions.onSubmitSearch()
            }),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { isFocused = it.isFocused }
                .semantics { contentDescription = "Cari produk atau SKU" }
                .testTag("kasir-search-field"),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Cari produk atau SKU", style = textStyle.copy(color = colors.teksContoh), maxLines = 1)
                    field()
                }
            },
        )
        if (query.isEmpty()) {
            KasirHeaderIcon(
                icon = ProdukIcons.Barcode,
                description = "Pindai barcode dengan kamera",
                tint = colors.teks,
                testTag = "kasir-scan-open",
                onClick = actions.onOpenScanner,
            )
        }
        if (isPhone || query.isNotEmpty()) {
            KasirHeaderIcon(
                icon = OwnerIcons.CloseX,
                description = if (isPhone) "Tutup pencarian" else "Hapus kata cari",
                tint = colors.teksKedua,
                testTag = "kasir-search-close",
                onClick = { actions.onSearchOpenChange(false) },
            )
        }
    }
}

@Composable
private fun KasirCategoryRow(
    catalog: PosCatalogUiState,
    isSearching: Boolean,
    isPhone: Boolean,
    onSelected: (String?) -> Unit,
    onFilterClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    // Sebelum semua produk tersalin ke HP, menyaring sebagian data akan menyesatkan.
    if (!catalog.isLocal) return
    // Mencari berlaku untuk semua kategori.
    val shownCategoryId = catalog.categoryId.takeUnless { isSearching }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            modifier = Modifier.weight(1f).testTag("kasir-categories"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp),
        ) {
            item(key = "semua") {
                CategoryPill("Semua", shownCategoryId == null, isPhone, colors, "kasir-category-all") { onSelected(null) }
            }
            items(catalog.categories, key = { it.id }) { category ->
                CategoryPill(category.name, shownCategoryId == category.id, isPhone, colors, "kasir-category-${category.id}") {
                    onSelected(category.id)
                }
            }
        }
        val isFiltered = catalog.onlyInStock || catalog.sort != PosCatalogSort.NAME
        KasirHeaderIcon(
            icon = OwnerIcons.SlidersAdjust,
            description = if (isFiltered) "Filter produk, sedang dipakai" else "Filter produk",
            tint = colors.teks,
            dotColor = colors.hijau.takeIf { isFiltered },
            testTag = "kasir-filter-open",
            onClick = onFilterClick,
        )
    }
}

@Composable
private fun CategoryPill(
    label: String,
    isSelected: Boolean,
    isPhone: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        val background = when {
            isSelected -> colors.tombolHijau
            isPhone -> colors.hover
            else -> colors.permukaan
        }
        Box(
            modifier = Modifier
                .height(36.dp)
                .clip(shape)
                .background(background)
                .border(1.dp, if (isSelected || isPhone) Color.Transparent else colors.garis, shape)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) colors.teksTombolHijau else colors.teks,
                ),
            )
        }
    }
}
