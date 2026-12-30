package id.dagara.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.ui.dashboard.owner.FilterModalScrimColor
import id.dagara.app.ui.dashboard.owner.FilterSheetDragHandle
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_TABLET_BREAKPOINT
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.OwnerVectorIcon
import id.dagara.app.ui.dashboard.owner.cssLineBoxHeight
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.SurfaceWhite

/**
 * Kontainer modal adaptif standar Owner: bottom sheet ringkas pada ponsel dan
 * dialog terpusat pada tablet dengan tipografi, scrim, serta tombol yang konsisten.
 */
@Composable
internal fun AppSheetModal(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tabletWidth: Dp = 560.dp,
    maxPhoneHeightFraction: Float = 0.85f,
    scrollable: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    showCloseButton: Boolean = true,
    headerEndContent: (@Composable RowScope.() -> Unit)? = null,
    sheetTestTag: String? = null,
    scrimTestTag: String? = null,
    closeTestTag: String? = null,
    scrollTestTag: String = "modal-sheet-scroll",
    footer: (@Composable (isTablet: Boolean) -> Unit)? = null,
    content: @Composable ColumnScope.(isTablet: Boolean) -> Unit
) {
    Dialog(
        onDismissRequest = { if (dismissOnClickOutside) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTablet = maxWidth >= OWNER_FILTER_TABLET_BREAKPOINT
            val availableHeight = maxHeight

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FilterModalScrimColor)
                    .then(if (!scrimTestTag.isNullOrBlank()) Modifier.testTag(scrimTestTag) else Modifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (dismissOnClickOutside) onDismiss() }
                    )
            )

            if (isTablet) {
                val maxDialogHeight = (availableHeight - 48.dp).coerceAtLeast(320.dp)
                Column(
                    modifier = modifier
                        .align(Alignment.Center)
                        .width(tabletWidth)
                        .heightIn(max = maxDialogHeight)
                        .imePadding()
                        .clip(RoundedCornerShape(24.dp))
                        .background(SurfaceWhite)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .then(if (!sheetTestTag.isNullOrBlank()) Modifier.testTag(sheetTestTag) else Modifier)
                ) {
                    AppModalHeader(
                        title = title,
                        subtitle = subtitle,
                        isTablet = true,
                        onDismiss = onDismiss,
                        showCloseButton = showCloseButton,
                        headerEndContent = headerEndContent,
                        closeTestTag = closeTestTag
                    )
                    if (scrollable) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .testTag(scrollTestTag)
                                .padding(
                                    start = 24.dp,
                                    top = 8.dp,
                                    end = 24.dp,
                                    bottom = if (footer == null) 24.dp else 20.dp
                                )
                        ) {
                            content(true)
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                        ) {
                            content(true)
                        }
                    }
                    footer?.invoke(true)
                }
            } else {
                val density = LocalDensity.current
                val statusBarTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
                val minTopClearance = maxOf(56.dp, statusBarTopDp + 8.dp)
                val fullSheetHeight = (availableHeight - minTopClearance).coerceAtLeast(320.dp)
                val cappedSheetHeight = (availableHeight * maxPhoneHeightFraction)
                    .coerceAtMost(fullSheetHeight)
                    .coerceAtLeast(320.dp)

                Column(
                    modifier = modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .imePadding()
                        .heightIn(max = cappedSheetHeight)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(SurfaceWhite)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .then(if (!sheetTestTag.isNullOrBlank()) Modifier.testTag(sheetTestTag) else Modifier)
                ) {
                    FilterSheetDragHandle()
                    AppModalHeader(
                        title = title,
                        subtitle = subtitle,
                        isTablet = false,
                        onDismiss = onDismiss,
                        showCloseButton = showCloseButton,
                        headerEndContent = headerEndContent,
                        closeTestTag = closeTestTag
                    )
                    if (scrollable) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .testTag(scrollTestTag)
                                .then(if (footer == null) Modifier.navigationBarsPadding() else Modifier)
                                .padding(
                                    start = 20.dp,
                                    top = 8.dp,
                                    end = 20.dp,
                                    bottom = if (footer == null) 24.dp else 16.dp
                                )
                        ) {
                            content(false)
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .then(if (footer == null) Modifier.navigationBarsPadding() else Modifier)
                        ) {
                            content(false)
                        }
                    }
                    footer?.invoke(false)
                }
            }
        }
    }
}

/**
 * Header modal bersih bergaya Owner dengan target sentuh tutup minimal 48dp.
 */
@Composable
internal fun AppModalHeader(
    title: String,
    isTablet: Boolean,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    showCloseButton: Boolean = true,
    headerEndContent: (@Composable RowScope.() -> Unit)? = null,
    closeTestTag: String? = null
) {
    val startPadding = if (isTablet) 24.dp else 20.dp
    val endPadding = if (showCloseButton) {
        if (isTablet) 12.dp else 8.dp
    } else {
        startPadding
    }
    val minRowHeight = if (subtitle.isNullOrBlank()) {
        if (isTablet) 64.dp else 48.dp
    } else {
        if (isTablet) 72.dp else 56.dp
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minRowHeight)
            .padding(start = startPadding, end = endPadding, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = ownerTextStyle(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .cssLineBoxHeight(26.dp)
                    .semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                        color = Muted
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (headerEndContent != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                headerEndContent()
            }
        }

        if (showCloseButton) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onDismiss
                    )
                    .semantics { contentDescription = "Tutup" }
                    .then(if (!closeTestTag.isNullOrBlank()) Modifier.testTag(closeTestTag) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.CloseX,
                    tint = Muted,
                    size = 24.dp
                )
            }
        }
    }
}

/**
 * Kontainer footer modal standar dengan garis pemisah halus dan padding aman.
 */
@Composable
internal fun AppSheetFooterContainer(
    isTablet: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val startEndPadding = if (isTablet) 24.dp else 20.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceWhite)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTablet) Modifier else Modifier.navigationBarsPadding())
                .padding(start = startEndPadding, top = 12.dp, end = startEndPadding, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/**
 * Footer standar sheet modal dengan 1 atau 2 tombol sejajar (rasio default 1:2).
 */
@Composable
internal fun AppSheetFooter(
    isTablet: Boolean,
    primaryText: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryText: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    primaryEnabled: Boolean = true,
    secondaryEnabled: Boolean = true,
    isLoading: Boolean = false,
    isDestructive: Boolean = false,
    primaryContainerColor: Color = Brand,
    secondaryWeight: Float = 1f,
    primaryWeight: Float = 2f,
    secondaryTestTag: String? = null,
    primaryTestTag: String? = null
) {
    val resolvedPrimaryColor = if (isDestructive) FieldErrorColor else primaryContainerColor
    AppSheetFooterContainer(isTablet = isTablet, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!secondaryText.isNullOrBlank() && onSecondaryClick != null) {
                AppModalSecondaryButton(
                    text = secondaryText,
                    onClick = onSecondaryClick,
                    enabled = secondaryEnabled && !isLoading,
                    modifier = Modifier.weight(secondaryWeight),
                    testTag = secondaryTestTag
                )
            }
            AppModalPrimaryButton(
                text = primaryText,
                onClick = onPrimaryClick,
                enabled = primaryEnabled,
                isLoading = isLoading,
                containerColor = resolvedPrimaryColor,
                modifier = if (!secondaryText.isNullOrBlank() && onSecondaryClick != null) {
                    Modifier.weight(primaryWeight)
                } else {
                    Modifier.fillMaxWidth()
                },
                testTag = primaryTestTag
            )
        }
    }
}

@Composable
internal fun AppModalPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    containerColor: Color = Brand,
    contentColor: Color = OnBrand,
    height: Dp = 52.dp,
    cornerRadius: Dp = 16.dp,
    fontSize: TextUnit = 16.sp,
    testTag: String? = null
) {
    val shape = RoundedCornerShape(cornerRadius)
    val isInteractive = enabled && !isLoading
    val bgColor = if (isInteractive || isLoading) containerColor else OwnerBorder
    val fgColor = if (isInteractive || isLoading) contentColor else Muted

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(bgColor)
            .clickable(
                enabled = isInteractive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .then(if (!testTag.isNullOrBlank()) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = contentColor
            )
        } else {
            Text(
                text = text,
                style = ownerTextStyle(
                    fontSize = fontSize,
                    lineHeight = 20.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = fgColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun AppModalSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textColor: Color = Ink,
    borderColor: Color = OwnerBorder,
    height: Dp = 52.dp,
    cornerRadius: Dp = 16.dp,
    fontSize: TextUnit = 16.sp,
    testTag: String? = null
) {
    val shape = RoundedCornerShape(cornerRadius)
    val fgColor = if (enabled) textColor else Muted

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(SurfaceWhite)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .then(if (!testTag.isNullOrBlank()) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = ownerTextStyle(
                fontSize = fontSize,
                lineHeight = 20.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = fgColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Dialog konfirmasi & peringatan terpusat dengan tipografi, warna, dan ukuran tombol konsisten.
 */
@Composable
internal fun AppAlertDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    dismissText: String? = "Batal",
    onDismissClick: (() -> Unit)? = onDismiss,
    icon: ImageVector? = null,
    iconTint: Color = Brand,
    iconBackgroundColor: Color = id.dagara.app.ui.theme.BrandTint,
    isDestructive: Boolean = false,
    confirmContainerColor: Color = Brand,
    confirmEnabled: Boolean = true,
    isLoading: Boolean = false,
    dismissOnClickOutside: Boolean = true,
    dialogTestTag: String? = null,
    dismissTestTag: String? = null,
    confirmTestTag: String? = null,
    customActions: (@Composable ColumnScope.() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val resolvedPrimaryColor = if (isDestructive) FieldErrorColor else confirmContainerColor

    Dialog(
        onDismissRequest = { if (dismissOnClickOutside && !isLoading) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FilterModalScrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (dismissOnClickOutside && !isLoading) onDismiss() }
                    )
            )
            Column(
                modifier = modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .imePadding()
                    .clip(RoundedCornerShape(24.dp))
                    .background(SurfaceWhite)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .then(if (!dialogTestTag.isNullOrBlank()) Modifier.testTag(dialogTestTag) else Modifier)
                    .padding(24.dp)
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(iconBackgroundColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                Text(
                    text = title,
                    style = ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        color = Ink
                    ),
                    modifier = Modifier.semantics { heading() }
                )

                if (!message.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = message,
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                            color = Muted
                        )
                    )
                }

                if (content != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    content()
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (customActions != null) {
                    customActions()
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!dismissText.isNullOrBlank() && onDismissClick != null) {
                            AppModalSecondaryButton(
                                text = dismissText,
                                onClick = onDismissClick,
                                enabled = !isLoading,
                                height = 48.dp,
                                cornerRadius = 14.dp,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f),
                                testTag = dismissTestTag
                            )
                        }
                        AppModalPrimaryButton(
                            text = confirmText,
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            isLoading = isLoading,
                            containerColor = resolvedPrimaryColor,
                            height = 48.dp,
                            cornerRadius = 14.dp,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f),
                            testTag = confirmTestTag
                        )
                    }
                }
            }
        }
    }
}
