package id.dagara.app.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import id.dagara.app.ui.components.notifications.InlineAlert
import id.dagara.app.ui.components.notifications.LocalAppNotifier
import id.dagara.app.ui.components.notifications.NotificationTone
import id.dagara.app.ui.components.notifications.ToastCard
import id.dagara.app.ui.components.notifications.ToastItem
import id.dagara.app.ui.components.notifications.sanitizeNotificationCopy

enum class AlertType {
    Error,
    Success,
    Warning,
}

private fun AlertType.toNotificationTone(): NotificationTone = when (this) {
    AlertType.Error -> NotificationTone.ERROR
    AlertType.Success -> NotificationTone.SUCCESS
    AlertType.Warning -> NotificationTone.WARNING
}

@Composable
fun AppAlert(
    type: AlertType,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    onDismiss: () -> Unit = {},
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    isRetrying: Boolean = false,
    preferLocalRender: Boolean = false,
) {
    val isInlineRetryAlert = type == AlertType.Error && !actionLabel.isNullOrBlank()
    if (isInlineRetryAlert) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(200)) +
                slideInVertically(animationSpec = tween(200)) { it / 2 },
            exit = fadeOut(animationSpec = tween(180)) +
                slideOutVertically(animationSpec = tween(180)) { it / 2 },
            modifier = modifier,
        ) {
            InlineAlert(
                title = title,
                description = message.takeIf { it.isNotBlank() },
                tone = NotificationTone.ERROR,
                actionLabel = actionLabel.orEmpty(),
                isRetrying = isRetrying,
                onRetry = onAction,
                elevated = true,
                cardTestTag = "app-alert-card",
                actionTestTag = "app-alert-action",
            )
        }
        return
    }

    val rootNotifier = LocalAppNotifier.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnAction by rememberUpdatedState(onAction)

    if (rootNotifier != null && !preferLocalRender) {
        var activePersistentKey by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(visible, type, title, message, actionLabel) {
            activePersistentKey?.let { prevKey ->
                rootNotifier.dismissByKey(prevKey, invokeCallback = false)
                activePersistentKey = null
            }

            if (!visible || title.isBlank()) return@LaunchedEffect
            val cleanTitle = sanitizeNotificationCopy(title)
            val cleanDesc = message.takeIf { it.isNotBlank() }?.let(::sanitizeNotificationCopy)
            val key = "alert:${type.name}:$cleanTitle"
            val hasAction = !actionLabel.isNullOrBlank()
            val retryLambda: (suspend () -> Boolean)? = if (hasAction) {
                {
                    currentOnAction()
                    true
                }
            } else {
                null
            }

            when (type) {
                AlertType.Success -> rootNotifier.success(
                    title = cleanTitle,
                    description = cleanDesc,
                    key = key,
                    durationMillis = 3500L,
                    onDismiss = { currentOnDismiss() },
                )
                AlertType.Warning -> {
                    rootNotifier.warning(
                        title = cleanTitle,
                        description = cleanDesc,
                        key = key,
                        actionLabel = actionLabel,
                        onAction = retryLambda,
                        durationMillis = 4000L,
                        onDismiss = { currentOnDismiss() },
                    )
                    if (hasAction) {
                        activePersistentKey = key
                    }
                }
                AlertType.Error -> {
                    val postedId = rootNotifier.error(
                        title = cleanTitle,
                        description = cleanDesc,
                        key = key,
                        actionLabel = actionLabel,
                        onAction = retryLambda,
                        onDismiss = { currentOnDismiss() },
                    )
                    if (postedId != null) {
                        activePersistentKey = key
                    }
                }
            }
        }

        DisposableEffect(rootNotifier) {
            onDispose {
                activePersistentKey?.let { key ->
                    rootNotifier.dismissByKey(key, invokeCallback = false)
                }
            }
        }
        return
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(200)) +
            slideInVertically(animationSpec = tween(200)) { -it / 2 },
        exit = fadeOut(animationSpec = tween(180)) +
            slideOutVertically(animationSpec = tween(180)) { -it / 2 },
        modifier = modifier,
    ) {
        val cleanTitle = sanitizeNotificationCopy(title)
        val hasAction = !actionLabel.isNullOrBlank()
        val toastItem = remember(cleanTitle, message, type, actionLabel, isRetrying) {
            ToastItem(
                id = cleanTitle,
                key = cleanTitle,
                tone = type.toNotificationTone(),
                title = cleanTitle,
                description = message.takeIf { it.isNotBlank() },
                actionLabel = actionLabel,
                onAction = if (hasAction) {
                    {
                        onAction()
                        true
                    }
                } else {
                    null
                },
                onDismiss = onDismiss,
                durationMillis = 3500L,
                showCloseButton = type == AlertType.Error,
                persistent = type == AlertType.Error || (type == AlertType.Warning && hasAction),
            )
        }

        ToastCard(
            item = toastItem,
            onDismiss = onDismiss,
            cardTestTag = "app-alert-card",
            actionTestTag = "app-alert-action",
            closeTestTag = "app-alert-dismiss",
            enablePointerGestures = type == AlertType.Error,
        )
    }
}
