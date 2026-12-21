package id.dagara.app.ui.keuangan.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun HeaderIconButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    colors: DagaraColorTokens,
    showDot: Boolean = false,
    dotTestTag: String = "filter-dot",
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(colors.headerSidebarBilahBawah)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.tautan)
                    .testTag(dotTestTag),
            )
        }
    }
}

@Composable
internal fun KeuanganSearchRow(
    isTablet: Boolean,
    gutter: Dp,
    query: String,
    placeholder: String,
    testTagPrefix: String,
    colors: DagaraColorTokens,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    autoFocus: Boolean = true,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    LaunchedEffect(autoFocus) {
        if (autoFocus) runCatching { focusRequester.requestFocus() }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isTablet) OwnerBerandaDimens.headerTinggiMinTablet else OwnerBerandaDimens.headerTinggiHP)
            .padding(horizontal = gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.disentuh)
                .border(
                    width = if (focused) 2.dp else 0.dp,
                    color = if (focused) colors.fokus else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                )
                .testTag("$testTagPrefix-search-field"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = KeuanganIcons.Search,
                contentDescription = null,
                tint = colors.teksKedua,
                modifier = Modifier.padding(start = 12.dp).size(20.dp),
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                interactionSource = interactionSource,
                textStyle = keuanganTextStyle(16.sp, 24.sp, FontWeight.Medium, colors.teks),
                cursorBrush = SolidColor(colors.fokus),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 4.dp)
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            onClose()
                            true
                        } else false
                    }
                    .testTag("$testTagPrefix-search-input"),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = keuanganTextStyle(16.sp, 24.sp, color = colors.teksContoh),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            Box(
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = "Tutup pencarian" }
                    .testTag("$testTagPrefix-search-close"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = KeuanganIcons.Close,
                    contentDescription = null,
                    tint = colors.teksKedua,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun <T> KeuanganTabBar(
    tabs: List<T>,
    activeTab: T,
    labelOf: (T) -> String,
    keyOf: (T) -> String,
    testTagPrefix: String,
    isTablet: Boolean,
    gutter: Dp,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onSelect: (T) -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth().height(49.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.garisHeader),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = gutter),
            horizontalArrangement = if (isTablet) Arrangement.spacedBy(28.dp) else Arrangement.Start,
        ) {
            tabs.forEachIndexed { index, tab ->
                val other = if (tabs.size > 1) tabs[(index + 1) % tabs.size] else tab
                KeuanganTabItem(
                    label = labelOf(tab),
                    selected = activeTab == tab,
                    reduceMotion = reduceMotion,
                    colors = colors,
                    onSelect = { onSelect(tab) },
                    onSwitch = { onSelect(other) },
                    testTag = "$testTagPrefix-tab-${keyOf(tab)}",
                    modifier = if (isTablet) Modifier else Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun KeuanganTabItem(
    label: String,
    selected: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onSelect: () -> Unit,
    onSwitch: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else 200),
        label = "keuangan_tab_indicator",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onSelect,
            )
            .onPreviewKeyEvent { event ->
                val arrow = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                if (event.type == KeyEventType.KeyDown && arrow) {
                    onSwitch()
                    true
                } else false
            }
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .padding(horizontal = 2.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = keuanganTextStyle(
                15.sp,
                22.sp,
                FontWeight.SemiBold,
                if (selected || pressed) colors.teks else colors.teksKedua,
            ),
            maxLines = 1,
        )
        Box(
            modifier = Modifier.matchParentSize().offset(y = 1.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .graphicsLayer {
                        scaleX = scale
                        transformOrigin = TransformOrigin.Center
                    }
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .background(colors.tautan),
            )
        }
    }
}
