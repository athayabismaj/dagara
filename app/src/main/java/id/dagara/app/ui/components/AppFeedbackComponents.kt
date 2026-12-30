package id.dagara.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import id.dagara.app.ui.components.window.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.components.notifications.InlineAlert
import id.dagara.app.ui.components.notifications.LocalAppNotifier
import id.dagara.app.ui.components.notifications.NotificationTone
import id.dagara.app.ui.components.notifications.ToastCard
import id.dagara.app.ui.components.notifications.ToastItem
import id.dagara.app.ui.components.notifications.sanitizeNotificationCopy

data class AppConfirmationSpec(
    val title: String,
    val target: String,
    val consequence: String,
    val confirmLabel: String,
) {
    init {
        require(title.isNotBlank() && target.isNotBlank() && consequence.isNotBlank() && confirmLabel.isNotBlank())
    }
}

enum class StatusTone { SUCCESS, WARNING, DANGER, INFO, NEUTRAL }

data class StatusPresentation(val label: String, val tone: StatusTone)

fun statusPresentation(status: String): StatusPresentation {
    val normalized = status.trim().uppercase().ifBlank { "-" }
    val tone = when (normalized) {
        "LUNAS", "PAID", "APPROVED", "ACTIVE", "AKTIF" -> StatusTone.SUCCESS
        "DP", "PARTIAL", "HUTANG", "UNPAID", "PENDING" -> StatusTone.WARNING
        "VOIDED", "REFUNDED", "REVERSED", "FAILED", "BATAL" -> StatusTone.DANGER
        "USED", "PROCESSING", "RUNNING" -> StatusTone.INFO
        else -> StatusTone.NEUTRAL
    }
    return StatusPresentation(normalized, tone)
}

@Composable
fun AppSnackbar(message: String?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val hostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) {
            hostState.currentSnackbarData?.dismiss()
            hostState.showSnackbar(message)
            onDismiss()
        }
    }
    SnackbarHost(hostState = hostState, modifier = modifier)
}

@Composable
fun AppConfirmDialog(
    spec: AppConfirmationSpec,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    isLoading: Boolean = false,
    destructive: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        title = { Text(spec.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(spec.target, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(spec.consequence, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isLoading,
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isLoading) "Memproses" else spec.confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isLoading) { Text("Batal") } },
    )
}

@Composable
fun AppErrorState(
    message: String,
    modifier: Modifier = Modifier,
    isRetrying: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    if (onRetry != null) {
        InlineAlert(
            title = "Gagal memuat data",
            description = message,
            tone = NotificationTone.ERROR,
            actionLabel = "Coba lagi",
            isRetrying = isRetrying,
            onRetry = onRetry,
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
        )
    } else {
        Column(
            modifier = modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.Warning, contentDescription = "Terjadi masalah", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(32.dp))
            Text(sanitizeNotificationCopy(message), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AppEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) Button(onClick = onAction) { Text(actionLabel) }
    }
}

@Composable
fun AppStatusChip(status: String, modifier: Modifier = Modifier) {
    val presentation = statusPresentation(status)
    val color = when (presentation.tone) {
        StatusTone.SUCCESS -> Color(0xFF047857)
        StatusTone.WARNING -> Color(0xFFB26A00)
        StatusTone.DANGER -> MaterialTheme.colorScheme.error
        StatusTone.INFO -> Color(0xFF0369A1)
        StatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(modifier = modifier, shape = RoundedCornerShape(999.dp), color = color.copy(alpha = 0.12f), contentColor = color) {
        Text(
            presentation.label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

enum class TopFeedbackTone {
    SUCCESS,
    ERROR,
    WARNING,
    INFO,
}

private fun resolveTopFeedbackTone(
    text: String?,
    isError: Boolean,
    explicitTone: TopFeedbackTone?,
): TopFeedbackTone {
    if (explicitTone != null) return explicitTone
    val lower = text.orEmpty().lowercase()
    val isPassiveLocalFallback = listOf(
        "shift aktif. server tidak tersambung",
        "mode kas lokal aktif",
    ).any { it in lower }
    if (isPassiveLocalFallback) return TopFeedbackTone.WARNING
    if (isError) return TopFeedbackTone.ERROR
    val isOfflineOrWarningNotice = listOf(
        "offline",
        "tidak ada koneksi",
        "data tersimpan di perangkat",
        "kas lokal",
        "data lokal",
        "disimpan lokal",
        "server terputus",
        "server tidak tersambung",
        "belum tersinkron",
    ).any { it in lower }
    return if (isOfflineOrWarningNotice) TopFeedbackTone.WARNING else TopFeedbackTone.SUCCESS
}

private fun TopFeedbackTone.toNotificationTone(): NotificationTone = when (this) {
    TopFeedbackTone.SUCCESS -> NotificationTone.SUCCESS
    TopFeedbackTone.ERROR -> NotificationTone.ERROR
    TopFeedbackTone.WARNING -> NotificationTone.WARNING
    TopFeedbackTone.INFO -> NotificationTone.INFO
}

/**
 * Legacy compatibility wrapper delegating to root [LocalAppNotifier] / [ToastCard].
 */
@Composable
fun TopFloatingCapsule(
    message: String?,
    error: String? = null,
    isError: Boolean = error != null,
    onDismiss: () -> Unit = {},
    durationMillis: Long = 3500L,
    modifier: Modifier = Modifier,
    tone: TopFeedbackTone? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isRetrying: Boolean = false,
    preferLocalRender: Boolean = false,
) {
    val activeText = error?.takeIf { it.isNotBlank() } ?: message?.takeIf { it.isNotBlank() }
    val effectiveIsError = isError || !error.isNullOrBlank()
    val effectiveTone = remember(activeText, effectiveIsError, tone) {
        resolveTopFeedbackTone(
            text = activeText,
            isError = effectiveIsError,
            explicitTone = tone,
        )
    }

    val rootNotifier = LocalAppNotifier.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnAction by rememberUpdatedState(onAction)

    if (rootNotifier != null && !preferLocalRender) {
        var activePersistentKey by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(activeText, effectiveTone, actionLabel, durationMillis) {
            activePersistentKey?.let { prevKey ->
                rootNotifier.dismissByKey(prevKey, invokeCallback = false)
                activePersistentKey = null
            }

            val text = activeText ?: return@LaunchedEffect
            val cleanText = sanitizeNotificationCopy(text)
            val key = "capsule:${effectiveTone.name}:$cleanText"
            val hasAction = !actionLabel.isNullOrBlank() && currentOnAction != null
            val retryLambda: (suspend () -> Boolean)? = if (hasAction) {
                {
                    currentOnAction?.invoke()
                    currentOnDismiss()
                    true
                }
            } else {
                null
            }

            when (effectiveTone) {
                TopFeedbackTone.SUCCESS -> rootNotifier.success(
                    title = cleanText,
                    key = key,
                    durationMillis = durationMillis,
                    onDismiss = { currentOnDismiss() },
                )
                TopFeedbackTone.INFO -> rootNotifier.info(
                    title = cleanText,
                    key = key,
                    durationMillis = durationMillis,
                    onDismiss = { currentOnDismiss() },
                )
                TopFeedbackTone.WARNING -> {
                    val timeout = durationMillis.coerceAtLeast(4000L)
                    val postedId = rootNotifier.warning(
                        title = cleanText,
                        key = key,
                        actionLabel = actionLabel,
                        onAction = retryLambda,
                        durationMillis = timeout,
                        onDismiss = { currentOnDismiss() },
                    )
                    if (postedId == null) {
                        currentOnDismiss()
                    } else if (hasAction) {
                        activePersistentKey = key
                    }
                }
                TopFeedbackTone.ERROR -> {
                    val postedId = rootNotifier.error(
                        title = cleanText,
                        key = key,
                        actionLabel = actionLabel,
                        onAction = retryLambda,
                        onDismiss = { currentOnDismiss() },
                    )
                    if (postedId == null) {
                        currentOnDismiss()
                    } else {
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

    // Isolated previews, modal windows, or component unit tests without root ToastHost.
    var isVisible by remember(activeText, effectiveTone) { mutableStateOf(activeText != null) }

    AnimatedVisibility(
        visible = isVisible && activeText != null,
        enter = fadeIn(animationSpec = tween(180)) +
            slideInVertically(animationSpec = tween(200)) { -it / 2 },
        exit = fadeOut(animationSpec = tween(150)) +
            slideOutVertically(animationSpec = tween(160)) { -it / 2 },
        modifier = modifier,
    ) {
        val cleanText = sanitizeNotificationCopy(activeText.orEmpty())
        val hasAction = !actionLabel.isNullOrBlank() && onAction != null
        val toastItem = remember(cleanText, effectiveTone, actionLabel, durationMillis, isRetrying) {
            ToastItem(
                id = cleanText,
                key = cleanText,
                tone = effectiveTone.toNotificationTone(),
                title = cleanText,
                actionLabel = actionLabel,
                onAction = if (hasAction) {
                    {
                        isVisible = false
                        onDismiss()
                        onAction.invoke()
                        true
                    }
                } else {
                    null
                },
                onDismiss = onDismiss,
                durationMillis = if (effectiveTone == TopFeedbackTone.WARNING) {
                    durationMillis.coerceAtLeast(4000L)
                } else {
                    durationMillis
                },
                showCloseButton = effectiveTone == TopFeedbackTone.ERROR,
                persistent = effectiveTone == TopFeedbackTone.ERROR || (effectiveTone == TopFeedbackTone.WARNING && hasAction),
            )
        }

        ToastCard(
            item = toastItem,
            onDismiss = {
                isVisible = false
                onDismiss()
            },
            cardTestTag = "top-floating-capsule",
            actionTestTag = "top-floating-capsule-action",
            closeTestTag = "top-floating-capsule-dismiss",
        )
    }
}
