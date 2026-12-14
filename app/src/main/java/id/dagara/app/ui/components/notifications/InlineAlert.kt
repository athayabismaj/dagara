package id.dagara.app.ui.components.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.NotificationTheme

/**
 * In-area alert for failed data loads and failed modal/form submissions.
 * Never includes a close button; always provides a "Coba lagi" retry action.
 */
@Composable
fun InlineAlert(
    title: String,
    description: String? = null,
    tone: NotificationTone = NotificationTone.ERROR,
    actionLabel: String = "Coba lagi",
    isRetrying: Boolean = false,
    onRetry: () -> Unit,
    elevated: Boolean = false,
    modifier: Modifier = Modifier,
    cardTestTag: String = "inline-alert",
    actionTestTag: String = "inline-alert-action",
) {
    val colors = NotificationTheme.colors
    val shape = RoundedCornerShape(8.dp)
    val shadowModifier = if (elevated) {
        Modifier.shadow(
            elevation = 8.dp,
            shape = shape,
            ambientColor = colors.shadow,
            spotColor = colors.shadow,
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(shadowModifier)
            .clip(shape)
            .background(colors.surface)
            .border(width = 1.dp, color = colors.border, shape = shape)
            .padding(start = 14.dp, top = 10.dp, end = 6.dp, bottom = 10.dp)
            .semantics {
                liveRegion = if (tone == NotificationTone.ERROR) {
                    LiveRegionMode.Assertive
                } else {
                    LiveRegionMode.Polite
                }
            }
            .testTag(cardTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (tone) {
            NotificationTone.ERROR -> NotificationAlertCircleIcon(
                tint = colors.error,
                contentDescription = "Gagal",
                modifier = Modifier.size(18.dp),
            )
            NotificationTone.WARNING -> NotificationCloudOffIcon(
                tint = colors.warning,
                contentDescription = "Peringatan",
                modifier = Modifier.size(18.dp),
            )
            NotificationTone.SUCCESS -> NotificationCheckCircleIcon(
                tint = colors.success,
                contentDescription = "Berhasil",
                modifier = Modifier.size(18.dp),
            )
            NotificationTone.INFO -> NotificationInfoIcon(
                tint = colors.textSecondary,
                contentDescription = "Informasi",
                modifier = Modifier.size(18.dp),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = sanitizeNotificationCopy(title),
                fontFamily = KawanSans,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = colors.text,
            )
            val cleanDesc = description?.let(::sanitizeNotificationCopy)?.takeIf { it.isNotBlank() }
            if (cleanDesc != null) {
                Text(
                    text = cleanDesc,
                    fontFamily = KawanSans,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textSecondary,
                )
            }
        }

        RetryActionButton(
            label = actionLabel,
            isLoading = isRetrying,
            onClick = onRetry,
            testTag = actionTestTag,
        )
    }
}

/**
 * Bottom-docked alert reserved strictly for Owner screens where a full-screen load fails
 * while previously loaded data remains visible.
 */
@Composable
fun BoxScope.OwnerDockedInlineAlert(
    title: String = "Gagal memuat data",
    description: String? = null,
    isTablet: Boolean = false,
    isRetrying: Boolean = false,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlineAlert(
        title = title,
        description = description,
        tone = NotificationTone.ERROR,
        actionLabel = "Coba lagi",
        isRetrying = isRetrying,
        onRetry = onRetry,
        elevated = true,
        modifier = modifier
            .align(Alignment.BottomCenter)
            .padding(start = 16.dp, end = 16.dp, bottom = if (isTablet) 24.dp else 96.dp),
    )
}
