package id.dagara.app.ui.sync

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.repository.SyncQueueUiModel
import id.dagara.app.data.sync.SyncErrorCategory
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.components.AppSheetFooterContainer
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.components.OfflineSessionAgeBanner
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.FilterModalScrimColor
import id.dagara.app.ui.dashboard.owner.OwnerHistoryAmberDotColor
import id.dagara.app.ui.dashboard.owner.OwnerHistoryLunasDotColor
import id.dagara.app.ui.dashboard.owner.OwnerHistoryStatusDot
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerTabletNavRail
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.cssLineBoxHeight
import id.dagara.app.ui.dashboard.owner.formatHistoryShortDateTime
import id.dagara.app.ui.dashboard.owner.ownerHeroLeftDivider
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandSoftText
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerSyncDot
import id.dagara.app.ui.theme.SurfaceWhite
import java.time.Instant
import java.time.ZoneId

private val OWNER_SYNC_TABLET_BREAKPOINT = 840.dp
private val SyncWibZone = ZoneId.of("Asia/Jakarta")
private val SyncErrorDotColor = Color(0xFFE11D48)
private val SyncHeroErrorDotColor = Color(0xFFFCA5A5)
private val SyncConflictBg = Color(0xFFFDF0F3)
private val SyncSheetHandleColor = Color(0xFFD5DCD9)

@Composable
fun SyncCenterScreen(
    uiState: SyncCenterUiState,
    onRetryItem: (Long) -> Unit,
    onMarkConflictReviewed: (Long) -> Unit,
    onRetryAllPending: () -> Unit,
    onRetryAllFailed: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
    showStatusSheet: Boolean = false,
    onOpenStatusSheet: () -> Unit = {},
    onDismissStatusSheet: () -> Unit = {},
    onBack: () -> Unit = {},
    onNavSelect: (DashboardNavDestination) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val phoneListState = rememberLazyListState()
    val tabletListState = rememberLazyListState()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .testTag("owner-sync-center-screen")
    ) {
        val isTablet = maxWidth >= OWNER_SYNC_TABLET_BREAKPOINT

        if (isTablet) {
            TabletOwnerSyncLayout(
                uiState = uiState,
                listState = tabletListState,
                onBack = onBack,
                onOpenStatusSheet = onOpenStatusSheet,
                onRetryItem = onRetryItem,
                onMarkConflictReviewed = onMarkConflictReviewed,
                onRetryAllPending = onRetryAllPending,
                onRetryAllFailed = onRetryAllFailed,
                onNavSelect = onNavSelect
            )
        } else {
            PhoneOwnerSyncLayout(
                uiState = uiState,
                listState = phoneListState,
                onBack = onBack,
                onOpenStatusSheet = onOpenStatusSheet,
                onRetryItem = onRetryItem,
                onMarkConflictReviewed = onMarkConflictReviewed,
                onRetryAllPending = onRetryAllPending,
                onRetryAllFailed = onRetryAllFailed
            )
        }

        if (showStatusSheet) {
            SyncStatusBottomSheet(
                uiState = uiState,
                isTablet = isTablet,
                onDismiss = onDismissStatusSheet,
                onRetryAllPending = onRetryAllPending,
                onRetryAllFailed = onRetryAllFailed
            )
        }

        TopFloatingCapsule(
            message = uiState.message,
            error = uiState.errorMessage,
            onDismiss = onDismissMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .zIndex(99f)
        )
    }
}

@Composable
private fun PhoneOwnerSyncLayout(
    uiState: SyncCenterUiState,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenStatusSheet: () -> Unit,
    onRetryItem: (Long) -> Unit,
    onMarkConflictReviewed: (Long) -> Unit,
    onRetryAllPending: () -> Unit,
    onRetryAllFailed: () -> Unit
) {
    val overlapPx = with(LocalDensity.current) { 28.dp.roundToPx() }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = 32.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .navigationBarsPadding()
            .testTag("sync-lazy-list")
    ) {
        item(key = "sync-phone-header-cap") {
            Layout(
                content = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brand)
                            .clipToBounds()
                    ) {
                        Box(modifier = Modifier.matchParentSize()) {
                            RingsPattern(
                                radii = listOf(50.dp, 95.dp, 140.dp),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                                    .offset(x = 90.dp, y = (-90).dp)
                                    .size(300.dp)
                            )
                            DotsPattern(
                                dotRadius = 1.5.dp,
                                step = 20.dp,
                                maskAtBottomRight = true,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(width = 190.dp, height = 110.dp)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(top = 56.dp, bottom = 52.dp)
                        ) {
                            SyncTopBar(
                                onBack = onBack,
                                onOpenStatusSheet = onOpenStatusSheet
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            SyncHeroSummary(uiState = uiState, isTablet = false)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                            .background(SurfaceWhite)
                            .padding(start = 20.dp, top = 24.dp, end = 20.dp)
                    ) {
                        SyncSheetTopSection(
                            uiState = uiState,
                            onRetryAllPending = onRetryAllPending,
                            onRetryAllFailed = onRetryAllFailed
                        )
                    }
                }
            ) { measurables, constraints ->
                val headerPlaceable = measurables[0].measure(
                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
                )
                val capPlaceable = measurables[1].measure(
                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
                )
                val totalHeight = (headerPlaceable.height - overlapPx + capPlaceable.height)
                    .coerceAtLeast(headerPlaceable.height)
                layout(constraints.maxWidth, totalHeight) {
                    headerPlaceable.placeRelative(0, 0)
                    capPlaceable.placeRelative(0, headerPlaceable.height - overlapPx)
                }
            }
        }

        syncBodyItems(
            uiState = uiState,
            horizontalPadding = 20.dp,
            onRetryItem = onRetryItem,
            onMarkConflictReviewed = onMarkConflictReviewed
        )
    }
}

@Composable
private fun TabletOwnerSyncLayout(
    uiState: SyncCenterUiState,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenStatusSheet: () -> Unit,
    onRetryItem: (Long) -> Unit,
    onMarkConflictReviewed: (Long) -> Unit,
    onRetryAllPending: () -> Unit,
    onRetryAllFailed: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceWhite)
    ) {
        OwnerTabletNavRail(
            activeDestination = DashboardNavDestination.MENU,
            onNavSelect = onNavSelect
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(432.dp)
                    .fillMaxHeight()
                    .background(Brand)
                    .clipToBounds()
            ) {
                RingsPattern(
                    radii = listOf(50.dp, 95.dp, 140.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                        .offset(x = 90.dp, y = (-90).dp)
                        .size(300.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 24.dp, top = 40.dp, end = 56.dp, bottom = 40.dp)
                ) {
                    SyncTopBar(
                        onBack = onBack,
                        onOpenStatusSheet = onOpenStatusSheet
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        SyncHeroSummary(uiState = uiState, isTablet = true)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .padding(start = 400.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp))
                    .background(SurfaceWhite)
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 56.dp, top = 40.dp, end = 32.dp, bottom = 32.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("sync-lazy-list")
                ) {
                    item(key = "sync-tablet-top") {
                        SyncSheetTopSection(
                            uiState = uiState,
                            onRetryAllPending = onRetryAllPending,
                            onRetryAllFailed = onRetryAllFailed
                        )
                    }

                    syncBodyItems(
                        uiState = uiState,
                        horizontalPadding = 0.dp,
                        onRetryItem = onRetryItem,
                        onMarkConflictReviewed = onMarkConflictReviewed
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncTopBar(
    onBack: () -> Unit,
    onOpenStatusSheet: () -> Unit
) {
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
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onBack
                    )
                    .semantics { contentDescription = "Kembali" }
                    .testTag("sync-back-btn"),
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
            text = "Sinkronisasi",
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnBrand,
                letterSpacing = (-0.01).em
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .cssLineBoxHeight(22.dp)
                .semantics { heading() }
        )

        Box(
            modifier = Modifier.size(width = 36.dp, height = 48.dp)
        ) {
            Box(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.CenterStart, unbounded = true)
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onOpenStatusSheet
                    )
                    .semantics { contentDescription = "Rincian status sinkronisasi" }
                    .testTag("sync-open-status-sheet"),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.DocumentReport,
                    tint = OnBrand,
                    size = 22.dp
                )
            }
        }
    }
}

@Composable
private fun SyncHeroSummary(
    uiState: SyncCenterUiState,
    isTablet: Boolean
) {
    val lineColor = Color.White.copy(alpha = 0.18f)
    val countFontSize = if (isTablet) 48.sp else 40.sp
    val countLineHeight = if (isTablet) 54.sp else 46.sp
    val countBoxHeight = if (isTablet) 54.dp else 46.dp

    val statusDotColor = when {
        uiState.totalConflict > 0 || uiState.totalFailed > 0 -> SyncHeroErrorDotColor
        uiState.totalPending > 0 || uiState.totalSyncing > 0 -> OwnerHistoryAmberDotColor
        else -> OwnerSyncDot
    }
    val statusLabel = when {
        uiState.isRetrying || uiState.totalSyncing > 0 -> "Sedang sinkron"
        uiState.totalConflict > 0 -> "Perlu ditinjau"
        uiState.totalFailed > 0 -> "Ada kendala"
        uiState.totalPending > 0 -> "Menunggu sinkron"
        else -> "Semua tersinkron"
    }
    val subtitleText = if (uiState.otherUsersPendingSyncCount > 0) {
        "${uiState.otherUsersPendingSyncCount} data kasir lain menunggu login"
    } else {
        "Sinkronisasi perangkat aktif"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Perangkat ini",
                style = ownerTextStyle(
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .cssLineBoxHeight(22.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Text(
                    text = statusLabel,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = subtitleText,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = BrandSoftText
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(18.dp)
        )

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Antrean perangkat",
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = BrandSoftText
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (uiState.isInitialLoading) "\u2014" else uiState.queueItems.size.toString(),
                style = ownerTextStyle(
                    fontSize = countFontSize,
                    lineHeight = countLineHeight,
                    fontWeight = FontWeight.Bold,
                    color = OnBrand,
                    letterSpacing = (-0.03).em,
                    tabularNumbers = true
                ),
                maxLines = 1,
                modifier = Modifier
                    .cssLineBoxHeight(countBoxHeight)
                    .alignByBaseline()
                    .testTag("sync-hero-count")
            )
            Text(
                text = "antrean",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = BrandSoftText
                ),
                maxLines = 1,
                modifier = Modifier
                    .cssLineBoxHeight(20.dp)
                    .alignByBaseline()
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(lineColor)
        )

        Spacer(modifier = Modifier.height(14.dp))

        val pendingCount = uiState.totalPending + uiState.totalSyncing
        val attentionCount = uiState.totalFailed + uiState.totalConflict

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            SyncHeroColumn(
                label = "Menunggu",
                value = if (uiState.isInitialLoading) "\u2014" else "$pendingCount data",
                modifier = Modifier.weight(1f)
            )
            SyncHeroColumn(
                label = "Gagal / konflik",
                value = if (uiState.isInitialLoading) "\u2014" else "$attentionCount data",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .ownerHeroLeftDivider(lineColor)
            )
            SyncHeroColumn(
                label = "Selesai hari ini",
                value = if (uiState.isInitialLoading) "\u2014" else "${uiState.totalSyncedToday} data",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .ownerHeroLeftDivider(lineColor)
            )
        }
    }
}

@Composable
private fun SyncHeroColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
                color = BrandSoftText
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(16.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnBrand,
                tabularNumbers = true
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )
    }
}

@Composable
private fun SyncSheetTopSection(
    uiState: SyncCenterUiState,
    onRetryAllPending: () -> Unit,
    onRetryAllFailed: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (uiState.isInitialLoading) {
            SyncOverviewSkeleton()
            return
        }

        uiState.offlineSessionAgeAlert?.let { alert ->
            OfflineSessionAgeBanner(
                alert = alert,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        val canRetryFailed = !uiState.isRefreshing && !uiState.isRetrying && uiState.canRetry && uiState.totalFailed > 0
        val canSync = !uiState.isRefreshing && !uiState.isRetrying && uiState.canRetry &&
            (uiState.totalPending > 0 || uiState.queueItems.isNotEmpty())

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SyncActionChip(
                label = "Coba gagal",
                icon = OwnerIcons.ActivityClock,
                enabled = canRetryFailed,
                isPrimary = false,
                isBusy = false,
                onClick = onRetryAllFailed,
                testTag = "sync-retry-failed",
                modifier = Modifier.weight(1f)
            )
            SyncActionChip(
                label = if (uiState.isRetrying) "Menyinkronkan..." else "Sinkronkan",
                icon = OwnerIcons.SyncArrows,
                enabled = canSync,
                isPrimary = true,
                isBusy = uiState.isRetrying,
                onClick = onRetryAllPending,
                testTag = "sync-all-pending",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SyncStatusSummarySection(
    uiState: SyncCenterUiState,
    horizontalPadding: Dp
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceWhite)
            .padding(horizontal = horizontalPadding)
    ) {
        Spacer(modifier = Modifier.height(28.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ringkasan status",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                modifier = Modifier
                    .cssLineBoxHeight(20.dp)
                    .semantics { heading() }
            )
            Text(
                text = "${uiState.queueItems.size} antrean",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                modifier = Modifier.cssLineBoxHeight(18.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        SyncSummaryRow(
            label = "Menunggu",
            value = "${uiState.totalPending} data",
            valueColor = if (uiState.totalPending > 0) OwnerAmberInk else Ink
        )
        SyncRowDivider()
        SyncSummaryRow(
            label = "Diproses",
            value = "${uiState.totalSyncing} data",
            valueColor = if (uiState.totalSyncing > 0) Brand else Ink
        )
        SyncRowDivider()
        SyncSummaryRow(
            label = "Gagal",
            value = "${uiState.totalFailed} data",
            valueColor = if (uiState.totalFailed > 0) FieldErrorColor else Ink
        )
        SyncRowDivider()
        SyncSummaryRow(
            label = "Konflik",
            value = "${uiState.totalConflict} data",
            valueColor = if (uiState.totalConflict > 0) FieldErrorColor else Ink
        )
        if (uiState.otherUsersPendingSyncCount > 0) {
            SyncRowDivider()
            SyncSummaryRow(
                label = "Akun kasir lain",
                value = "${uiState.otherUsersPendingSyncCount} menunggu login",
                valueColor = OwnerAmberInk
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerBorder)
        )

        SyncSummaryRow(
            label = "Berhasil hari ini",
            value = "${uiState.totalSyncedToday} data",
            labelWeight = FontWeight.SemiBold,
            labelColor = Ink,
            valueColor = Brand,
            valueWeight = FontWeight.Bold,
            valueSize = 16.sp
        )
    }
}

private fun LazyListScope.syncBodyItems(
    uiState: SyncCenterUiState,
    horizontalPadding: Dp,
    onRetryItem: (Long) -> Unit,
    onMarkConflictReviewed: (Long) -> Unit
) {
    if (uiState.isInitialLoading) {
        item(key = "sync-queue-skeleton") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
            ) {
                Spacer(modifier = Modifier.height(24.dp))
                repeat(3) { index ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp)
                                .height(1.dp)
                                .background(OwnerDivider)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SkeletonBox(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SkeletonBox(modifier = Modifier.fillMaxWidth(0.55f).height(15.dp))
                            SkeletonBox(modifier = Modifier.fillMaxWidth(0.4f).height(13.dp))
                        }
                        SkeletonBox(modifier = Modifier.width(68.dp).height(15.dp))
                    }
                }
            }
        }
        return
    }

    item(key = "sync-queue-header") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceWhite)
                .padding(horizontal = horizontalPadding)
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Antrean data offline",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    modifier = Modifier
                        .cssLineBoxHeight(20.dp)
                        .semantics { heading() }
                )
                Text(
                    text = "${uiState.queueItems.size} data",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    modifier = Modifier.cssLineBoxHeight(18.dp)
                )
            }
        }
    }

    if (uiState.queueItems.isEmpty()) {
        item(key = "sync-queue-empty") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(BrandTint),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.CheckCircle,
                        tint = Brand,
                        size = 26.dp
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Semua data sudah tersinkron",
                    style = ownerTextStyle(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Antrean data offline akan tampil di halaman ini saat transaksi diproses tanpa internet.",
                    style = ownerTextStyle(
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 280.dp)
                )
            }
        }
    } else {
        val conflictItems = uiState.queueItems.filter { it.syncStatus == SyncStatus.CONFLICT }
        val groupedNonConflictItems = uiState.groupedItems
            .mapValues { (_, items) -> items.filter { it.syncStatus != SyncStatus.CONFLICT } }
            .filterValues { it.isNotEmpty() }

        if (conflictItems.isNotEmpty()) {
            item(key = "sync-group-conflict") {
                SyncQueueGroupHeader(
                    title = "Perlu ditinjau",
                    count = conflictItems.size,
                    horizontalPadding = horizontalPadding
                )
            }
            itemsIndexed(
                items = conflictItems,
                key = { _, item -> "sync-conflict-${item.localId}" }
            ) { index, item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceWhite)
                        .padding(horizontal = horizontalPadding)
                ) {
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp)
                                .height(1.dp)
                                .background(OwnerDivider)
                        )
                    }
                    SyncQueueRow(
                        item = item,
                        canRetry = uiState.canRetry,
                        isRetrying = uiState.isRetrying,
                        onRetry = { onRetryItem(item.localId) },
                        onMarkReviewed = { onMarkConflictReviewed(item.localId) }
                    )
                }
            }
        }

        entityOrder(groupedNonConflictItems.keys).forEach { entityType ->
            val entries = groupedNonConflictItems[entityType].orEmpty()
            if (entries.isNotEmpty()) {
                item(key = "sync-group-${entityType.name}") {
                    SyncQueueGroupHeader(
                        title = entityType.sectionTitle(),
                        count = entries.size,
                        horizontalPadding = horizontalPadding
                    )
                }
                itemsIndexed(
                    items = entries,
                    key = { _, item -> "sync-item-${item.localId}" }
                ) { index, item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceWhite)
                            .padding(horizontal = horizontalPadding)
                    ) {
                        if (index > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 52.dp)
                                    .height(1.dp)
                                    .background(OwnerDivider)
                            )
                        }
                        SyncQueueRow(
                            item = item,
                            canRetry = uiState.canRetry,
                            isRetrying = uiState.isRetrying,
                            onRetry = { onRetryItem(item.localId) },
                            onMarkReviewed = { onMarkConflictReviewed(item.localId) }
                        )
                    }
                }
            }
        }
    }

    item(key = "sync-status-summary") {
        SyncStatusSummarySection(
            uiState = uiState,
            horizontalPadding = horizontalPadding
        )
    }
}

@Composable
private fun SyncQueueGroupHeader(
    title: String,
    count: Int,
    horizontalPadding: Dp
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceWhite)
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 16.dp,
                bottom = 2.dp
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Muted
            )
        )
        Text(
            text = "$count item",
            style = ownerTextStyle(
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = Muted,
                tabularNumbers = true
            )
        )
    }
}

@Composable
private fun SyncQueueRow(
    item: SyncQueueUiModel,
    canRetry: Boolean,
    isRetrying: Boolean,
    onRetry: () -> Unit,
    onMarkReviewed: () -> Unit
) {
    var expanded by rememberSaveable(item.localId) { mutableStateOf(false) }
    val isConflict = item.syncStatus == SyncStatus.CONFLICT
    val isError = item.syncStatus == SyncStatus.FAILED || isConflict

    val dotColor = when (item.syncStatus) {
        SyncStatus.PENDING -> OwnerHistoryAmberDotColor
        SyncStatus.SYNCING -> Brand
        SyncStatus.FAILED, SyncStatus.CONFLICT, SyncStatus.IN_REVIEW -> SyncErrorDotColor
        SyncStatus.SYNCED, SyncStatus.DISMISSED -> OwnerHistoryLunasDotColor
    }
    val iconTint = when (item.syncStatus) {
        SyncStatus.PENDING -> OwnerAmberInk
        SyncStatus.SYNCING, SyncStatus.SYNCED, SyncStatus.DISMISSED -> Brand
        SyncStatus.FAILED, SyncStatus.CONFLICT, SyncStatus.IN_REVIEW -> FieldErrorColor
    }
    val statusColor = when (item.syncStatus) {
        SyncStatus.PENDING -> OwnerAmberInk
        SyncStatus.SYNCING, SyncStatus.SYNCED, SyncStatus.DISMISSED -> Brand
        SyncStatus.FAILED, SyncStatus.CONFLICT, SyncStatus.IN_REVIEW -> FieldErrorColor
    }
    val icon = when (item.entityType) {
        SyncEntityType.TRANSACTION -> OwnerIcons.Receipt
        SyncEntityType.CASH_SESSION -> OwnerIcons.ClipboardCheck
        SyncEntityType.CASH_EXPENSE -> OwnerIcons.Banknote
        SyncEntityType.CUSTOMER -> OwnerIcons.Receipt
    }

    val updatedText = remember(item.updatedAt) { item.updatedAt.formatSyncTimestamp() }
    val actionEnabled = !isRetrying && item.syncStatus != SyncStatus.SYNCING

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
            .testTag("sync-queue-row-${item.localId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .semantics { contentDescription = item.syncStatus.displayName() }
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceWhite)
                        .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    OwnerVectorIcon(
                        imageVector = icon,
                        tint = iconTint,
                        size = 20.dp
                    )
                }
                OwnerHistoryStatusDot(
                    color = dotColor,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 1.dp, y = 1.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.entityType.displayName(),
                    style = ownerTextStyle(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Ink
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Data lokal #${item.entityId} \u00B7 $updatedText",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.syncStatus.displayName(),
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "Percobaan ${item.retryCount}",
                    style = ownerTextStyle(
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (item.lastError != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp, top = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isError) SyncConflictBg else ChipBg)
                        .clickable(role = Role.Button, onClick = { expanded = !expanded })
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.AlertCircle,
                        tint = if (isError) FieldErrorColor else Muted,
                        size = 16.dp
                    )
                    Text(
                        text = if (isConflict) "Periksa konflik data" else "Lihat kendala sinkronisasi",
                        style = ownerTextStyle(
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isError) FieldErrorColor else Ink
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.ChevronDown,
                        tint = Muted,
                        size = 16.dp,
                        modifier = Modifier.rotate(if (expanded) 180f else 0f)
                    )
                }

                if (expanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.lastError,
                            style = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = Ink
                            )
                        )
                        if (isConflict) {
                            Text(
                                text = "Jenis kendala: ${item.conflictTitle ?: item.errorCategory.displayName()}",
                                style = ownerTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FieldErrorColor
                                )
                            )
                            Text(
                                text = item.recommendation,
                                style = ownerTextStyle(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = Muted
                                )
                            )
                        }
                    }
                }
            }
        }

        if (canRetry && item.syncStatus != SyncStatus.SYNCED) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceWhite)
                        .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                        .clickable(enabled = actionEnabled, role = Role.Button, onClick = onRetry)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("sync-retry-item-${item.localId}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Coba lagi",
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (actionEnabled) Ink else Muted
                        )
                    )
                }

                if (isConflict) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BrandTint)
                            .clickable(enabled = actionEnabled, role = Role.Button, onClick = onMarkReviewed)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("sync-review-item-${item.localId}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tandai ditinjau",
                            style = ownerTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (actionEnabled) Brand else Muted
                            )
                        )
                    }
                }
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun SyncStatusBottomSheet(
    uiState: SyncCenterUiState,
    onDismiss: () -> Unit,
    onRetryAllPending: () -> Unit,
    onRetryAllFailed: () -> Unit,
    isTablet: Boolean = false
) {
    val canRetryFailed = !uiState.isRefreshing && !uiState.isRetrying && uiState.canRetry && uiState.totalFailed > 0
    val canSync = !uiState.isRefreshing && !uiState.isRetrying && uiState.canRetry &&
        (uiState.totalPending > 0 || uiState.queueItems.isNotEmpty())

    AppSheetModal(
        title = "Rincian sinkronisasi",
        subtitle = "Pantau status dan antrean data perangkat",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        sheetTestTag = "sync-status-sheet",
        footer = { modalIsTablet ->
            AppSheetFooterContainer(isTablet = modalIsTablet) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SyncActionChip(
                        label = "Coba gagal",
                        icon = OwnerIcons.ActivityClock,
                        enabled = canRetryFailed,
                        isPrimary = false,
                        isBusy = false,
                        onClick = {
                            onDismiss()
                            onRetryAllFailed()
                        },
                        testTag = "sync-sheet-retry-failed",
                        modifier = Modifier.weight(1f)
                    )
                    SyncActionChip(
                        label = "Sinkronkan",
                        icon = OwnerIcons.SyncArrows,
                        enabled = canSync,
                        isPrimary = true,
                        isBusy = uiState.isRetrying,
                        onClick = {
                            onDismiss()
                            onRetryAllPending()
                        },
                        testTag = "sync-sheet-all-pending",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    ) {
        SyncStatusMetricRow(
            label = "Menunggu",
            value = uiState.totalPending,
            dotColor = OwnerHistoryAmberDotColor
        )
        SyncRowDivider()
        SyncStatusMetricRow(
            label = "Diproses",
            value = uiState.totalSyncing,
            dotColor = Brand
        )
        SyncRowDivider()
        SyncStatusMetricRow(
            label = "Gagal",
            value = uiState.totalFailed,
            dotColor = SyncErrorDotColor
        )
        SyncRowDivider()
        SyncStatusMetricRow(
            label = "Konflik",
            value = uiState.totalConflict,
            dotColor = FieldErrorColor
        )
        SyncRowDivider()
        SyncStatusMetricRow(
            label = "Berhasil hari ini",
            value = uiState.totalSyncedToday,
            dotColor = OwnerHistoryLunasDotColor
        )
    }
}

@Composable
private fun SyncStatusMetricRow(
    label: String,
    value: Int,
    dotColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted
                )
            )
        }
        Text(
            text = "$value data",
            style = ownerTextStyle(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                tabularNumbers = true
            )
        )
    }
}

@Composable
private fun SyncActionChip(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    isPrimary: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isPrimary && enabled -> Brand
        isPrimary -> ChipBg
        else -> SurfaceWhite
    }
    val contentColor = when {
        isPrimary && enabled -> OnBrand
        enabled -> Ink
        else -> Muted.copy(alpha = 0.6f)
    }
    val borderColor = when {
        isPrimary && enabled -> Brand
        enabled -> OwnerBorder
        else -> OwnerBorder.copy(alpha = 0.7f)
    }

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = contentColor
            )
        } else {
            OwnerVectorIcon(
                imageVector = icon,
                tint = contentColor,
                size = 18.dp
            )
        }
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.cssLineBoxHeight(18.dp)
        )
    }
}

@Composable
private fun SyncOverviewSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sync-initial-skeleton"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SkeletonBox(modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)))
            SkeletonBox(modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp)))
        }
        repeat(4) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SkeletonBox(modifier = Modifier.width(100.dp).height(14.dp))
                SkeletonBox(modifier = Modifier.width(64.dp).height(14.dp))
            }
        }
    }
}

@Composable
private fun SyncRowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OwnerDivider)
    )
}

@Composable
private fun SyncSummaryRow(
    label: String,
    value: String,
    labelWeight: FontWeight = FontWeight.Normal,
    labelColor: Color = Muted,
    valueColor: Color = Ink,
    valueWeight: FontWeight = FontWeight.Medium,
    valueSize: TextUnit = 15.sp
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = labelWeight,
                color = labelColor
            ),
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .cssLineBoxHeight(20.dp)
        )
        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = valueSize,
                lineHeight = 20.sp,
                fontWeight = valueWeight,
                color = valueColor,
                tabularNumbers = true
            ),
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End
        )
    }
}

private fun entityOrder(keys: Set<SyncEntityType>): List<SyncEntityType> {
    val preferred = listOf(
        SyncEntityType.TRANSACTION,
        SyncEntityType.CASH_SESSION,
        SyncEntityType.CASH_EXPENSE
    )
    return preferred.filter { it in keys } + keys.filterNot { it in preferred }.sortedBy { it.name }
}

private fun SyncEntityType.sectionTitle(): String = when (this) {
    SyncEntityType.TRANSACTION -> "Transaksi"
    SyncEntityType.CASH_SESSION -> "Sesi kas"
    SyncEntityType.CASH_EXPENSE -> "Pengeluaran kas"
    SyncEntityType.CUSTOMER -> "Pelanggan"
}

private fun SyncEntityType.displayName(): String = sectionTitle()

private fun SyncStatus.displayName(): String = when (this) {
    SyncStatus.PENDING -> "Menunggu"
    SyncStatus.SYNCING -> "Diproses"
    SyncStatus.FAILED -> "Gagal"
    SyncStatus.CONFLICT -> "Konflik"
    SyncStatus.IN_REVIEW -> "Ditinjau"
    SyncStatus.DISMISSED -> "Tidak dicatat"
    SyncStatus.SYNCED -> "Berhasil"
}

private fun SyncErrorCategory.displayName(): String = when (this) {
    SyncErrorCategory.NETWORK -> "Jaringan"
    SyncErrorCategory.AUTH -> "Sesi masuk"
    SyncErrorCategory.VALIDATION -> "Validasi"
    SyncErrorCategory.CONFLICT -> "Konflik"
    SyncErrorCategory.UNKNOWN -> "Tidak diketahui"
}

private fun Long.formatSyncTimestamp(): String {
    val raw = Instant.ofEpochMilli(this).atZone(SyncWibZone).toOffsetDateTime().toString()
    return formatHistoryShortDateTime(raw)
}
