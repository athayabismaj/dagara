package id.dagara.app.ui.checkout.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.dashboard.owner.FilterFooter
import id.dagara.app.ui.dashboard.owner.FilterSection
import id.dagara.app.ui.dashboard.owner.FilterSheetContainer
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_TABLET_BREAKPOINT
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.SalesFilterChipOption
import id.dagara.app.ui.dashboard.owner.rememberGreenHeaderStatusBarTopDp
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberWarning
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerHeaderGlass
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerLine
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.OwnerOnlineDot
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite

/**
 * Header POS bergaya Owner berlatar [OwnerHeroGreen] dengan pola titik & cincin halus.
 * Secara default hanya menampilkan ikon cari dan scan; ketika ikon cari diketuk,
 * header beranimasi menjadi bar pencarian penuh seperti halaman Owner.
 */
@Composable
internal fun PosMinimalistHeader(
    isTabletSplit: Boolean,
    searchQuery: String,
    onSearchChanged: (String) -> Unit,
    onOpenCameraScanner: () -> Unit,
    heldCartsCount: Int,
    cartItemCount: Int,
    onOpenHeldCarts: () -> Unit,
    onOpenHoldCartDialog: () -> Unit,
    onOpenMaterialEstimator: () -> Unit,
    isOnline: Boolean = true,
    pendingSyncCount: Int = 0,
    otherUsersPendingSyncCount: Int = 0,
    isPrinterReady: Boolean = true,
    onStatusClick: (() -> Unit)? = null,
    onPrinterClick: (() -> Unit)? = null,
    shiftSubtitle: String? = null,
    isCollapsed: Boolean = false,
    isSearchExpanded: Boolean = false,
    onOpenSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    onSubmitSearch: () -> Unit = {},
    autoFocusSearch: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val statusBarTopDp = rememberGreenHeaderStatusBarTopDp(minTopDp = 24.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(OwnerHeroGreen)
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clipToBounds()
        ) {
            DotsPattern(
                dotRadius = 1.5.dp,
                step = 20.dp,
                maskAtBottomRight = true,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(width = 190.dp, height = 110.dp)
            )
            RingsPattern(
                radii = listOf(56.dp, 98.dp, 140.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                    .offset(x = 90.dp, y = (-90).dp)
                    .size(300.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBarTopDp)
                .height(56.dp)
                .padding(start = 20.dp, end = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isSearchExpanded,
                modifier = Modifier.fillMaxWidth(),
                contentKey = { it },
                transitionSpec = {
                    (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) {
                            if (targetState) it / 7 else -it / 7
                        })
                        .togetherWith(
                            fadeOut(tween(190, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(190, easing = FastOutSlowInEasing)) {
                                    if (targetState) -it / 7 else it / 7
                                }
                        )
                },
                label = "posHeaderSearchTransition"
            ) { searchMode ->
                if (searchMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(width = 36.dp, height = 48.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .wrapContentSize(align = Alignment.CenterEnd, unbounded = true)
                                    .size(PosMetrics.MinTouchTarget)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClick = onCloseSearch)
                                    .semantics { contentDescription = "Tutup pencarian" }
                                    .testTag("pos-search-back"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = OwnerIcons.ChevronLeft,
                                    contentDescription = null,
                                    tint = OnBrand,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        PosHeaderSearchCapsule(
                            searchQuery = searchQuery,
                            onSearchChanged = onSearchChanged,
                            onOpenCameraScanner = onOpenCameraScanner,
                            onSubmitSearch = onSubmitSearch,
                            showBorder = false,
                            autoFocus = autoFocusSearch,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    val alertStatus = resolvePosAlertStatus(
                        isOnline = isOnline,
                        pendingSyncCount = pendingSyncCount,
                        otherUsersPendingSyncCount = otherUsersPendingSyncCount,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Kasir",
                                style = PosTypography.title(OnBrand).copy(
                                    fontSize = 20.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.01).em
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isTabletSplit) {
                                if (!shiftSubtitle.isNullOrBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .then(
                                                if (alertStatus == null && onStatusClick != null) {
                                                    Modifier.clickable(role = Role.Button, onClick = onStatusClick)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .padding(vertical = 1.dp)
                                            .semantics {
                                                contentDescription = if (alertStatus == null) {
                                                    "Terminal online, $shiftSubtitle"
                                                } else {
                                                    shiftSubtitle
                                                }
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (alertStatus == null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(OwnerOnlineDot)
                                            )
                                        }
                                        Text(
                                            text = shiftSubtitle,
                                            style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.Normal),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            } else if (alertStatus != null) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(
                                            if (onStatusClick != null) {
                                                Modifier.clickable(role = Role.Button, onClick = onStatusClick)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(vertical = 1.dp)
                                        .semantics {
                                            contentDescription = "Status terminal: ${alertStatus.label}"
                                        }
                                        .testTag("pos-status-pill"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(alertStatus.dotColor)
                                    )
                                    AnimatedVisibility(
                                        visible = !isCollapsed && !shiftSubtitle.isNullOrBlank(),
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        val compactShiftText = shiftSubtitle.orEmpty().substringBefore(" · ")
                                        Text(
                                            text = "${alertStatus.label} · $compactShiftText",
                                            style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.Normal),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isCollapsed || shiftSubtitle.isNullOrBlank()) {
                                        Text(
                                            text = alertStatus.label,
                                            style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.Normal),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            } else if (!shiftSubtitle.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .then(
                                            if (onStatusClick != null) {
                                                Modifier.clickable(role = Role.Button, onClick = onStatusClick)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(vertical = 1.dp)
                                        .semantics {
                                            contentDescription = "Terminal online, $shiftSubtitle"
                                        }
                                        .testTag("pos-shift-status"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(OwnerOnlineDot)
                                    )
                                    val displayShift = if (isCollapsed) {
                                        shiftSubtitle.substringBefore(" · ")
                                    } else {
                                        shiftSubtitle
                                    }
                                    Text(
                                        text = displayShift,
                                        style = PosTypography.caption(OwnerOnGreenMuted, FontWeight.Normal),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        PosHeaderActionGroup(
                            showStatusPill = isTabletSplit,
                            heldCartsCount = heldCartsCount,
                            cartItemCount = cartItemCount,
                            onOpenHeldCarts = onOpenHeldCarts,
                            onOpenHoldCartDialog = onOpenHoldCartDialog,
                            onOpenMaterialEstimator = onOpenMaterialEstimator,
                            onOpenSearch = onOpenSearch,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            otherUsersPendingSyncCount = otherUsersPendingSyncCount,
                            isPrinterReady = isPrinterReady,
                            onStatusClick = onStatusClick,
                            onPrinterClick = onPrinterClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PosHeaderSearchCapsule(
    searchQuery: String,
    onSearchChanged: (String) -> Unit,
    onOpenCameraScanner: () -> Unit,
    modifier: Modifier = Modifier,
    onSubmitSearch: () -> Unit = {},
    showBorder: Boolean = false,
    autoFocus: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    Surface(
        modifier = modifier.height(PosMetrics.SearchBarHeight),
        shape = RoundedCornerShape(999.dp),
        color = SurfaceWhite,
        border = if (showBorder) BorderStroke(1.dp, OwnerLine) else null,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = OwnerIcons.Search,
                contentDescription = "Cari produk kasir",
                tint = OwnerTextMuted,
                modifier = Modifier.size(18.dp)
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchChanged,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            onSubmitSearch()
                            defaultKeyboardAction(ImeAction.Done)
                        }
                    ),
                    textStyle = PosTypography.body(OwnerTextPrimary),
                    cursorBrush = SolidColor(Brand),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("pos-search-input"),
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Cari produk atau barcode...",
                                style = PosTypography.body(OwnerTextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                )
            }

            if (searchQuery.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = PosMetrics.SearchBarHeight)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = { onSearchChanged("") }),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = OwnerIcons.CloseX,
                        contentDescription = "Hapus Pencarian",
                        tint = OwnerTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(OwnerLine)
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = PosMetrics.SearchBarHeight)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onOpenCameraScanner),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = "Scan Barcode Kamera",
                            tint = OwnerGreenInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosHeaderActionGroup(
    showStatusPill: Boolean,
    heldCartsCount: Int,
    cartItemCount: Int,
    onOpenHeldCarts: () -> Unit,
    onOpenHoldCartDialog: () -> Unit,
    onOpenMaterialEstimator: () -> Unit,
    onOpenSearch: () -> Unit,
    isOnline: Boolean,
    pendingSyncCount: Int,
    otherUsersPendingSyncCount: Int,
    isPrinterReady: Boolean,
    onStatusClick: (() -> Unit)?,
    onPrinterClick: (() -> Unit)?,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val hasAlertStatus = resolvePosAlertStatus(
        isOnline = isOnline,
        pendingSyncCount = pendingSyncCount,
        otherUsersPendingSyncCount = otherUsersPendingSyncCount,
    ) != null
    val showAlertPill = showStatusPill && hasAlertStatus

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        if (heldCartsCount > 0) {
            Box(
                modifier = Modifier
                    .heightIn(min = PosMetrics.MinTouchTarget)
                    .padding(end = if (showAlertPill || !isPrinterReady) 6.dp else 2.dp)
                    .clickable(role = Role.Button, onClick = onOpenHeldCarts),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = OwnerHeaderGlass,
                    shadowElevation = 0.dp,
                    modifier = Modifier.height(32.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(OwnerAmberWarning)
                        )
                        Text(
                            text = "Parkir $heldCartsCount",
                            style = PosTypography.caption(OnBrand, FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (showAlertPill) {
            PosStatusPill(
                isOnline = isOnline,
                pendingSyncCount = pendingSyncCount,
                otherUsersPendingSyncCount = otherUsersPendingSyncCount,
                onClick = onStatusClick,
                modifier = Modifier.padding(end = if (!isPrinterReady) 6.dp else 4.dp)
            )
        }

        if (!isPrinterReady) {
            PosPrinterOffBadge(
                onClick = onPrinterClick ?: onStatusClick,
                modifier = Modifier.padding(end = 4.dp)
            )
        }

        Box(
            modifier = Modifier.size(width = 44.dp, height = 48.dp)
        ) {
            Box(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.Center, unbounded = true)
                    .size(PosMetrics.MinTouchTarget)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenSearch)
                    .semantics { contentDescription = "Cari produk kasir" }
                    .testTag("pos-toggle-search"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = OwnerIcons.Search,
                    contentDescription = null,
                    tint = OnBrand,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier.size(width = 36.dp, height = 48.dp)
            ) {
                Box(
                    modifier = Modifier
                        .wrapContentSize(align = Alignment.CenterStart, unbounded = true)
                        .size(PosMetrics.MinTouchTarget)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = { menuExpanded = true })
                        .semantics { contentDescription = "Menu kasir lainnya" }
                        .testTag("pos-header-more-menu"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = null,
                        tint = OnBrand,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = SurfaceWhite
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (heldCartsCount > 0) {
                                "Transaksi diparkir ($heldCartsCount)"
                            } else {
                                "Transaksi diparkir"
                            },
                            style = PosTypography.bodyMedium(OwnerTextPrimary)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.PauseCircleOutline,
                            contentDescription = null,
                            tint = OwnerTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onOpenHeldCarts()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Tahan transaksi ini",
                            style = PosTypography.bodyMedium(
                                if (cartItemCount > 0) OwnerTextPrimary else OwnerTextMuted
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = null,
                            tint = if (cartItemCount > 0) OwnerGreenInk else OwnerTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    enabled = cartItemCount > 0,
                    onClick = {
                        menuExpanded = false
                        onOpenHoldCartDialog()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Kalkulator bahan",
                            style = PosTypography.bodyMedium(OwnerTextPrimary)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Calculate,
                            contentDescription = null,
                            tint = OwnerGreenInk,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    modifier = Modifier.testTag("pos-open-calculator"),
                    onClick = {
                        menuExpanded = false
                        onOpenMaterialEstimator()
                    }
                )
            }
        }
    }
}

private data class PosStatusVisual(
    val dotColor: Color,
    val label: String,
)

@Suppress("UNUSED_PARAMETER")
private fun resolvePosAlertStatus(
    isOnline: Boolean,
    pendingSyncCount: Int,
    otherUsersPendingSyncCount: Int,
): PosStatusVisual? {
    // Offline dan perubahan milik kasir ini tampil lewat strip Offline di status bar dan tombol bundar
    // sinkron. Pil header hanya untuk data kasir lain di perangkat ini yang belum terkirim (tidak tampil di
    // strip maupun tombol).
    return if (otherUsersPendingSyncCount > 0) {
        PosStatusVisual(OwnerAmberWarning, "Kasir lain: $otherUsersPendingSyncCount belum terkirim")
    } else {
        null
    }
}

@Composable
internal fun PosPrinterOffBadge(
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = PosMetrics.MinTouchTarget)
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .semantics { contentDescription = "Printer belum terhubung" }
            .testTag("pos-printer-off-badge"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = OwnerHeaderGlass,
            shadowElevation = 0.dp,
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = OwnerIcons.PrinterOff,
                    contentDescription = null,
                    tint = OwnerAmberWarning,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun PosStatusPill(
    isOnline: Boolean,
    pendingSyncCount: Int,
    otherUsersPendingSyncCount: Int = 0,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val visual = resolvePosAlertStatus(
        isOnline = isOnline,
        pendingSyncCount = pendingSyncCount,
        otherUsersPendingSyncCount = otherUsersPendingSyncCount,
    ) ?: return

    Box(
        modifier = modifier
            .heightIn(min = PosMetrics.MinTouchTarget)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .semantics { contentDescription = "Status terminal: ${visual.label}" }
            .testTag("pos-status-pill"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = OwnerHeaderGlass,
            shadowElevation = 0.dp,
            modifier = Modifier.height(32.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(visual.dotColor)
                )
                Text(
                    text = visual.label,
                    style = PosTypography.caption(OnBrand, FontWeight.Medium),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun PosFilterChipsRow(
    categories: List<String>,
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    activeFilterCount: Int,
    onOpenFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allCategory = "Semua Kategori"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PosMetrics.SmallGap)
    ) {
        PosFilterTriggerChip(
            activeFilterCount = activeFilterCount,
            onClick = onOpenFilter,
            modifier = Modifier.testTag("pos-open-filter")
        )

        if (categories.size > 1) {
            PosFilterChipPill(
                label = "Semua",
                isSelected = selectedCategory == allCategory,
                onClick = { onCategorySelected(allCategory) }
            )

            categories.filter { it != allCategory }.forEach { category ->
                PosFilterChipPill(
                    label = category,
                    isSelected = selectedCategory == category,
                    onClick = { onCategorySelected(category) }
                )
            }
        }
    }
}

@Composable
private fun PosFilterTriggerChip(
    activeFilterCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = activeFilterCount > 0
    Box(
        modifier = modifier
            .heightIn(min = PosMetrics.MinTouchTarget)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isActive) BrandTint else SurfaceWhite,
            shadowElevation = 0.dp,
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = OwnerIcons.FilterSliders,
                    contentDescription = null,
                    tint = if (isActive) OwnerGreenInk else OwnerTextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Filter",
                    style = PosTypography.bodyMedium(
                        color = if (isActive) OwnerGreenInk else OwnerTextMuted
                    )
                )
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Brand),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeFilterCount.toString(),
                            style = PosTypography.caption(OnBrand, FontWeight.SemiBold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosFilterChipPill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = PosMetrics.MinTouchTarget)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isSelected) Brand else SurfaceWhite,
            shadowElevation = 0.dp,
            modifier = Modifier.height(34.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (isSelected) OnBrand else OwnerTextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = label,
                    style = PosTypography.bodyMedium(
                        color = if (isSelected) OnBrand else OwnerTextMuted
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun PosFilterDialog(
    categories: List<String>,
    selectedCategory: String,
    onlyInStock: Boolean,
    onApplyFilter: (category: String, onlyInStock: Boolean) -> Unit,
    onResetFilter: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var tempCategory by remember(selectedCategory) { mutableStateOf(selectedCategory) }
    var tempOnlyInStock by remember(onlyInStock) { mutableStateOf(onlyInStock) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= OWNER_FILTER_TABLET_BREAKPOINT
        val availableHeight = maxHeight

        FilterSheetContainer(
            title = "Filter produk",
            isTablet = isTablet,
            availableHeight = availableHeight,
            onDismiss = onDismiss,
            sheetTestTag = "pos-filter-sheet",
            closeTestTag = "pos-filter-close",
            maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
            footer = {
                FilterFooter(
                    isTablet = isTablet,
                    onReset = onResetFilter,
                    onApply = { onApplyFilter(tempCategory, tempOnlyInStock) },
                    resetTestTag = "pos-filter-reset",
                    applyTestTag = "pos-filter-apply"
                )
            }
        ) {
            val sectionSpacing = if (isTablet) 24.dp else 28.dp

            FilterSection(
                label = "Ketersediaan stok",
                columns = 2,
                options = listOf(
                    SalesFilterChipOption(
                        id = "all",
                        label = "Semua produk",
                        selected = !tempOnlyInStock,
                        testTag = "pos-filter-stock-all",
                        onClick = { tempOnlyInStock = false }
                    ),
                    SalesFilterChipOption(
                        id = "available",
                        label = "Stok tersedia (>0)",
                        selected = tempOnlyInStock,
                        testTag = "pos-filter-stock-available",
                        onClick = { tempOnlyInStock = true }
                    )
                )
            )

            Spacer(modifier = Modifier.height(sectionSpacing))

            FilterSection(
                label = "Kategori produk",
                columns = 2,
                options = categories.map { category ->
                    SalesFilterChipOption(
                        id = category,
                        label = category,
                        selected = category == tempCategory,
                        testTag = "pos-filter-cat-$category",
                        onClick = { tempCategory = category }
                    )
                }
            )
        }
    }
}
