package id.dagara.app.ui.components.notifications

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Immutable

enum class NotificationTone {
    SUCCESS,
    WARNING,
    ERROR,
    INFO,
}

enum class StatusBannerKind {
    SYNC_FAILED,
    OFFLINE_INTERNET,
    SERVER_DISCONNECTED,
    LOCAL_CASH_MODE,
    SYNC_PENDING,
    OTHER_USERS_PENDING,
}

@Immutable
data class StatusBannerItem(
    val id: String,
    val kind: StatusBannerKind,
    val tone: NotificationTone,
    val message: String,
    val priority: Int,
)

@Immutable
data class ToastItem(
    val id: String,
    val key: String,
    val tone: NotificationTone,
    val title: String,
    val description: String? = null,
    val actionLabel: String? = null,
    val onAction: (suspend () -> Boolean)? = null,
    val onDismiss: () -> Unit = {},
    val durationMillis: Long = 3500L,
    val showCloseButton: Boolean = false,
    val persistent: Boolean = false,
    val revision: Int = 0,
)

private val LEADING_APOLOGY_REGEX = Regex(
    pattern = "^(mohon\\s+maaf|maaf)[,:\\s-]+",
    options = setOf(RegexOption.IGNORE_CASE),
)

/**
 * Formats notification copy to calm Indonesian sentence case without exclamation marks or apologies.
 */
fun sanitizeNotificationCopy(raw: String): String {
    var cleaned = raw.trim()
        .replace(LEADING_APOLOGY_REGEX, "")
        .replace("!", "")
        .trim()
    if (cleaned.isNotEmpty() && cleaned[0].isLowerCase()) {
        cleaned = cleaned.replaceFirstChar { it.uppercaseChar() }
    }
    return cleaned
}

fun isReduceMotionEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }.getOrDefault(false)
}
