package id.dagara.app.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import id.dagara.app.ui.components.notifications.FailureBox
import id.dagara.app.ui.components.notifications.InlineAlert
import id.dagara.app.ui.components.notifications.NotificationTone
import id.dagara.app.ui.theme.rememberDagaraColors

/** Kegagalan yang menetap di halaman. Dengan [actionLabel] ada tombol aksinya; tanpa itu kotaknya hanya bisa ditutup. */
@Composable
fun AppAlert(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    onDismiss: () -> Unit = {},
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    isRetrying: Boolean = false,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(200)) +
            slideInVertically(animationSpec = tween(200)) { it / 2 },
        exit = fadeOut(animationSpec = tween(180)) +
            slideOutVertically(animationSpec = tween(180)) { it / 2 },
        modifier = modifier,
    ) {
        if (actionLabel.isNullOrBlank()) {
            FailureBox(
                message = if (message.isBlank()) title else "$title\n$message",
                colors = rememberDagaraColors(),
                testTag = "app-alert-card",
                onClose = onDismiss,
            )
        } else {
            InlineAlert(
                title = title,
                description = message.takeIf { it.isNotBlank() },
                tone = NotificationTone.ERROR,
                actionLabel = actionLabel,
                isRetrying = isRetrying,
                onRetry = onAction,
                elevated = true,
                cardTestTag = "app-alert-card",
                actionTestTag = "app-alert-action",
            )
        }
    }
}
