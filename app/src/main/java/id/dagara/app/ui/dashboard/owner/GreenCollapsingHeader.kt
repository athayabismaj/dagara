package id.dagara.app.ui.dashboard.owner

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import id.dagara.app.ui.auth.DotsPattern
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.components.notifications.LocalOfflineStatus
import id.dagara.app.ui.components.notifications.resolveHeaderStatusDotColor
import id.dagara.app.ui.dashboard.cashier.CashierExpandedBreakpoint
import id.dagara.app.ui.dashboard.cashier.LocalCashierScreenChrome
import id.dagara.app.ui.theme.FieldBorder
import id.dagara.app.ui.theme.NotificationTheme
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerHeaderGlass
import id.dagara.app.ui.theme.OwnerHeaderGlassBorder
import id.dagara.app.ui.theme.OwnerHeaderShade
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerOnGreenMuted
import id.dagara.app.ui.theme.OwnerOnGreenStatLabel
import id.dagara.app.ui.theme.OwnerOnlineDot
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTabletSheetBg

@Immutable
internal data class GreenHeaderStatSpec(
    val label: String,
    val value: String,
    val valueColor: Color = OnBrand,
    val leadingDotColor: Color? = null,
    val onClick: (() -> Unit)? = null,
    val testTag: String? = null,
    val valueTestTag: String? = null
)

/**
 * Mengatur warna ikon status bar saat berada di layar owner (putih di header hijau HP,
 * gelap di tata letak tablet yang ujung kiri dan kanannya berlatar terang), lalu mengembalikan
 * konfigurasi sebelumnya saat layar dilepas.
 */
@Composable
internal fun OwnerLightStatusBarIcons() {
    OwnerStatusBarIcons(darkIcons = false)
}

@Composable
internal fun OwnerDarkStatusBarIcons() {
    OwnerStatusBarIcons(darkIcons = true)
}

@Composable
private fun OwnerStatusBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, darkIcons) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousLightStatusBars = controller?.isAppearanceLightStatusBars
        if (controller != null) {
            controller.isAppearanceLightStatusBars = darkIcons
        }
        onDispose {
            if (controller != null && previousLightStatusBars != null) {
                controller.isAppearanceLightStatusBars = previousLightStatusBars
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Menghitung tinggi inset status bar dengan batas minimal 24dp agar tampilan preview/snapshot
 * tetap identik dengan referensi sekaligus menghormati status bar nyata pada perangkat.
 */
@Composable
internal fun rememberGreenHeaderStatusBarTopDp(minTopDp: Dp = 24.dp): Dp {
    val density = LocalDensity.current
    val rawTopPx = WindowInsets.statusBars.getTop(density)
    return with(density) { rawTopPx.toDp() }.coerceAtLeast(minTopDp)
}

/**
 * Chip aksi kanan di top bar hijau (tinggi visual 36dp, radius 18dp, border putih 40%, area sentuh 48dp).
 */
@Composable
internal fun GreenHeaderActionChip(
    label: String,
    expanded: Boolean,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderAlpha = if (expanded) 0.70f else 0.40f

    Box(
        modifier = Modifier.height(36.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = modifier
                .requiredHeight(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.DropdownList,
                    onClick = onClick
                )
                .semantics {
                    this.contentDescription = contentDescription
                    stateDescription = if (expanded) "Terbuka" else "Tertutup"
                }
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = borderAlpha),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(start = 14.dp, end = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                OwnerVectorIcon(
                    imageVector = OwnerIcons.ChevronDown,
                    tint = OnBrand,
                    size = 18.dp
                )
            }
        }
    }
}

private val HeaderActionEnterEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val HeaderActionExitEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

internal fun greenHeaderCollapsedActionEnter(): EnterTransition =
    expandHorizontally(
        animationSpec = tween(durationMillis = 400, easing = HeaderActionEnterEasing),
        expandFrom = Alignment.End,
        clip = false,
        initialWidth = { (it * 0.35f).roundToInt() }
    ) +
        slideInVertically(
            animationSpec = tween(durationMillis = 440, easing = HeaderActionEnterEasing)
        ) { (it * 1.45f).roundToInt() } +
        scaleIn(
            animationSpec = tween(durationMillis = 420, easing = HeaderActionEnterEasing),
            initialScale = 0.72f,
            transformOrigin = TransformOrigin(0.5f, 0.85f)
        ) +
        fadeIn(animationSpec = tween(durationMillis = 340, easing = HeaderActionEnterEasing))

internal fun greenHeaderCollapsedActionExit(): ExitTransition =
    shrinkHorizontally(
        animationSpec = tween(durationMillis = 340, easing = HeaderActionExitEasing),
        shrinkTowards = Alignment.End,
        clip = false,
        targetWidth = { (it * 0.35f).roundToInt() }
    ) +
        slideOutVertically(
            animationSpec = tween(durationMillis = 360, easing = HeaderActionExitEasing)
        ) { (it * 1.30f).roundToInt() } +
        scaleOut(
            animationSpec = tween(durationMillis = 340, easing = HeaderActionExitEasing),
            targetScale = 0.72f,
            transformOrigin = TransformOrigin(0.5f, 0.85f)
        ) +
        fadeOut(animationSpec = tween(durationMillis = 260, easing = HeaderActionExitEasing))

/**
 * Tombol aksi kompak di bar hijau saat header menyusut (tinggi visual 36dp, radius 18dp, area sentuh 48dp).
 */
@Composable
internal fun GreenHeaderCollapsedActionPill(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = Modifier.height(36.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = modifier
                .requiredHeight(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .semantics {
                    this.contentDescription = contentDescription
                }
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .widthIn(max = 164.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.40f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(start = 10.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OwnerVectorIcon(
                    imageVector = icon,
                    tint = OnBrand,
                    size = 16.dp
                )
                Text(
                    text = label,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Avatar akun di pojok kanan top bar hijau (40dp saat terbuka, 36dp saat pinned),
 * latar putih 16%, border putih 55%, titik online 12dp #4ADE80, area sentuh 48dp.
 */
@Composable
internal fun GreenHeaderAvatar(
    userName: String,
    synced: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 40.dp,
    testTag: String = "dashboard-owner-avatar-btn"
) {
    val initial = remember(userName) {
        userName.trim().firstOrNull()?.uppercase() ?: "P"
    }
    val syncLabel = if (synced) "tersinkron" else "offline"
    val letterSize = if (avatarSize >= 40.dp) 16.sp else 14.sp

    Box(
        modifier = modifier.size(width = 44.dp, height = 48.dp)
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize(align = Alignment.Center, unbounded = true)
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .semantics { contentDescription = "Akun $userName, $syncLabel" }
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .reportOwnerAvatarAnchor(LocalOwnerAccountAnchorReporter.current)
            ) {
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(
                            width = 1.5.dp,
                            color = Color.White.copy(alpha = 0.55f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        style = ownerTextStyle(
                            fontSize = letterSize,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnBrand
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                val syncDotColor = resolveHeaderStatusDotColor(
                    offlineStatus = LocalOfflineStatus.current,
                    synced = synced,
                    onlineColor = OwnerOnlineDot,
                    warningColor = NotificationTheme.colors.warning,
                    errorColor = NotificationTheme.colors.error,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(syncDotColor)
                        .border(width = 2.dp, color = OwnerHeroGreen, shape = CircleShape)
                        .testTag("owner-sync-dot")
                )
            }
        }
    }
}

@Immutable
internal data class GreenSegmentedOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val testTag: String
)

/**
 * Kontrol segmen pil reusable untuk header hijau (tinggi wadah 48dp, padding 4dp, gap 4dp,
 * tinggi segmen 40dp dengan area sentuh minimal 48dp, transisi 180ms).
 */
@Composable
internal fun <T> GreenHeaderSegmentedControl(
    options: List<GreenSegmentedOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    groupContentDescription: String,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    labelFontSize: TextUnit = 14.sp,
    minLabelFontSize: TextUnit = labelFontSize,
    optionHorizontalPadding: Dp = 12.dp,
    tabularNumbers: Boolean = false
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var containerWidthPx by remember { mutableIntStateOf(0) }
    val resolvedLabelFontSize = remember(
        options,
        containerWidthPx,
        labelFontSize,
        minLabelFontSize,
        optionHorizontalPadding,
        tabularNumbers,
        density.fontScale
    ) {
        if (options.isEmpty() || minLabelFontSize.value >= labelFontSize.value || containerWidthPx <= 0) {
            labelFontSize
        } else {
            val outerPaddingPx = with(density) { 8.dp.roundToPx() }
            val gapPx = with(density) { 4.dp.roundToPx() }
            val totalGapPx = gapPx * (options.size - 1).coerceAtLeast(0)
            val slotWidthPx = ((containerWidthPx - outerPaddingPx - totalGapPx) / options.size)
                .coerceAtLeast(1)
            val optionPaddingPx = with(density) { (optionHorizontalPadding * 2).roundToPx() }
            val iconChromePx = with(density) { (18.dp + 8.dp).roundToPx() }
            val candidatesSp = buildList {
                var current = labelFontSize.value
                val min = minLabelFontSize.value
                while (current > min + 0.01f) {
                    add(current)
                    current -= 0.5f
                }
                add(min)
            }
            pickFittingSingleLineFontSize(
                candidatesSp = candidatesSp,
                maxWidthPx = slotWidthPx
            ) { candidate ->
                options.maxOf { option ->
                    val textWidth = textMeasurer.measure(
                        text = option.label,
                        style = ownerTextStyle(
                            fontSize = candidate,
                            lineHeight = (candidate.value + 4f).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OnBrand,
                            tabularNumbers = tabularNumbers
                        ),
                        maxLines = 1,
                        softWrap = false
                    ).size.width
                    val chrome = optionPaddingPx + if (option.icon != null) iconChromePx else 0
                    textWidth + chrome
                }
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { containerWidthPx = it.width }
            .height(48.dp)
            .background(Color.White.copy(alpha = 0.12f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .padding(4.dp)
            .selectableGroup()
            .semantics { contentDescription = groupContentDescription }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { option ->
            val selected = option.value == selectedValue
            val bgColor by animateColorAsState(
                targetValue = if (selected) Color.White else Color.Transparent,
                animationSpec = tween(durationMillis = 180),
                label = "segmentedBgColor"
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) OwnerHeroGreen else Color.White.copy(alpha = 0.85f),
                animationSpec = tween(durationMillis = 180),
                label = "segmentedContentColor"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .requiredHeight(48.dp)
                        .selectable(
                            selected = selected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(option.value) }
                        )
                        .testTag(option.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .then(
                                if (selected) {
                                    Modifier.shadow(
                                        elevation = 4.dp,
                                        shape = CircleShape,
                                        ambientColor = Color.Black.copy(alpha = 0.12f),
                                        spotColor = Color.Black.copy(alpha = 0.16f)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clip(CircleShape)
                            .background(bgColor)
                            .padding(horizontal = optionHorizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (option.icon != null) {
                            OwnerVectorIcon(
                                imageVector = option.icon,
                                tint = contentColor,
                                size = 18.dp
                            )
                        }
                        Text(
                            text = option.label,
                            style = ownerTextStyle(
                                fontSize = resolvedLabelFontSize,
                                lineHeight = (resolvedLabelFontSize.value + 4f).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor,
                                tabularNumbers = tabularNumbers
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Pill status/saldo di header hijau (titik status + teks, latar hitam 16%).
 */
@Composable
internal fun GreenHeaderStatusPill(
    label: String,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
    dotColor: Color = OwnerOnlineDot,
    textTestTag: String? = null
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(OwnerHeaderShade)
            .padding(
                start = if (isTablet) 8.dp else 9.dp,
                top = if (isTablet) 4.dp else 5.dp,
                end = if (isTablet) 10.dp else 11.dp,
                bottom = if (isTablet) 4.dp else 5.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                fontSize = if (isTablet) 12.sp else 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnBrand,
                tabularNumbers = true
            ),
            maxLines = 1,
            softWrap = false,
            modifier = if (textTestTag != null) Modifier.testTag(textTestTag) else Modifier
        )
    }
}

/**
 * Kartu statistik kaca baris tunggal di header hijau (putih 10% + border putih 12%).
 * HP: tinggi 52dp, radius 16dp, nilai 16sp bold; Tablet: tinggi 56dp, radius 18dp, nilai 18sp bold.
 */
@Composable
internal fun GreenHeaderSingleStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    isTablet: Boolean = false,
    isLoading: Boolean = false
) {
    val radius = if (isTablet) 18.dp else 16.dp
    val shape = RoundedCornerShape(radius)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (isTablet) 56.dp else 52.dp)
            .clip(shape)
            .background(OwnerHeaderGlass)
            .border(width = 1.dp, color = OwnerHeaderGlassBorder, shape = shape)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = OwnerOnGreenMuted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (isLoading) "—" else value,
            style = ownerTextStyle(
                fontSize = if (isTablet) 18.sp else 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = OnBrand,
                tabularNumbers = true
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Slot ringkasan di dalam header hijau: baris label + tombol mata + pill status di kanan,
 * diikuti nilai besar Rp (36sp di HP, 40sp di tablet).
 */
@Composable
internal fun GreenHeaderSummaryBlock(
    label: String,
    value: String,
    balanceHidden: Boolean,
    onToggleHidden: () -> Unit,
    modifier: Modifier = Modifier,
    statusPill: (@Composable () -> Unit)? = null,
    isLoading: Boolean = false,
    isTablet: Boolean = false,
    valueTestTag: String? = null
) {
    val labelSize = if (isTablet) 13.sp else 14.sp
    val valueSize = if (isTablet) 40.sp else 36.sp
    val valueLineHeight = if (isTablet) 46.sp else 44.sp

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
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
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier.size(width = 32.dp, height = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onToggleHidden
                            )
                            .semantics {
                                contentDescription = if (balanceHidden) "Tampilkan nominal" else "Sembunyikan nominal"
                            }
                            .testTag("owner-dashboard-toggle-privacy"),
                        contentAlignment = Alignment.Center
                    ) {
                        OwnerVectorIcon(
                            imageVector = if (balanceHidden) OwnerIcons.EyeOff else OwnerIcons.Eye,
                            tint = OnBrand,
                            size = 18.dp
                        )
                    }
                }
            }

            if (!isLoading && statusPill != null) {
                Spacer(modifier = Modifier.width(8.dp))
                statusPill()
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (isLoading) {
            Box(
                modifier = Modifier
                    .width(if (isTablet) 240.dp else 220.dp)
                    .height(valueLineHeight.value.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.20f))
            )
        } else {
            Text(
                text = value,
                style = ownerTextStyle(
                    fontSize = valueSize,
                    lineHeight = valueLineHeight,
                    fontWeight = FontWeight.Bold,
                    color = OnBrand,
                    letterSpacing = (-0.02).em,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .then(if (valueTestTag != null) Modifier.testTag(valueTestTag) else Modifier)
            )
        }
    }
}

/**
 * Kartu statistik kaca 3 kolom di header hijau (putih 10% + border putih 12%, radius 18dp,
 * padding vertikal 16dp di HP / 14dp di tablet, pemisah vertikal putih 16%).
 */
@Composable
internal fun GreenHeaderStatsCard(
    items: List<GreenHeaderStatSpec>,
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 16.dp,
    columnHorizontalPadding: Dp = 14.dp
) {
    val shape = RoundedCornerShape(18.dp)
    val dividerColor = Color.White.copy(alpha = 0.16f)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val leadingDotReservedPx = with(density) { 14.dp.roundToPx() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(OwnerHeaderGlass)
            .border(width = 1.dp, color = OwnerHeaderGlassBorder, shape = shape)
    ) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .padding(vertical = verticalPadding)
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(dividerColor)
                )
            }

            val clickableModifier = if (item.onClick != null) {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = item.onClick
                )
            } else {
                Modifier
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(clickableModifier)
                    .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)
                    .padding(horizontal = columnHorizontalPadding, vertical = verticalPadding),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.label,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerOnGreenStatLabel
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                var valueRowWidthPx by remember { mutableIntStateOf(0) }
                val availableTextWidthPx = if (item.leadingDotColor != null) {
                    (valueRowWidthPx - leadingDotReservedPx).coerceAtLeast(1)
                } else {
                    valueRowWidthPx
                }
                val fittedFontSize = remember(item.value, availableTextWidthPx, density.fontScale) {
                    if (valueRowWidthPx <= 0) {
                        16.sp
                    } else {
                        pickFittingSingleLineFontSize(
                            candidatesSp = listOf(16f, 15f, 14f, 13f, 12f, 11f),
                            maxWidthPx = availableTextWidthPx
                        ) { candidate ->
                            textMeasurer.measure(
                                text = item.value,
                                style = ownerTextStyle(
                                    fontSize = candidate,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = item.valueColor,
                                    tabularNumbers = true
                                ),
                                maxLines = 1,
                                softWrap = false
                            ).size.width
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { valueRowWidthPx = it.width },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (item.leadingDotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(item.leadingDotColor)
                        )
                    }
                    Text(
                        text = item.value,
                        style = ownerTextStyle(
                            fontSize = fittedFontSize,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = item.valueColor,
                            tabularNumbers = true
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (item.valueTestTag != null) {
                            Modifier.testTag(item.valueTestTag)
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

/**
 * Komponen header hijau reusable untuk tata letak HP (Beranda, Transaksi, Keuangan, Stok, Menu):
 * - Menghormati status bar inset (area di belakang status bar selalu hijau).
 * - Saat mulai di-scroll ke bawah, hero hijau (termasuk ringkasan seperti "Penjualan bersih" + statistik)
 *   dan slot [collapsibleSheetHeader] (seperti 3 tombol aksi cepat) otomatis collapse/hide di bawah
 *   bar hijau pinned (`status bar inset + 56dp`).
 * - Saat di-scroll kembali ke atas mentok di puncak sheet, hero dan [collapsibleSheetHeader] otomatis
 *   tampil kembali tanpa memicu pull-to-refresh pada gestur yang sama.
 */
@Composable
private fun WithOptionalCashierPhoneBottomBar(
    modifier: Modifier,
    hasExplicitBottomBar: Boolean,
    content: @Composable (innerModifier: Modifier, includeNavBarBottomPadding: Boolean) -> Unit
) {
    val cashierChrome = LocalCashierScreenChrome.current
    if (!hasExplicitBottomBar && cashierChrome != null && cashierChrome.showPhoneBottomBar) {
        Column(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                content(Modifier.fillMaxSize(), false)
            }
            cashierChrome.phoneBottomBar()
        }
    } else {
        content(modifier, true)
    }
}

@Composable
internal fun GreenCollapsingHeader(
    expandedTitle: String,
    collapsedTitle: String,
    avatar: @Composable (avatarSize: Dp) -> Unit,
    summaryContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    expandedTitleFontSize: TextUnit = 20.sp,
    collapsedTitleFontSize: TextUnit = 20.sp,
    trailingAction: (@Composable () -> Unit)? = null,
    collapsedTrailingAction: (@Composable () -> Unit)? = null,
    customTopBar: (@Composable (isCollapsed: Boolean) -> Unit)? = null,
    pinnedSubHeader: (@Composable () -> Unit)? = null,
    pinnedBottomPaddingCollapsed: Dp = 0.dp,
    heroTopPadding: Dp = 12.dp,
    heroBottomPadding: Dp = 32.dp,
    statsContent: (@Composable () -> Unit)? = null,
    collapsibleSheetHeader: (@Composable () -> Unit)? = null,
    scrollState: ScrollState = rememberScrollState(),
    initialCollapsed: Boolean = false,
    sheetBackgroundColor: Color = OwnerPageBg,
    sheetBottomPadding: Dp? = null,
    sheetFillViewportContent: (@Composable ColumnScope.(minContentHeight: Dp) -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    floatingAction: (@Composable (isCollapsed: Boolean) -> Unit)? = null,
    sheetContent: @Composable ColumnScope.() -> Unit = {}
) {
    WithOptionalCashierPhoneBottomBar(
        modifier = modifier,
        hasExplicitBottomBar = bottomBar != null
    ) { innerModifier, includeNavBarBottomPadding ->
        GreenCollapsingShell(
            expandedTitle = expandedTitle,
            collapsedTitle = collapsedTitle,
            avatar = avatar,
            summaryContent = summaryContent,
            modifier = innerModifier,
            expandedTitleFontSize = expandedTitleFontSize,
            collapsedTitleFontSize = collapsedTitleFontSize,
            trailingAction = trailingAction,
            collapsedTrailingAction = collapsedTrailingAction,
            customTopBar = customTopBar,
            pinnedSubHeader = pinnedSubHeader,
            pinnedBottomPaddingCollapsed = pinnedBottomPaddingCollapsed,
            heroTopPadding = heroTopPadding,
            heroBottomPadding = heroBottomPadding,
            statsContent = statsContent,
            collapsibleSheetHeader = collapsibleSheetHeader,
            scrollKey = scrollState,
            scrollProgress = { scrollState.value },
            canScrollForward = { scrollState.maxValue > 0 },
            dispatchScrollDelta = { delta -> -scrollState.dispatchRawDelta(-delta) },
            initialCollapsed = initialCollapsed,
            sheetBackgroundColor = sheetBackgroundColor,
            bottomBar = bottomBar,
            floatingAction = floatingAction,
            includeNavBarBottomPadding = includeNavBarBottomPadding
        ) { bottomAreaPadding ->
            val resolvedBottomPadding = sheetBottomPadding ?: bottomAreaPadding
            if (sheetFillViewportContent != null) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val minContentHeight = (maxHeight - resolvedBottomPadding).coerceAtLeast(0.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(bottom = resolvedBottomPadding)
                    ) {
                        sheetFillViewportContent(minContentHeight)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(bottom = resolvedBottomPadding)
                ) {
                    sheetContent()
                }
            }
        }
    }
}

/**
 * Varian [GreenCollapsingHeader] berbasis [LazyColumn] untuk daftar paginasi/infinite scroll
 * (mis. Pelanggan) agar tetap mendapat header hijau menyusut saat di-scroll di HP.
 */
@Composable
internal fun GreenCollapsingLazyHeader(
    expandedTitle: String,
    collapsedTitle: String,
    avatar: @Composable (avatarSize: Dp) -> Unit,
    summaryContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    expandedTitleFontSize: TextUnit = 20.sp,
    collapsedTitleFontSize: TextUnit = 20.sp,
    trailingAction: (@Composable () -> Unit)? = null,
    collapsedTrailingAction: (@Composable () -> Unit)? = null,
    customTopBar: (@Composable (isCollapsed: Boolean) -> Unit)? = null,
    pinnedSubHeader: (@Composable () -> Unit)? = null,
    pinnedBottomPaddingCollapsed: Dp = 0.dp,
    heroTopPadding: Dp = 12.dp,
    heroBottomPadding: Dp = 32.dp,
    statsContent: (@Composable () -> Unit)? = null,
    collapsibleSheetHeader: (@Composable () -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    listTestTag: String? = null,
    initialCollapsed: Boolean = false,
    sheetBackgroundColor: Color = OwnerPageBg,
    bottomBar: (@Composable () -> Unit)? = null,
    floatingAction: (@Composable (isCollapsed: Boolean) -> Unit)? = null,
    sheetContent: LazyListScope.() -> Unit
) {
    WithOptionalCashierPhoneBottomBar(
        modifier = modifier,
        hasExplicitBottomBar = bottomBar != null
    ) { innerModifier, includeNavBarBottomPadding ->
        GreenCollapsingShell(
            expandedTitle = expandedTitle,
            collapsedTitle = collapsedTitle,
            avatar = avatar,
            summaryContent = summaryContent,
            modifier = innerModifier,
            expandedTitleFontSize = expandedTitleFontSize,
            collapsedTitleFontSize = collapsedTitleFontSize,
            trailingAction = trailingAction,
            collapsedTrailingAction = collapsedTrailingAction,
            customTopBar = customTopBar,
            pinnedSubHeader = pinnedSubHeader,
            pinnedBottomPaddingCollapsed = pinnedBottomPaddingCollapsed,
            heroTopPadding = heroTopPadding,
            heroBottomPadding = heroBottomPadding,
            statsContent = statsContent,
            collapsibleSheetHeader = collapsibleSheetHeader,
            scrollKey = listState,
            scrollProgress = {
                if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset
                } else {
                    listState.firstVisibleItemIndex * 100_000 + listState.firstVisibleItemScrollOffset
                }
            },
            canScrollForward = { listState.canScrollForward },
            dispatchScrollDelta = { delta -> -listState.dispatchRawDelta(-delta) },
            initialCollapsed = initialCollapsed,
            sheetBackgroundColor = sheetBackgroundColor,
            bottomBar = bottomBar,
            floatingAction = floatingAction,
            includeNavBarBottomPadding = includeNavBarBottomPadding
        ) { bottomAreaPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (listTestTag != null) Modifier.testTag(listTestTag) else Modifier),
                contentPadding = PaddingValues(bottom = bottomAreaPadding),
                content = sheetContent
            )
        }
    }
}

@Composable
private fun GreenCollapsingShell(
    expandedTitle: String,
    collapsedTitle: String,
    avatar: @Composable (avatarSize: Dp) -> Unit,
    summaryContent: @Composable () -> Unit,
    modifier: Modifier,
    expandedTitleFontSize: TextUnit,
    collapsedTitleFontSize: TextUnit,
    trailingAction: (@Composable () -> Unit)?,
    collapsedTrailingAction: (@Composable () -> Unit)?,
    customTopBar: (@Composable (isCollapsed: Boolean) -> Unit)?,
    pinnedSubHeader: (@Composable () -> Unit)?,
    pinnedBottomPaddingCollapsed: Dp,
    heroTopPadding: Dp,
    heroBottomPadding: Dp,
    statsContent: (@Composable () -> Unit)?,
    collapsibleSheetHeader: (@Composable () -> Unit)?,
    scrollKey: Any,
    scrollProgress: () -> Int,
    canScrollForward: () -> Boolean,
    dispatchScrollDelta: (Float) -> Float,
    initialCollapsed: Boolean,
    sheetBackgroundColor: Color,
    bottomBar: (@Composable () -> Unit)?,
    floatingAction: (@Composable (isCollapsed: Boolean) -> Unit)?,
    includeNavBarBottomPadding: Boolean = true,
    sheetBody: @Composable ColumnScope.(bottomAreaPadding: Dp) -> Unit
) {
    OwnerLightStatusBarIcons()

    val density = LocalDensity.current
    val statusBarTopDp = rememberGreenHeaderStatusBarTopDp()
    val pinnedBarHeightDp = 56.dp
    val pinnedTotalDp = statusBarTopDp + pinnedBarHeightDp
    val sheetOverlapDp = 24.dp

    val navBarBottomDp = if (includeNavBarBottomPadding) {
        with(density) {
            WindowInsets.navigationBars.getBottom(density).toDp()
        }
    } else {
        0.dp
    }
    val bottomAreaPadding = when {
        bottomBar != null && floatingAction != null -> 152.dp
        bottomBar != null -> 108.dp
        floatingAction != null -> 92.dp
        else -> 32.dp
    } + navBarBottomDp

    val coroutineScope = rememberCoroutineScope()
    var collapseFraction by rememberSaveable {
        mutableFloatStateOf(if (initialCollapsed || scrollProgress() > 0) 1f else 0f)
    }
    var heroExpandedHeightPx by remember { mutableIntStateOf(0) }
    var sheetHeaderExpandedHeightPx by remember { mutableIntStateOf(0) }
    val hasCollapsibleSheetHeader = collapsibleSheetHeader != null
    LaunchedEffect(hasCollapsibleSheetHeader) {
        if (!hasCollapsibleSheetHeader) {
            sheetHeaderExpandedHeightPx = 0
        }
    }
    val fallbackCollapsePx = with(density) { 320.dp.toPx() }
    val snapDistancePx = with(density) { 36.dp.toPx() }
    val flingVelocityThresholdPx = with(density) { 250.dp.toPx() }
    var activeSnapJob by remember { mutableStateOf<Job?>(null) }
    var isTouchScrolling by remember { mutableStateOf(false) }

    fun currentTotalCollapsePx(): Float {
        val measured = heroExpandedHeightPx + sheetHeaderExpandedHeightPx
        return if (measured > 0) measured.toFloat() else fallbackCollapsePx
    }

    fun animateCollapseTo(target: Float) {
        val clamped = target.coerceIn(0f, 1f)
        activeSnapJob?.cancel()
        if (kotlin.math.abs(collapseFraction - clamped) < 0.001f) {
            collapseFraction = clamped
            return
        }
        activeSnapJob = coroutineScope.launch {
            animate(
                initialValue = collapseFraction,
                targetValue = clamped,
                animationSpec = spring(
                    dampingRatio = 0.94f,
                    stiffness = 135f
                )
            ) { value, _ ->
                collapseFraction = value
            }
        }
    }

    LaunchedEffect(scrollKey) {
        var lastScrollValue = scrollProgress()
        if (lastScrollValue > 0 && collapseFraction < 1f) {
            collapseFraction = 1f
        }
        snapshotFlow { Triple(scrollProgress(), canScrollForward(), isTouchScrolling) }
            .collect { (current, scrollable, touching) ->
                if (!touching) {
                    if (current > lastScrollValue && current > 0 && collapseFraction < 1f) {
                        animateCollapseTo(1f)
                    } else if (current == 0 && lastScrollValue > 0 && scrollable && collapseFraction > 0f) {
                        animateCollapseTo(0f)
                    }
                }
                lastScrollValue = current
            }
    }

    val nestedScrollConnection = remember(scrollKey) {
        var blockPullToRefreshUntilGestureEnd = false
        var startFractionInGesture = collapseFraction
        var gestureStarted = false

        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (source == NestedScrollSource.UserInput) {
                    isTouchScrolling = true
                    if (!gestureStarted) {
                        gestureStarted = true
                        startFractionInGesture = collapseFraction
                        activeSnapJob?.cancel()
                    }
                    val totalPx = currentTotalCollapsePx()

                    if (dy < 0f && collapseFraction < 1f) {
                        blockPullToRefreshUntilGestureEnd = false
                        val currentPx = collapseFraction * totalPx
                        val canConsume = (totalPx - currentPx).coerceAtLeast(0f)
                        val consumed = (-dy).coerceAtMost(canConsume)
                        if (consumed > 0f) {
                            collapseFraction = ((currentPx + consumed) / totalPx).coerceIn(0f, 1f)
                            return Offset(0f, -consumed)
                        }
                    } else if (dy > 0f && scrollProgress() == 0) {
                        if (collapseFraction > 0f) {
                            blockPullToRefreshUntilGestureEnd = true
                            val currentPx = collapseFraction * totalPx
                            val consumed = dy.coerceAtMost(currentPx)
                            if (consumed > 0f) {
                                collapseFraction = ((currentPx - consumed) / totalPx).coerceIn(0f, 1f)
                                return Offset(0f, consumed)
                            }
                        } else if (blockPullToRefreshUntilGestureEnd) {
                            return Offset(0f, dy)
                        }
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val dy = available.y
                if (dy > 0f && scrollProgress() == 0) {
                    if (source == NestedScrollSource.UserInput && (collapseFraction > 0f || blockPullToRefreshUntilGestureEnd)) {
                        blockPullToRefreshUntilGestureEnd = true
                        if (collapseFraction > 0f) {
                            val totalPx = currentTotalCollapsePx()
                            val currentPx = collapseFraction * totalPx
                            val consumedExpand = dy.coerceAtMost(currentPx)
                            collapseFraction = ((currentPx - consumedExpand) / totalPx).coerceIn(0f, 1f)
                        }
                        return Offset(0f, dy)
                    } else if (source == NestedScrollSource.SideEffect && collapseFraction > 0f) {
                        animateCollapseTo(0f)
                        return Offset(0f, dy)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (collapseFraction > 0f && collapseFraction < 1f) {
                    val totalPx = currentTotalCollapsePx()
                    val threshold = (snapDistancePx / totalPx).coerceIn(0.10f, 0.35f)
                    val target = when {
                        available.y < -flingVelocityThresholdPx -> 1f
                        available.y > flingVelocityThresholdPx -> 0f
                        startFractionInGesture < 0.5f -> if (collapseFraction >= threshold) 1f else 0f
                        else -> if (collapseFraction <= 1f - threshold) 0f else 1f
                    }
                    animateCollapseTo(target)
                    gestureStarted = false
                    return available
                }
                if (blockPullToRefreshUntilGestureEnd && available.y > 0f && scrollProgress() == 0) {
                    gestureStarted = false
                    return available
                }
                gestureStarted = false
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                blockPullToRefreshUntilGestureEnd = false
                gestureStarted = false
                isTouchScrolling = false
                return Velocity.Zero
            }
        }
    }

    val isCollapsed = collapseFraction >= 0.36f
    val animatedAvatarSize = lerp(40.dp, 36.dp, collapseFraction)
    val animatedTitleSize = lerp(expandedTitleFontSize, collapsedTitleFontSize, collapseFraction)
    val animatedTitleLineHeight = lerp(expandedTitleFontSize * 1.2f, collapsedTitleFontSize * 1.2f, collapseFraction)
    val animatedPinnedSubHeaderBottomPadding = lerp(0.dp, pinnedBottomPaddingCollapsed, collapseFraction)

    val containerForwardingModifier = rememberScrollForwardingModifier(
        scrollKey = scrollKey,
        dispatchScrollDelta = dispatchScrollDelta
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(sheetBackgroundColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
                .then(containerForwardingModifier)
        ) {
            // 1. Area hijau atas: bar pinned (status bar inset + 56dp + pinnedSubHeader opsional) + hero
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OwnerHeroGreen)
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
                            .graphicsLayer { alpha = (1f - collapseFraction).coerceIn(0f, 1f) }
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    // Bar hijau pinned di atas (status bar inset + 56dp + sub-header opsional)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("green-collapsing-pinned-bar")
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(pinnedTotalDp)
                        ) {
                            if (customTopBar != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = statusBarTopDp)
                                        .height(pinnedBarHeightDp)
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    customTopBar(isCollapsed)
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = statusBarTopDp)
                                        .height(pinnedBarHeightDp)
                                        .padding(start = 20.dp, end = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (expandedTitle == collapsedTitle) {
                                            Text(
                                                text = expandedTitle,
                                                style = ownerTextStyle(
                                                    fontSize = animatedTitleSize,
                                                    lineHeight = animatedTitleLineHeight,
                                                    fontWeight = FontWeight.Bold,
                                                    color = OnBrand,
                                                    letterSpacing = (-0.01).em
                                                ),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .semantics { heading() }
                                                    .testTag("green-header-title")
                                            )
                                        } else {
                                            AnimatedContent(
                                                targetState = isCollapsed,
                                                transitionSpec = {
                                                    (fadeIn(tween(220)) + slideInVertically(tween(220)) { if (targetState) it / 4 else -it / 4 })
                                                        .togetherWith(
                                                            fadeOut(tween(160)) + slideOutVertically(tween(160)) { if (targetState) -it / 4 else it / 4 }
                                                        )
                                                },
                                                label = "greenHeaderTitleTransition"
                                            ) { collapsed ->
                                                Text(
                                                    text = if (collapsed) collapsedTitle else expandedTitle,
                                                    style = ownerTextStyle(
                                                        fontSize = animatedTitleSize,
                                                        lineHeight = animatedTitleLineHeight,
                                                        fontWeight = FontWeight.Bold,
                                                        color = OnBrand,
                                                        letterSpacing = (-0.01).em
                                                    ),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .semantics { heading() }
                                                        .testTag("green-header-title")
                                                )
                                            }
                                        }
                                    }

                                    if (trailingAction != null) {
                                        trailingAction()
                                    }

                                    if (collapsedTrailingAction != null) {
                                        AnimatedVisibility(
                                            visible = isCollapsed,
                                            enter = greenHeaderCollapsedActionEnter(),
                                            exit = greenHeaderCollapsedActionExit()
                                        ) {
                                            collapsedTrailingAction()
                                        }
                                    }

                                    avatar(animatedAvatarSize)
                                }
                            }
                        }

                        if (pinnedSubHeader != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = animatedPinnedSubHeaderBottomPadding)
                            ) {
                                pinnedSubHeader()
                            }
                        }
                    }

                    // Hero hijau (ringkasan + kartu statistik) mengikuti progres gestur + spring snap
                    CollapsibleProgressBox(
                        collapseFraction = collapseFraction,
                        onMeasuredExpandedHeight = { heroExpandedHeightPx = it }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, top = heroTopPadding, end = 20.dp, bottom = heroBottomPadding)
                        ) {
                            summaryContent()

                            if (statsContent != null) {
                                Spacer(modifier = Modifier.height(20.dp))
                                statsContent()
                            }
                        }
                    }
                }
            }

            // 2. Kontainer isi dengan lengkungan atas 24dp di atas latar hijau
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(sheetOverlapDp)
                        .background(OwnerHeroGreen)
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = sheetOverlapDp, topEnd = sheetOverlapDp))
                        .background(sheetBackgroundColor)
                        .padding(top = sheetOverlapDp)
                ) {
                    if (collapsibleSheetHeader != null) {
                        CollapsibleProgressBox(
                            collapseFraction = collapseFraction,
                            onMeasuredExpandedHeight = { sheetHeaderExpandedHeightPx = it },
                            verticalTravelFraction = 0.85f,
                            collapseScaleMin = 0.88f,
                            fadeThreshold = 0.20f,
                            useQuadraticFade = true
                        ) {
                            collapsibleSheetHeader()
                        }
                    }

                    sheetBody(bottomAreaPadding)
                }
            }
        }

        if (bottomBar != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(2f)
            ) {
                bottomBar()
            }
        }

        if (floatingAction != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(3f)
            ) {
                floatingAction(isCollapsed)
            }
        }
    }
}

@Composable
private fun CollapsibleProgressBox(
    collapseFraction: Float,
    onMeasuredExpandedHeight: (Int) -> Unit,
    modifier: Modifier = Modifier,
    verticalTravelFraction: Float = 0.30f,
    collapseScaleMin: Float = 1f,
    fadeThreshold: Float = 0.15f,
    useQuadraticFade: Boolean = false,
    content: @Composable () -> Unit
) {
    val visibleFraction = (1f - collapseFraction).coerceIn(0f, 1f)
    if (visibleFraction <= 0.001f) {
        return
    }
    val linearAlpha = ((visibleFraction - fadeThreshold) / (1f - fadeThreshold)).coerceIn(0f, 1f)
    val contentAlpha = if (useQuadraticFade) linearAlpha * linearAlpha else linearAlpha
    val contentScale = collapseScaleMin + (1f - collapseScaleMin) * visibleFraction

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
                )
                onMeasuredExpandedHeight(placeable.height)
                val currentHeight = (placeable.height * visibleFraction).roundToInt()
                layout(placeable.width, currentHeight) {
                    val offsetY = -((placeable.height - currentHeight) * verticalTravelFraction).roundToInt()
                    placeable.placeRelative(0, offsetY)
                }
            }
            .graphicsLayer {
                alpha = contentAlpha
                scaleX = contentScale
                scaleY = contentScale
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
    ) {
        content()
    }
}

@Composable
private fun rememberScrollForwardingModifier(
    scrollKey: Any,
    dispatchScrollDelta: (Float) -> Float
): Modifier {
    val dispatcher = remember(scrollKey) { NestedScrollDispatcher() }
    val scrollableState = rememberScrollableState { delta ->
        val preConsumed = dispatcher.dispatchPreScroll(
            available = Offset(0f, delta),
            source = NestedScrollSource.UserInput
        )
        val remainingAfterPre = delta - preConsumed.y
        val consumedByScroll = dispatchScrollDelta(remainingAfterPre)
        val remainingAfterScroll = remainingAfterPre - consumedByScroll
        val postConsumed = dispatcher.dispatchPostScroll(
            consumed = Offset(0f, preConsumed.y + consumedByScroll),
            available = Offset(0f, remainingAfterScroll),
            source = NestedScrollSource.UserInput
        )
        preConsumed.y + consumedByScroll + postConsumed.y
    }
    val relayConnection = remember(scrollKey) { object : NestedScrollConnection {} }
    return Modifier
        .nestedScroll(relayConnection, dispatcher)
        .scrollable(
            state = scrollableState,
            orientation = Orientation.Vertical
        )
}

/**
 * Tata letak split tablet reusable (rail kiri + panel hijau 400dp diam + panel isi kanan scroll mandiri).
 */
@Composable
internal fun GreenTabletSplitScaffold(
    navRail: @Composable () -> Unit,
    title: String,
    avatar: @Composable () -> Unit,
    summaryContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    titleFontSize: TextUnit = 18.sp,
    trailingAction: (@Composable () -> Unit)? = null,
    customTopBar: (@Composable () -> Unit)? = null,
    heroTopContent: (@Composable () -> Unit)? = null,
    summaryAtBottom: Boolean = false,
    statsContent: (@Composable () -> Unit)? = null,
    bottomHeroContent: (@Composable () -> Unit)? = null,
    sheetBackgroundColor: Color = OwnerTabletSheetBg,
    sheetTopPadding: Dp? = null,
    sheetFillViewportContent: (@Composable ColumnScope.(minContentHeight: Dp) -> Unit)? = null,
    customSheetContent: (@Composable BoxScope.(contentPadding: PaddingValues) -> Unit)? = null,
    sheetContent: @Composable ColumnScope.() -> Unit = {}
) {
    OwnerDarkStatusBarIcons()

    val cashierChrome = LocalCashierScreenChrome.current
    if (cashierChrome == null) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(Color.White)
        ) {
            navRail()
            GreenTabletSplitBody(
                heroPanelWidth = 400.dp,
                includeNavBarBottomPadding = true,
                title = title,
                avatar = avatar,
                summaryContent = summaryContent,
                titleFontSize = titleFontSize,
                trailingAction = trailingAction,
                customTopBar = customTopBar,
                heroTopContent = heroTopContent,
                summaryAtBottom = summaryAtBottom,
                statsContent = statsContent,
                bottomHeroContent = bottomHeroContent,
                sheetBackgroundColor = sheetBackgroundColor,
                sheetTopPadding = sheetTopPadding,
                sheetFillViewportContent = sheetFillViewportContent,
                customSheetContent = customSheetContent,
                sheetContent = sheetContent,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        val showSidebar = maxWidth >= CashierExpandedBreakpoint
        val showBottomBar = !showSidebar && cashierChrome.showPhoneBottomBar
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (showSidebar) {
                    cashierChrome.tabletSidebar()
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    val heroPanelWidth = if (maxWidth < 760.dp) {
                        (maxWidth * 0.43f).coerceIn(250.dp, 360.dp)
                    } else {
                        400.dp
                    }
                    GreenTabletSplitBody(
                        heroPanelWidth = heroPanelWidth,
                        includeNavBarBottomPadding = !showBottomBar,
                        title = title,
                        avatar = avatar,
                        summaryContent = summaryContent,
                        titleFontSize = titleFontSize,
                        trailingAction = trailingAction,
                        customTopBar = customTopBar,
                        heroTopContent = heroTopContent,
                        summaryAtBottom = summaryAtBottom,
                        statsContent = statsContent,
                        bottomHeroContent = bottomHeroContent,
                        sheetBackgroundColor = sheetBackgroundColor,
                        sheetTopPadding = sheetTopPadding,
                        sheetFillViewportContent = sheetFillViewportContent,
                        customSheetContent = customSheetContent,
                        sheetContent = sheetContent,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (showBottomBar) {
                cashierChrome.phoneBottomBar()
            }
        }
    }
}

@Composable
private fun GreenTabletSplitBody(
    heroPanelWidth: Dp,
    includeNavBarBottomPadding: Boolean,
    title: String,
    avatar: @Composable () -> Unit,
    summaryContent: @Composable () -> Unit,
    titleFontSize: TextUnit,
    trailingAction: (@Composable () -> Unit)?,
    customTopBar: (@Composable () -> Unit)?,
    heroTopContent: (@Composable () -> Unit)?,
    summaryAtBottom: Boolean,
    statsContent: (@Composable () -> Unit)?,
    bottomHeroContent: (@Composable () -> Unit)?,
    sheetBackgroundColor: Color,
    sheetTopPadding: Dp?,
    sheetFillViewportContent: (@Composable ColumnScope.(minContentHeight: Dp) -> Unit)?,
    customSheetContent: (@Composable BoxScope.(contentPadding: PaddingValues) -> Unit)?,
    sheetContent: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val statusBarTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val topPaddingDp = (statusBarTopDp + 16.dp).coerceAtLeast(40.dp)
    val navBarBottomDp = if (includeNavBarBottomPadding) {
        with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    } else {
        0.dp
    }
    val resolvedSheetTopPadding = sheetTopPadding?.let {
        (statusBarTopDp + 8.dp).coerceAtLeast(it)
    } ?: topPaddingDp
    val resolvedSheetBottomPadding = 32.dp + navBarBottomDp

    Row(
        modifier = modifier.background(OwnerHeroGreen)
    ) {
        // Panel hijau hero
        BoxWithConstraints(
            modifier = Modifier
                .width(heroPanelWidth)
                .fillMaxHeight()
                .background(OwnerHeroGreen)
                .clipToBounds()
        ) {
                val panelMinHeight = maxHeight
                RingsPattern(
                    radii = listOf(50.dp, 95.dp, 140.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .wrapContentSize(align = Alignment.TopEnd, unbounded = true)
                        .offset(x = 122.dp, y = (-90).dp)
                        .size(300.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = panelMinHeight)
                            .padding(
                                start = 24.dp,
                                top = topPaddingDp,
                                end = 24.dp,
                                bottom = 32.dp + navBarBottomDp
                            ),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (customTopBar != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 44.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    customTopBar()
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = title,
                                        style = ownerTextStyle(
                                            fontSize = titleFontSize,
                                            lineHeight = (titleFontSize.value + 4f).sp,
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
                                            .testTag("green-header-title")
                                    )

                                    if (trailingAction != null) {
                                        trailingAction()
                                    }

                                    avatar()
                                }
                            }

                            if (heroTopContent != null) {
                                Spacer(modifier = Modifier.height(20.dp))
                                heroTopContent()
                            }

                            if (!summaryAtBottom) {
                                Spacer(modifier = Modifier.height(28.dp))

                                summaryContent()

                                if (statsContent != null) {
                                    Spacer(modifier = Modifier.height(20.dp))
                                    statsContent()
                                }
                            }
                        }

                        if (summaryAtBottom || bottomHeroContent != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 32.dp)
                            ) {
                                if (summaryAtBottom) {
                                    summaryContent()

                                    if (statsContent != null) {
                                        Spacer(modifier = Modifier.height(20.dp))
                                        statsContent()
                                    }
                                }

                                if (bottomHeroContent != null) {
                                    bottomHeroContent()
                                }
                            }
                        }
                    }
                }
            }

            // Panel isi kanan: sudut kiri radius 32dp di atas latar hijau, scroll mandiri
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp))
                    .background(sheetBackgroundColor)
            ) {
                val sheetContentPadding = PaddingValues(
                    start = 40.dp,
                    top = resolvedSheetTopPadding,
                    end = 32.dp,
                    bottom = resolvedSheetBottomPadding
                )
                if (customSheetContent != null) {
                    customSheetContent(sheetContentPadding)
                } else {
                    val minContentHeight = (maxHeight - resolvedSheetTopPadding - resolvedSheetBottomPadding)
                        .coerceAtLeast(0.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(sheetContentPadding)
                    ) {
                        if (sheetFillViewportContent != null) {
                            sheetFillViewportContent(minContentHeight)
                        } else {
                            sheetContent()
                        }
                    }
                }
            }
        }
}
