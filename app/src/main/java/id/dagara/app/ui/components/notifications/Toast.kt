package id.dagara.app.ui.components.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.NotificationTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ToastCard(
    item: ToastItem,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    cardTestTag: String = "toast-card",
    actionTestTag: String = "toast-action",
    closeTestTag: String = "toast-dismiss",
    enablePointerGestures: Boolean = true,
) {
    val colors = NotificationTheme.colors
    val scope = rememberCoroutineScope()
    var isRetrying by remember(item.id, item.revision) { mutableStateOf(false) }
    var isPressed by remember(item.id) { mutableStateOf(false) }
    var dragOffsetX by remember(item.id, item.revision) { mutableFloatStateOf(0f) }

    val hasAction = !item.actionLabel.isNullOrBlank() && item.onAction != null
    val shouldAutoDismiss = !item.persistent &&
        item.tone != NotificationTone.ERROR &&
        !hasAction &&
        item.durationMillis > 0L

    LaunchedEffect(item.id, item.revision, shouldAutoDismiss, item.durationMillis) {
        if (!shouldAutoDismiss) return@LaunchedEffect
        var elapsed = 0L
        while (elapsed < item.durationMillis) {
            delay(100L)
            if (!isPressed && !isRetrying) {
                elapsed += 100L
            }
        }
        onDismiss()
    }

    val shape = RoundedCornerShape(8.dp)
    val endPadding = if (hasAction || item.showCloseButton) 6.dp else 14.dp
    val gestureModifier = if (enablePointerGestures) {
        Modifier
            .offset { IntOffset(dragOffsetX.roundToInt(), 0) }
            .pointerInput(item.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        isPressed = event.changes.any { it.pressed }
                    }
                }
            }
            .pointerInput(item.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(dragOffsetX) > 96f) {
                            onDismiss()
                        } else {
                            dragOffsetX = 0f
                        }
                    },
                    onDragCancel = { dragOffsetX = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        dragOffsetX += dragAmount
                    },
                )
            }
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .then(gestureModifier)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = colors.shadow,
                spotColor = colors.shadow,
            )
            .clip(shape)
            .background(colors.surface)
            .border(width = 1.dp, color = colors.border, shape = shape)
            .padding(start = 14.dp, end = endPadding, top = 10.dp, bottom = 10.dp)
            .semantics {
                liveRegion = if (item.tone == NotificationTone.ERROR) {
                    LiveRegionMode.Assertive
                } else {
                    LiveRegionMode.Polite
                }
            }
            .testTag(cardTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (item.tone) {
            NotificationTone.SUCCESS -> NotificationCheckCircleIcon(
                tint = colors.success,
                contentDescription = "Berhasil",
                modifier = Modifier.size(18.dp),
            )
            NotificationTone.WARNING -> NotificationCloudOffIcon(
                tint = colors.warning,
                contentDescription = "Peringatan",
                modifier = Modifier.size(18.dp),
            )
            NotificationTone.ERROR -> NotificationAlertCircleIcon(
                tint = colors.error,
                contentDescription = "Gagal",
                modifier = Modifier.size(18.dp),
            )
            NotificationTone.INFO -> NotificationInfoIcon(
                tint = colors.textSecondary,
                contentDescription = "Informasi",
                modifier = Modifier.size(18.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = sanitizeNotificationCopy(item.title),
                fontFamily = KawanSans,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val cleanDesc = item.description?.let(::sanitizeNotificationCopy)?.takeIf { it.isNotBlank() }
            if (cleanDesc != null) {
                Text(
                    text = cleanDesc,
                    fontFamily = KawanSans,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (hasAction) {
            RetryActionButton(
                label = item.actionLabel.orEmpty(),
                isLoading = isRetrying,
                onClick = {
                    val action = item.onAction ?: return@RetryActionButton
                    isRetrying = true
                    scope.launch {
                        val succeeded = try {
                            action()
                        } finally {
                            isRetrying = false
                        }
                        if (succeeded) {
                            onDismiss()
                        }
                    }
                },
                testTag = actionTestTag,
            )
        }

        if (item.showCloseButton) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .testTag(closeTestTag),
                contentAlignment = Alignment.Center,
            ) {
                NotificationCloseIcon(
                    tint = colors.iconMuted,
                    contentDescription = "Tutup",
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
fun ToastHost(
    notifier: AppNotifier,
    modifier: Modifier = Modifier,
    activeBannerCount: Int = 0,
) {
    val toasts by notifier.toasts.collectAsState()
    if (toasts.isEmpty()) return

    val context = LocalContext.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val isTablet = LocalConfiguration.current.screenWidthDp >= 840
    val topOffset = (activeBannerCount * 40 + 8).dp

    val containerModifier = if (isTablet) {
        modifier
            .widthIn(max = 380.dp)
            .statusBarsPadding()
            .padding(top = topOffset, end = 16.dp)
    } else {
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = topOffset, start = 16.dp, end = 16.dp)
    }

    Column(
        modifier = containerModifier.testTag("toast-host"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        toasts.take(3).forEach { toast ->
            key(toast.id) {
                AnimatedVisibility(
                    visible = true,
                    enter = if (reduceMotion) {
                        fadeIn(animationSpec = tween(80))
                    } else {
                        fadeIn(animationSpec = tween(180)) +
                            slideInVertically(animationSpec = tween(200)) { -it / 2 }
                    },
                    exit = if (reduceMotion) {
                        fadeOut(animationSpec = tween(80))
                    } else {
                        fadeOut(animationSpec = tween(150)) +
                            slideOutVertically(animationSpec = tween(160)) { -it / 2 }
                    },
                ) {
                    ToastCard(
                        item = toast,
                        onDismiss = { notifier.dismiss(toast.id) },
                    )
                }
            }
        }
    }
}
