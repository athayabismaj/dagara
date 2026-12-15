package id.dagara.app.ui.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldBorder
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.KeyPressedBg
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.RadiusControl

/**
 * Komponen titik & keypad PIN yang dipakai bersama oleh [id.dagara.app.ui.settings.CredentialChangeModal]
 * selama modal pengaturan kredensial belum di-redesign.
 */
@Composable
internal fun PinDots(
    pinLength: Int,
    errorMessage: String?,
    modifier: Modifier = Modifier,
    totalDigits: Int = MaxPinLength,
    shakeTrigger: Int = 0,
    errorFontSize: TextUnit = 12.sp,
    errorLineHeight: TextUnit = 16.sp,
    errorTopSpacing: Dp = 8.dp,
    unlockStateDescription: String? = null,
) {
    val hasError = !errorMessage.isNullOrBlank()
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(errorMessage, shakeTrigger) {
        if (!errorMessage.isNullOrBlank() || shakeTrigger > 0) {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 300
                    0f at 0
                    (-8f) at 60
                    8f at 120
                    (-6f) at 180
                    6f at 240
                    0f at 300
                },
            )
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .offset { IntOffset(shakeOffset.value.dp.roundToPx(), 0) }
                .semantics {
                    contentDescription = "$pinLength dari $totalDigits digit terisi"
                    if (!unlockStateDescription.isNullOrBlank()) {
                        stateDescription = unlockStateDescription
                    }
                    liveRegion = LiveRegionMode.Polite
                }
                .testTag("pin-dots-row"),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(totalDigits) { index ->
                val filled = index < pinLength
                val dotModifier = when {
                    hasError -> Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(FieldErrorColor)
                    filled -> Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Brand)
                    else -> Modifier
                        .size(16.dp)
                        .border(width = 1.5.dp, color = FieldBorder, shape = CircleShape)
                }
                Box(modifier = dotModifier.testTag("pin-dot-$index"))
            }
        }

        Spacer(modifier = Modifier.height(errorTopSpacing))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (hasError) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Assertive }
                        .testTag("pin-error-text"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = errorMessage!!,
                        fontFamily = KawanSans,
                        fontSize = errorFontSize,
                        fontWeight = FontWeight.Normal,
                        lineHeight = errorLineHeight,
                        color = FieldErrorColor,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.None,
                            ),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PinKeypad(
    enabled: Boolean,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 64.dp,
    spacing: Dp = 12.dp,
    digitFontSize: TextUnit = 24.sp,
    backspaceIconSize: Dp = 26.dp,
    enableHaptics: Boolean = false,
    onBiometricClick: (() -> Unit)? = null,
) {
    val hapticFeedback = LocalHapticFeedback.current
    fun triggerDigit(digit: String) {
        if (enableHaptics) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        onDigitClick(digit)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        ).forEach { rowDigits ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                rowDigits.forEach { digit ->
                    PinKeyButton(
                        enabled = enabled,
                        buttonHeight = buttonHeight,
                        onClick = { triggerDigit(digit) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pin-key-$digit"),
                    ) {
                        Text(
                            text = digit,
                            fontFamily = KawanSans,
                            fontSize = digitFontSize,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = (digitFontSize.value * 1.21f).sp,
                            color = Ink,
                            style = TextStyle(
                                fontFeatureSettings = "tnum",
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.None,
                                ),
                            ),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            if (onBiometricClick != null) {
                PinKeyButton(
                    enabled = enabled,
                    buttonHeight = buttonHeight,
                    onClick = onBiometricClick,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "Buka kunci dengan biometrik" }
                        .testTag("pin-biometric-button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        tint = Brand,
                        modifier = Modifier.size(26.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            PinKeyButton(
                enabled = enabled,
                buttonHeight = buttonHeight,
                onClick = { triggerDigit("0") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("pin-key-0"),
            ) {
                Text(
                    text = "0",
                    fontFamily = KawanSans,
                    fontSize = digitFontSize,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = (digitFontSize.value * 1.21f).sp,
                    color = Ink,
                    style = TextStyle(
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None,
                        ),
                    ),
                )
            }
            PinKeyButton(
                enabled = enabled,
                buttonHeight = buttonHeight,
                onClick = {
                    if (enableHaptics) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onBackspaceClick()
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Hapus digit" }
                    .testTag("pin-key-backspace"),
            ) {
                PinBackspaceIcon(modifier = Modifier.size(backspaceIconSize))
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 64.dp,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val containerColor = if (isPressed) KeyPressedBg else ChipBg

    Box(
        modifier = modifier
            .height(buttonHeight)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(RadiusControl))
            .background(containerColor)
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
private fun PinBackspaceIcon(modifier: Modifier = Modifier) {
    val bodyPath = remember {
        PathParser().parsePathString("M9 5h11a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-6-7z").toPath()
    }
    val cross1Path = remember { PathParser().parsePathString("M12.5 9.5l5 5").toPath() }
    val cross2Path = remember { PathParser().parsePathString("M17.5 9.5l-5 5").toPath() }

    Canvas(modifier = modifier) {
        val scale = size.width / 24f
        val stroke = Stroke(
            width = 1.8f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = bodyPath, color = Muted, style = stroke)
            drawPath(path = cross1Path, color = Muted, style = stroke)
            drawPath(path = cross2Path, color = Muted, style = stroke)
        }
    }
}
