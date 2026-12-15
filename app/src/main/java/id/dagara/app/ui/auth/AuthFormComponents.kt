package id.dagara.app.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowCompat
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.R
import id.dagara.app.ui.common.AppBranding
import id.dagara.app.ui.components.notifications.isReduceMotionEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

internal enum class LoginToastTone {
    SUCCESS,
    INFO,
}

internal data class LoginToastMessage(
    val id: Long,
    val message: String,
    val tone: LoginToastTone = LoginToastTone.INFO,
)

@Composable
internal fun rememberAuthReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReduceMotionEnabled(context) }
}

@Immutable
internal data class AuthScrollViewportInfo(
    val isScrollActive: Boolean = false,
    val viewportHeightPx: Int = 0,
)

internal val LocalAuthScrollViewportInfo = compositionLocalOf { AuthScrollViewportInfo() }

/**
 * Wadah adaptif untuk layar Login dan Lupa Kata Sandi:
 * - HP (< 600dp): satu kolom tanpa panel merek, tepi 24dp, atas 16dp di bawah status bar, bawah 30dp.
 * - Tablet tegak (>= 600dp, portrait): pita hijau 33% di atas, formulir maks 440dp di tengah.
 * - Tablet mendatar (>= 600dp, landscape): panel hijau 46% di kiri, formulir maks 400dp di kanan tengah vertikal.
 *
 * Tata letak tetap (tanpa verticalScroll maupun overscroll) saat konten muat dalam tinggi layar;
 * scroll hanya aktif saat papan ketik terbuka atau tinggi tersedia lebih kecil dari konten.
 */
@Composable
internal fun AuthAdaptiveBrandLayout(
    brandHeadline: String,
    colors: LoginColorTokens,
    toast: LoginToastMessage?,
    onDismissToast: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    footerContent: (@Composable () -> Unit)? = null,
    formContent: @Composable ColumnScope.(isTablet: Boolean) -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar)
    ) {
        val isTablet = maxWidth >= LoginDimens.batasTablet
        val isLandscapeTablet = isTablet && maxWidth > maxHeight
        val isPortraitTablet = isTablet && !isLandscapeTablet

        AuthSystemBarAppearance(
            lightStatusBars = !colors.isDark && !isPortraitTablet,
            lightNavigationBars = !colors.isDark,
        )

        when {
            isLandscapeTablet -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    AuthBrandPanel(
                        headline = brandHeadline,
                        isPortraitBand = false,
                        colors = colors,
                        modifier = Modifier
                            .fillMaxWidth(LoginDimens.PANEL_MEREK_MENDATAR_FRACTION)
                            .fillMaxHeight(),
                    )
                    AuthTabletFormPane(
                        maxFormWidth = LoginDimens.lebarFormulirTabletMendatar,
                        horizontalPadding = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding(),
                        footerContent = footerContent,
                        formContent = formContent,
                    )
                }
            }

            isPortraitTablet -> {
                val bandHeight = (maxHeight * LoginDimens.PITA_MEREK_TEGAK_FRACTION)
                    .coerceAtLeast(180.dp)
                Column(modifier = Modifier.fillMaxSize()) {
                    AuthBrandPanel(
                        headline = brandHeadline,
                        isPortraitBand = true,
                        colors = colors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bandHeight),
                    )
                    AuthTabletFormPane(
                        maxFormWidth = LoginDimens.lebarFormulirTabletTegak,
                        horizontalPadding = 32.dp,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding(),
                        footerContent = footerContent,
                        formContent = formContent,
                    )
                }
            }

            else -> {
                AuthConditionalScrollContainer(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding(),
                    centerContentWhenFits = false,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = LoginDimens.tepiHP,
                                top = 16.dp,
                                end = LoginDimens.tepiHP,
                                bottom = 30.dp,
                            ),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            formContent(false)
                        }
                        footerContent?.invoke()
                    }
                }
            }
        }

        LoginFloatingToast(
            toast = toast,
            isTablet = isTablet,
            colors = colors,
            reduceMotion = reduceMotion,
            onDismiss = onDismissToast,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun AuthTabletFormPane(
    maxFormWidth: Dp,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
    footerContent: (@Composable () -> Unit)? = null,
    formContent: @Composable ColumnScope.(isTablet: Boolean) -> Unit,
) {
    AuthConditionalScrollContainer(
        modifier = modifier,
        centerContentWhenFits = true,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 32.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = maxFormWidth)
                    .fillMaxWidth(),
            ) {
                formContent(true)
                footerContent?.invoke()
            }
        }
    }
}

@Composable
internal fun AuthConditionalScrollContainer(
    modifier: Modifier = Modifier,
    centerContentWhenFits: Boolean = false,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val overscrollEffect = rememberOverscrollEffect()
    var contentOverflows by remember { mutableStateOf(false) }
    val isScrollActive = isImeVisible || contentOverflows

    LaunchedEffect(isScrollActive) {
        if (!isScrollActive && scrollState.value != 0) {
            scrollState.scrollTo(0)
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val viewportHeightPx = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE
        val scrollModifier = if (isScrollActive) {
            Modifier.verticalScroll(
                state = scrollState,
                overscrollEffect = if (contentOverflows) overscrollEffect else null,
                enabled = true,
            )
        } else {
            Modifier
        }

        val viewportInfo = remember(isScrollActive, viewportHeightPx) {
            AuthScrollViewportInfo(
                isScrollActive = isScrollActive,
                viewportHeightPx = if (viewportHeightPx < Int.MAX_VALUE) viewportHeightPx else 0,
            )
        }

        CompositionLocalProvider(LocalAuthScrollViewportInfo provides viewportInfo) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("auth-scroll-container")
                    .then(scrollModifier),
            ) {
                Layout(
                    modifier = Modifier.fillMaxWidth(),
                    content = content,
                ) { measurables, childConstraints ->
                    val boundedViewport = viewportHeightPx < Int.MAX_VALUE
                    val measureConstraints = if (centerContentWhenFits || !boundedViewport) {
                        childConstraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
                    } else {
                        childConstraints.copy(minHeight = viewportHeightPx, maxHeight = Constraints.Infinity)
                    }
                    val placeables = measurables.map { it.measure(measureConstraints) }
                    val measuredHeight = placeables.maxOfOrNull { it.height } ?: 0
                    val overflows = boundedViewport && measuredHeight > viewportHeightPx
                    if (contentOverflows != overflows) {
                        contentOverflows = overflows
                    }

                    val layoutHeight = when {
                        !boundedViewport -> measuredHeight
                        isScrollActive -> maxOf(measuredHeight, viewportHeightPx)
                        else -> minOf(maxOf(measuredHeight, viewportHeightPx), childConstraints.maxHeight)
                    }
                    val layoutWidth = (placeables.maxOfOrNull { it.width } ?: childConstraints.minWidth)
                        .coerceIn(childConstraints.minWidth, childConstraints.maxWidth)

                    layout(width = layoutWidth, height = layoutHeight) {
                        val yOffset = if (centerContentWhenFits && boundedViewport && measuredHeight < viewportHeightPx) {
                            (viewportHeightPx - measuredHeight) / 2
                        } else {
                            0
                        }
                        placeables.forEach { placeable ->
                            placeable.placeRelative(0, yOffset)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AuthPageHeader(
    title: String,
    isTablet: Boolean,
    colors: LoginColorTokens,
    modifier: Modifier = Modifier,
    subtitleContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = loginTextStyle(
                    fontSize = if (isTablet) 32.sp else 28.sp,
                    lineHeight = if (isTablet) 40.sp else 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                    letterSpacing = (-0.02).em,
                ),
            )
            if (subtitleContent != null) {
                Spacer(modifier = Modifier.height(4.dp))
                subtitleContent()
            }
        }

        if (!isTablet) {
            Image(
                painter = painterResource(id = R.drawable.dagara_ikon_aplikasi),
                contentDescription = AppBranding.PRODUCT_NAME,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("login-app-icon"),
            )
        }
    }
}

@Composable
internal fun LoginRoleSelector(
    selectedMode: LoginMode,
    enabled: Boolean,
    colors: LoginColorTokens,
    reduceMotion: Boolean,
    onModeSelected: (LoginMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillEasing = remember { CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f) }
    val trackPadding = 4.dp
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(LoginDimens.tinggiPilihanPeran)
            .clip(CircleShape)
            .background(colors.jalurPeran)
            .border(
                width = 1.dp,
                color = if (colors.isDark) Color.White.copy(alpha = 0.05f) else colors.teks.copy(alpha = 0.06f),
                shape = CircleShape,
            )
            .padding(trackPadding)
    ) {
        val segmentWidth = maxWidth / 2f
        val targetOffset = if (selectedMode == LoginMode.CASHIER) segmentWidth else 0.dp
        val pillOffset by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = tween(
                durationMillis = if (reduceMotion) 0 else 260,
                easing = pillEasing,
            ),
            label = "role_pill_offset",
        )

        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .then(
                    if (!colors.isDark) {
                        Modifier.shadow(elevation = 2.dp, shape = CircleShape, clip = false)
                    } else {
                        Modifier.border(1.dp, Color.White.copy(alpha = 0.06f), CircleShape)
                    }
                )
                .clip(CircleShape)
                .background(colors.pilPeran)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            RoleTabButton(
                label = "Pemilik",
                isSelected = selectedMode == LoginMode.OWNER,
                enabled = enabled,
                colors = colors,
                isOwnerIcon = true,
                onClick = { onModeSelected(LoginMode.OWNER) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("login-mode-owner"),
            )
            RoleTabButton(
                label = "Kasir",
                isSelected = selectedMode == LoginMode.CASHIER,
                enabled = enabled,
                colors = colors,
                isOwnerIcon = false,
                onClick = { onModeSelected(LoginMode.CASHIER) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("login-mode-cashier"),
            )
        }
    }
}

@Composable
private fun RoleTabButton(
    label: String,
    isSelected: Boolean,
    enabled: Boolean,
    colors: LoginColorTokens,
    isOwnerIcon: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (isSelected) colors.teks else colors.teksKedua
    Row(
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { selected = isSelected },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isOwnerIcon) {
            OwnerRoleIcon(color = contentColor)
        } else {
            CashierRoleIcon(color = contentColor)
        }
        Text(
            text = label,
            style = loginTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
            ),
        )
    }
}

@Composable
internal fun LoginInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    errorMessage: String?,
    enabled: Boolean,
    colors: LoginColorTokens,
    reduceMotion: Boolean,
    contentType: ContentType,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    testTag: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null,
    showCapsLockWarning: Boolean = false,
    onCapsLockStateChanged: ((Boolean) -> Unit)? = null,
    hintText: String? = null,
    toggleTestTag: String = "${testTag}-toggle",
    bringIntoViewBottomExtra: Dp = 16.dp,
) {
    var isFocused by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val localFocusRequester = remember { FocusRequester() }
    val effectiveFocusRequester = focusRequester ?: localFocusRequester
    val hasError = !errorMessage.isNullOrBlank()
    val scrollViewportInfo = LocalAuthScrollViewportInfo.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val currentExtraBottomPx by rememberUpdatedState(with(density) { bringIntoViewBottomExtra.toPx() })

    LaunchedEffect(isFocused, scrollViewportInfo.isScrollActive) {
        if (!isFocused || !scrollViewportInfo.isScrollActive) return@LaunchedEffect
        snapshotFlow {
            Triple(scrollViewportInfo.viewportHeightPx, fieldSize, currentExtraBottomPx)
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

    val targetBorderColor = when {
        hasError -> colors.salah
        isFocused -> colors.fokus
        isHovered -> colors.garisHover
        else -> colors.garis
    }
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
        label = "login_field_border",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { fieldSize = it }
            .bringIntoViewRequester(bringIntoViewRequester),
    ) {
        Text(
            text = label,
            style = loginTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = colors.teks,
            ),
        )
        Spacer(modifier = Modifier.height(LoginDimens.jarakLabelKeKolom))

        val endPadding = if (isPassword && onTogglePasswordVisibility != null) 46.dp else 14.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(LoginDimens.tinggiKolom)
                .alpha(if (enabled) 1f else 0.6f)
                .clip(RoundedCornerShape(LoginDimens.sudutKolom))
                .background(colors.permukaan)
                .border(
                    width = LoginDimens.garisKolom,
                    color = borderColor,
                    shape = RoundedCornerShape(LoginDimens.sudutKolom),
                )
                .hoverable(interactionSource = interactionSource, enabled = enabled),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                enabled = enabled,
                readOnly = !enabled,
                visualTransformation = if (isPassword && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                textStyle = loginTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.teks,
                ),
                cursorBrush = SolidColor(if (hasError) colors.salah else colors.fokus),
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(effectiveFocusRequester)
                    .onFocusChanged { focusState ->
                        isFocused = focusState.isFocused
                        if (wasFocused && !focusState.isFocused) {
                            onCapsLockStateChanged?.invoke(false)
                        }
                        wasFocused = focusState.isFocused
                    }
                    .onPreviewKeyEvent { keyEvent ->
                        if (onCapsLockStateChanged != null) {
                            onCapsLockStateChanged(keyEvent.nativeKeyEvent.isCapsLockOn)
                        }
                        false
                    }
                    .semantics {
                        this.contentType = contentType
                        if (hasError) {
                            error(errorMessage.orEmpty())
                        }
                    }
                    .testTag(testTag),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 14.dp, end = endPadding),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(
                                text = placeholder,
                                style = loginTextStyle(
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
                val toggleDescription = if (passwordVisible) {
                    "Sembunyikan kata sandi"
                } else {
                    "Tampilkan kata sandi"
                }
                val eyeInteraction = remember { MutableInteractionSource() }
                val eyeHovered by eyeInteraction.collectIsHoveredAsState()
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 2.dp)
                        .size(width = 44.dp, height = 48.dp)
                        .clickable(
                            enabled = enabled,
                            interactionSource = eyeInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onTogglePasswordVisibility,
                        )
                        .semantics { contentDescription = toggleDescription }
                        .testTag(toggleTestTag),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (eyeHovered) colors.jalurPeran else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        PasswordEyeIcon(
                            visible = passwordVisible,
                            color = colors.teksKedua,
                        )
                    }
                }
            }
        }

        if (hasError) {
            Spacer(modifier = Modifier.height(6.dp))
            LoginMessageRow(
                message = errorMessage.orEmpty(),
                color = colors.salah,
                isCapsLockIcon = false,
                testTag = "${testTag}-error",
            )
        } else if (!hintText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = hintText,
                style = loginTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.teksKedua,
                ),
            )
        }

        if (showCapsLockWarning) {
            Spacer(modifier = Modifier.height(6.dp))
            LoginMessageRow(
                message = "Caps Lock menyala",
                color = colors.teksPeringatan,
                isCapsLockIcon = true,
                testTag = "${testTag}-capslock",
            )
        }
    }
}

@Composable
internal fun LoginMessageRow(
    message: String,
    color: Color,
    isCapsLockIcon: Boolean = false,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier.size(LoginDimens.kotakIkonPesan),
            contentAlignment = Alignment.Center,
        ) {
            if (isCapsLockIcon) {
                CapsLockStrokeIcon(color = color)
            } else {
                WarningStrokeIcon(color = color)
            }
        }
        Text(
            text = message,
            style = loginTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = color,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun LoginPrimaryButton(
    text: String,
    isLoading: Boolean,
    loadingText: String,
    isSuccess: Boolean,
    successText: String,
    colors: LoginColorTokens,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val buttonColor by animateColorAsState(
        targetValue = if (isPressed && !isLoading) colors.tombolTekan else colors.tombol,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
        label = "login_primary_btn_bg",
    )

    val labelText = when {
        isLoading -> loadingText
        isSuccess -> successText
        else -> text
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(LoginDimens.tinggiTombol)
            .alpha(if (isLoading) 0.92f else 1f)
            .clip(RoundedCornerShape(LoginDimens.sudutTombol))
            .background(buttonColor)
            .clickable(
                enabled = !isLoading && !isSuccess,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.teksTombol,
                    strokeWidth = 2.5.dp,
                )
            } else if (isSuccess) {
                CheckStrokeIcon(
                    color = colors.teksTombol,
                    size = 20.dp,
                    strokeWidth = 2.4f,
                )
            }
            Text(
                text = labelText,
                style = loginTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teksTombol,
                ),
            )
        }
    }
}

@Composable
internal fun LoginFloatingToast(
    toast: LoginToastMessage?,
    isTablet: Boolean,
    colors: LoginColorTokens,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(toast?.id) {
        if (toast != null) {
            delay(2_400L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = toast != null,
        enter = fadeIn(tween(durationMillis = if (reduceMotion) 0 else 150)),
        exit = fadeOut(tween(durationMillis = if (reduceMotion) 0 else 150)),
        modifier = modifier
            .statusBarsPadding()
            .padding(
                top = if (isTablet) 24.dp else 56.dp,
                start = 16.dp,
                end = 16.dp,
            ),
    ) {
        val current = toast ?: return@AnimatedVisibility
        val iconColor = when {
            current.tone == LoginToastTone.SUCCESS && !colors.isDark -> Color(0xFF8FD1B3)
            current.tone == LoginToastTone.SUCCESS && colors.isDark -> Color(0xFF1F6B52)
            else -> colors.teksToast.copy(alpha = 0.7f)
        }
        Row(
            modifier = Modifier
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(LoginDimens.sudutToast),
                    clip = false,
                )
                .clip(RoundedCornerShape(LoginDimens.sudutToast))
                .background(colors.toast)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("login-toast"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (current.tone == LoginToastTone.SUCCESS) {
                CheckStrokeIcon(color = iconColor, size = 16.dp, strokeWidth = 2f)
            } else {
                InfoStrokeIcon(color = iconColor, size = 16.dp)
            }
            Text(
                text = current.message,
                style = loginTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.teksToast,
                ),
            )
        }
    }
}

@Composable
internal fun WarningStrokeIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    // SPESIFIKASI.md: lingkaran r 9.25, garis tanda seru y 7.25..12.5, titik r 1.15 di y 16.1 (viewBox 24), garis 1.5
    Canvas(modifier = modifier.size(LoginDimens.ikonPesan)) {
        val scale = size.width / 24f
        val stroke = Stroke(
            width = 1.5f * scale,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawCircle(
                color = color,
                radius = 9.25f,
                center = Offset(12f, 12f),
                style = stroke,
            )
            drawLine(
                color = color,
                start = Offset(12f, 7.25f),
                end = Offset(12f, 12.5f),
                strokeWidth = 1.5f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = color,
                radius = 1.15f,
                center = Offset(12f, 16.1f),
            )
        }
    }
}

@Composable
private fun CapsLockStrokeIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val arrowPath = remember { PathParser().parsePathString("M12 4L4 12h4v4h8v-4h4Z").toPath() }
    Canvas(modifier = modifier.size(LoginDimens.ikonPesan)) {
        val scale = size.width / 24f
        val stroke = Stroke(
            width = 1.8f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = arrowPath, color = color, style = stroke)
            drawLine(
                color = color,
                start = Offset(8f, 20f),
                end = Offset(16f, 20f),
                strokeWidth = 1.8f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
internal fun CheckStrokeIcon(
    color: Color,
    size: Dp = 20.dp,
    strokeWidth: Float = 2.4f,
    modifier: Modifier = Modifier,
) {
    val path = remember { PathParser().parsePathString("M5 12.5L9.5 17L19 7.5").toPath() }
    Canvas(modifier = modifier.size(size)) {
        val scale = this.size.width / 24f
        val stroke = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(path = path, color = color, style = stroke)
        }
    }
}

@Composable
private fun InfoStrokeIcon(
    color: Color,
    size: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val scale = this.size.width / 24f
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawLine(
                color = color,
                start = Offset(12f, 11f),
                end = Offset(12f, 17f),
                strokeWidth = 2f,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = color,
                radius = 1.2f,
                center = Offset(12f, 7.5f),
            )
        }
    }
}

@Composable
private fun OwnerRoleIcon(color: Color) {
    val roofPath = remember { PathParser().parsePathString("M3 10.5L12 4l9 6.5").toPath() }
    val bodyPath = remember { PathParser().parsePathString("M5 9.5V20h14V9.5").toPath() }
    val doorPath = remember { PathParser().parsePathString("M10 20v-5h4v5").toPath() }
    Canvas(modifier = Modifier.size(18.dp)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(roofPath, color = color, style = stroke)
            drawPath(bodyPath, color = color, style = stroke)
            drawPath(doorPath, color = color, style = stroke)
        }
    }
}

@Composable
private fun CashierRoleIcon(color: Color) {
    val topPath = remember { PathParser().parsePathString("M8 9V5h8v4").toPath() }
    Canvas(modifier = Modifier.size(18.dp)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawRoundRect(
                color = color,
                topLeft = Offset(4f, 9f),
                size = Size(16f, 11f),
                cornerRadius = CornerRadius(2f, 2f),
                style = stroke,
            )
            drawPath(topPath, color = color, style = stroke)
            drawLine(color, Offset(8f, 13f), Offset(10f, 13f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawLine(color, Offset(12f, 13f), Offset(14f, 13f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawLine(color, Offset(8f, 16f), Offset(10f, 16f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawLine(color, Offset(12f, 16f), Offset(14f, 16f), strokeWidth = 1.8f, cap = StrokeCap.Round)
            drawLine(color, Offset(16f, 13f), Offset(16f, 16f), strokeWidth = 1.8f, cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun PasswordEyeIcon(
    visible: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val outlinePath = remember {
        PathParser().parsePathString("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z").toPath()
    }
    Canvas(modifier = modifier.size(20.dp)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawPath(outlinePath, color = color, style = stroke)
            drawCircle(color = color, radius = 3f, center = Offset(12f, 12f), style = stroke)
            if (!visible) {
                drawLine(
                    color = color,
                    start = Offset(4f, 4f),
                    end = Offset(20f, 20f),
                    strokeWidth = 1.8f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
internal fun DevGearIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val gearPath = remember {
        PathParser().parsePathString(
            "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1Z"
        ).toPath()
    }
    Canvas(modifier = modifier.size(16.dp)) {
        val scale = size.width / 24f
        val stroke = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawCircle(color = color, radius = 3f, center = Offset(12f, 12f), style = stroke)
            drawPath(gearPath, color = color, style = stroke)
        }
    }
}

@Composable
private fun AuthSystemBarAppearance(
    lightStatusBars: Boolean,
    lightNavigationBars: Boolean,
) {
    val view = LocalView.current
    DisposableEffect(view, lightStatusBars, lightNavigationBars) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousLightStatusBars = controller?.isAppearanceLightStatusBars
        val previousLightNavigationBars = controller?.isAppearanceLightNavigationBars
        if (controller != null) {
            controller.isAppearanceLightStatusBars = lightStatusBars
            controller.isAppearanceLightNavigationBars = lightNavigationBars
        }
        onDispose {
            if (controller != null) {
                if (previousLightStatusBars != null) {
                    controller.isAppearanceLightStatusBars = previousLightStatusBars
                }
                if (previousLightNavigationBars != null) {
                    controller.isAppearanceLightNavigationBars = previousLightNavigationBars
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
