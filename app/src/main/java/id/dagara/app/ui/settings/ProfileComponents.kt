package id.dagara.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import id.dagara.app.ui.components.window.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.ui.checkout.components.LocalUncertainOrders
import id.dagara.app.ui.checkout.components.UncertainOrdersReminder
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.PlusJakartaSans
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay

internal object ProfileDimens {
    val hpBreakpoint = 600.dp
    val tabletLandscapeBreakpoint = 1000.dp

    val headerHeightPhone = 56.dp
    val headerHeightTablet = 64.dp
    val backButtonSize = 44.dp
    val backButtonCorner = 12.dp

    val phoneHorizontalPadding = 16.dp
    val tabletHorizontalPadding = 32.dp
    val bottomPadding = 40.dp
    val portraitMaxWidth = 600.dp
    val landscapeMaxWidth = 960.dp
    val landscapeLeftColWidth = 340.dp
    val landscapeColumnGap = 24.dp
    val editProfileTabletMaxWidth = 480.dp

    val cardRadius = 12.dp
    val avatarDetailSize = 56.dp
    val avatarEditSize = 80.dp

    val accountRowMinHeight = 52.dp
    val securityRowMinHeight = 60.dp
    val logoutRowMinHeight = 52.dp

    val fieldHeight = 48.dp
    val fieldCorner = 10.dp
    val buttonHeight = 48.dp
    val buttonCorner = 10.dp

    val sheetPhoneTopCorner = 24.dp
    val sheetTabletDialogWidth = 440.dp
    val sheetTabletDialogCorner = 20.dp
    val confirmDialogMaxWidth = 340.dp
    val confirmDialogCorner = 20.dp

    val pinDotSize = 14.dp
    val pinDotSpacing = 16.dp
    val pinKeyWidth = 72.dp
    val pinKeyHeight = 64.dp
    val pinKeyVerticalGap = 8.dp
    val pinKeyHorizontalGap = 28.dp
}

internal enum class ProfileToastTone {
    SUCCESS,
    INFO,
}

@Immutable
internal data class ProfileToastState(
    val id: Long,
    val message: String,
    val tone: ProfileToastTone = ProfileToastTone.INFO,
)

@Immutable
internal data class ProfileScreenUiModel(
    val userName: String = "Pemilik Toko",
    val role: String = "OWNER",
    val email: String? = null,
    val username: String? = null,
    val userId: String = "OWN-001",
    val storeName: String = "",
) {
    val isOwner: Boolean
        get() = role.trim().equals("OWNER", ignoreCase = true)

    val roleDisplayLabel: String
        get() = formatProfileRoleLabel(role)

    val identitySubtitle: String
        get() = if (isOwner) {
            email?.trim().orEmpty()
        } else {
            val cleanUsername = username?.trim()?.removePrefix("@").orEmpty()
            if (cleanUsername.isNotEmpty()) "@$cleanUsername" else ""
        }

    val initials: String
        get() = formatProfileInitials(userName)
}

internal fun profileTextStyle(
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    tabularNumbers: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = PlusJakartaSans,
    fontSize = fontSize,
    lineHeight = lineHeight,
    fontWeight = fontWeight,
    color = color,
    letterSpacing = letterSpacing,
    fontFeatureSettings = if (tabularNumbers) "tnum" else null,
)

internal fun formatProfileRoleLabel(role: String?): String = when (role?.trim()?.uppercase(Locale.ROOT)) {
    "OWNER" -> "Pemilik"
    "KASIR" -> "Kasir"
    else -> "Kasir"
}

internal fun formatProfileInitials(name: String): String {
    val words = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase(Locale.ROOT)
        words.size == 1 -> words[0].take(2).uppercase(Locale.ROOT)
        else -> "PT"
    }
}

internal fun formatShortProfileUserId(
    rawId: String?,
    role: String?,
    username: String? = null,
): String {
    val trimmed = rawId?.trim().orEmpty()
    val shortCodeRegex = Regex("^[A-Za-z]{2,5}-\\d{2,6}$")
    if (trimmed.matches(shortCodeRegex)) {
        return trimmed.uppercase(Locale.ROOT)
    }
    if (trimmed.isNotEmpty() && trimmed.length <= 12 && !trimmed.contains('-')) {
        return trimmed
    }
    val prefix = when (role?.trim()?.lowercase(Locale.ROOT)) {
        "owner" -> "OWN"
        else -> "KSR"
    }
    val digits = trimmed.filter(Char::isDigit)
    val suffix = if (digits.length >= 3) {
        digits.takeLast(3)
    } else {
        val seed = (trimmed.ifEmpty { username?.trim().orEmpty() }).ifEmpty { "001" }
        val num = if (digits.isNotEmpty()) digits.toIntOrNull() ?: 1 else (abs(seed.hashCode()) % 900) + 100
        num.toString().padStart(3, '0').takeLast(3)
    }
    return "$prefix-$suffix"
}

internal fun resolveProfileStoreName(candidate: String?): String? {
    val trimmed = candidate?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.equals("TB TERMINAL", ignoreCase = true)) {
        return null
    }
    return trimmed
}

@Composable
internal fun rememberProfileReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReduceMotionEnabled(context) }
}

@Composable
internal fun ProfileTopHeader(
    title: String,
    isTablet: Boolean,
    isScrolled: Boolean,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTestTag: String = "profile-back-btn",
    titleTestTag: String = "profile-header-title",
) {
    Surface(
        color = colors.headerSidebarBilahBawah,
        shadowElevation = if (isScrolled) 4.dp else 0.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(if (isTablet) ProfileDimens.headerHeightTablet else ProfileDimens.headerHeightPhone)
                    .padding(
                        start = if (isTablet) 12.dp else 6.dp,
                        end = if (isTablet) 16.dp else 8.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(ProfileDimens.backButtonCorner))
                        .clickable(
                            role = Role.Button,
                            onClick = onBack,
                        )
                        .testTag(backTestTag),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Kembali",
                        tint = colors.teks,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    text = title,
                    style = profileTextStyle(
                        fontSize = if (isTablet) 20.sp else 17.sp,
                        lineHeight = if (isTablet) 28.sp else 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .semantics { heading() }
                        .testTag(titleTestTag),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.garisHeader),
            )
        }
    }
}

@Composable
internal fun ProfileAvatarCircle(
    initials: String,
    size: Dp,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.avatar),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = profileTextStyle(
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.Bold,
                color = colors.teks,
                letterSpacing = 0.01.em,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun ProfileToastBanner(
    toast: ProfileToastState?,
    onDismiss: () -> Unit,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    testTag: String = "profile-toast",
) {
    LaunchedEffect(toast?.id) {
        if (toast != null) {
            delay(2_400L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = toast != null,
        enter = if (reduceMotion) {
            fadeIn(tween(0))
        } else {
            fadeIn(tween(150)) + slideInVertically(tween(150)) { -it / 2 }
        },
        exit = if (reduceMotion) {
            fadeOut(tween(0))
        } else {
            fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 2 }
        },
        modifier = modifier,
    ) {
        val current = toast ?: return@AnimatedVisibility
        val iconTint = if (current.tone == ProfileToastTone.SUCCESS) {
            colors.toastIkonSukses
        } else {
            colors.teksToast.copy(alpha = 0.7f)
        }
        Surface(
            color = colors.toast,
            shape = RoundedCornerShape(10.dp),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(testTag),
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, top = 10.dp, end = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (current.tone == ProfileToastTone.SUCCESS) {
                        Icons.Outlined.Check
                    } else {
                        Icons.Outlined.Info
                    },
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = current.message,
                    style = profileTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.teksToast,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun ProfileErrorMessageRow(
    message: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Assertive }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = colors.salah,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Text(
            text = message,
            style = profileTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = colors.salah,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun ProfileFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    helperText: String? = null,
    helperAnnotated: AnnotatedString? = null,
    errorMessage: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null,
    trailingHeaderAction: (@Composable () -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    fieldTestTag: String? = null,
    clearTestTag: String? = null,
    eyeTestTag: String? = null,
    errorTestTag: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val hasError = !errorMessage.isNullOrBlank()

    val borderColor = when {
        hasError -> colors.salah
        isFocused && enabled && !readOnly -> colors.fokus
        else -> colors.garisKolom
    }
    val containerColor = if (enabled && !readOnly) {
        colors.permukaan
    } else {
        colors.hover
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = profileTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.teks,
                ),
            )
            trailingHeaderAction?.invoke()
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ProfileDimens.fieldHeight)
                .clip(RoundedCornerShape(ProfileDimens.fieldCorner))
                .background(containerColor)
                .border(
                    width = 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(ProfileDimens.fieldCorner),
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled && !readOnly,
                readOnly = readOnly,
                singleLine = true,
                interactionSource = interactionSource,
                textStyle = profileTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled && !readOnly) colors.teks else colors.teksKedua,
                ),
                cursorBrush = SolidColor(colors.fokus),
                visualTransformation = if (isPassword && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = if (isPassword || (isFocused && value.isNotEmpty())) 4.dp else 14.dp)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .then(if (fieldTestTag != null) Modifier.testTag(fieldTestTag) else Modifier),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(
                                text = placeholder,
                                style = profileTextStyle(
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.teksContoh,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                },
            )

            if (isPassword && onTogglePasswordVisibility != null) {
                Box(
                    modifier = Modifier
                        .padding(end = 3.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            enabled = enabled,
                            role = Role.Button,
                            onClick = onTogglePasswordVisibility,
                        )
                        .semantics {
                            contentDescription = if (passwordVisible) {
                                "Sembunyikan kata sandi"
                            } else {
                                "Tampilkan kata sandi"
                            }
                        }
                        .then(if (eyeTestTag != null) Modifier.testTag(eyeTestTag) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (passwordVisible) {
                            Icons.Outlined.VisibilityOff
                        } else {
                            Icons.Outlined.Visibility
                        },
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else if (enabled && !readOnly && isFocused && value.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .padding(end = 3.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            role = Role.Button,
                            onClick = { onValueChange("") },
                        )
                        .semantics { contentDescription = "Hapus isi" }
                        .then(if (clearTestTag != null) Modifier.testTag(clearTestTag) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = colors.teksKedua,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (hasError) {
            Spacer(modifier = Modifier.height(6.dp))
            ProfileErrorMessageRow(
                message = errorMessage.orEmpty(),
                colors = colors,
                testTag = errorTestTag,
            )
        } else if (helperAnnotated != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = helperAnnotated,
                style = profileTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.teksKedua,
                ),
            )
        } else if (!helperText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = helperText,
                style = profileTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.teksKedua,
                ),
            )
        }
    }
}

@Composable
internal fun ProfilePrimaryButton(
    text: String,
    loadingText: String,
    isLoading: Boolean,
    enabled: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    accentColor: Color = colors.tombol,
    accentPressedColor: Color = colors.tombolTekan,
    onAccentColor: Color = colors.teksTombol,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val isButtonEnabled = enabled && !isLoading
    val disabledBg = if (colors.isDark) colors.avatar else colors.garis
    val disabledText = colors.teksContoh

    val containerColor = when {
        !enabled && !isLoading -> disabledBg
        isPressed -> accentPressedColor
        else -> accentColor
    }
    val contentColor = when {
        !enabled && !isLoading -> disabledText
        else -> onAccentColor
    }

    Button(
        onClick = onClick,
        enabled = isButtonEnabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(ProfileDimens.buttonCorner),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = if (isLoading) accentColor.copy(alpha = 0.92f) else disabledBg,
            disabledContentColor = if (isLoading) onAccentColor else disabledText,
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(ProfileDimens.buttonHeight)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = onAccentColor,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = loadingText,
                style = profileTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = onAccentColor,
                ),
                maxLines = 1,
            )
        } else {
            Text(
                text = text,
                style = profileTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ProfileConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String?,
    dismissLabel: String,
    isDanger: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    warningContent: (@Composable () -> Unit)? = null,
    isBusy: Boolean = false,
    dialogTestTag: String = "profile-confirm-dialog",
    dismissTestTag: String = "profile-confirm-cancel",
    confirmTestTag: String = "profile-confirm-accept",
    /** Isi dengan bagian tebal (mis. nama); menggantikan [message] bila diisi. */
    annotatedMessage: AnnotatedString? = null,
    /** Spinner di tombol konfirmasi selama [isBusy]. */
    showConfirmSpinner: Boolean = false,
) {
    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            color = colors.permukaan,
            shape = RoundedCornerShape(ProfileDimens.confirmDialogCorner),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier
                .widthIn(max = ProfileDimens.confirmDialogMaxWidth)
                .fillMaxWidth()
                .testTag(dialogTestTag),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = title,
                    style = profileTextStyle(
                        fontSize = 18.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.teks,
                    ),
                )
                Spacer(modifier = Modifier.height(8.dp))
                val messageStyle = profileTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = colors.teksKedua,
                )
                if (annotatedMessage != null) {
                    Text(text = annotatedMessage, style = messageStyle)
                } else {
                    Text(text = message, style = messageStyle)
                }
                if (warningContent != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    warningContent()
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(ProfileDimens.buttonCorner),
                        border = BorderStroke(1.dp, colors.garisHeader),
                        modifier = Modifier
                            .weight(1f)
                            .height(ProfileDimens.buttonHeight)
                            .testTag(dismissTestTag),
                    ) {
                        Text(
                            text = dismissLabel,
                            style = profileTextStyle(
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teks,
                            ),
                            maxLines = 1,
                        )
                    }
                    if (confirmLabel != null) {
                        val btnContainer = if (isDanger) colors.merah else colors.tombol
                        val btnContent = if (isDanger) {
                            if (colors.isDark) colors.teksTombol else Color.White
                        } else {
                            colors.teksTombol
                        }
                        val spinning = isBusy && showConfirmSpinner
                        Button(
                            onClick = onConfirm,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(ProfileDimens.buttonCorner),
                            colors = if (spinning) {
                                ButtonDefaults.buttonColors(
                                    containerColor = btnContainer,
                                    contentColor = btnContent,
                                    disabledContainerColor = btnContainer.copy(alpha = 0.92f),
                                    disabledContentColor = btnContent,
                                )
                            } else {
                                ButtonDefaults.buttonColors(
                                    containerColor = btnContainer,
                                    contentColor = btnContent,
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(ProfileDimens.buttonHeight)
                                .testTag(confirmTestTag),
                        ) {
                            if (spinning) {
                                CircularProgressIndicator(
                                    color = btnContent,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Text(
                                    text = confirmLabel,
                                    style = profileTextStyle(
                                        fontSize = 15.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = btnContent,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileLogoutConfirmDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    colors: DagaraColorTokens,
    hasActiveShift: Boolean = false,
    unsyncedDataCount: Int = 0,
    warningMessage: String? = null,
) {
    val hasNotes = hasActiveShift || unsyncedDataCount > 0 || !warningMessage.isNullOrBlank()
    val hasWarnings = hasNotes || LocalUncertainOrders.current.count > 0
    ProfileConfirmDialog(
        title = "Keluar dari akun?",
        message = "Kamu perlu masuk lagi untuk memakai Dagara di perangkat ini.",
        confirmLabel = if (hasWarnings) "Tetap keluar" else "Keluar",
        dismissLabel = "Batal",
        isDanger = true,
        isBusy = isBusy,
        colors = colors,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        dialogTestTag = "profile-logout-dialog",
        dismissTestTag = "profile-logout-cancel",
        confirmTestTag = "account-confirm-logout",
        warningContent = if (hasWarnings) {
            {
                UncertainOrdersReminder(onLeave = onDismiss)
                if (hasNotes && LocalUncertainOrders.current.count > 0) Spacer(modifier = Modifier.height(8.dp))
                if (hasNotes) Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.latarKuning)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (hasActiveShift) {
                        Text(
                            text = "• Shift kasir saat ini masih aktif. Tutup shift lebih dulu bila sudah selesai.",
                            style = profileTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.teksPeringatan,
                            ),
                        )
                    }
                    if (unsyncedDataCount > 0) {
                        Text(
                            text = "• Ada $unsyncedDataCount data belum terkirim. Data tetap tersimpan aman di perangkat ini.",
                            style = profileTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.teksPeringatan,
                            ),
                        )
                    }
                    if (!warningMessage.isNullOrBlank()) {
                        Text(
                            text = warningMessage,
                            style = profileTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.teksPeringatan,
                            ),
                        )
                    }
                }
            }
        } else {
            null
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileModalSheetOrDialog(
    isTablet: Boolean,
    dismissEnabled: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    testTag: String,
    tabletBottomPadding: Dp = 28.dp,
    content: @Composable () -> Unit,
) {
    if (isTablet) {
        Dialog(
            onDismissRequest = { if (dismissEnabled) onDismiss() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.lapisanGelap)
                    .clickable(
                        enabled = dismissEnabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = colors.permukaan,
                    shape = RoundedCornerShape(ProfileDimens.sheetTabletDialogCorner),
                    border = BorderStroke(1.dp, colors.garis),
                    modifier = Modifier
                        .width(ProfileDimens.sheetTabletDialogWidth)
                        .shadow(20.dp, RoundedCornerShape(ProfileDimens.sheetTabletDialogCorner))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .imePadding()
                        .testTag(testTag),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = tabletBottomPadding),
                    ) {
                        content()
                    }
                }
            }
        }
    } else {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (dismissEnabled) onDismiss() },
            sheetState = sheetState,
            shape = RoundedCornerShape(
                topStart = ProfileDimens.sheetPhoneTopCorner,
                topEnd = ProfileDimens.sheetPhoneTopCorner,
            ),
            containerColor = colors.permukaan,
            tonalElevation = 0.dp,
            scrimColor = colors.lapisanGelap,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp, bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.garisHeader),
                )
            },
            modifier = Modifier.testTag(testTag),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, bottom = 34.dp),
            ) {
                content()
            }
        }
    }
}
