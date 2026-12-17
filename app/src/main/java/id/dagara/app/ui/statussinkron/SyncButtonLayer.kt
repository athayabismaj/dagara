package id.dagara.app.ui.statussinkron

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Tinggi strip Offline saat ini (dipakai batas atas cadangan tombol bila halaman tidak mendaftarkan header). */
val LocalStatusStripOffset = compositionLocalOf { 0.dp }

internal const val SYNC_ANNOUNCER_TAG = "sync-announcer"
private const val HEADER_FALLBACK_DP = 64f
private const val DISMISS_GUARD_MILLIS = 300L

/**
 * Lapisan selebar layar tempat tombol bundar sinkron digambar dan diseret. Dipasang di akar aplikasi
 * (cadangan) atau oleh shell agar tombol berada di bawah lapisan redup laci.
 */
@Composable
fun SyncButtonLayer(
    controller: SyncButtonController,
    modifier: Modifier = Modifier,
    colors: DagaraColorTokens = rememberDagaraColors(),
    reduceMotion: Boolean = rememberReduceMotion(),
) {
    val density = LocalDensity.current
    var layerBounds by remember { mutableStateOf<Rect?>(null) }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val stripOffset = LocalStatusStripOffset.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { layerBounds = it.boundsInWindow() },
    ) {
        val layer = layerBounds ?: return@BoxWithConstraints
        val bounds = resolveSyncButtonBounds(
            controller = controller,
            layerInWindow = layer,
            density = density.density,
            widthDp = maxWidth.value,
            heightDp = maxHeight.value,
            statusBarTop = statusBarTop,
            stripOffset = stripOffset,
            navigationBottom = navigationBottom,
        )
        SyncButtonPlacement(controller = controller, bounds = bounds, colors = colors, reduceMotion = reduceMotion)
    }
}

/** Mengubah batas yang didaftarkan halaman (piksel jendela) ke dp lapisan, dengan cadangan bila tidak ada. */
internal fun resolveSyncButtonBounds(
    controller: SyncButtonController,
    layerInWindow: Rect,
    density: Float,
    widthDp: Float,
    heightDp: Float,
    statusBarTop: Dp,
    stripOffset: Dp,
    navigationBottom: Dp,
): SyncButtonBounds {
    fun y(px: Float) = (px - layerInWindow.top) / density
    fun x(px: Float) = (px - layerInWindow.left) / density
    val layoutClass = SyncButtonLayoutClass.fromWidthDp(widthDp)
    val isPhone = layoutClass == SyncButtonLayoutClass.PHONE
    val headerBottom = controller.obstacle(SyncObstacleKind.HEADER)?.let { y(it.bottom) }
        ?: (y(0f) + statusBarTop.value + stripOffset.value + HEADER_FALLBACK_DP)
    val screenBottom = heightDp - navigationBottom.value
    val bottomBar = controller.obstacle(SyncObstacleKind.BOTTOM_BAR)
    val bottomLimit = if (isPhone && bottomBar != null) y(bottomBar.top).coerceAtMost(heightDp) else screenBottom
    val contentStart = if (isPhone) {
        0f
    } else {
        controller.obstacle(SyncObstacleKind.CONTENT_START)?.let { x(it.right) }?.coerceIn(0f, widthDp / 2f) ?: 0f
    }
    val contentEnd = controller.obstacle(SyncObstacleKind.CONTENT_END)
        ?.let { x(it.left) }
        ?.coerceIn(contentStart + SyncButtonPositioner.SIZE + 2 * SyncButtonPositioner.EDGE, widthDp)
        ?: widthDp
    val fab = if (isPhone) {
        controller.obstacle(SyncObstacleKind.FAB)?.let { Rect(x(it.left), y(it.top), x(it.right), y(it.bottom)) }
    } else {
        null
    }
    return SyncButtonBounds(
        width = widthDp,
        height = heightDp,
        contentStart = contentStart,
        contentEnd = contentEnd,
        headerBottom = headerBottom,
        bottomLimit = bottomLimit,
        fab = fab,
        layoutClass = layoutClass,
    )
}

@Composable
private fun SyncButtonPlacement(
    controller: SyncButtonController,
    bounds: SyncButtonBounds,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
) {
    val state = controller.state
    val visible = state.mode != SyncButtonMode.HIDDEN && controller.suppressCount == 0
    val screenDensity = LocalDensity.current.density
    var shownState by remember { mutableStateOf(state) }
    if (visible) shownState = state

    // Pembaca layar: dibacakan hanya saat keadaan berubah, bukan setiap persen naik.
    var previousMode by remember { mutableStateOf<SyncButtonMode?>(null) }
    var announcement by remember { mutableStateOf("") }
    LaunchedEffect(state.mode) {
        syncAnnouncement(previousMode, state)?.let { announcement = it }
        previousMode = state.mode
    }
    if (announcement.isNotEmpty()) {
        Box(
            modifier = Modifier
                .size(1.dp)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = announcement
                    testTag = SYNC_ANNOUNCER_TAG
                },
        )
    }

    val appear = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible, reduceMotion) {
        when {
            reduceMotion -> appear.snapTo(if (visible) 1f else 0f)
            visible -> appear.animateTo(1f, tween(220, easing = SyncButtonPopEasing))
            else -> appear.animateTo(0f, tween(220, easing = FastOutLinearInEasing))
        }
    }

    val shownProgress = remember { Animatable(state.progress) }
    LaunchedEffect(state.progress) {
        if (state.progress < shownProgress.value || reduceMotion) {
            shownProgress.snapTo(state.progress)
        } else {
            shownProgress.animateTo(state.progress, tween(600, easing = LinearEasing))
        }
    }

    val currentBounds by rememberUpdatedState(bounds)
    val target = controller.positionFor(bounds)
    val x = remember { Animatable(SyncButtonPositioner.x(target.side, bounds)) }
    val y = remember { Animatable(target.top) }
    var dragging by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var lastDismissAt by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(target, bounds.contentEnd, bounds.contentStart, dragging) {
        if (dragging) return@LaunchedEffect
        val targetX = SyncButtonPositioner.x(target.side, bounds)
        if (reduceMotion) {
            x.snapTo(targetX)
            y.snapTo(target.top)
        } else {
            launch { x.animateTo(targetX, tween(280, easing = SyncButtonSnapEasing)) }
            launch { y.animateTo(target.top, tween(280, easing = StatusStandardEasing)) }
        }
    }

    if (appear.value <= 0f && !visible) return

    val toggleBox = {
        if (System.currentTimeMillis() - lastDismissAt > DISMISS_GUARD_MILLIS &&
            shownState.mode != SyncButtonMode.DONE
        ) {
            controller.boxOpen = !controller.boxOpen
        }
    }
    val label = syncButtonLabel(shownState)
    val dragScale = if (dragging) 1.08f else 1f
    val appearScale = 0.4f + 0.6f * appear.value

    Box(
        modifier = Modifier
            .offset { IntOffset((x.value * density).roundToInt(), (y.value * density).roundToInt()) }
            .size(48.dp)
            .graphicsLayer {
                scaleX = appearScale * dragScale
                scaleY = appearScale * dragScale
                alpha = appear.value.coerceIn(0f, 1f)
            }
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val key = when (event.key) {
                    Key.DirectionLeft -> SyncButtonKey.LEFT
                    Key.DirectionRight -> SyncButtonKey.RIGHT
                    Key.DirectionUp -> SyncButtonKey.UP
                    Key.DirectionDown -> SyncButtonKey.DOWN
                    Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                        toggleBox()
                        return@onPreviewKeyEvent true
                    }
                    else -> return@onPreviewKeyEvent false
                }
                val current = controller.positionFor(currentBounds)
                controller.savePosition(
                    currentBounds.layoutClass,
                    SyncButtonPositioner.moveByKey(current, key, currentBounds),
                )
                true
            }
            .semantics {
                role = Role.Button
                contentDescription = label
                testTag = SYNC_BUTTON_TAG
                onClick(label = "Buka detail sinkron") {
                    toggleBox()
                    true
                }
            }
            .focusable()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    val slop = SyncButtonPositioner.DRAG_SLOP.dp.toPx()
                    var total = Offset.Zero
                    var isDragging = false
                    var dragX = x.value
                    var dragY = y.value
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                if (isDragging) {
                                    val b = currentBounds
                                    val snapped = SyncButtonPositioner.snap(dragX + SyncButtonPositioner.SIZE / 2f, dragY, b)
                                    controller.savePosition(b.layoutClass, snapped)
                                } else {
                                    toggleBox()
                                }
                                break
                            }
                            val delta = change.positionChange()
                            total += delta
                            if (!isDragging && total.getDistance() > slop) {
                                isDragging = true
                                dragging = true
                                controller.boxOpen = false
                                dragX = x.value
                                dragY = y.value
                            }
                            if (isDragging) {
                                val b = currentBounds
                                dragX = (dragX + delta.x / density).coerceIn(
                                    b.contentStart,
                                    b.contentEnd - SyncButtonPositioner.SIZE,
                                )
                                val maxTop = maxOf(
                                    SyncButtonPositioner.maxTop(SyncButtonSide.LEFT, b),
                                    SyncButtonPositioner.maxTop(SyncButtonSide.RIGHT, b),
                                )
                                dragY = (dragY + delta.y / density).coerceIn(
                                    SyncButtonPositioner.minTop(b),
                                    maxOf(SyncButtonPositioner.minTop(b), maxTop),
                                )
                                val nx = dragX
                                val ny = dragY
                                scope.launch { x.snapTo(nx) }
                                scope.launch { y.snapTo(ny) }
                                change.consume()
                            }
                        }
                    } finally {
                        pressed = false
                        dragging = false
                    }
                }
            },
    ) {
        SyncFloatingButtonVisual(
            mode = shownState.mode,
            progress = if (shownState.mode == SyncButtonMode.DONE) 1f else shownProgress.value,
            colors = colors,
            pressed = pressed && !dragging,
            dragging = dragging,
            focused = focused,
            reduceMotion = reduceMotion,
        )
    }

    if (controller.boxOpen && visible && state.mode != SyncButtonMode.DONE) {
        val boxWidth = minOf(SyncBoxWidth.value, bounds.width - 32f).dp
        val provider = remember(x.value, y.value, bounds, target.side) {
            SyncBoxPositionProvider(
                buttonLeft = x.value,
                buttonTop = y.value,
                side = target.side,
                layerHeight = bounds.height,
                density = screenDensity,
            )
        }
        Popup(
            popupPositionProvider = provider,
            onDismissRequest = {
                lastDismissAt = System.currentTimeMillis()
                controller.boxOpen = false
            },
            properties = PopupProperties(focusable = true),
        ) {
            SyncInfoBox(
                state = state,
                colors = colors,
                onRetry = controller.onRetry,
                onOpenSyncPage = controller.onOpenSyncPage?.let { open ->
                    {
                        controller.boxOpen = false
                        open()
                    }
                },
                width = boxWidth,
                modifier = Modifier.onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        controller.boxOpen = false
                        true
                    } else {
                        false
                    }
                },
            )
        }
    }
}

/**
 * Kotak di sisi dalam tombol: rata kiri dengan tombol bila tombol di kiri, rata kanan bila di kanan;
 * di atas tombol bila tombol di separuh bawah layar, di bawahnya bila di separuh atas; jarak 8, tepi 16.
 */
internal class SyncBoxPositionProvider(
    private val buttonLeft: Float,
    private val buttonTop: Float,
    private val side: SyncButtonSide,
    private val layerHeight: Float,
    private val density: Float,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = syncBoxOffset(
        anchorLeft = anchorBounds.left,
        anchorTop = anchorBounds.top,
        anchorWidth = anchorBounds.width,
        buttonLeft = buttonLeft,
        buttonTop = buttonTop,
        side = side,
        layerHeight = layerHeight,
        density = density,
        popupWidth = popupContentSize.width,
        popupHeight = popupContentSize.height,
    )
}

internal fun syncBoxOffset(
    anchorLeft: Int,
    anchorTop: Int,
    anchorWidth: Int,
    buttonLeft: Float,
    buttonTop: Float,
    side: SyncButtonSide,
    layerHeight: Float,
    density: Float,
    popupWidth: Int,
    popupHeight: Int,
): IntOffset {
    val size = SyncButtonPositioner.SIZE * density
    val gap = 8f * density
    val edge = 16f * density
    val left = anchorLeft + buttonLeft * density
    val top = anchorTop + buttonTop * density
    val rawX = if (side == SyncButtonSide.LEFT) left else left + size - popupWidth
    val minX = anchorLeft + edge
    val maxX = anchorLeft + anchorWidth - edge - popupWidth
    val boxX = rawX.coerceIn(minX, maxOf(minX, maxX))
    val buttonCenter = buttonTop + SyncButtonPositioner.SIZE / 2f
    val boxY = if (buttonCenter > layerHeight / 2f) top - gap - popupHeight else top + size + gap
    return IntOffset(boxX.roundToInt(), boxY.roundToInt())
}
