package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tbterminal.app.ui.dashboard.cashier.LocalCashierScreenChrome
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerAmberWarning
import com.tbterminal.app.ui.theme.OwnerHeroGreen
import com.tbterminal.app.ui.theme.OwnerLine
import com.tbterminal.app.ui.theme.OwnerOnGreenMuted
import com.tbterminal.app.ui.theme.OwnerOnlineDot
import com.tbterminal.app.ui.theme.OwnerPageBg
import com.tbterminal.app.ui.theme.OwnerTabletLine
import com.tbterminal.app.ui.theme.OwnerTabletSheetBg
import com.tbterminal.app.ui.theme.OwnerTextMuted
import com.tbterminal.app.ui.theme.OwnerTextPrimary
import com.tbterminal.app.ui.theme.SurfaceWhite
import java.math.BigDecimal

internal val OWNER_SECONDARY_TABLET_BREAKPOINT = 600.dp

internal val LocalOwnerSheetMinContentHeight = compositionLocalOf<Dp?> { null }

internal data class OwnerTopBarIconAction(
    val icon: ImageVector,
    val contentDescription: String,
    val testTag: String,
    val onClick: () -> Unit,
)

/**
 * Top bar adaptif standar untuk halaman turunan owner:
 * - Mode normal: tombol kembali, judul (20sp Bold), pill "+ Tambah" saat header collapsed di HP,
 *   serta ikon Cari & Filter (48dp touch target) dengan indikator dot saat filter aktif.
 * - Mode pencarian: diganti [SearchTopBar].
 */
@Composable
internal fun OwnerSecondaryTopBar(
    title: String,
    isSearchExpanded: Boolean,
    searchQuery: String,
    isFiltered: Boolean,
    showCollapsedAddCta: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchChanged: (String) -> Unit,
    autoFocusSearch: Boolean,
    backTestTag: String,
    searchTestTag: String,
    searchBackTestTag: String,
    searchInputTestTag: String,
    searchClearTestTag: String,
    searchPlaceholder: String,
    searchContentDescription: String,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
    titleTestTag: String = "green-header-title",
    showFilterAction: Boolean = true,
    filterTestTag: String = "",
    filterContentDescription: String = "",
    onOpenFilter: () -> Unit = {},
    collapsedAddTestTag: String = "",
    collapsedAddContentDescription: String = "",
    onAddClick: () -> Unit = {},
    trailingAction: OwnerTopBarIconAction? = null,
) {
    AnimatedContent(
        targetState = isSearchExpanded,
        modifier = modifier.fillMaxWidth(),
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
        label = "ownerSecondaryTopBarSearchTransition"
    ) { searchMode ->
        if (searchMode) {
            SearchTopBar(
                query = searchQuery,
                onQueryChanged = onSearchChanged,
                onCloseSearch = onCloseSearch,
                autoFocus = autoFocusSearch,
                placeholder = searchPlaceholder,
                backTestTag = searchBackTestTag,
                inputTestTag = searchInputTestTag,
                clearTestTag = searchClearTestTag,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showBackButton) {
                    Box(
                        modifier = Modifier.size(width = 36.dp, height = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.CenterEnd, unbounded = true)
                                .size(48.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onBack
                                )
                                .semantics { contentDescription = "Kembali" }
                                .testTag(backTestTag),
                            contentAlignment = Alignment.Center
                        ) {
                            OwnerVectorIcon(
                                imageVector = OwnerIcons.ChevronLeft,
                                tint = OnBrand,
                                size = 24.dp
                            )
                        }
                    }
                }

                Text(
                    text = title,
                    style = ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = OnBrand,
                        letterSpacing = (-0.01).em
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                        .testTag(titleTestTag)
                )

                AnimatedVisibility(
                    visible = showCollapsedAddCta,
                    enter = greenHeaderCollapsedActionEnter(),
                    exit = greenHeaderCollapsedActionExit()
                ) {
                    OwnerSecondaryCollapsedAddCta(
                        contentDescription = collapsedAddContentDescription,
                        testTag = collapsedAddTestTag,
                        onClick = onAddClick
                    )
                }

                val searchButton: @Composable (Modifier) -> Unit = { buttonModifier ->
                    Box(
                        modifier = buttonModifier
                            .size(48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onOpenSearch
                            )
                            .semantics { contentDescription = searchContentDescription }
                            .testTag(searchTestTag),
                        contentAlignment = Alignment.Center
                    ) {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.Search,
                            tint = OnBrand,
                            size = 22.dp
                        )
                    }
                }

                val searchHasTrailing = showFilterAction || trailingAction != null
                Box(modifier = Modifier.size(width = if (searchHasTrailing) 44.dp else 36.dp, height = 48.dp)) {
                    val searchAlign = if (searchHasTrailing) Alignment.Center else Alignment.CenterStart
                    searchButton(Modifier.wrapContentSize(align = searchAlign, unbounded = true))
                }

                if (showFilterAction) {
                    Box(
                        modifier = Modifier.size(width = if (trailingAction != null) 44.dp else 36.dp, height = 48.dp)
                    ) {
                        val filterAlign = if (trailingAction != null) Alignment.Center else Alignment.CenterStart
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = filterAlign, unbounded = true)
                                .size(48.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onOpenFilter
                                )
                                .semantics { contentDescription = filterContentDescription }
                                .testTag(filterTestTag),
                            contentAlignment = Alignment.Center
                        ) {
                            OwnerVectorIcon(
                                imageVector = OwnerIcons.FilterSliders,
                                tint = OnBrand,
                                size = 22.dp
                            )
                            if (isFiltered) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 10.dp, end = 10.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(OwnerAmberWarning)
                                        .border(1.5.dp, OwnerHeroGreen, CircleShape)
                                )
                            }
                        }
                    }
                }

                if (trailingAction != null) {
                    Box(modifier = Modifier.size(width = 36.dp, height = 48.dp)) {
                        Box(
                            modifier = Modifier
                                .wrapContentSize(align = Alignment.CenterStart, unbounded = true)
                                .size(48.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = trailingAction.onClick
                                )
                                .semantics { contentDescription = trailingAction.contentDescription }
                                .testTag(trailingAction.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            OwnerVectorIcon(
                                imageVector = trailingAction.icon,
                                tint = OnBrand,
                                size = 22.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pill kompak "+ Tambah" di header hijau yang ter-collapse pada layar HP.
 */
@Composable
internal fun OwnerSecondaryCollapsedAddCta(
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GreenHeaderCollapsedActionPill(
        label = "Tambah",
        icon = OwnerIcons.Plus,
        contentDescription = contentDescription,
        testTag = testTag,
        onClick = onClick,
        modifier = modifier
    )
}

@Immutable
internal data class OwnerSpeedDialAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val testTag: String,
    val contentDescription: String = label,
    val isPrimary: Boolean = false
)

/**
 * Pemilih otomatis antara [OwnerSecondaryFloatingAddPill] (1 aksi) dan
 * [OwnerSecondarySpeedDial] (> 1 aksi) saat header HP ter-collapse.
 */
@Composable
internal fun OwnerSecondaryFloatingActions(
    visible: Boolean,
    actions: List<OwnerSpeedDialAction>,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 24.dp,
    speedDialTestTag: String = "secondary-speed-dial-fab",
    speedDialContentDescription: String = "Menu aksi"
) {
    if (actions.isEmpty()) return
    if (actions.size == 1) {
        val action = actions.first()
        OwnerSecondaryFloatingAddPill(
            visible = visible,
            label = action.label,
            contentDescription = action.contentDescription,
            testTag = action.testTag,
            onClick = action.onClick,
            modifier = modifier,
            icon = action.icon,
            bottomPadding = bottomPadding
        )
    } else {
        OwnerSecondarySpeedDial(
            visible = visible,
            actions = actions,
            mainButtonTestTag = speedDialTestTag,
            mainContentDescription = speedDialContentDescription,
            modifier = modifier,
            bottomPadding = bottomPadding
        )
    }
}

/**
 * Pill aksi melayang di pojok kanan-bawah yang muncul halus saat header HP ter-collapse,
 * menjaga ikon Cari & Filter di header tetap diam.
 */
@Composable
internal fun OwnerSecondaryFloatingAddPill(
    visible: Boolean,
    label: String,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = OwnerIcons.Plus,
    bottomPadding: Dp = 24.dp
) {
    val enterEasing = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }
    val hasCashierBottomBar = LocalCashierScreenChrome.current?.showPhoneBottomBar == true
    val resolvedBottomPadding = if (hasCashierBottomBar) 16.dp else bottomPadding
    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .then(if (hasCashierBottomBar) Modifier else Modifier.navigationBarsPadding())
                .padding(end = 20.dp, bottom = resolvedBottomPadding),
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 380, easing = enterEasing)
            ) { it + it / 2 } +
                scaleIn(
                    animationSpec = tween(durationMillis = 360, easing = enterEasing),
                    initialScale = 0.80f
                ) +
                fadeIn(animationSpec = tween(durationMillis = 280, easing = enterEasing)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            ) { it + it / 2 } +
                scaleOut(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    targetScale = 0.82f
                ) +
                fadeOut(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(24.dp),
                        ambientColor = Color.Black.copy(alpha = 0.18f),
                        spotColor = Color.Black.copy(alpha = 0.24f)
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(OwnerHeroGreen)
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onClick
                    )
                    .padding(start = 16.dp, end = 20.dp)
                    .semantics { this.contentDescription = contentDescription }
                    .testTag(testTag),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OwnerVectorIcon(
                    imageVector = icon,
                    tint = OnBrand,
                    size = 20.dp
                )
                Text(
                    text = label,
                    style = ownerTextStyle(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * FAB Speed Dial di pojok kanan-bawah untuk halaman dengan lebih dari satu aksi
 * (mis. Daftar Produk, Piutang Pelanggan, Hutang Supplier):
 * ikon `+` berputar halus menjadi `x` dan memekarkan pilihan aksi ke atas disertai scrim redup.
 */
@Composable
internal fun OwnerSecondarySpeedDial(
    visible: Boolean,
    actions: List<OwnerSpeedDialAction>,
    mainButtonTestTag: String,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 24.dp,
    scrimTestTag: String = "$mainButtonTestTag-scrim",
    mainContentDescription: String = "Menu aksi"
) {
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) expanded = false
    }

    val enterEasing = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }
    val fabRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ownerSpeedDialFabRotation"
    )

    val hasCashierBottomBar = LocalCashierScreenChrome.current?.showPhoneBottomBar == true
    val resolvedBottomPadding = if (hasCashierBottomBar) 16.dp else bottomPadding

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible && expanded,
            enter = fadeIn(tween(durationMillis = 220, easing = enterEasing)),
            exit = fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { expanded = false }
                    )
                    .semantics { contentDescription = "Tutup menu aksi" }
                    .testTag(scrimTestTag)
            )
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .then(if (hasCashierBottomBar) Modifier else Modifier.navigationBarsPadding())
                .padding(end = 20.dp, bottom = resolvedBottomPadding),
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 380, easing = enterEasing)
            ) { it + it / 2 } +
                scaleIn(
                    animationSpec = tween(durationMillis = 360, easing = enterEasing),
                    initialScale = 0.80f
                ) +
                fadeIn(animationSpec = tween(durationMillis = 280, easing = enterEasing)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
            ) { it + it / 2 } +
                scaleOut(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    targetScale = 0.82f
                ) +
                fadeOut(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                actions.forEachIndexed { index, action ->
                    val reverseIndex = actions.lastIndex - index
                    val staggerDelay = reverseIndex * 35

                    AnimatedVisibility(
                        visible = expanded,
                        enter = slideInVertically(
                            animationSpec = tween(
                                durationMillis = 240,
                                delayMillis = staggerDelay,
                                easing = enterEasing
                            )
                        ) { it / 2 } +
                            scaleIn(
                                animationSpec = tween(
                                    durationMillis = 240,
                                    delayMillis = staggerDelay,
                                    easing = enterEasing
                                ),
                                initialScale = 0.84f
                            ) +
                            fadeIn(
                                animationSpec = tween(
                                    durationMillis = 200,
                                    delayMillis = staggerDelay,
                                    easing = enterEasing
                                )
                            ),
                        exit = slideOutVertically(
                            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                        ) { it / 2 } +
                            scaleOut(
                                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                                targetScale = 0.84f
                            ) +
                            fadeOut(animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing))
                    ) {
                        SpeedDialActionItemRow(
                            action = action,
                            onActionClick = {
                                expanded = false
                                action.onClick()
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = CircleShape,
                            ambientColor = Color.Black.copy(alpha = 0.20f),
                            spotColor = Color.Black.copy(alpha = 0.28f)
                        )
                        .clip(CircleShape)
                        .background(OwnerHeroGreen)
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.16f),
                            shape = CircleShape
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { expanded = !expanded }
                        )
                        .semantics {
                            contentDescription = if (expanded) "Tutup menu aksi" else mainContentDescription
                        }
                        .testTag(mainButtonTestTag),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.Plus,
                        tint = OnBrand,
                        size = 24.dp,
                        modifier = Modifier.graphicsLayer {
                            rotationZ = fabRotation
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedDialActionItemRow(
    action: OwnerSpeedDialAction,
    onActionClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onActionClick
            )
            .semantics { contentDescription = action.contentDescription }
            .testTag(action.testTag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(12.dp),
                    ambientColor = Color.Black.copy(alpha = 0.12f),
                    spotColor = Color.Black.copy(alpha = 0.16f)
                )
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceWhite)
                .border(1.dp, OwnerLine, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Text(
                text = action.label,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OwnerTextPrimary
                ),
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .size(44.dp)
                .shadow(
                    elevation = 5.dp,
                    shape = RoundedCornerShape(16.dp),
                    ambientColor = Color.Black.copy(alpha = 0.16f),
                    spotColor = Color.Black.copy(alpha = 0.22f)
                )
                .clip(RoundedCornerShape(16.dp))
                .background(if (action.isPrimary) OwnerHeroGreen else SurfaceWhite)
                .then(
                    if (action.isPrimary) {
                        Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                    } else {
                        Modifier.border(1.dp, OwnerLine, RoundedCornerShape(16.dp))
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = action.icon,
                tint = if (action.isPrimary) OnBrand else OwnerHeroGreen,
                size = 20.dp
            )
        }
    }
}

/**
 * Tombol aksi utama halaman turunan (tinggi 56dp, radius 18dp, latar OwnerHeroGreen).
 */
@Composable
internal fun OwnerSecondaryPrimaryAddButton(
    label: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(OwnerHeroGreen)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = label }
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.Plus,
            tint = OnBrand,
            size = 22.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnBrand
            ),
            maxLines = 1
        )
    }
}

/**
 * Ringkasan Hero KPI standar untuk halaman turunan:
 * baris label + pill status aktif opsional di kanan, lalu angka besar + satuan di baseline.
 */
@Composable
internal fun OwnerSecondaryHeroSummary(
    label: String,
    totalCount: Long,
    unitLabel: String,
    totalCountTestTag: String,
    modifier: Modifier = Modifier,
    activePillLabel: String? = null,
    activePillTestTag: String? = null,
    isTablet: Boolean = false,
    countOverride: String? = null,
) {
    val labelSize = if (isTablet) 13.sp else 14.sp
    val countSize = if (isTablet) 40.sp else 36.sp
    val countLineHeight = if (isTablet) 46.sp else 44.sp

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = labelSize,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerOnGreenMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (activePillLabel != null) {
                GreenHeaderStatusPill(
                    label = activePillLabel,
                    isTablet = isTablet,
                    dotColor = OwnerOnlineDot,
                    modifier = if (activePillTestTag != null) Modifier.testTag(activePillTestTag) else Modifier
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = countOverride ?: totalCount.toString(),
                style = ownerTextStyle(
                    fontSize = countSize,
                    lineHeight = countLineHeight,
                    fontWeight = FontWeight.Bold,
                    color = OnBrand,
                    letterSpacing = (-0.02).em,
                    tabularNumbers = true
                ),
                maxLines = 1,
                modifier = Modifier
                    .alignByBaseline()
                    .testTag(totalCountTestTag)
            )

            if (countOverride == null) {
                Text(
                    text = unitLabel,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = OwnerOnGreenMuted
                    ),
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline()
                )
            }
        }
    }
}

/**
 * Header baris bagian daftar di atas item (judul bagian + label urutan di kanan).
 */
@Composable
internal fun OwnerSecondarySectionHeaderRow(
    sectionTitle: String,
    sortLabel: String,
    sortTestTag: String,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    val formattedSort = remember(sortLabel) {
        if (sortLabel.startsWith("Urut:")) sortLabel else "Urut: $sortLabel"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = sectionTitle,
            style = ownerTextStyle(
                fontSize = if (isTablet) 16.sp else 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            modifier = Modifier.semantics { heading() }
        )

        Text(
            text = formattedSort,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerTextMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(sortTestTag)
        )
    }
}

/**
 * Ringkasan Hero KPI bernilai Rupiah untuk halaman turunan (mis. Piutang pelanggan):
 * baris label + nominal Rupiah tabular responsif agar selalu muat 1 baris.
 */
@Composable
internal fun OwnerSecondaryAmountHeroSummary(
    label: String,
    amount: BigDecimal,
    amountTestTag: String,
    modifier: Modifier = Modifier,
    activePillLabel: String? = null,
    activePillTestTag: String? = null,
    isTablet: Boolean = false
) {
    val heroAmountText = remember(amount) { formatSalesHeroAmount(amount) }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = if (isTablet) 13.sp else 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = OwnerOnGreenMuted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (activePillLabel != null) {
                GreenHeaderStatusPill(
                    label = activePillLabel,
                    isTablet = isTablet,
                    dotColor = OwnerOnlineDot,
                    modifier = if (activePillTestTag != null) Modifier.testTag(activePillTestTag) else Modifier
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        var heroRowWidthPx by remember { mutableIntStateOf(0) }
        val rpWidthPx = remember(density.fontScale) {
            textMeasurer.measure(
                text = "Rp",
                style = ownerTextStyle(
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OwnerOnGreenMuted
                ),
                maxLines = 1,
                softWrap = false
            ).size.width
        }
        val gapPx = with(density) { 6.dp.roundToPx() }
        val availableNumberWidthPx = (heroRowWidthPx - rpWidthPx - gapPx).coerceAtLeast(1)

        val baseHeroSp = if (isTablet) 40 else 36
        val heroFontSize = remember(heroAmountText, heroRowWidthPx, availableNumberWidthPx, density.fontScale, isTablet) {
            if (heroRowWidthPx <= 0) {
                baseHeroSp.sp
            } else {
                pickFittingSingleLineFontSize(
                    candidatesSp = (baseHeroSp downTo 24 step 2).map { it.toFloat() },
                    maxWidthPx = availableNumberWidthPx
                ) { candidate ->
                    textMeasurer.measure(
                        text = heroAmountText,
                        style = ownerTextStyle(
                            fontSize = candidate,
                            lineHeight = (candidate.value * 1.15f).sp,
                            fontWeight = FontWeight.Bold,
                            color = OnBrand,
                            letterSpacing = (-0.02).em,
                            tabularNumbers = true
                        ),
                        maxLines = 1,
                        softWrap = false
                    ).size.width
                }
            }
        }
        val heroLineHeight = (heroFontSize.value * 1.15f).sp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { heroRowWidthPx = it.width },
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "Rp",
                style = ownerTextStyle(
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OwnerOnGreenMuted
                ),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.alignByBaseline()
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = heroAmountText,
                style = ownerTextStyle(
                    fontSize = heroFontSize,
                    lineHeight = heroLineHeight,
                    fontWeight = FontWeight.Bold,
                    color = OnBrand,
                    letterSpacing = (-0.02).em,
                    tabularNumbers = true
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .alignByBaseline()
                    .testTag(amountTestTag)
            )
        }
    }
}

/**
 * Kerangka bersama keadaan kosong / loading / error halaman turunan pada HP & Tablet.
 */
@Composable
internal fun OwnerSecondaryEmptyScaffold(
    title: String,
    topBar: @Composable () -> Unit,
    summaryContent: @Composable (isTablet: Boolean) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    centerPanelContent: Boolean,
    panelContent: @Composable (isTablet: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    statsContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.MENU,
    initialPhoneHeaderCollapsed: Boolean = false,
    phoneFloatingActions: List<OwnerSpeedDialAction> = emptyList(),
    showPhoneFloatingActions: Boolean = true,
    phoneFloatingSpeedDialTestTag: String = "secondary-speed-dial-fab",
    phoneFloatingSpeedDialContentDescription: String = "Menu aksi",
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= OWNER_SECONDARY_TABLET_BREAKPOINT
        if (isTablet) {
            GreenTabletSplitScaffold(
                navRail = {
                    OwnerTabletNavRail(
                        activeDestination = activeNavDestination,
                        onNavSelect = onNavSelect
                    )
                },
                title = title,
                avatar = {},
                customTopBar = { topBar() },
                summaryAtBottom = true,
                summaryContent = { summaryContent(true) },
                statsContent = statsContent?.let { { it(true) } },
                sheetBackgroundColor = OwnerTabletSheetBg,
                sheetTopPadding = 36.dp,
                sheetFillViewportContent = { minContentHeight ->
                    CompositionLocalProvider(LocalOwnerSheetMinContentHeight provides minContentHeight) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minContentHeight),
                            contentAlignment = if (centerPanelContent) Alignment.Center else Alignment.TopStart
                        ) {
                            panelContent(true)
                        }
                    }
                }
            )
        } else {
            GreenCollapsingHeader(
                expandedTitle = title,
                collapsedTitle = title,
                avatar = {},
                customTopBar = { _ -> topBar() },
                heroTopPadding = 12.dp,
                heroBottomPadding = 28.dp,
                scrollState = rememberScrollState(),
                initialCollapsed = initialPhoneHeaderCollapsed,
                sheetBackgroundColor = OwnerPageBg,
                summaryContent = { summaryContent(false) },
                statsContent = statsContent?.let { { it(false) } },
                floatingAction = if (phoneFloatingActions.isNotEmpty()) {
                    {
                        OwnerSecondaryFloatingActions(
                            visible = showPhoneFloatingActions,
                            actions = phoneFloatingActions,
                            speedDialTestTag = phoneFloatingSpeedDialTestTag,
                            speedDialContentDescription = phoneFloatingSpeedDialContentDescription
                        )
                    }
                } else {
                    null
                },
                sheetFillViewportContent = { minContentHeight ->
                    CompositionLocalProvider(LocalOwnerSheetMinContentHeight provides minContentHeight) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minContentHeight)
                                .padding(horizontal = 21.dp),
                            contentAlignment = if (centerPanelContent) Alignment.Center else Alignment.TopStart
                        ) {
                            panelContent(false)
                        }
                    }
                }
            )
        }
    }
}

/**
 * Kerangka bersama daftar berpaginasi halaman turunan untuk HP & Tablet:
 * - HP: [GreenCollapsingLazyHeader] berlatar [OwnerPageBg] dan garis pemisah [OwnerLine].
 * - Tablet: [GreenTabletSplitScaffold] berlatar [OwnerTabletSheetBg], ringkasan menempel di bawah panel hijau,
 *   dan garis pemisah [OwnerTabletLine].
 */
@Composable
internal fun <T> OwnerSecondaryLazyListScaffold(
    title: String,
    items: List<T>,
    itemKey: (T) -> Any,
    footerStatus: PelangganFooterStatus,
    hasMorePages: Boolean,
    listTestTag: String,
    topBar: @Composable (isCollapsed: Boolean) -> Unit,
    summaryContent: @Composable (isTablet: Boolean) -> Unit,
    sectionHeaderContent: @Composable (isTablet: Boolean) -> Unit,
    itemContent: @Composable (item: T, dotBorderColor: Color) -> Unit,
    footerContent: @Composable () -> Unit,
    onLoadMore: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    statsContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    phoneCollapsibleSheetHeader: (@Composable () -> Unit)? = null,
    tabletTopSheetHeader: (@Composable () -> Unit)? = null,
    topNoticeContent: (@Composable () -> Unit)? = null,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.MENU,
    listState: LazyListState = rememberLazyListState(),
    initialPhoneHeaderCollapsed: Boolean = false,
    dividerStartPadding: Dp = 52.dp,
    phoneFloatingActions: List<OwnerSpeedDialAction> = emptyList(),
    showPhoneFloatingActions: Boolean = true,
    phoneFloatingSpeedDialTestTag: String = "secondary-speed-dial-fab",
    phoneFloatingSpeedDialContentDescription: String = "Menu aksi"
) {
    LaunchedEffect(listState, items.size, hasMorePages, footerStatus) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val totalItems = listState.layoutInfo.totalItemsCount
            lastVisible >= (totalItems - 3).coerceAtLeast(0) && totalItems > 1
        }.collect { nearBottom ->
            if (nearBottom && hasMorePages && footerStatus == PelangganFooterStatus.NONE) {
                onLoadMore()
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= OWNER_SECONDARY_TABLET_BREAKPOINT
        if (isTablet) {
            GreenTabletSplitScaffold(
                navRail = {
                    OwnerTabletNavRail(
                        activeDestination = activeNavDestination,
                        onNavSelect = onNavSelect
                    )
                },
                title = title,
                avatar = {},
                customTopBar = { topBar(false) },
                summaryAtBottom = true,
                summaryContent = { summaryContent(true) },
                statsContent = statsContent?.let { { it(true) } },
                sheetBackgroundColor = OwnerTabletSheetBg,
                sheetTopPadding = 36.dp,
                customSheetContent = { contentPadding ->
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(listTestTag),
                        contentPadding = contentPadding
                    ) {
                        if (tabletTopSheetHeader != null) {
                            item(key = "secondary-tablet-top-cta") {
                                tabletTopSheetHeader()
                            }
                        }

                        if (topNoticeContent != null) {
                            item(key = "secondary-top-notice") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                ) {
                                    topNoticeContent()
                                }
                            }
                        }

                        item(key = "secondary-section-header") {
                            sectionHeaderContent(true)
                        }

                        itemsIndexed(
                            items = items,
                            key = { _, item -> itemKey(item) }
                        ) { index, item ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                itemContent(item, OwnerTabletSheetBg)
                                if (index < items.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = dividerStartPadding)
                                            .height(1.dp)
                                            .background(OwnerTabletLine)
                                    )
                                }
                            }
                        }

                        item(key = "secondary-footer") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                            ) {
                                footerContent()
                            }
                        }
                    }
                }
            )
        } else {
            GreenCollapsingLazyHeader(
                expandedTitle = title,
                collapsedTitle = title,
                avatar = {},
                customTopBar = { isCollapsed -> topBar(isCollapsed) },
                heroTopPadding = 12.dp,
                heroBottomPadding = 28.dp,
                sheetBackgroundColor = OwnerPageBg,
                listState = listState,
                listTestTag = listTestTag,
                initialCollapsed = initialPhoneHeaderCollapsed,
                summaryContent = { summaryContent(false) },
                statsContent = statsContent?.let { { it(false) } },
                collapsibleSheetHeader = phoneCollapsibleSheetHeader?.let { header ->
                    {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 21.dp)
                        ) {
                            header()
                        }
                    }
                },
                floatingAction = if (phoneFloatingActions.isNotEmpty()) {
                    {
                        OwnerSecondaryFloatingActions(
                            visible = showPhoneFloatingActions,
                            actions = phoneFloatingActions,
                            speedDialTestTag = phoneFloatingSpeedDialTestTag,
                            speedDialContentDescription = phoneFloatingSpeedDialContentDescription
                        )
                    }
                } else {
                    null
                }
            ) {
                if (topNoticeContent != null) {
                    item(key = "secondary-top-notice") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 21.dp, end = 21.dp, bottom = 12.dp)
                        ) {
                            topNoticeContent()
                        }
                    }
                }

                item(key = "secondary-section-header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 21.dp)
                    ) {
                        sectionHeaderContent(false)
                    }
                }

                itemsIndexed(
                    items = items,
                    key = { _, item -> itemKey(item) }
                ) { index, item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 21.dp)
                    ) {
                        itemContent(item, OwnerPageBg)
                        if (index < items.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = dividerStartPadding)
                                    .height(1.dp)
                                    .background(OwnerLine)
                            )
                        }
                    }
                }

                item(key = "secondary-footer") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 21.dp, top = 8.dp, end = 21.dp)
                    ) {
                        footerContent()
                    }
                }
            }
        }
    }
}

/**
 * Top bar ringkas untuk layar detail & form owner:
 * tombol kembali 48dp, judul tunggal, serta aksi kanan opsional (mis. Edit).
 */
@Composable
internal fun OwnerSecondaryBackTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTestTag: String = "secondary-back-btn",
    titleTestTag: String = "green-header-title",
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier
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
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onBack
                    )
                    .semantics { contentDescription = "Kembali" }
                    .testTag(backTestTag),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.ChevronLeft,
                    tint = OnBrand,
                    size = 24.dp
                )
            }
        }

        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = OnBrand,
                letterSpacing = (-0.01).em
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
                .testTag(titleTestTag)
        )

        if (trailingContent != null) {
            trailingContent()
        }
    }
}

/**
 * Pill aksi Edit transparan pada top bar layar detail owner (target sentuh minimum 48dp).
 */
@Composable
internal fun OwnerSecondaryHeaderEditPill(
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.16f))
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.EditPencil,
                tint = OnBrand,
                size = 15.dp
            )
            Text(
                text = "Edit",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                ),
                maxLines = 1
            )
        }
    }
}

/**
 * Scaffold adaptif untuk layar detail & analitik owner (ponsel: header hijau kolaps + lembaran
 * [OwnerPageBg]; tablet >= 600dp: rail navigasi + panel hijau kiri 400dp + lembaran [OwnerTabletSheetBg]).
 */
@Composable
internal fun OwnerSecondaryDetailScaffold(
    title: String,
    topBar: @Composable () -> Unit,
    summaryContent: @Composable (isTablet: Boolean) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.MENU,
    statsContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    heroTopContent: (@Composable () -> Unit)? = null,
    bottomHeroContent: (@Composable () -> Unit)? = null,
    pinnedSubHeader: (@Composable () -> Unit)? = null,
    pinnedBottomPaddingCollapsed: Dp = 0.dp,
    summaryAtBottom: Boolean = true,
    heroTopPadding: Dp = 12.dp,
    heroBottomPadding: Dp = 28.dp,
    scrollState: ScrollState = rememberScrollState(),
    phoneBottomBar: (@Composable () -> Unit)? = null,
    tabletCustomSheetContent: (@Composable BoxScope.(contentPadding: PaddingValues) -> Unit)? = null,
    sheetContent: @Composable ColumnScope.(isTablet: Boolean) -> Unit
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= OWNER_SECONDARY_TABLET_BREAKPOINT
        if (isTablet) {
            GreenTabletSplitScaffold(
                navRail = {
                    OwnerTabletNavRail(
                        activeDestination = activeNavDestination,
                        onNavSelect = onNavSelect
                    )
                },
                title = title,
                avatar = {},
                customTopBar = topBar,
                heroTopContent = heroTopContent,
                summaryAtBottom = summaryAtBottom,
                summaryContent = { summaryContent(true) },
                statsContent = statsContent?.let { { it(true) } },
                bottomHeroContent = bottomHeroContent,
                sheetBackgroundColor = OwnerTabletSheetBg,
                sheetTopPadding = 36.dp,
                customSheetContent = tabletCustomSheetContent,
                sheetContent = { sheetContent(true) }
            )
        } else {
            val renderPhoneHeader: @Composable (sheetBottomPadding: Dp?) -> Unit = { resolvedSheetBottomPadding ->
                GreenCollapsingHeader(
                    expandedTitle = title,
                    collapsedTitle = title,
                    avatar = {},
                    customTopBar = { topBar() },
                    pinnedSubHeader = pinnedSubHeader,
                    pinnedBottomPaddingCollapsed = pinnedBottomPaddingCollapsed,
                    heroTopPadding = heroTopPadding,
                    heroBottomPadding = heroBottomPadding,
                    summaryContent = { summaryContent(false) },
                    statsContent = statsContent?.let { { it(false) } },
                    scrollState = scrollState,
                    sheetBackgroundColor = OwnerPageBg,
                    sheetBottomPadding = resolvedSheetBottomPadding
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 21.dp)
                    ) {
                        sheetContent(false)
                    }
                }
            }

            if (phoneBottomBar != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OwnerPageBg)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        renderPhoneHeader(28.dp)
                    }
                    phoneBottomBar()
                }
            } else {
                renderPhoneHeader(null)
            }
        }
    }
}

/**
 * Scaffold adaptif untuk layar form tambah/edit owner dengan dukungan [imePadding] dan slot
 * action bar bawah opsional pada ponsel maupun tablet.
 */
@Composable
internal fun OwnerSecondaryFormScaffold(
    title: String,
    topBar: @Composable () -> Unit,
    tabletHeroContent: @Composable () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.MENU,
    phoneHeroContent: (@Composable () -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
    bottomBar: (@Composable (isTablet: Boolean) -> Unit)? = null,
    formContent: @Composable ColumnScope.(isTablet: Boolean) -> Unit
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .imePadding()
    ) {
        val isTablet = maxWidth >= OWNER_SECONDARY_TABLET_BREAKPOINT
        if (isTablet) {
            GreenTabletSplitScaffold(
                navRail = {
                    OwnerTabletNavRail(
                        activeDestination = activeNavDestination,
                        onNavSelect = onNavSelect
                    )
                },
                title = title,
                avatar = {},
                customTopBar = topBar,
                summaryAtBottom = true,
                summaryContent = tabletHeroContent,
                sheetBackgroundColor = OwnerTabletSheetBg,
                sheetTopPadding = 36.dp,
                customSheetContent = { contentPadding ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(contentPadding)
                        ) {
                            formContent(true)
                        }
                        bottomBar?.invoke(true)
                    }
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OwnerPageBg)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    GreenCollapsingHeader(
                        expandedTitle = title,
                        collapsedTitle = title,
                        avatar = {},
                        customTopBar = { topBar() },
                        heroTopPadding = if (phoneHeroContent != null) 12.dp else 0.dp,
                        heroBottomPadding = if (phoneHeroContent != null) 28.dp else 12.dp,
                        summaryContent = { phoneHeroContent?.invoke() },
                        scrollState = scrollState,
                        sheetBackgroundColor = OwnerPageBg,
                        sheetBottomPadding = 28.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 21.dp)
                        ) {
                            formContent(false)
                        }
                    }
                }
                bottomBar?.invoke(false)
            }
        }
    }
}

/**
 * Varian [OwnerSecondaryDetailScaffold] berbasis [LazyColumn] (ponsel: [GreenCollapsingLazyHeader];
 * tablet >= 600dp: [GreenTabletSplitScaffold]) untuk halaman detail dengan daftar panjang seperti
 * Detail Piutang, Detail Hutang, dan Mutasi Kartu Stok.
 */
@Composable
internal fun OwnerSecondaryLazyDetailScaffold(
    title: String,
    listTestTag: String,
    topBar: @Composable () -> Unit,
    summaryContent: @Composable (isTablet: Boolean) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.KEUANGAN,
    statsContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    heroTopContent: (@Composable () -> Unit)? = null,
    pinnedSubHeader: (@Composable () -> Unit)? = null,
    pinnedBottomPaddingCollapsed: Dp = 0.dp,
    heroTopPadding: Dp = 12.dp,
    heroBottomPadding: Dp = 28.dp,
    lazyContent: LazyListScope.(isTablet: Boolean) -> Unit
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        val isTablet = maxWidth >= OWNER_SECONDARY_TABLET_BREAKPOINT
        if (isTablet) {
            GreenTabletSplitScaffold(
                navRail = {
                    OwnerTabletNavRail(
                        activeDestination = activeNavDestination,
                        onNavSelect = onNavSelect
                    )
                },
                title = title,
                avatar = {},
                customTopBar = topBar,
                heroTopContent = heroTopContent,
                summaryAtBottom = true,
                summaryContent = { summaryContent(true) },
                statsContent = statsContent?.let { { it(true) } },
                sheetBackgroundColor = OwnerTabletSheetBg,
                sheetTopPadding = 36.dp,
                customSheetContent = { contentPadding ->
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(listTestTag),
                        contentPadding = contentPadding
                    ) {
                        lazyContent(true)
                    }
                }
            )
        } else {
            GreenCollapsingLazyHeader(
                expandedTitle = title,
                collapsedTitle = title,
                avatar = {},
                customTopBar = { topBar() },
                pinnedSubHeader = pinnedSubHeader,
                pinnedBottomPaddingCollapsed = pinnedBottomPaddingCollapsed,
                heroTopPadding = heroTopPadding,
                heroBottomPadding = heroBottomPadding,
                sheetBackgroundColor = OwnerPageBg,
                listState = listState,
                listTestTag = listTestTag,
                summaryContent = { summaryContent(false) },
                statsContent = statsContent?.let { { it(false) } }
            ) {
                lazyContent(false)
            }
        }
    }
}

/**
 * Konten hero standar untuk panel kiri hijau tablet pada layar form tambah/edit owner:
 * ikon 36dp, judul, subjudul, serta kartu daftar poin panduan bernuansa frosted glass.
 */
@Composable
internal fun OwnerSecondaryFormHeroPanel(
    icon: ImageVector,
    heroTitle: String,
    heroSubtitle: String,
    heroChecks: List<String>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = OnBrand,
            size = 36.dp
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = heroTitle,
            style = ownerTextStyle(
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                color = OnBrand,
                letterSpacing = (-0.02).em
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = heroSubtitle,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerOnGreenMuted
            )
        )

        if (heroChecks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(20.dp))

            val cardShape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), cardShape)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                heroChecks.forEach { check ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.CheckPlain,
                            tint = Color(0xFFA9DCC4),
                            size = 18.dp
                        )
                        Text(
                            text = check,
                            style = ownerTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = OnBrand
                            )
                        )
                    }
                }
            }
        }
    }
}
