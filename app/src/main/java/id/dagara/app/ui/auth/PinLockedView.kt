package id.dagara.app.ui.auth

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun PinLockedView(
    remainingSeconds: Long,
    totalLockoutSeconds: Long?,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onForgotPin: () -> Unit,
    modifier: Modifier = Modifier,
    isSendingForgotPin: Boolean = false,
    forgotPinCooldownSeconds: Long = 0L,
) {
    val safeSeconds = remainingSeconds.coerceAtLeast(0L)
    val formattedCountdown = remember(safeSeconds) { formatPinLockoutCountdown(safeSeconds) }
    var maxObservedSeconds by remember { mutableLongStateOf(safeSeconds.coerceAtLeast(1L)) }
    if (safeSeconds > maxObservedSeconds) {
        maxObservedSeconds = safeSeconds
    }

    val totalSeconds = if (totalLockoutSeconds != null && totalLockoutSeconds > 0L) {
        maxOf(totalLockoutSeconds, maxObservedSeconds, safeSeconds, 1L)
    } else {
        resolveLockoutProgressTotalSeconds(safeSeconds, maxObservedSeconds)
    }

    var lastAnnouncedSeconds by remember { mutableLongStateOf(-1L) }
    var announcedText by remember { mutableStateOf("") }
    LaunchedEffect(safeSeconds) {
        if (safeSeconds > 0L && (lastAnnouncedSeconds == -1L || safeSeconds % 15L == 0L)) {
            lastAnnouncedSeconds = safeSeconds
            announcedText = "PIN terkunci. Coba lagi dalam $safeSeconds detik."
        }
    }

    val targetProgress = (safeSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else 250,
            easing = LinearEasing,
        ),
        label = "pin-lock-progress",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pin-locked-panel"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(colors.latarMerah),
            contentAlignment = Alignment.Center,
        ) {
            PinLockIcon(color = colors.merah, modifier = Modifier.size(28.dp))
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "PIN terkunci",
            style = loginTextStyle(
                fontSize = if (isTablet) 28.sp else 24.sp,
                lineHeight = if (isTablet) 36.sp else 32.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
                letterSpacing = (-0.02).em,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("pin-locked-title"),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Terlalu banyak percobaan salah.",
            style = loginTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = colors.teksKedua,
            ),
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "Coba lagi dalam",
            style = loginTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = colors.teksKedua,
            ),
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = formattedCountdown,
            style = loginTextStyle(
                fontSize = 40.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
                letterSpacing = (-0.03).em,
                tabularNumbers = true,
            ),
            modifier = Modifier.testTag("pin-lockout-countdown"),
        )

        Box(
            modifier = Modifier
                .size(1.dp)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = announcedText
                }
                .testTag("pin-lockout-live-region"),
        )

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .size(width = 160.dp, height = 4.dp)
                .clip(CircleShape)
                .background(colors.jalurBilah)
                .testTag("pin-lockout-progress"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.hijau),
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        PinForgotLink(
            enabled = !isSendingForgotPin && forgotPinCooldownSeconds <= 0L,
            colors = colors,
            onClick = onForgotPin,
            isSending = isSendingForgotPin,
            cooldownSeconds = forgotPinCooldownSeconds,
            modifier = Modifier.testTag("pin-locked-forgot-link"),
        )
    }
}
