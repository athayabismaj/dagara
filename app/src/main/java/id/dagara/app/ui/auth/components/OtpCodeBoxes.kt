package id.dagara.app.ui.auth.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.auth.LocalAuthScrollViewportInfo
import id.dagara.app.ui.auth.LoginDimens
import id.dagara.app.ui.auth.LoginMessageRow
import id.dagara.app.ui.auth.loginTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun OtpCodeBoxes(
    digits: List<String>,
    onDigitsChanged: (List<String>) -> Unit,
    onCodeComplete: () -> Unit,
    errorMessage: String?,
    enabled: Boolean,
    focusRequesters: List<FocusRequester>,
    colors: DagaraColorTokens = LightDagaraColors,
    reduceMotion: Boolean = false,
    bringIntoViewBottomExtra: Dp = 88.dp,
    modifier: Modifier = Modifier,
) {
    val hasError = !errorMessage.isNullOrBlank()
    val scrollViewportInfo = LocalAuthScrollViewportInfo.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var sectionSize by remember { mutableStateOf(IntSize.Zero) }
    var anyBoxFocused by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val currentExtraBottomPx by rememberUpdatedState(with(density) { bringIntoViewBottomExtra.toPx() })
    val latestDigits by rememberUpdatedState(digits)
    val latestOnDigitsChanged by rememberUpdatedState(onDigitsChanged)
    val latestOnCodeComplete by rememberUpdatedState(onCodeComplete)

    LaunchedEffect(anyBoxFocused, scrollViewportInfo.isScrollActive) {
        if (!anyBoxFocused || !scrollViewportInfo.isScrollActive) return@LaunchedEffect
        snapshotFlow {
            Triple(scrollViewportInfo.viewportHeightPx, sectionSize, currentExtraBottomPx)
        }
            .distinctUntilChanged()
            .collectLatest { (viewportPx, size, extraBottomPx) ->
                if (viewportPx > 0 && size.height > 0 && size.width > 0) {
                    val h = size.height.toFloat()
                    val extra = extraBottomPx.coerceAtLeast(0f)
                    val targetHeight = when {
                        h + extra <= viewportPx -> h + extra
                        h <= viewportPx -> viewportPx.toFloat().coerceAtMost(h + extra)
                        else -> h
                    }
                    try {
                        bringIntoViewRequester.bringIntoView(
                            Rect(
                                left = 0f,
                                top = 0f,
                                right = size.width.toFloat(),
                                bottom = targetHeight,
                            )
                        )
                    } catch (e: CancellationException) {
                        coroutineContext.ensureActive()
                    }
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { sectionSize = it }
            .bringIntoViewRequester(bringIntoViewRequester),
    ) {
        Text(
            text = "Kode 6 angka",
            style = loginTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = colors.teks,
            ),
        )
        Spacer(modifier = Modifier.height(LoginDimens.jarakLabelKeKolom))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("forgot-password-otp"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (index in 0 until OtpCodeLogic.CODE_LENGTH) {
                val digit = digits.getOrNull(index).orEmpty()
                val requester = focusRequesters.getOrElse(index) { remember { FocusRequester() } }
                OtpDigitBox(
                    index = index,
                    digit = digit,
                    hasError = hasError,
                    errorMessage = errorMessage,
                    enabled = enabled,
                    focusRequester = requester,
                    colors = colors,
                    reduceMotion = reduceMotion,
                    onFocusChanged = { focused ->
                        if (focused) anyBoxFocused = true
                    },
                    onValueInput = { raw ->
                        val result = OtpCodeLogic.applyInput(latestDigits, index, raw)
                        latestOnDigitsChanged(result.digits)
                        if (result.nextFocusIndex != index) {
                            focusRequesters.getOrNull(result.nextFocusIndex)?.requestFocus()
                        }
                        if (result.shouldAutoSubmit) {
                            latestOnCodeComplete()
                        }
                    },
                    onBackspaceKey = {
                        val result = OtpCodeLogic.applyBackspace(latestDigits, index)
                        latestOnDigitsChanged(result.digits)
                        if (result.nextFocusIndex != index) {
                            focusRequesters.getOrNull(result.nextFocusIndex)?.requestFocus()
                        }
                    },
                    onMoveFocus = { targetIndex ->
                        focusRequesters.getOrNull(targetIndex)?.requestFocus()
                    },
                    onImeDone = {
                        if (OtpCodeLogic.isComplete(latestDigits)) {
                            latestOnCodeComplete()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (hasError) {
            Spacer(modifier = Modifier.height(6.dp))
            LoginMessageRow(
                message = errorMessage.orEmpty(),
                color = colors.salah,
                testTag = "forgot-password-otp-error",
            )
        }
    }
}

@Composable
private fun OtpDigitBox(
    index: Int,
    digit: String,
    hasError: Boolean,
    errorMessage: String?,
    enabled: Boolean,
    focusRequester: FocusRequester,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onValueInput: (String) -> Unit,
    onBackspaceKey: () -> Unit,
    onMoveFocus: (Int) -> Unit,
    onImeDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val targetBorderColor = when {
        hasError -> colors.salah
        isFocused -> colors.fokus
        isHovered -> colors.garisHover
        else -> colors.garisKolom
    }
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
        label = "otp_box_border_$index",
    )

    Box(
        modifier = modifier
            .height(56.dp)
            .alpha(if (enabled) 1f else 0.6f)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.permukaan)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp),
            )
            .hoverable(interactionSource = interactionSource, enabled = enabled),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = TextFieldValue(
                text = digit,
                selection = TextRange(digit.length),
            ),
            onValueChange = { fieldValue ->
                onValueInput(fieldValue.text)
            },
            singleLine = true,
            enabled = enabled,
            readOnly = !enabled,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Number,
                imeAction = if (index == OtpCodeLogic.CODE_LENGTH - 1) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onNext = { onMoveFocus(OtpCodeLogic.arrowRight(index)) },
                onDone = { onImeDone() },
            ),
            textStyle = loginTextStyle(
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.teks,
            ).copy(
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum",
            ),
            cursorBrush = SolidColor(if (hasError) colors.salah else colors.fokus),
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                    onFocusChanged(focusState.isFocused)
                }
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        when (keyEvent.key) {
                            Key.Backspace -> {
                                if (digit.isEmpty() && index > 0) {
                                    onBackspaceKey()
                                    true
                                } else {
                                    false
                                }
                            }
                            Key.DirectionLeft -> {
                                if (index > 0) {
                                    onMoveFocus(OtpCodeLogic.arrowLeft(index))
                                    true
                                } else {
                                    false
                                }
                            }
                            Key.DirectionRight -> {
                                if (index < OtpCodeLogic.CODE_LENGTH - 1) {
                                    onMoveFocus(OtpCodeLogic.arrowRight(index))
                                    true
                                } else {
                                    false
                                }
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                }
                .semantics {
                    contentDescription = "Angka ${index + 1}"
                    if (index == 0) {
                        contentType = ContentType.SmsOtpCode
                    }
                    if (hasError) {
                        error(errorMessage.orEmpty())
                    }
                }
                .testTag("forgot-password-otp-$index"),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    innerTextField()
                }
            },
        )
    }
}

@Preview(showBackground = true)
@Composable
fun OtpCodeBoxesPreview() {
    val requesters = List(6) { FocusRequester() }
    OtpCodeBoxes(
        digits = listOf("4", "8", "2", "", "", ""),
        onDigitsChanged = {},
        onCodeComplete = {},
        errorMessage = null,
        enabled = true,
        focusRequesters = requesters,
    )
}
