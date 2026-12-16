package id.dagara.app.ui.auth

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun PinEntrySection(
    state: PinUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onForgotPin: () -> Unit,
    onBiometricClick: (() -> Unit)?,
) {
    var errorDotsActive by remember { mutableStateOf(false) }
    var shakeTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.error, state.pin, state.isLoading, state.isSuccess) {
        if (!state.error.isNullOrBlank() && state.pin.isEmpty() && !state.isLoading && !state.isSuccess) {
            errorDotsActive = true
            shakeTrigger += 1
            delay(PIN_ERROR_DOTS_DURATION_MS)
            errorDotsActive = false
        } else {
            errorDotsActive = false
        }
    }

    val keypadEnabled = !state.isLoading && !state.isSuccess && !state.isLockedOut

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Masukkan PIN",
            style = loginTextStyle(
                fontSize = if (isTablet) 28.sp else 24.sp,
                lineHeight = if (isTablet) 36.sp else 32.sp,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
                letterSpacing = (-0.02).em,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("pin-title"),
        )

        Spacer(modifier = Modifier.height(32.dp))

        PinScreenDots(
            pinLength = state.pin.length,
            isError = errorDotsActive,
            isSuccess = state.isSuccess,
            shakeTrigger = shakeTrigger,
            reduceMotion = reduceMotion,
            colors = colors,
        )

        Spacer(modifier = Modifier.height(16.dp))

        PinMessageRow(
            isLoading = state.isLoading,
            isSuccess = state.isSuccess,
            errorMessage = state.error,
            colors = colors,
        )

        Spacer(modifier = Modifier.height(16.dp))

        PinForgotLink(
            enabled = keypadEnabled && !state.isSendingForgotPin && state.forgotPinCooldownSeconds <= 0L,
            colors = colors,
            onClick = onForgotPin,
            isSending = state.isSendingForgotPin,
            cooldownSeconds = state.forgotPinCooldownSeconds,
            modifier = Modifier.testTag("pin-forgot-link"),
        )

        Spacer(modifier = Modifier.height(24.dp))

        PinScreenKeypad(
            enabled = keypadEnabled,
            isLoading = state.isLoading,
            isTablet = isTablet,
            colors = colors,
            onDigitClick = onDigit,
            onBackspaceClick = onBackspace,
            onClearAllClick = onClearAll,
            onBiometricClick = onBiometricClick,
        )
    }
}

@Composable
private fun PinScreenDots(
    pinLength: Int,
    isError: Boolean,
    isSuccess: Boolean,
    shakeTrigger: Int,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(shakeTrigger, reduceMotion) {
        if (shakeTrigger > 0 && !reduceMotion) {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 320
                    0f at 0
                    (-6f) at 55
                    6f at 110
                    (-5f) at 165
                    5f at 220
                    (-2f) at 270
                    0f at 320
                },
            )
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    Row(
        modifier = Modifier
            .offset { IntOffset(shakeOffset.value.dp.roundToPx(), 0) }
            .semantics {
                contentDescription = "$pinLength dari $MaxPinLength digit terisi"
                liveRegion = LiveRegionMode.Polite
            }
            .testTag("pin-dots-row"),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(MaxPinLength) { index ->
            val filled = index < pinLength
            val dotScale by animateFloatAsState(
                targetValue = if (!reduceMotion && (filled || isError || isSuccess)) 1.0f else 1f,
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 120),
                label = "pin-dot-scale-$index",
            )
            val fillColor by animateColorAsState(
                targetValue = when {
                    isSuccess -> colors.hijau
                    isError -> colors.merah
                    filled -> colors.teks
                    else -> Color.Transparent
                },
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 120),
                label = "pin-dot-fill-$index",
            )
            val borderColor = when {
                isSuccess || isError || filled -> fillColor
                else -> colors.titikKosong
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(fillColor)
                    .border(width = 1.5.dp, color = borderColor, shape = CircleShape)
                    .testTag("pin-dot-$index"),
            )
        }
    }
}

@Composable
private fun PinMessageRow(
    isLoading: Boolean,
    isSuccess: Boolean,
    errorMessage: String?,
    colors: DagaraColorTokens,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isLoading -> {
                Row(
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("pin-verifying-message"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.teksKedua,
                    )
                    Text(
                        text = "Memeriksa…",
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.teksKedua,
                        ),
                    )
                }
            }
            isSuccess -> {
                Row(
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("pin-success-message"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PinCircleCheckIcon(color = colors.hijau)
                    Text(
                        text = "PIN benar",
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.hijau,
                        ),
                    )
                }
            }
            !errorMessage.isNullOrBlank() -> {
                Row(
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Assertive }
                        .testTag("pin-error-text"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WarningStrokeIcon(color = colors.merah)
                    Text(
                        text = errorMessage,
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.merah,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun PinScreenKeypad(
    enabled: Boolean,
    isLoading: Boolean,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onClearAllClick: () -> Unit,
    onBiometricClick: (() -> Unit)?,
) {
    val hapticFeedback = LocalHapticFeedback.current
    val keySize = if (isTablet) 76.dp else 72.dp
    val colGap = if (isTablet) 32.dp else 28.dp
    val rowGap = 16.dp
    val keypadAlpha = if (isLoading) 0.45f else 1f

    fun triggerDigit(digit: String) {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onDigitClick(digit)
    }

    Column(
        modifier = Modifier
            .alpha(keypadAlpha)
            .testTag("pin-keypad"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(rowGap),
    ) {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        ).forEach { rowDigits ->
            Row(horizontalArrangement = Arrangement.spacedBy(colGap)) {
                rowDigits.forEach { digit ->
                    PinCircularKeyButton(
                        enabled = enabled,
                        size = keySize,
                        colors = colors,
                        onClick = { triggerDigit(digit) },
                        modifier = Modifier.testTag("pin-key-$digit"),
                    ) {
                        Text(
                            text = digit,
                            style = loginTextStyle(
                                fontSize = 28.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.teks,
                                tabularNumbers = true,
                            ),
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(colGap)) {
            if (onBiometricClick != null) {
                PinCircularKeyButton(
                    enabled = enabled,
                    size = keySize,
                    colors = colors,
                    onClick = onBiometricClick,
                    modifier = Modifier
                        .semantics { contentDescription = "Buka kunci dengan biometrik" }
                        .testTag("pin-biometric-button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        tint = colors.tautan,
                        modifier = Modifier.size(28.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(keySize))
            }

            PinCircularKeyButton(
                enabled = enabled,
                size = keySize,
                colors = colors,
                onClick = { triggerDigit("0") },
                modifier = Modifier.testTag("pin-key-0"),
            ) {
                Text(
                    text = "0",
                    style = loginTextStyle(
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.teks,
                        tabularNumbers = true,
                    ),
                )
            }

            PinBackspaceCircleButton(
                enabled = enabled,
                size = keySize,
                colors = colors,
                onBackspace = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBackspaceClick()
                },
                onClearAll = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClearAllClick()
                },
            )
        }
    }
}

@Composable
private fun PinCircularKeyButton(
    enabled: Boolean,
    size: Dp,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val bgColor = when {
        isPressed && enabled -> colors.tombolAngkaSorot
        isHovered && enabled -> colors.hover
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .hoverable(interactionSource, enabled = enabled)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun PinBackspaceCircleButton(
    enabled: Boolean,
    size: Dp,
    colors: DagaraColorTokens,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var isPressed by remember { mutableStateOf(false) }
    val currentOnBackspace by rememberUpdatedState(onBackspace)
    val currentOnClearAll by rememberUpdatedState(onClearAll)
    val currentEnabled by rememberUpdatedState(enabled)

    val bgColor = when {
        isPressed && enabled -> colors.tombolAngkaSorot
        isHovered && enabled -> colors.hover
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .hoverable(interactionSource, enabled = enabled)
            .pointerInput(enabled) {
                if (!enabled) {
                    isPressed = false
                    return@pointerInput
                }
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentEnabled) return@awaitEachGesture
                        isPressed = true
                        var longPressTriggered = false
                        val timerJob = launch {
                            delay(PIN_LONG_PRESS_CLEAR_MS)
                            longPressTriggered = true
                            currentOnClearAll()
                        }
                        val up = waitForUpOrCancellation()
                        timerJob.cancel()
                        isPressed = false
                        if (up != null && !longPressTriggered && currentEnabled) {
                            if (up.uptimeMillis - down.uptimeMillis >= PIN_LONG_PRESS_CLEAR_MS) {
                                currentOnClearAll()
                            } else {
                                currentOnBackspace()
                            }
                        }
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "Hapus"
                if (enabled) {
                    onClick(label = "Hapus") {
                        currentOnBackspace()
                        true
                    }
                    onLongClick(label = "Hapus semua") {
                        currentOnClearAll()
                        true
                    }
                }
            }
            .testTag("pin-key-backspace"),
        contentAlignment = Alignment.Center,
    ) {
        PinDeleteIcon(color = colors.teks, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun PinForgotLink(
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSending: Boolean = false,
    cooldownSeconds: Long = 0L,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val effectiveEnabled = enabled && !isSending && cooldownSeconds <= 0L
    val linkText = when {
        isSending -> "Mengirim kode…"
        cooldownSeconds > 0L -> "Coba lagi dalam ${ForgotPasswordValidatorAndErrorMapper.formatCountdown(cooldownSeconds.toInt())}"
        else -> "Lupa PIN?"
    }
    val textColor = if (cooldownSeconds > 0L || isSending) colors.teksKedua else colors.tautan

    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .alpha(if (effectiveEnabled || isSending || cooldownSeconds > 0L) 1f else 0.45f)
            .clip(RoundedCornerShape(8.dp))
            .background(if (effectiveEnabled && (isPressed || isHovered)) colors.hover else Color.Transparent)
            .hoverable(interactionSource, enabled = effectiveEnabled)
            .clickable(
                enabled = effectiveEnabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = linkText,
            style = loginTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = if (cooldownSeconds > 0L || isSending) FontWeight.Normal else FontWeight.SemiBold,
                color = textColor,
            ),
        )
    }
}
