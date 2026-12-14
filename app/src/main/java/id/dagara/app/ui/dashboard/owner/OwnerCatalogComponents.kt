package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

internal val OWNER_CATALOG_TABLET_BREAKPOINT = OWNER_SECONDARY_TABLET_BREAKPOINT
private val CatalogDangerColor = Color(0xFFB3123F)
private val CatalogDangerBorderColor = Color(0xFFF5C6D3)

internal data class CatalogBreakdownMetric(
    val label: String,
    val value: String
)

internal enum class CatalogSaveErrorTarget {
    NONE,
    NAME,
    SYMBOL,
    NETWORK_TOAST,
    GENERIC_TOAST
}

internal fun isCatalogErrorMessage(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    return message.contains("gagal", ignoreCase = true) ||
        message.contains("tidak", ignoreCase = true) ||
        message.contains("kosong", ignoreCase = true)
}

internal fun classifyCatalogSaveError(message: String?): CatalogSaveErrorTarget {
    if (message.isNullOrBlank()) return CatalogSaveErrorTarget.NONE
    val lower = message.lowercase()
    val isSuccess = "berhasil" in lower && ("disimpan" in lower || "dihapus" in lower)
    if (isSuccess) return CatalogSaveErrorTarget.NONE
    if (UserFacingErrorMapper.isNetworkOrServerMessage(message)) return CatalogSaveErrorTarget.NETWORK_TOAST
    val isSymbol = listOf("simbol", "singkatan", "symbol").any { it in lower }
    if (isSymbol) return CatalogSaveErrorTarget.SYMBOL
    val isName = listOf("nama", "name", "duplikat", "sudah ada", "terdaftar").any { it in lower }
    if (isName) return CatalogSaveErrorTarget.NAME
    return CatalogSaveErrorTarget.GENERIC_TOAST
}

internal fun formatCatalogCreatedDate(rawCreatedAt: String): String {
    val trimmed = rawCreatedAt.trim()
    if (trimmed.isEmpty()) return "-"
    val zone = ZoneId.systemDefault()
    val date = runCatching { OffsetDateTime.parse(trimmed).atZoneSameInstant(zone).toLocalDate() }
        .recoverCatching { Instant.parse(trimmed).atZone(zone).toLocalDate() }
        .recoverCatching { LocalDate.parse(trimmed.substringBefore("T")) }
        .getOrNull()
        ?: return trimmed.substringBefore("T").ifBlank { "-" }
    return "${date.dayOfMonth} ${indonesianShortMonth(date.monthValue)} ${date.year}"
}

/**
 * Mengakumulasi halaman item terpaginasi pada route daftar master catalog Owner (Satuan / Kategori)
 * sehingga mendukung infinite scroll tanpa mengubah ViewModel/Repository.
 */
@Composable
internal fun <T> rememberAccumulatedCatalogItems(
    pageItems: List<T>,
    page: Int,
    isLoading: Boolean,
    hasError: Boolean,
    searchQuery: String,
    keyOf: (T) -> String
): List<T> {
    var accumulated by remember { mutableStateOf<List<T>>(emptyList()) }
    var lastLoadedPage by remember { mutableIntStateOf(0) }
    var lastSearchQuery by remember { mutableStateOf(searchQuery) }

    LaunchedEffect(pageItems, page, isLoading, hasError, searchQuery) {
        if (searchQuery != lastSearchQuery) {
            lastSearchQuery = searchQuery
            lastLoadedPage = 0
        }
        if (!isLoading && !hasError) {
            if (page <= 1) {
                accumulated = pageItems
                lastLoadedPage = 1
            } else if (page > lastLoadedPage) {
                accumulated = (accumulated + pageItems).distinctBy(keyOf)
                lastLoadedPage = page
            } else if (page == lastLoadedPage) {
                val updatedById = pageItems.associateBy(keyOf)
                accumulated = accumulated.map { existing ->
                    updatedById[keyOf(existing)] ?: existing
                }
            }
        }
    }
    return accumulated
}

@Composable
internal fun rememberCatalogBackHandler(
    onBack: (() -> Unit)?,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    activeNavDestination: DashboardNavDestination
): Pair<() -> Unit, (DashboardNavDestination) -> Unit> {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: onBack ?: {
        destinationNavigator?.invoke(AdminDestination.StockHub) ?: onStockClick()
    }

    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub)
            DashboardNavDestination.STOK ->
                if (activeNavDestination == DashboardNavDestination.STOK) navigateBack()
                else destinationNavigator?.invoke(AdminDestination.StockHub) ?: onStockClick()
            DashboardNavDestination.MENU ->
                if (activeNavDestination == DashboardNavDestination.MENU) navigateBack()
                else destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }
    return navigateBack to handleNavSelect
}

@Composable
internal fun CatalogHeaderBar(
    title: String,
    isSearchExpanded: Boolean,
    searchQuery: String,
    searchPlaceholder: String,
    searchContentDescription: String,
    backTestTag: String,
    searchToggleTestTag: String,
    searchBackTestTag: String,
    searchInputTestTag: String,
    searchClearTestTag: String,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    autoFocusSearch: Boolean,
    showFilterAction: Boolean = false,
    isFiltered: Boolean = false,
    filterTestTag: String = "",
    filterContentDescription: String = "",
    onOpenFilter: () -> Unit = {},
    showCollapsedAddCta: Boolean = false,
    collapsedAddTestTag: String = "",
    collapsedAddContentDescription: String = "",
    onAddClick: () -> Unit = {}
) {
    OwnerSecondaryTopBar(
        title = title,
        isSearchExpanded = isSearchExpanded,
        searchQuery = searchQuery,
        isFiltered = isFiltered,
        showCollapsedAddCta = showCollapsedAddCta,
        onBack = onBack,
        onOpenSearch = onOpenSearch,
        onCloseSearch = onCloseSearch,
        onSearchChanged = onSearchChanged,
        autoFocusSearch = autoFocusSearch,
        backTestTag = backTestTag,
        searchTestTag = searchToggleTestTag,
        searchBackTestTag = searchBackTestTag,
        searchInputTestTag = searchInputTestTag,
        searchClearTestTag = searchClearTestTag,
        searchPlaceholder = searchPlaceholder,
        searchContentDescription = searchContentDescription,
        showFilterAction = showFilterAction,
        filterTestTag = filterTestTag,
        filterContentDescription = filterContentDescription,
        onOpenFilter = onOpenFilter,
        collapsedAddTestTag = collapsedAddTestTag,
        collapsedAddContentDescription = collapsedAddContentDescription,
        onAddClick = onAddClick
    )
}

@Composable
internal fun CatalogSummaryStats(
    totalLabel: String,
    totalCount: Long,
    unitLabel: String,
    countTestTag: String,
    breakdownMetrics: List<CatalogBreakdownMetric> = emptyList(),
    modifier: Modifier = Modifier,
    isTablet: Boolean = false
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OwnerSecondaryHeroSummary(
            label = totalLabel,
            totalCount = totalCount,
            unitLabel = unitLabel,
            totalCountTestTag = countTestTag,
            isTablet = isTablet
        )

        if (breakdownMetrics.size == 2) {
            Spacer(modifier = Modifier.height(20.dp))

            val statsItems = remember(breakdownMetrics) {
                breakdownMetrics.map { metric ->
                    GreenHeaderStatSpec(
                        label = metric.label,
                        value = metric.value
                    )
                }
            }
            GreenHeaderStatsCard(
                items = statsItems,
                verticalPadding = if (isTablet) 14.dp else 16.dp,
                columnHorizontalPadding = 16.dp
            )
        }
    }
}

@Composable
internal fun CatalogListHeaderSection(
    addButtonLabel: String,
    addButtonTestTag: String,
    sectionTitle: String,
    sortLabel: String,
    sortTestTag: String,
    onAddClick: () -> Unit,
    isTablet: Boolean = false
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OwnerSecondaryPrimaryAddButton(
            onClick = onAddClick,
            testTag = addButtonTestTag,
            label = addButtonLabel
        )

        Spacer(modifier = Modifier.height(24.dp))

        OwnerSecondarySectionHeaderRow(
            sectionTitle = sectionTitle,
            sortLabel = sortLabel,
            sortTestTag = sortTestTag,
            isTablet = isTablet
        )
    }
}

@Composable
internal fun CatalogIconCircleBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(SurfaceWhite)
            .border(1.dp, OwnerBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = OwnerGreenInk,
            size = 20.dp
        )
    }
}

@Composable
internal fun CatalogListRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leading()

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = OwnerTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.cssLineBoxHeight(20.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerTextMuted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ChevronRight,
                tint = Color(0xFF3A3D3B),
                size = 20.dp
            )
        }
    }
}

@Composable
internal fun CatalogListDivider(
    color: Color = OwnerLine
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 52.dp)
            .height(1.dp)
            .background(color)
    )
}

@Composable
internal fun <T> OwnerCatalogDataScreen(
    items: List<T>,
    itemKey: (T) -> String,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    listTestTag: String,
    footerLoadingText: String,
    footerEndText: String,
    footerTestTag: String,
    footerRetryTestTag: String,
    headerBar: @Composable () -> Unit,
    summaryStats: @Composable (isTablet: Boolean) -> Unit,
    listHeaderSection: @Composable () -> Unit,
    rowContent: @Composable (T) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.STOK,
    title: String = "",
    topBar: (@Composable (isCollapsed: Boolean) -> Unit)? = null,
    statsContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    phoneCollapsibleSheetHeader: (@Composable () -> Unit)? = null,
    sectionHeaderContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    initialPhoneHeaderCollapsed: Boolean = false,
    phoneFloatingActions: List<OwnerSpeedDialAction> = emptyList(),
    showPhoneFloatingActions: Boolean = true,
    phoneFloatingSpeedDialTestTag: String = "catalog-speed-dial-fab"
) {
    OwnerSecondaryLazyListScaffold(
        title = title,
        items = items,
        itemKey = itemKey,
        footerStatus = footerStatus,
        hasMorePages = hasMorePages,
        listTestTag = listTestTag,
        topBar = { isCollapsed ->
            if (topBar != null) topBar(isCollapsed) else headerBar()
        },
        summaryContent = summaryStats,
        statsContent = statsContent,
        phoneCollapsibleSheetHeader = phoneCollapsibleSheetHeader,
        sectionHeaderContent = { isTablet ->
            if (sectionHeaderContent != null) {
                sectionHeaderContent(isTablet)
            } else {
                listHeaderSection()
            }
        },
        itemContent = { item, _ ->
            rowContent(item)
        },
        footerContent = {
            ListFooterState(
                status = footerStatus,
                onRetry = onRetryLoadMore,
                loadingText = footerLoadingText,
                endText = footerEndText,
                footerTestTag = footerTestTag,
                retryTestTag = footerRetryTestTag
            )
        },
        onLoadMore = onLoadMore,
        onNavSelect = onNavSelect,
        activeNavDestination = activeNavDestination,
        listState = listState,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        phoneFloatingActions = phoneFloatingActions,
        showPhoneFloatingActions = showPhoneFloatingActions,
        phoneFloatingSpeedDialTestTag = phoneFloatingSpeedDialTestTag,
        modifier = modifier
    )
}

@Composable
internal fun OwnerCatalogEmptyScreen(
    headerBar: @Composable () -> Unit,
    summaryStats: @Composable (isTablet: Boolean) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    centerPanelContent: Boolean,
    panelContent: @Composable (isTablet: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.STOK,
    title: String = "",
    statsContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    initialPhoneHeaderCollapsed: Boolean = false,
    phoneFloatingActions: List<OwnerSpeedDialAction> = emptyList(),
    showPhoneFloatingActions: Boolean = true,
    phoneFloatingSpeedDialTestTag: String = "secondary-speed-dial-fab",
    phoneFloatingSpeedDialContentDescription: String = "Menu aksi",
) {
    OwnerSecondaryEmptyScaffold(
        title = title,
        topBar = headerBar,
        summaryContent = summaryStats,
        statsContent = statsContent,
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        activeNavDestination = activeNavDestination,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        phoneFloatingActions = phoneFloatingActions,
        showPhoneFloatingActions = showPhoneFloatingActions,
        phoneFloatingSpeedDialTestTag = phoneFloatingSpeedDialTestTag,
        phoneFloatingSpeedDialContentDescription = phoneFloatingSpeedDialContentDescription,
        modifier = modifier
    )
}

@Composable
internal fun CatalogLoadingSkeleton(
    compact: Boolean,
    testTag: String
) {
    val count = if (compact) 4 else 5
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkeletonBox(modifier = Modifier.width(120.dp).height(18.dp), shape = RoundedCornerShape(6.dp))
            SkeletonBox(modifier = Modifier.width(96.dp).height(14.dp), shape = RoundedCornerShape(6.dp))
        }
        Spacer(modifier = Modifier.height(12.dp))
        repeat(count) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SkeletonBox(modifier = Modifier.size(40.dp), shape = CircleShape)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SkeletonBox(modifier = Modifier.width(140.dp).height(16.dp), shape = RoundedCornerShape(6.dp))
                    SkeletonBox(modifier = Modifier.width(120.dp).height(12.dp), shape = RoundedCornerShape(6.dp))
                }
                SkeletonBox(modifier = Modifier.size(20.dp), shape = RoundedCornerShape(6.dp))
            }
            if (index < count - 1) {
                CatalogListDivider()
            }
        }
    }
}

@Composable
internal fun CatalogErrorPanel(
    message: String,
    retryTestTag: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = message,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = OwnerTextMuted
            ),
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OwnerHeroGreen)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onRetry
                )
                .padding(horizontal = 20.dp)
                .testTag(retryTestTag),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Muat ulang",
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                )
            )
        }
    }
}

@Composable
internal fun CatalogDeleteDangerButton(
    label: String,
    busyLabel: String,
    isBusy: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceWhite)
            .border(1.dp, CatalogDangerBorderColor, RoundedCornerShape(16.dp))
            .clickable(
                enabled = !isBusy,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.Trash,
            tint = CatalogDangerColor,
            size = 20.dp
        )
        Text(
            text = if (isBusy) busyLabel else label,
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = CatalogDangerColor
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
    }
}

@Composable
internal fun CatalogDeleteConfirmDialog(
    title: String,
    message: String,
    isBusy: Boolean,
    dialogTestTag: String,
    cancelTestTag: String,
    confirmTestTag: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    id.dagara.app.ui.components.AppAlertDialog(
        title = title,
        message = message,
        onDismiss = onDismiss,
        confirmText = if (isBusy) "Menghapus..." else "Hapus",
        onConfirm = onConfirm,
        dismissText = "Batal",
        isDestructive = true,
        confirmEnabled = !isBusy,
        isLoading = isBusy,
        dismissOnClickOutside = !isBusy,
        dialogTestTag = dialogTestTag,
        dismissTestTag = cancelTestTag,
        confirmTestTag = confirmTestTag
    )
}

@Composable
internal fun OwnerCatalogFormScaffold(
    pageTitle: String,
    buttonLabel: String,
    heroIcon: ImageVector,
    heroTitle: String,
    heroSubtitle: String,
    heroChecks: List<String>,
    isSaveEnabled: Boolean,
    isSaving: Boolean,
    backTestTag: String,
    saveButtonTestTag: String,
    loadingTestTag: String,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.STOK,
    formContent: @Composable (isTablet: Boolean) -> Unit
) {
    OwnerSecondaryFormScaffold(
        title = pageTitle,
        topBar = {
            OwnerSecondaryBackTopBar(
                title = pageTitle,
                onBack = onBack,
                backTestTag = backTestTag
            )
        },
        tabletHeroContent = {
            OwnerSecondaryFormHeroPanel(
                icon = heroIcon,
                heroTitle = heroTitle,
                heroSubtitle = heroSubtitle,
                heroChecks = heroChecks
            )
        },
        onNavSelect = onNavSelect,
        activeNavDestination = activeNavDestination,
        modifier = modifier,
        bottomBar = { isTablet ->
            if (isTablet) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 40.dp, top = 12.dp, end = 32.dp, bottom = 24.dp)
                ) {
                    SaveCustomerButton(
                        enabled = isSaveEnabled,
                        isSaving = isSaving,
                        onClick = onSubmit,
                        label = buttonLabel,
                        buttonTestTag = saveButtonTestTag,
                        loadingTestTag = loadingTestTag
                    )
                }
            } else {
                StickyActionBar(
                    enabled = isSaveEnabled,
                    isSaving = isSaving,
                    onSaveClick = onSubmit,
                    buttonLabel = buttonLabel,
                    buttonTestTag = saveButtonTestTag,
                    loadingTestTag = loadingTestTag
                )
            }
        }
    ) { isTablet ->
        formContent(isTablet)
    }
}
