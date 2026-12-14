package id.dagara.app.ui.components.notifications

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val MAX_VISIBLE_TOASTS = 3
internal const val CONNECTION_STATUS_TOAST_KEY = "connection_status"

internal fun isPassiveConnectionOrLocalFallbackNotice(text: String?): Boolean {
    val lower = text.orEmpty().lowercase()
    if (lower.isBlank()) return false
    val isExplicitUserActionConfirmation = listOf(
        "berhasil dibuka",
        "berhasil ditutup",
        "berhasil dicatat",
    ).any { it in lower }
    if (isExplicitUserActionConfirmation) return false

    return listOf(
        "sesi kas aktif dari data lokal",
        "mode kas lokal aktif",
        "server kas tidak tersambung",
        "transaksi akan disimpan lokal",
    ).any { it in lower }
}

/**
 * Single root-level toast queue with key deduplication, 3-item cap, and server-down suppression.
 */
@Stable
class AppNotifier {
    private val _toasts = MutableStateFlow<List<ToastItem>>(emptyList())
    val toasts: StateFlow<List<ToastItem>> = _toasts.asStateFlow()

    @Volatile
    var isServerUnavailable: Boolean = false

    @Volatile
    var isConnectionOfflineOrUnreachable: Boolean = false

    fun success(
        title: String,
        description: String? = null,
        key: String? = null,
        durationMillis: Long = 3500L,
        onDismiss: () -> Unit = {},
    ): String {
        val cleanTitle = sanitizeNotificationCopy(title)
        val effectiveKey = key ?: "success:$cleanTitle"
        return show(
            ToastItem(
                id = UUID.randomUUID().toString(),
                key = effectiveKey,
                tone = NotificationTone.SUCCESS,
                title = cleanTitle,
                description = description?.let(::sanitizeNotificationCopy)?.takeIf { it.isNotBlank() },
                durationMillis = durationMillis,
                showCloseButton = false,
                persistent = false,
                onDismiss = onDismiss,
            )
        )
    }

    fun warning(
        title: String,
        description: String? = null,
        key: String? = null,
        actionLabel: String? = null,
        onAction: (suspend () -> Boolean)? = null,
        durationMillis: Long = 4000L,
        onDismiss: () -> Unit = {},
    ): String? {
        val cleanTitle = sanitizeNotificationCopy(title)
        val isPassiveFallback = key != CONNECTION_STATUS_TOAST_KEY &&
            isPassiveConnectionOrLocalFallbackNotice(cleanTitle)
        if (isPassiveFallback &&
            (isConnectionOfflineOrUnreachable || _toasts.value.any { it.key == CONNECTION_STATUS_TOAST_KEY })
        ) {
            return null
        }
        val effectiveKey = if (isPassiveFallback) {
            CONNECTION_STATUS_TOAST_KEY
        } else {
            key ?: "warning:$cleanTitle"
        }
        val hasAction = !actionLabel.isNullOrBlank() && onAction != null
        return show(
            ToastItem(
                id = UUID.randomUUID().toString(),
                key = effectiveKey,
                tone = NotificationTone.WARNING,
                title = cleanTitle,
                description = description?.let(::sanitizeNotificationCopy)?.takeIf { it.isNotBlank() },
                actionLabel = actionLabel,
                onAction = onAction,
                durationMillis = durationMillis,
                showCloseButton = false,
                persistent = hasAction,
                onDismiss = onDismiss,
            )
        )
    }

    fun info(
        title: String,
        description: String? = null,
        key: String? = null,
        durationMillis: Long = 3500L,
        onDismiss: () -> Unit = {},
    ): String {
        val cleanTitle = sanitizeNotificationCopy(title)
        val effectiveKey = key ?: "info:$cleanTitle"
        return show(
            ToastItem(
                id = UUID.randomUUID().toString(),
                key = effectiveKey,
                tone = NotificationTone.INFO,
                title = cleanTitle,
                description = description?.let(::sanitizeNotificationCopy)?.takeIf { it.isNotBlank() },
                durationMillis = durationMillis,
                showCloseButton = false,
                persistent = false,
                onDismiss = onDismiss,
            )
        )
    }

    fun error(
        title: String,
        description: String? = null,
        key: String? = null,
        actionLabel: String? = null,
        onAction: (suspend () -> Boolean)? = null,
        bypassServerDownSuppression: Boolean = false,
        onDismiss: () -> Unit = {},
    ): String? {
        val cleanTitle = sanitizeNotificationCopy(title)
        val isPassiveFallback = key != CONNECTION_STATUS_TOAST_KEY &&
            isPassiveConnectionOrLocalFallbackNotice(cleanTitle)
        if (isPassiveFallback) {
            if (isConnectionOfflineOrUnreachable || _toasts.value.any { it.key == CONNECTION_STATUS_TOAST_KEY }) {
                return null
            }
            return warning(
                title = cleanTitle,
                description = description,
                key = CONNECTION_STATUS_TOAST_KEY,
                onDismiss = onDismiss,
            )
        }
        if (!bypassServerDownSuppression &&
            isServerUnavailable &&
            (
                UserFacingErrorMapper.isNetworkOrServerMessage(title) ||
                    UserFacingErrorMapper.isNetworkOrServerMessage(description)
                )
        ) {
            // Avoid flooding error toasts when StatusBanner already communicates offline/server down.
            return null
        }
        val effectiveKey = key ?: "error:$cleanTitle"
        return show(
            ToastItem(
                id = UUID.randomUUID().toString(),
                key = effectiveKey,
                tone = NotificationTone.ERROR,
                title = cleanTitle,
                description = description?.let(::sanitizeNotificationCopy)?.takeIf { it.isNotBlank() },
                actionLabel = actionLabel,
                onAction = onAction,
                durationMillis = 0L,
                showCloseButton = true,
                persistent = true,
                onDismiss = onDismiss,
            )
        )
    }

    fun show(item: ToastItem): String {
        var resolvedId = item.id
        _toasts.update { current ->
            val existingIndex = current.indexOfFirst { it.key == item.key }
            if (existingIndex >= 0) {
                val existing = current[existingIndex]
                resolvedId = existing.id
                current.toMutableList().apply {
                    this[existingIndex] = item.copy(
                        id = existing.id,
                        revision = existing.revision + 1,
                    )
                }
            } else {
                val next = current.toMutableList()
                while (next.size >= MAX_VISIBLE_TOASTS) {
                    val evictIndex = next.indexOfFirst { !it.persistent }
                    if (evictIndex >= 0) {
                        next.removeAt(evictIndex)
                    } else {
                        next.removeAt(0)
                    }
                }
                next.add(item)
                next
            }
        }
        return resolvedId
    }

    fun dismiss(id: String) {
        var dismissedItem: ToastItem? = null
        _toasts.update { current ->
            val index = current.indexOfFirst { it.id == id }
            if (index < 0) return@update current
            dismissedItem = current[index]
            current.toMutableList().apply { removeAt(index) }
        }
        dismissedItem?.onDismiss?.invoke()
    }

    fun dismissByKey(key: String, invokeCallback: Boolean = false) {
        var dismissedItem: ToastItem? = null
        _toasts.update { current ->
            val index = current.indexOfFirst { it.key == key }
            if (index < 0) return@update current
            dismissedItem = current[index]
            current.toMutableList().apply { removeAt(index) }
        }
        if (invokeCallback) {
            dismissedItem?.onDismiss?.invoke()
        }
    }

    fun clear() {
        _toasts.value = emptyList()
    }
}

val LocalAppNotifier = staticCompositionLocalOf<AppNotifier?> { null }

val LocalOfflineStatus = staticCompositionLocalOf { OfflineStatus() }

val LocalStatusDetailNavigator = staticCompositionLocalOf<(() -> Unit)?> { null }

sealed interface ConnectionToastEvent {
    data class Warning(val title: String, val key: String) : ConnectionToastEvent
    data class Error(val title: String, val key: String, val actionLabel: String) : ConnectionToastEvent
    data class Success(val title: String, val key: String) : ConnectionToastEvent
}

/**
 * Emits a single transient toast on meaningful connection or sync-failure transitions
 * without keeping a persistent banner in the app header.
 */
class ConnectionTransitionTracker {
    private var lastDisconnectKind: String? = null
    private var wasDisconnected: Boolean = false
    private var peakPendingWhileDisconnected: Int = 0
    private var lastReportedFailedCount: Int = 0

    fun onStatus(
        status: OfflineStatus,
        isAuthRoute: Boolean = false,
    ): List<ConnectionToastEvent> {
        val events = mutableListOf<ConnectionToastEvent>()
        val pendingCount = status.totalSyncBadgeCount.coerceAtLeast(status.pendingSyncCount)

        when {
            !status.isInternetOnline -> {
                wasDisconnected = true
                if (pendingCount > peakPendingWhileDisconnected) {
                    peakPendingWhileDisconnected = pendingCount
                }
                if (lastDisconnectKind != "offline") {
                    lastDisconnectKind = "offline"
                    events += ConnectionToastEvent.Warning(
                        title = "Tidak ada koneksi internet. Data tersimpan di perangkat.",
                        key = "connection_status",
                    )
                }
            }
            status.backendStatus == BackendStatus.UNREACHABLE -> {
                wasDisconnected = true
                if (pendingCount > peakPendingWhileDisconnected) {
                    peakPendingWhileDisconnected = pendingCount
                }
                if (lastDisconnectKind != "server") {
                    lastDisconnectKind = "server"
                    events += ConnectionToastEvent.Warning(
                        title = "Server terputus. Data tersimpan di perangkat.",
                        key = "connection_status",
                    )
                }
            }
            status.backendStatus == BackendStatus.CONNECTED -> {
                lastDisconnectKind = null
                if (wasDisconnected && status.failedSyncCount == 0 && pendingCount == 0) {
                    val synced = peakPendingWhileDisconnected
                    wasDisconnected = false
                    peakPendingWhileDisconnected = 0
                    events += ConnectionToastEvent.Success(
                        title = if (synced > 0) {
                            "Tersambung kembali. $synced transaksi disinkronkan."
                        } else {
                            "Tersambung kembali"
                        },
                        key = "connection_status",
                    )
                }
            }
            else -> {
                if (wasDisconnected && pendingCount > peakPendingWhileDisconnected) {
                    peakPendingWhileDisconnected = pendingCount
                }
            }
        }

        if (!isAuthRoute) {
            if (status.failedSyncCount > lastReportedFailedCount) {
                lastReportedFailedCount = status.failedSyncCount
                events += ConnectionToastEvent.Error(
                    title = "${status.failedSyncCount} transaksi gagal sinkron.",
                    key = "sync_failed",
                    actionLabel = "Periksa",
                )
            } else if (status.failedSyncCount == 0) {
                lastReportedFailedCount = 0
            }
        }

        return events
    }
}

/**
 * Emits a single reconnect toast only when offline/disconnected queue recovers and N > 0 items synced.
 */
class ReconnectSyncTracker {
    private var wasDisconnected: Boolean = false
    private var peakPendingWhileDisconnected: Int = 0

    fun onStatus(status: OfflineStatus): String? {
        val isDisconnected = !status.isInternetOnline || status.backendStatus == BackendStatus.UNREACHABLE
        val pendingCount = status.totalSyncBadgeCount.coerceAtLeast(status.pendingSyncCount)

        if (isDisconnected) {
            wasDisconnected = true
            if (pendingCount > peakPendingWhileDisconnected) {
                peakPendingWhileDisconnected = pendingCount
            }
            return null
        }

        val isConnected = status.isInternetOnline && status.backendStatus == BackendStatus.CONNECTED
        if (!isConnected) {
            if (wasDisconnected && pendingCount > peakPendingWhileDisconnected) {
                peakPendingWhileDisconnected = pendingCount
            }
            return null
        }

        if (wasDisconnected && status.failedSyncCount == 0 && pendingCount == 0) {
            val syncedCount = peakPendingWhileDisconnected
            wasDisconnected = false
            peakPendingWhileDisconnected = 0
            return if (syncedCount > 0) {
                "Tersambung kembali. $syncedCount transaksi disinkronkan."
            } else {
                null
            }
        }

        return null
    }
}
