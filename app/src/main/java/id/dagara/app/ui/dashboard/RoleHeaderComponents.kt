package id.dagara.app.ui.dashboard

import android.content.Context
import android.view.WindowManager
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import id.dagara.app.R
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

private val TopBarBrandGreen = Color(0xFF10533C)
private val TopBarSheetGreen = Color(0xFF1B5E3C)
private val TopBarSlate900 = Color(0xFF0F172A)
private val TopBarSlate700 = Color(0xFF334155)
private val TopBarSlate600 = Color(0xFF475569)
private val TopBarSlate500 = Color(0xFF64748B)
private val TopBarSlate400 = Color(0xFF94A3B8)
private val TopBarSlate300 = Color(0xFFCBD5E1)
private val TopBarSlate200 = Color(0xFFE2E8F0)
private val TopBarSlate100 = Color(0xFFF1F5F9)
private val TopBarSlate50 = Color(0xFFF8FAFC)

/**
 * Item menu di dalam dropdown profil pada top bar berbasis role.
 */
data class RoleHeaderMenuItem(
    val icon: ImageVector,
    val label: String,
    val textColor: Color,
    val iconColor: Color,
    val iconBgColor: Color = Color.Transparent,
    val showDividerBefore: Boolean = false,
    val trailingBadge: String? = null,
    val onClick: () -> Unit,
)

/**
 * Top bar terpadu bergaya minimalis modern (seragam dengan header Kasir):
 * badge "TB" atau tombol kembali di kiri, judul + subjudul 2 baris, tombol aksi halaman,
 * dan tombol pil profil dengan popover animasi yang menyesuaikan role & kebutuhan halaman.
 */
@Composable
fun BrandedRoleTopBar(
    displayName: String,
    roleSubtitle: String,
    statusBadgeText: String,
    title: String,
    subtitle: String,
    menuItems: List<RoleHeaderMenuItem>,
    modifier: Modifier = Modifier,
    defaultInitial: String = "T",
    onBackClick: (() -> Unit)? = null,
    onBrandClick: (() -> Unit)? = null,
    pillAvatarBgColor: Color = Color(0xFFDCFCE7),
    pillAvatarTextColor: Color = Color(0xFF166534),
    statusBadgeDotColor: Color = Color(0xFF10B981),
    statusBadgeTextColor: Color = Color(0xFF047857),
    showProfileMenu: Boolean = true,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var lastDismissTime by remember { mutableLongStateOf(0L) }
    val menuTransitionState = remember { MutableTransitionState(false) }
    menuTransitionState.targetState = expanded

    val infiniteTransition = rememberInfiniteTransition(label = "TopBarPulseTransition")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "TopBarDotAlpha",
    )

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(
            durationMillis = 200,
            easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
        ),
        label = "ChevronRotation",
    )

    val cardScale by animateFloatAsState(
        targetValue = if (expanded) 1f else 0.95f,
        animationSpec = tween(
            durationMillis = 200,
            easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
        ),
        label = "UserCardScale",
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = 180,
            easing = LinearEasing,
        ),
        label = "UserCardAlpha",
    )

    val userInitial = remember(displayName, defaultInitial) {
        displayName.trim().firstOrNull()?.uppercase() ?: defaultInitial
    }

    val cleanRoleSubtitle = remember(roleSubtitle) {
        val upper = roleSubtitle.uppercase()
        when {
            upper.contains("KASIR") -> "Kasir"
            upper.contains("PEMILIK") || upper.contains("OWNER") -> "Pemilik Toko"
            else -> roleSubtitle.split("·", "-").firstOrNull()?.trim() ?: roleSubtitle
        }
    }

    val density = LocalDensity.current
    val popupYOffset = remember(density) { with(density) { 42.dp.roundToPx() } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Sisi Kiri: Tombol Kembali (child screen) / Badge TB (root screen) + Title & Subtitle
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onBackClick != null) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .testTag("topbar-back-button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                            tint = TopBarSlate700,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TopBarBrandGreen)
                            .then(
                                if (onBrandClick != null) {
                                    Modifier.clickable(onClick = onBrandClick)
                                } else {
                                    Modifier
                                },
                            )
                            .testTag("topbar-brand-badge"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.dagara_simbol_putih),
                            contentDescription = "Dagara",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy((-1).dp),
                ) {
                    Text(
                        text = title,
                        color = TopBarSlate900,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        letterSpacing = (-0.2).sp,
                        lineHeight = 20.sp,
                    )
                    Text(
                        text = subtitle,
                        color = TopBarSlate500,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        letterSpacing = (-0.15).sp,
                        lineHeight = 14.sp,
                    )
                }
            }

            // Sisi Kanan: Optional Actions + User Profile Pill + Popover Menu
            if (actions != null || showProfileMenu) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (actions != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            content = actions,
                        )
                    }

                    if (showProfileMenu) {
                        Box {
                    Surface(
                        onClick = {
                            val now = System.currentTimeMillis()
                            if (now - lastDismissTime > 250L) {
                                expanded = !expanded
                            }
                        },
                        shape = CircleShape,
                        color = Color.White,
                        border = BorderStroke(1.dp, TopBarSlate200),
                        shadowElevation = 0.5.dp,
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("topbar-profile-pill"),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 3.dp, end = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(pillAvatarBgColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = userInitial,
                                    color = pillAvatarTextColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = "Menu akun pengguna",
                                tint = TopBarSlate500,
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer { rotationZ = chevronRotation },
                            )
                        }
                    }

                    if (menuTransitionState.currentState || menuTransitionState.targetState) {
                        Popup(
                            alignment = Alignment.TopEnd,
                            offset = IntOffset(x = 0, y = popupYOffset),
                            onDismissRequest = {
                                lastDismissTime = System.currentTimeMillis()
                                expanded = false
                            },
                            properties = PopupProperties(focusable = true),
                        ) {
                            val view = LocalView.current
                            DisposableEffect(view) {
                                try {
                                    val windowManager = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                                    val rootView = view.rootView
                                    val params = rootView.layoutParams as? WindowManager.LayoutParams
                                    if (windowManager != null && params != null) {
                                        params.flags = params.flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
                                        params.dimAmount = 0.25f
                                        windowManager.updateViewLayout(rootView, params)
                                    }
                                } catch (_: Throwable) {}
                                onDispose { }
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visibleState = menuTransitionState,
                                enter = fadeIn(
                                    animationSpec = tween(
                                        durationMillis = 200,
                                        easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
                                    ),
                                ) + scaleIn(
                                    initialScale = 0.95f,
                                    transformOrigin = TransformOrigin(1f, 0f),
                                    animationSpec = tween(
                                        durationMillis = 200,
                                        easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
                                    ),
                                ),
                                exit = fadeOut(
                                    animationSpec = tween(
                                        durationMillis = 180,
                                        easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
                                    ),
                                ) + scaleOut(
                                    targetScale = 0.95f,
                                    transformOrigin = TransformOrigin(1f, 0f),
                                    animationSpec = tween(
                                        durationMillis = 180,
                                        easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
                                    ),
                                ),
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .width(288.dp)
                                        .shadow(
                                            elevation = 20.dp,
                                            shape = RoundedCornerShape(16.dp),
                                            ambientColor = Color(0x1F0F172A),
                                            spotColor = Color(0x2B0F172A),
                                        ),
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, TopBarSlate200.copy(alpha = 0.8f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                    ) {
                                        // Identity Card
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(TopBarSlate50)
                                                .border(1.dp, TopBarSlate100, RoundedCornerShape(12.dp))
                                                .padding(12.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFFECFDF5))
                                                        .border(
                                                            1.dp,
                                                            Color(0xFFA7F3D0).copy(alpha = 0.5f),
                                                            CircleShape,
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = userInitial,
                                                        color = Color(0xFF047857),
                                                        fontSize = 16.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = displayName,
                                                        color = TopBarSlate900,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = cleanRoleSubtitle,
                                                        color = TopBarSlate500,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(statusBadgeDotColor.copy(alpha = dotAlpha)),
                                                        )
                                                        Text(
                                                            text = statusBadgeText,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = statusBadgeTextColor,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        menuItems.forEach { item ->
                                            if (item.showDividerBefore) {
                                                HorizontalDivider(
                                                    color = TopBarSlate100,
                                                    thickness = 1.dp,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                                )
                                            }
                                            RoleHeaderDropdownItem(
                                                icon = item.icon,
                                                label = item.label,
                                                textColor = item.textColor,
                                                iconColor = item.iconColor,
                                                iconBgColor = item.iconBgColor,
                                                trailingBadge = item.trailingBadge,
                                                onClick = {
                                                    expanded = false
                                                    item.onClick()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
                }
            }
        }
        HorizontalDivider(color = TopBarSlate100, thickness = 1.dp)
    }
}

@Composable
fun RoleHeaderDropdownItem(
    icon: ImageVector,
    label: String,
    textColor: Color,
    iconColor: Color,
    iconBgColor: Color = Color.Transparent,
    trailingBadge: String? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconColor,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailingBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(TopBarSlate100)
                        .border(
                            1.dp,
                            TopBarSlate200.copy(alpha = 0.8f),
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = trailingBadge,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = TopBarSlate500,
                    )
                }
            }
        }
    }
}

/**
 * Sheet info toko & sistem untuk role Owner (senada dengan CashierTerminalInfoModalSheet).
 */
@Composable
fun BackofficeSystemInfoModalSheet(
    userName: String,
    role: String,
    onSecondaryActionClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val displayName = remember(userName) {
        val trimmed = userName.trim()
        when {
            trimmed.isEmpty() -> "Pemilik Toko"
            trimmed.equals("owner", ignoreCase = true) || trimmed.equals("pemilik", ignoreCase = true) -> "Pemilik Toko"
            else -> trimmed
        }
    }

    AppSheetModal(
        title = "Ringkasan Sistem & Toko",
        subtitle = "Online · Kendali Eksekutif",
        onDismiss = onDismiss,
        maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Tutup",
                onPrimaryClick = onDismiss,
                secondaryText = "Buka Laporan Bisnis",
                onSecondaryClick = {
                    onDismiss()
                    onSecondaryActionClick()
                },
                secondaryWeight = 1.4f,
                primaryWeight = 1f
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Status Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandTint)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "STATUS SERVER & BACKOFFICE",
                        style = ownerTextStyle(11.sp, 14.sp, FontWeight.SemiBold, Muted, letterSpacing = 0.5.sp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "ONLINE",
                            style = ownerTextStyle(15.sp, 20.sp, FontWeight.Bold, Brand),
                        )
                        Text(
                            text = "· Tersambung Cloud Server",
                            style = ownerTextStyle(13.sp, 18.sp, FontWeight.SemiBold, Ink),
                        )
                    }
                    Text(
                        text = "Laporan bisnis, keuangan, gudang, dan log keamanan toko tersinkronisasi real-time.",
                        style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, Muted),
                    )
                }
            }

            // Detail Rows
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val storeName = LocalStoreIdentity.current.displayStoreName()
                BackofficeSystemDetailRow(
                    label = "Nama Toko",
                    value = storeName.ifBlank { "Belum diatur" },
                    subValue = "",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChipBg)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        Column {
                            Text(
                                text = "Peran Akses",
                                style = ownerTextStyle(11.sp, 15.sp, FontWeight.Medium, Muted),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "OWNER ",
                                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.Bold, Ink),
                                )
                                Text(
                                    text = "(Penuh)",
                                    style = ownerTextStyle(11.sp, 15.sp, FontWeight.Normal, Muted),
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChipBg)
                            .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        Column {
                            Text(
                                text = "Versi Aplikasi",
                                style = ownerTextStyle(11.sp, 15.sp, FontWeight.Medium, Muted),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "v1.0.0 ",
                                    style = ownerTextStyle(13.sp, 18.sp, FontWeight.Bold, Ink),
                                )
                                Text(
                                    text = "(Build 1)",
                                    style = ownerTextStyle(11.sp, 15.sp, FontWeight.SemiBold, Brand),
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ChipBg)
                        .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Brand),
                            )
                            Text(
                                text = "Keamanan",
                                style = ownerTextStyle(12.sp, 16.sp, FontWeight.Medium, Muted),
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Audit & Cloud",
                                style = ownerTextStyle(13.sp, 18.sp, FontWeight.Bold, Ink),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(BrandTint)
                                    .border(1.dp, OwnerBorder, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "Aktif",
                                    style = ownerTextStyle(11.sp, 14.sp, FontWeight.SemiBold, Brand),
                                )
                            }
                        }
                    }
                }

                BackofficeSystemDetailRow(
                    label = "Pemilik Bertugas",
                    value = displayName,
                    subValue = "(Aktif)",
                )
            }
        }
    }
}

@Composable
private fun BackofficeSystemDetailRow(
    label: String,
    value: String,
    subValue: String = "",
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TopBarSlate50)
            .border(1.dp, TopBarSlate200, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = TopBarSlate500,
                fontWeight = FontWeight.Medium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = value,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TopBarSlate900,
                )
                if (subValue.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = subValue,
                        fontSize = 10.sp,
                        color = TopBarSlate500,
                    )
                }
            }
        }
    }
}
