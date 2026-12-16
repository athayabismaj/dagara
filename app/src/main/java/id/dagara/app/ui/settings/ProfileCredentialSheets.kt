package id.dagara.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.auth.MaxPinLength
import id.dagara.app.ui.auth.PIN_ERROR_DOTS_DURATION_MS
import id.dagara.app.ui.auth.PIN_LONG_PRESS_CLEAR_MS
import id.dagara.app.ui.auth.formatWrongPinPolicyMessage
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ProfileChangePasswordSheet(
    isTablet: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    isCurrentPasswordError: Boolean,
    colors: DagaraColorTokens,
    onInputChanged: () -> Unit,
    onDismiss: () -> Unit,
    onForgotPasswordClick: () -> Unit,
    onSubmit: (oldPassword: String, newPassword: String, confirmPassword: String) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val reduceMotion = rememberProfileReduceMotion()

    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }

    var submitAttempted by remember { mutableStateOf(false) }
    var currentLocalError by remember { mutableStateOf<String?>(null) }
    var confirmLocalError by remember { mutableStateOf<String?>(null) }

    val currentFocus = remember { FocusRequester() }
    val newFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }

    fun clearSensitiveFields() {
        currentPassword = ""
        newPassword = ""
        confirmPassword = ""
        showCurrent = false
        showNew = false
        showConfirm = false
    }

    DisposableEffect(Unit) {
        onDispose { clearSensitiveFields() }
    }

    val hasMinLength = newPassword.length >= CredentialValidator.PASSWORD_MIN_LENGTH
    val withinMaxLength = newPassword.length <= CredentialValidator.PASSWORD_MAX_LENGTH
    val hasLetterAndDigit = hasPasswordLetterAndDigit(newPassword)
    val isDifferentFromCurrent = newPassword.isNotEmpty() && newPassword != currentPassword
    val allRulesSatisfied = hasMinLength && withinMaxLength && hasLetterAndDigit && isDifferentFromCurrent

    val effectiveCurrentError = currentLocalError ?: if (isCurrentPasswordError) errorMessage else null
    val effectiveNewMaxLengthError = if (!withinMaxLength) {
        "Maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter."
    } else null
    val effectiveConfirmError = confirmLocalError
    val generalServerError = if (!isCurrentPasswordError) errorMessage else null

    fun attemptSubmit() {
        if (isSaving) return
        submitAttempted = true
        currentLocalError = if (currentPassword.isBlank()) "Wajib diisi." else null
        confirmLocalError = when {
            confirmPassword.isBlank() -> "Wajib diisi."
            allRulesSatisfied && confirmPassword != newPassword -> "Kata sandi tidak sama."
            else -> null
        }

        val hasFieldError = currentLocalError != null || !allRulesSatisfied || confirmLocalError != null
        if (hasFieldError) {
            when {
                currentLocalError != null -> runCatching { currentFocus.requestFocus() }
                !allRulesSatisfied -> runCatching { newFocus.requestFocus() }
                else -> runCatching { confirmFocus.requestFocus() }
            }
            return
        }
        focusManager.clearFocus()
        onSubmit(currentPassword, newPassword, confirmPassword)
    }

    ProfileModalSheetOrDialog(
        isTablet = isTablet,
        dismissEnabled = !isSaving,
        colors = colors,
        onDismiss = {
            if (!isSaving) {
                clearSensitiveFields()
                onDismiss()
            }
        },
        testTag = "credential-dialog",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Ubah kata sandi",
                style = profileTextStyle(
                    fontSize = 18.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                ),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        enabled = !isSaving,
                        role = Role.Button,
                        onClick = {
                            clearSensitiveFields()
                            onDismiss()
                        },
                    )
                    .semantics { contentDescription = "Tutup" }
                    .testTag("credential-close-btn"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    tint = colors.teksKedua,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(modifier = Modifier.alpha(if (isSaving) 0.6f else 1f)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ProfileFormField(
                    label = "Kata sandi saat ini",
                    value = currentPassword,
                    onValueChange = { updated ->
                        currentPassword = updated
                        currentLocalError = null
                        onInputChanged()
                    },
                    colors = colors,
                    errorMessage = effectiveCurrentError,
                    enabled = !isSaving,
                    isPassword = true,
                    passwordVisible = showCurrent,
                    onTogglePasswordVisibility = { showCurrent = !showCurrent },
                    trailingHeaderAction = {
                        Text(
                            text = "Lupa kata sandi?",
                            style = profileTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.tautan,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(
                                    enabled = !isSaving,
                                    role = Role.Button,
                                    onClick = {
                                        clearSensitiveFields()
                                        onForgotPasswordClick()
                                    },
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("password-forgot-link"),
                        )
                    },
                    focusRequester = currentFocus,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { runCatching { newFocus.requestFocus() } },
                    ),
                    fieldTestTag = "credential-current",
                    eyeTestTag = "credential-current-eye",
                    errorTestTag = "credential-current-error",
                )

                Spacer(modifier = Modifier.height(16.dp))

                ProfileFormField(
                    label = "Kata sandi baru",
                    value = newPassword,
                    onValueChange = { updated ->
                        newPassword = updated
                        if (submitAttempted && confirmPassword.isNotBlank()) {
                            confirmLocalError = if (updated != confirmPassword) {
                                "Kata sandi tidak sama."
                            } else null
                        }
                        onInputChanged()
                    },
                    colors = colors,
                    errorMessage = effectiveNewMaxLengthError,
                    enabled = !isSaving,
                    isPassword = true,
                    passwordVisible = showNew,
                    onTogglePasswordVisibility = { showNew = !showNew },
                    focusRequester = newFocus,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { runCatching { confirmFocus.requestFocus() } },
                    ),
                    fieldTestTag = "credential-new",
                    eyeTestTag = "credential-new-eye",
                    errorTestTag = "credential-new-error",
                )

                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PasswordRequirementItem(
                        label = "Minimal 8 karakter",
                        satisfied = hasMinLength,
                        showUnmetAsError = submitAttempted,
                        colors = colors,
                        testTag = "password-rule-length",
                    )
                    PasswordRequirementItem(
                        label = "Ada huruf dan angka",
                        satisfied = hasLetterAndDigit,
                        showUnmetAsError = submitAttempted,
                        colors = colors,
                        testTag = "password-rule-mix",
                    )
                    PasswordRequirementItem(
                        label = "Beda dari kata sandi saat ini",
                        satisfied = isDifferentFromCurrent,
                        showUnmetAsError = submitAttempted,
                        colors = colors,
                        testTag = "password-rule-diff",
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                ProfileFormField(
                    label = "Ulangi kata sandi baru",
                    value = confirmPassword,
                    onValueChange = { updated ->
                        confirmPassword = updated
                        confirmLocalError = if (submitAttempted && updated.isNotEmpty() && updated != newPassword) {
                            "Kata sandi tidak sama."
                        } else null
                        onInputChanged()
                    },
                    colors = colors,
                    errorMessage = effectiveConfirmError,
                    enabled = !isSaving,
                    isPassword = true,
                    passwordVisible = showConfirm,
                    onTogglePasswordVisibility = { showConfirm = !showConfirm },
                    focusRequester = confirmFocus,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { attemptSubmit() },
                    ),
                    fieldTestTag = "credential-confirmation",
                    eyeTestTag = "credential-confirmation-eye",
                    errorTestTag = "credential-confirmation-error",
                )
            }
        }

        if (!generalServerError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(durationMillis = if (reduceMotion) 0 else 150)),
            ) {
                ProfileErrorMessageRow(
                    message = generalServerError,
                    colors = colors,
                    testTag = "password-general-error",
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        } else {
            Spacer(modifier = Modifier.height(24.dp))
        }

        ProfilePrimaryButton(
            text = "Simpan kata sandi",
            loadingText = "Menyimpan…",
            isLoading = isSaving,
            enabled = !isSaving,
            colors = colors,
            onClick = { attemptSubmit() },
            testTag = "credential-save",
        )
    }
}

@Composable
private fun PasswordRequirementItem(
    label: String,
    satisfied: Boolean,
    showUnmetAsError: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
) {
    val textColor = when {
        satisfied -> colors.teks
        showUnmetAsError -> colors.salah
        else -> colors.teksKedua
    }
    val iconColor = when {
        satisfied -> colors.fokus
        showUnmetAsError -> colors.salah
        else -> colors.teksKedua
    }
    Row(
        modifier = Modifier.testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (satisfied) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(14.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .padding(1.dp)
                    .size(12.dp)
                    .border(width = 1.4.dp, color = iconColor, shape = CircleShape),
            )
        }
        Text(
            text = label,
            style = profileTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = textColor,
            ),
        )
    }
}

@Composable
internal fun ProfileChangePinSheet(
    isTablet: Boolean,
    isSaving: Boolean,
    serverErrorMessage: String?,
    pinRejectedAtStep1: Boolean,
    pinLockedTriggered: Boolean,
    forceLogoutTriggered: Boolean,
    colors: DagaraColorTokens,
    onInputChanged: () -> Unit,
    onConsumeOutcomes: () -> Unit,
    onDismiss: () -> Unit,
    onVerifyCurrentPin: (String, (PinVerifyOutcome) -> Unit) -> Unit,
    onSubmitPinChange: (oldPin: String, newPin: String, confirmPin: String) -> Unit,
    onForgotPinClick: () -> Unit,
    onPinLocked: () -> Unit,
    onForceLogout: () -> Unit,
) {
    val reduceMotion = rememberProfileReduceMotion()

    var step by remember { mutableIntStateOf(1) }
    var currentPin by remember { mutableStateOf("") }
    var verifiedOldPin by remember { mutableStateOf("") }
    var candidateNewPin by remember { mutableStateOf("") }

    var isVerifyingLocal by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var errorDotsActive by remember { mutableStateOf(false) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    var errorResetToken by remember { mutableIntStateOf(0) }

    fun clearSensitivePinState() {
        currentPin = ""
        verifiedOldPin = ""
        candidateNewPin = ""
    }

    DisposableEffect(Unit) {
        onDispose { clearSensitivePinState() }
    }

    fun triggerPinError(message: String) {
        localError = message
        errorDotsActive = true
        shakeTrigger++
        errorResetToken++
    }

    LaunchedEffect(errorResetToken) {
        if (errorResetToken > 0) {
            delay(if (reduceMotion) 0L else PIN_ERROR_DOTS_DURATION_MS)
            errorDotsActive = false
            currentPin = ""
        }
    }

    LaunchedEffect(pinRejectedAtStep1, pinLockedTriggered, forceLogoutTriggered) {
        when {
            forceLogoutTriggered -> {
                clearSensitivePinState()
                onConsumeOutcomes()
                onForceLogout()
            }
            pinLockedTriggered -> {
                clearSensitivePinState()
                onConsumeOutcomes()
                onPinLocked()
            }
            pinRejectedAtStep1 -> {
                clearSensitivePinState()
                step = 1
                onConsumeOutcomes()
                triggerPinError("PIN salah.")
            }
        }
    }

    val isBusy = isSaving || isVerifyingLocal
    val effectiveError = localError ?: if (!pinRejectedAtStep1) serverErrorMessage else null

    fun handleClose() {
        if (isBusy) return
        clearSensitivePinState()
        onDismiss()
    }

    fun handleBackStep() {
        if (isBusy) return
        localError = null
        errorDotsActive = false
        currentPin = ""
        onInputChanged()
        when (step) {
            3 -> {
                candidateNewPin = ""
                step = 2
            }
            2 -> {
                verifiedOldPin = ""
                candidateNewPin = ""
                step = 1
            }
            else -> handleClose()
        }
    }

    BackHandler(enabled = !isBusy, onBack = ::handleBackStep)

    fun handleDigit(digit: String) {
        if (isBusy || errorDotsActive || currentPin.length >= MaxPinLength) return
        localError = null
        onInputChanged()
        val updated = currentPin + digit
        currentPin = updated
        if (updated.length < MaxPinLength) return

        when (step) {
            1 -> {
                isVerifyingLocal = true
                onVerifyCurrentPin(updated) { outcome ->
                    isVerifyingLocal = false
                    when (outcome) {
                        PinVerifyOutcome.Verified -> {
                            verifiedOldPin = updated
                            currentPin = ""
                            localError = null
                            step = 2
                        }
                        is PinVerifyOutcome.Rejected -> {
                            if (outcome.isLocked) {
                                clearSensitivePinState()
                                onPinLocked()
                            } else {
                                val msg = if (outcome.attemptsLeft > 0) {
                                    formatWrongPinPolicyMessage(outcome.attemptsLeft)
                                } else {
                                    outcome.message.ifBlank { "PIN salah." }
                                }
                                triggerPinError(msg)
                            }
                        }
                        is PinVerifyOutcome.ForceLogout -> {
                            clearSensitivePinState()
                            onForceLogout()
                        }
                        is PinVerifyOutcome.Error -> {
                            triggerPinError(outcome.message)
                        }
                    }
                }
            }
            2 -> {
                when {
                    CredentialValidator.isWeakPin(updated) -> {
                        triggerPinError(CredentialValidator.WEAK_PIN_MESSAGE)
                    }
                    updated == verifiedOldPin -> {
                        triggerPinError("PIN baru harus beda dari PIN saat ini.")
                    }
                    else -> {
                        candidateNewPin = updated
                        currentPin = ""
                        localError = null
                        step = 3
                    }
                }
            }
            3 -> {
                if (updated != candidateNewPin) {
                    triggerPinError("PIN tidak sama. Coba lagi.")
                } else {
                    val oldSnapshot = verifiedOldPin
                    val newSnapshot = candidateNewPin
                    onSubmitPinChange(oldSnapshot, newSnapshot, updated)
                }
            }
        }
    }

    fun handleBackspace() {
        if (isBusy || errorDotsActive || currentPin.isEmpty()) return
        currentPin = currentPin.dropLast(1)
        localError = null
        onInputChanged()
    }

    fun handleClearAll() {
        if (isBusy || errorDotsActive || currentPin.isEmpty()) return
        currentPin = ""
        localError = null
        onInputChanged()
    }

    val titleText = when (step) {
        1 -> "Masukkan PIN saat ini"
        2 -> "Buat PIN baru"
        else -> "Ulangi PIN baru"
    }
    val subtitleText = when (step) {
        1 -> ""
        2 -> "6 angka yang mudah kamu ingat."
        else -> "Ketik sekali lagi PIN barunya."
    }

    ProfileModalSheetOrDialog(
        isTablet = isTablet,
        dismissEnabled = !isBusy,
        colors = colors,
        onDismiss = ::handleClose,
        testTag = "credential-dialog",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || isBusy || errorDotsActive) return@onPreviewKeyEvent false
                    val digit = when (event.key) {
                        Key.Zero, Key.NumPad0 -> "0"
                        Key.One, Key.NumPad1 -> "1"
                        Key.Two, Key.NumPad2 -> "2"
                        Key.Three, Key.NumPad3 -> "3"
                        Key.Four, Key.NumPad4 -> "4"
                        Key.Five, Key.NumPad5 -> "5"
                        Key.Six, Key.NumPad6 -> "6"
                        Key.Seven, Key.NumPad7 -> "7"
                        Key.Eight, Key.NumPad8 -> "8"
                        Key.Nine, Key.NumPad9 -> "9"
                        else -> null
                    }
                    when {
                        digit != null -> {
                            handleDigit(digit)
                            true
                        }
                        event.key == Key.Backspace -> {
                            handleBackspace()
                            true
                        }
                        else -> false
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.semantics {
                        contentDescription = "Langkah $step dari 3"
                    },
                ) {
                    repeat(3) { index ->
                        Box(
                            modifier = Modifier
                                .size(width = 24.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index < step) colors.tautan else colors.garisHeader
                                ),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Langkah $step dari 3",
                        style = profileTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Normal,
                            color = colors.teksKedua,
                        ),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            enabled = !isBusy,
                            role = Role.Button,
                            onClick = ::handleClose,
                        )
                        .semantics { contentDescription = "Tutup" }
                        .testTag("credential-close-btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = titleText,
                style = profileTextStyle(
                    fontSize = 20.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                    letterSpacing = (-0.01).em,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )

            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier.heightIn(min = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (subtitleText.isNotEmpty()) {
                    Text(
                        text = subtitleText,
                        style = profileTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal,
                            color = colors.teksKedua,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            ProfilePinDotsRow(
                pinLength = currentPin.length,
                isError = errorDotsActive,
                isSuccess = isSaving && step == 3 && !errorDotsActive,
                shakeTrigger = shakeTrigger,
                reduceMotion = reduceMotion,
                colors = colors,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isBusy -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("pin-sheet-loading"),
                        ) {
                            CircularProgressIndicator(
                                color = colors.teksKedua,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (step == 1) "Memeriksa…" else "Menyimpan…",
                                style = profileTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.teksKedua,
                                ),
                            )
                        }
                    }
                    !effectiveError.isNullOrBlank() -> {
                        ProfileErrorMessageRow(
                            message = effectiveError,
                            colors = colors,
                            modifier = Modifier.padding(horizontal = 8.dp),
                            testTag = "pin-sheet-error",
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier.heightIn(min = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (step) {
                    1 -> {
                        Text(
                            text = "Lupa PIN?",
                            style = profileTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.tautan,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(
                                    enabled = !isBusy,
                                    role = Role.Button,
                                    onClick = {
                                        clearSensitivePinState()
                                        onForgotPinClick()
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("pin-forgot-link"),
                        )
                    }
                    3 -> {
                        Text(
                            text = "Ganti PIN baru",
                            style = profileTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.tautan,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(
                                    enabled = !isBusy,
                                    role = Role.Button,
                                    onClick = {
                                        localError = null
                                        errorDotsActive = false
                                        currentPin = ""
                                        candidateNewPin = ""
                                        step = 2
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("pin-change-new-link"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            ProfilePinKeypad(
                enabled = !isBusy && !errorDotsActive,
                colors = colors,
                onDigitClick = ::handleDigit,
                onBackspaceClick = ::handleBackspace,
                onClearAllClick = ::handleClearAll,
            )
        }
    }
}

@Composable
private fun ProfilePinDotsRow(
    pinLength: Int,
    isError: Boolean,
    isSuccess: Boolean,
    shakeTrigger: Int,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
) {
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0 && !reduceMotion) {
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

    Row(
        modifier = Modifier
            .height(24.dp)
            .offset { IntOffset(shakeOffset.value.dp.roundToPx(), 0) }
            .semantics {
                contentDescription = "PIN, $pinLength dari $MaxPinLength angka"
                liveRegion = LiveRegionMode.Polite
            }
            .testTag("pin-dots-row"),
        horizontalArrangement = Arrangement.spacedBy(ProfileDimens.pinDotSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(MaxPinLength) { index ->
            val filled = index < pinLength
            val fillColor = when {
                isError -> colors.salah
                isSuccess -> colors.fokus
                filled -> colors.teks
                else -> Color.Transparent
            }
            val borderColor = when {
                isError -> colors.salah
                isSuccess -> colors.fokus
                filled -> colors.teks
                else -> colors.titikKosong
            }
            Box(
                modifier = Modifier
                    .size(ProfileDimens.pinDotSize)
                    .clip(CircleShape)
                    .background(fillColor)
                    .border(width = 1.5.dp, color = borderColor, shape = CircleShape)
                    .testTag("pin-dot-$index"),
            )
        }
    }
}

@Composable
private fun ProfilePinKeypad(
    enabled: Boolean,
    colors: DagaraColorTokens,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onClearAllClick: () -> Unit,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(null, "0", "BACKSPACE"),
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ProfileDimens.pinKeyVerticalGap),
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .testTag("pin-keypad"),
    ) {
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(ProfileDimens.pinKeyHorizontalGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { key ->
                    when (key) {
                        null -> Spacer(
                            modifier = Modifier.size(
                                width = ProfileDimens.pinKeyWidth,
                                height = ProfileDimens.pinKeyHeight,
                            ),
                        )
                        "BACKSPACE" -> ProfileBackspaceKey(
                            enabled = enabled,
                            colors = colors,
                            onBackspaceClick = onBackspaceClick,
                            onClearAllClick = onClearAllClick,
                        )
                        else -> ProfileDigitKey(
                            digit = key,
                            enabled = enabled,
                            colors = colors,
                            onClick = { onDigitClick(key) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileDigitKey(
    digit: String,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val background = when {
        isPressed -> colors.avatar
        isHovered -> colors.tombolAngkaSorot
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(width = ProfileDimens.pinKeyWidth, height = ProfileDimens.pinKeyHeight)
            .clip(CircleShape)
            .background(background)
            .hoverable(interactionSource = interactionSource, enabled = enabled)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .testTag("pin-key-$digit"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = digit,
            style = profileTextStyle(
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Medium,
                color = colors.teks,
                tabularNumbers = true,
            ),
        )
    }
}

@Composable
private fun ProfileBackspaceKey(
    enabled: Boolean,
    colors: DagaraColorTokens,
    onBackspaceClick: () -> Unit,
    onClearAllClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val latestBackspace by rememberUpdatedState(onBackspaceClick)
    val latestClearAll by rememberUpdatedState(onClearAllClick)

    val background = when {
        isPressed -> colors.avatar
        isHovered -> colors.tombolAngkaSorot
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(width = ProfileDimens.pinKeyWidth, height = ProfileDimens.pinKeyHeight)
            .clip(CircleShape)
            .background(background)
            .hoverable(interactionSource = interactionSource, enabled = enabled)
            .semantics {
                role = Role.Button
                contentDescription = "Hapus"
                onClick(label = "Hapus satu angka") {
                    if (enabled) latestBackspace()
                    true
                }
                onLongClick(label = "Hapus semua angka") {
                    if (enabled) latestClearAll()
                    true
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                coroutineScope {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var longPressed = false
                        val longPressJob = launch {
                            delay(PIN_LONG_PRESS_CLEAR_MS)
                            longPressed = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestClearAll()
                        }
                        val up = waitForUpOrCancellation()
                        longPressJob.cancel()
                        if (up != null && !longPressed) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestBackspace()
                        }
                    }
                }
            }
            .testTag("pin-key-backspace"),
        contentAlignment = Alignment.Center,
    ) {
        val outlinePath = remember {
            PathParser().parsePathString(
                "M10.2,6.5 H22 A2.5,2.5 0 0,1 24.5,9 V19 A2.5,2.5 0 0,1 22,21.5 H10.2 A2,2 0 0,1 8.7,20.8 L3.5,14 L8.7,7.2 A2,2 0 0,1 10.2,6.5 Z"
            ).toPath()
        }
        val crossPath1 = remember {
            PathParser().parsePathString("M13.5,11 L19.5,17").toPath()
        }
        val crossPath2 = remember {
            PathParser().parsePathString("M19.5,11 L13.5,17").toPath()
        }
        Canvas(modifier = Modifier.size(28.dp)) {
            val scale = size.width / 28f
            val stroke = Stroke(width = 1.6f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
            withTransform({ scale(scale, scale) }) {
                drawPath(outlinePath, color = colors.teks, style = stroke)
                drawPath(crossPath1, color = colors.teks, style = stroke)
                drawPath(crossPath2, color = colors.teks, style = stroke)
            }
        }
    }
}
