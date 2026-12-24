package id.dagara.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.DagaraApplication
import id.dagara.app.data.local.isolation.TenantLocalIsolationManager
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.auth.ForgotPinEntryState
import id.dagara.app.ui.auth.ForgotPinViewModel
import id.dagara.app.ui.auth.LocalOwnerSwitchTenant
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.displayStoreName
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.DashboardNavDestination
import id.dagara.app.ui.dashboard.owner.LocalOwnerLockScreen
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerBerandaLayoutMode
import id.dagara.app.ui.dashboard.owner.OwnerSidebarActiveItem
import id.dagara.app.ui.dashboard.owner.OwnerSidebarPanel
import id.dagara.app.ui.dashboard.owner.resolveOwnerBerandaLayoutMode
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

internal enum class ProfileCredentialSheet {
    PASSWORD,
    PIN,
}

@Composable
internal fun ProfileRoute(
    fallbackName: String,
    fallbackRole: String,
    profileViewModel: ProfileViewModel,
    onBack: () -> Unit,
    onEditProfileClick: (() -> Unit)?,
    onLogout: () -> Unit,
    onPinLocked: () -> Unit = {},
    onNavigateToForgotPassword: (String) -> Unit = {},
    onNavigateToResetPin: () -> Unit = {},
    forgotPinViewModel: ForgotPinViewModel? = null,
    externalToastMessage: String? = null,
    onConsumeExternalToast: () -> Unit = {},
    isOnlineOverride: Boolean? = null,
) {
    val uiState by profileViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val switchTenantClick = LocalOwnerSwitchTenant.current
    val lockScreenClick = LocalOwnerLockScreen.current
    val scope = rememberCoroutineScope()

    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val offlineStatus by (
        offlineStatusFlow?.collectAsState(initial = OfflineStatus())
            ?: remember { mutableStateOf(OfflineStatus()) }
        )
    val settingsDataSource = remember(appContainer) { appContainer?.localAppSettingsDataSource }
    val sidebarCollapsed by (
        settingsDataSource?.observeOwnerSidebarCollapsed()?.collectAsState(initial = false)
            ?: remember { mutableStateOf(false) }
        )

    val initialStoreName = LocalStoreIdentity.current.displayStoreName()
    var storeName by remember(initialStoreName) { mutableStateOf(initialStoreName) }
    LaunchedEffect(appContainer) {
        val cachedName = runCatching {
            settingsDataSource?.getCachedStoreConfig()?.storeName
        }.getOrNull()
        resolveProfileStoreName(cachedName)?.let { storeName = it }

        val remoteRes = runCatching { appContainer?.storeSettingsRepository?.getStoreSettings() }.getOrNull()
        if (remoteRes is id.dagara.app.data.repository.RepositoryResult.Success) {
            resolveProfileStoreName(remoteRes.data.storeName)?.let { storeName = it }
        }
    }

    val isOnline = isOnlineOverride
        ?: (appContainer?.networkMonitor?.isOnline() ?: offlineStatus.isInternetOnline)

    val profile = uiState.profile
    val resolvedRole = profile?.role?.takeIf { it.isNotBlank() } ?: fallbackRole
    val isOwnerRole = resolvedRole.trim().equals("OWNER", ignoreCase = true)

    var guardRefreshSeq by remember { mutableIntStateOf(0) }
    var blockingSummary by remember {
        mutableStateOf(TenantLocalIsolationManager.TenantBlockingSummary())
    }
    var hasActiveCashierShift by remember { mutableStateOf(false) }
    LaunchedEffect(appContainer, profile?.id, isOwnerRole, guardRefreshSeq) {
        if (appContainer != null) {
            blockingSummary = runCatching {
                appContainer.tenantLocalIsolationManager.readBlockingSummary(appContainer.sessionManager.resolveOwnerUserId())
            }.getOrDefault(TenantLocalIsolationManager.TenantBlockingSummary())
            val userId = profile?.id ?: appContainer.sessionManager.readSessionUser()?.userId
            hasActiveCashierShift = if (!isOwnerRole && !userId.isNullOrBlank()) {
                runCatching {
                    appContainer.cashSessionLocalDataSource.getLatestOpenSession(userId) != null
                }.getOrDefault(false)
            } else {
                false
            }
        }
    }
    val hasActiveShift = hasActiveCashierShift || blockingSummary.openCashSessionsCount > 0
    val unsyncedDataCount = maxOf(
        blockingSummary.unsyncedDataCount,
        offlineStatus.totalSyncBadgeCount + offlineStatus.otherUsersPendingSyncCount,
    )

    var activeSheet by remember { mutableStateOf<ProfileCredentialSheet?>(null) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var isCopiedIconActive by remember { mutableStateOf(false) }
    var copySequence by remember { mutableIntStateOf(0) }
    var toastState by remember { mutableStateOf<ProfileToastState?>(null) }
    var nextToastId by remember { mutableLongStateOf(1L) }

    fun showToast(message: String, tone: ProfileToastTone = ProfileToastTone.INFO) {
        toastState = ProfileToastState(
            id = nextToastId++,
            message = message,
            tone = tone,
        )
    }

    LaunchedEffect(externalToastMessage) {
        if (!externalToastMessage.isNullOrBlank()) {
            showToast(externalToastMessage, ProfileToastTone.SUCCESS)
            onConsumeExternalToast()
        }
    }

    LaunchedEffect(copySequence) {
        if (copySequence > 0) {
            isCopiedIconActive = true
            delay(1_500L)
            isCopiedIconActive = false
        }
    }

    LaunchedEffect(uiState.passwordChanged) {
        if (uiState.passwordChanged) {
            profileViewModel.consumePasswordChanged()
            profileViewModel.clearMessage()
            activeSheet = null
            showToast("Kata sandi diganti.", ProfileToastTone.SUCCESS)
        }
    }

    LaunchedEffect(uiState.pinChanged) {
        if (uiState.pinChanged) {
            profileViewModel.consumePinChanged()
            profileViewModel.clearMessage()
            activeSheet = null
            showToast("PIN baru tersimpan.", ProfileToastTone.SUCCESS)
        }
    }

    val forgotPinEntryState by (
        forgotPinViewModel?.entryState ?: remember { flowOf(ForgotPinEntryState()) }
        ).collectAsState(initial = ForgotPinEntryState())
    val forgotPinUiState = forgotPinViewModel?.uiState?.collectAsState()?.value

    LaunchedEffect(forgotPinEntryState.noticeId, forgotPinEntryState.noticeMessage) {
        val notice = forgotPinEntryState.noticeMessage
        if (!notice.isNullOrBlank()) {
            showToast(notice, ProfileToastTone.INFO)
            forgotPinViewModel?.consumeEntryNotice()
        }
    }

    LaunchedEffect(forgotPinUiState?.shouldNavigateToResetScreen) {
        if (forgotPinUiState?.shouldNavigateToResetScreen == true) {
            forgotPinViewModel.consumeNavigationToResetScreen()
            onNavigateToResetPin()
        }
    }

    BackHandler(onBack = onBack)

    val model = remember(profile, fallbackName, fallbackRole, storeName) {
        val resolvedName = profile?.name?.takeIf { it.isNotBlank() }
            ?: fallbackName.ifBlank { if (isOwnerRole) "Pemilik Toko" else "Kasir" }
        val resolvedEmail = profile?.email?.trim()?.takeIf { it.isNotBlank() }
        val resolvedUsername = profile?.username?.trim()?.takeIf { it.isNotBlank() }
        val resolvedId = formatShortProfileUserId(
            rawId = profile?.id,
            role = resolvedRole,
            username = resolvedUsername,
        )
        ProfileScreenUiModel(
            userName = resolvedName,
            role = resolvedRole,
            email = resolvedEmail,
            username = resolvedUsername,
            userId = resolvedId,
            storeName = storeName,
        )
    }

    fun handleCopyUserId() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("ID pengguna", model.userId))
        copySequence++
        showToast("ID pengguna disalin.", ProfileToastTone.SUCCESS)
    }

    fun handleOpenPasswordSheet() {
        if (!isOnline) {
            showToast("Butuh koneksi internet.")
            return
        }
        profileViewModel.clearMessage()
        activeSheet = ProfileCredentialSheet.PASSWORD
    }

    fun handleOpenPinSheet() {
        if (!isOnline) {
            showToast("Butuh koneksi internet.")
            return
        }
        profileViewModel.clearMessage()
        activeSheet = ProfileCredentialSheet.PIN
    }

    val colors = rememberDagaraColors()
    val reduceMotion = rememberProfileReduceMotion()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= ProfileDimens.hpBreakpoint

        ProfileScreen(
            model = model,
            isCopied = isCopiedIconActive,
            isLandscapeSidebarCollapsed = sidebarCollapsed,
            onToggleLandscapeSidebarCollapsed = {
                scope.launch { settingsDataSource?.setOwnerSidebarCollapsed(!sidebarCollapsed) }
            },
            onBack = onBack,
            onEditProfileClick = if (model.isOwner && onEditProfileClick != null) {
                { onEditProfileClick() }
            } else {
                null
            },
            onCopyUserId = { handleCopyUserId() },
            onChangePasswordClick = { handleOpenPasswordSheet() },
            onChangePinClick = { handleOpenPinSheet() },
            onLogoutClick = {
                guardRefreshSeq++
                showLogoutConfirm = true
            },
            onSwitchTenant = switchTenantClick,
            onSelectPrimaryTab = { dest ->
                val target = when (dest) {
                    DashboardNavDestination.BERANDA -> AdminDestination.Dashboard
                    DashboardNavDestination.TRANSAKSI -> AdminDestination.TransactionsHub
                    DashboardNavDestination.KEUANGAN -> AdminDestination.FinanceHub
                    DashboardNavDestination.STOK -> AdminDestination.StockHub
                    DashboardNavDestination.MENU -> AdminDestination.Settings
                }
                destinationNavigator?.invoke(target)
            },
            onSettingsClick = { destinationNavigator?.invoke(AdminDestination.Settings) },
            onLockScreenClick = lockScreenClick,
            colors = colors,
        )

        ProfileToastBanner(
            toast = toastState,
            onDismiss = { toastState = null },
            colors = colors,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                .zIndex(20f),
        )

        if (showLogoutConfirm) {
            ProfileLogoutConfirmDialog(
                isBusy = uiState.isSaving,
                hasActiveShift = hasActiveShift,
                unsyncedDataCount = unsyncedDataCount,
                onDismiss = { if (!uiState.isSaving) showLogoutConfirm = false },
                onConfirm = {
                    showLogoutConfirm = false
                    onLogout()
                },
                colors = colors,
            )
        }

        when (activeSheet) {
            ProfileCredentialSheet.PASSWORD -> {
                ProfileChangePasswordSheet(
                    isTablet = isTablet,
                    isSaving = uiState.isSaving,
                    errorMessage = uiState.error,
                    isCurrentPasswordError = uiState.isCurrentPasswordError,
                    colors = colors,
                    onInputChanged = profileViewModel::clearMessage,
                    onDismiss = {
                        if (!uiState.isSaving) {
                            activeSheet = null
                            profileViewModel.clearMessage()
                        }
                    },
                    onForgotPasswordClick = {
                        if (!model.isOwner) {
                            showToast("Minta pemilik mengatur ulang sandi")
                        } else if (!isOnline) {
                            showToast("Butuh koneksi internet.")
                        } else {
                            activeSheet = null
                            profileViewModel.clearMessage()
                            onNavigateToForgotPassword(model.email.orEmpty())
                        }
                    },
                    onSubmit = { oldPass, newPass, confirmPass ->
                        profileViewModel.changePasswordWithPolicy(oldPass, newPass, confirmPass)
                    },
                )
            }
            ProfileCredentialSheet.PIN -> {
                ProfileChangePinSheet(
                    isTablet = isTablet,
                    isSaving = uiState.isSaving,
                    serverErrorMessage = uiState.error,
                    pinRejectedAtStep1 = uiState.pinRejectedAtStep1,
                    pinLockedTriggered = uiState.pinLockedTriggered,
                    forceLogoutTriggered = uiState.forceLogoutTriggered,
                    colors = colors,
                    onInputChanged = profileViewModel::clearMessage,
                    onConsumeOutcomes = profileViewModel::consumePinSheetOutcomes,
                    onDismiss = {
                        if (!uiState.isSaving) {
                            activeSheet = null
                            profileViewModel.clearMessage()
                        }
                    },
                    onVerifyCurrentPin = profileViewModel::verifyCurrentPin,
                    onSubmitPinChange = { oldPin, newPin, confirmPin ->
                        profileViewModel.changePin(oldPin, newPin, confirmPin)
                    },
                    onForgotPinClick = {
                        if (!isOnline) {
                            showToast("Butuh koneksi internet.")
                        } else {
                            activeSheet = null
                            profileViewModel.clearMessage()
                            if (forgotPinViewModel != null) {
                                forgotPinViewModel.requestStartForgotPin(
                                    isOnline = isOnline,
                                    fromProfile = true,
                                )
                            } else {
                                onNavigateToResetPin()
                            }
                        }
                    },
                    onPinLocked = {
                        activeSheet = null
                        profileViewModel.clearMessage()
                        onPinLocked()
                    },
                    onForceLogout = {
                        activeSheet = null
                        profileViewModel.clearMessage()
                        onLogout()
                    },
                )
            }
            null -> Unit
        }
    }
}

@Composable
internal fun ProfileScreen(
    model: ProfileScreenUiModel,
    isCopied: Boolean = false,
    isLandscapeSidebarCollapsed: Boolean = false,
    onToggleLandscapeSidebarCollapsed: () -> Unit = {},
    onBack: () -> Unit,
    onEditProfileClick: (() -> Unit)?,
    onCopyUserId: () -> Unit,
    onChangePasswordClick: () -> Unit,
    onChangePinClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onSwitchTenant: (() -> Unit)? = null,
    onSelectPrimaryTab: (DashboardNavDestination) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLockScreenClick: (() -> Unit)? = null,
    showOwnerSidebar: Boolean = true,
    colors: DagaraColorTokens = rememberDagaraColors(),
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val shadowThresholdPx = with(density) { 4.dp.toPx() }

    DagaraSystemBarAppearance(
        lightStatusBars = !colors.isDark,
        lightNavigationBars = !colors.isDark,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.latar),
    ) {
        val layoutMode = resolveOwnerBerandaLayoutMode(maxWidth)
        val isPhone = layoutMode == OwnerBerandaLayoutMode.PHONE
        val isTablet = !isPhone
        val isTabletLandscape = layoutMode == OwnerBerandaLayoutMode.TABLET_LANDSCAPE

        Row(modifier = Modifier.fillMaxSize()) {
            if (showOwnerSidebar && model.isOwner && isTablet) {
                    val isSidebarRail = if (layoutMode == OwnerBerandaLayoutMode.TABLET_PORTRAIT) true else isLandscapeSidebarCollapsed
                    OwnerSidebarPanel(
                    userName = model.userName,
                    role = model.role,
                    storeName = model.storeName,
                    activeItem = OwnerSidebarActiveItem.PENGATURAN,
                    isPrinterConfigured = true,
                    colors = colors,
                    isPhone = false,
                    isRail = isSidebarRail,
                    showPrimaryTabs = true,
                    onToggleOrClose = onToggleLandscapeSidebarCollapsed,
                    onSwitchTenant = onSwitchTenant,
                    onSelectPrimaryTab = onSelectPrimaryTab,
                    onSettingsClick = onSettingsClick,
                    onLockScreenClick = onLockScreenClick,
                    onProfileClick = {},
                    onLogoutClick = onLogoutClick,
                    modifier = Modifier
                        .width(
                            if (isSidebarRail) {
                                OwnerBerandaDimens.relTablet
                            } else {
                                OwnerBerandaDimens.sidebarTabletMendatar
                            }
                        )
                        .testTag(if (isSidebarRail) "owner-sidebar-rail" else "owner-sidebar-full"),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colors.garis),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                ProfileTopHeader(
                    title = "Profil",
                    isTablet = isTablet,
                    isScrolled = scrollState.value > shadowThresholdPx,
                    colors = colors,
                    onBack = onBack,
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .padding(
                            start = if (isPhone) ProfileDimens.phoneHorizontalPadding else ProfileDimens.tabletHorizontalPadding,
                            top = if (isPhone) 16.dp else 24.dp,
                            end = if (isPhone) ProfileDimens.phoneHorizontalPadding else ProfileDimens.tabletHorizontalPadding,
                            bottom = ProfileDimens.bottomPadding,
                        ),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    if (isTabletLandscape) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = ProfileDimens.landscapeMaxWidth)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ProfileDimens.landscapeColumnGap),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.width(ProfileDimens.landscapeLeftColWidth),
                            ) {
                                ProfileIdentityCard(
                                    model = model,
                                    colors = colors,
                                    onEditProfileClick = onEditProfileClick,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                ProfileLogoutCard(
                                    colors = colors,
                                    onClick = onLogoutClick,
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                ProfileGroupLabel(
                                    text = "Akun",
                                    colors = colors,
                                    topPadding = 0.dp,
                                )
                                ProfileAccountCard(
                                    model = model,
                                    isCopied = isCopied,
                                    colors = colors,
                                    onCopyUserId = onCopyUserId,
                                )
                                ProfileGroupLabel(
                                    text = "Keamanan",
                                    colors = colors,
                                    topPadding = 24.dp,
                                )
                                ProfileSecurityCard(
                                    isOwner = model.isOwner,
                                    colors = colors,
                                    onChangePasswordClick = onChangePasswordClick,
                                    onChangePinClick = onChangePinClick,
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .then(
                                    if (isTablet) {
                                        Modifier.widthIn(max = ProfileDimens.portraitMaxWidth)
                                    } else {
                                        Modifier
                                    }
                                )
                                .fillMaxWidth(),
                        ) {
                            ProfileIdentityCard(
                                model = model,
                                colors = colors,
                                onEditProfileClick = onEditProfileClick,
                            )

                            ProfileGroupLabel(
                                text = "Akun",
                                colors = colors,
                                topPadding = 24.dp,
                            )
                            ProfileAccountCard(
                                model = model,
                                isCopied = isCopied,
                                colors = colors,
                                onCopyUserId = onCopyUserId,
                            )

                            ProfileGroupLabel(
                                text = "Keamanan",
                                colors = colors,
                                topPadding = 24.dp,
                            )
                            ProfileSecurityCard(
                                isOwner = model.isOwner,
                                colors = colors,
                                onChangePasswordClick = onChangePasswordClick,
                                onChangePinClick = onChangePinClick,
                            )

                            Spacer(modifier = Modifier.height(24.dp))

                            ProfileLogoutCard(
                                colors = colors,
                                onClick = onLogoutClick,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileIdentityCard(
    model: ProfileScreenUiModel,
    colors: DagaraColorTokens,
    onEditProfileClick: (() -> Unit)?,
) {
    val canEdit = model.isOwner && onEditProfileClick != null
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            color = if (canEdit && isPressed) colors.hover else colors.permukaan,
            shape = RoundedCornerShape(ProfileDimens.cardRadius),
            border = BorderStroke(1.dp, colors.garis),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ProfileDimens.cardRadius))
                .then(
                    if (canEdit) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onEditProfileClick,
                        )
                    } else {
                        Modifier
                    }
                )
                .semantics {
                    if (canEdit) {
                        contentDescription = "Ubah profil, ${model.userName}"
                    }
                }
                .testTag("profile-identity-card"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ProfileAvatarCircle(
                    initials = model.initials,
                    size = ProfileDimens.avatarDetailSize,
                    fontSize = 20.sp,
                    lineHeight = 28.sp,
                    colors = colors,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.userName,
                        style = profileTextStyle(
                            fontSize = 17.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                            letterSpacing = (-0.01).em,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("profile-detail-name"),
                    )
                    if (model.identitySubtitle.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = model.identitySubtitle,
                            style = profileTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Normal,
                                color = colors.teksKedua,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("profile-detail-subtitle"),
                        )
                    }
                }

                if (canEdit) {
                    Text(
                        text = "Ubah",
                        style = profileTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.tautan,
                        ),
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .testTag("profile-edit-label"),
                    )
                }
            }
        }

        if (!model.isOwner) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Hubungi pemilik untuk mengubah nama atau nama pengguna.",
                style = profileTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.teksKedua,
                ),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .testTag("profile-cashier-edit-hint"),
            )
        }
    }
}

@Composable
private fun ProfileGroupLabel(
    text: String,
    colors: DagaraColorTokens,
    topPadding: androidx.compose.ui.unit.Dp,
) {
    Text(
        text = text,
        style = profileTextStyle(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.teksKedua,
        ),
        modifier = Modifier.padding(
            start = 16.dp,
            top = topPadding,
            end = 16.dp,
            bottom = 8.dp,
        ),
    )
}

@Composable
private fun ProfileAccountCard(
    model: ProfileScreenUiModel,
    isCopied: Boolean,
    colors: DagaraColorTokens,
    onCopyUserId: () -> Unit,
) {
    val copyInteraction = remember { MutableInteractionSource() }
    val isCopyPressed by copyInteraction.collectIsPressedAsState()

    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(ProfileDimens.cardRadius),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ProfileDimens.accountRowMinHeight)
                    .background(if (isCopyPressed) colors.hover else colors.permukaan)
                    .clickable(
                        interactionSource = copyInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onCopyUserId,
                    )
                    .semantics { contentDescription = "Salin ID pengguna" }
                    .padding(horizontal = 16.dp)
                    .testTag("profile-copy-id-btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "ID pengguna",
                    style = profileTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.teksKedua,
                    ),
                )
                Text(
                    text = model.userId,
                    style = profileTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.teks,
                        tabularNumbers = true,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile-user-id"),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
                Icon(
                    imageVector = if (isCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    contentDescription = if (isCopied) "Tersalin" else "Salin",
                    tint = if (isCopied) colors.fokus else colors.teksKedua,
                    modifier = Modifier
                        .size(20.dp)
                        .testTag(if (isCopied) "profile-copy-check-icon" else "profile-copy-icon"),
                )
            }

            ProfileCardDivider(colors = colors)

            ProfileReadOnlyAccountRow(
                label = "Peran",
                value = model.roleDisplayLabel,
                colors = colors,
                valueTestTag = "profile-role-value",
            )

            ProfileCardDivider(colors = colors)

            ProfileReadOnlyAccountRow(
                label = "Toko",
                value = model.storeName.ifBlank { "-" },
                colors = colors,
                valueTestTag = "profile-store-value",
            )
        }
    }
}

@Composable
private fun ProfileReadOnlyAccountRow(
    label: String,
    value: String,
    colors: DagaraColorTokens,
    valueTestTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ProfileDimens.accountRowMinHeight)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = profileTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = colors.teksKedua,
            ),
        )
        Text(
            text = value,
            style = profileTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.teks,
                tabularNumbers = true,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .testTag(valueTestTag),
        )
        // Sisakan kolom ikon 20dp supaya nilai rata kanan lurus dengan baris ID pengguna
        Spacer(modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ProfileSecurityCard(
    isOwner: Boolean,
    colors: DagaraColorTokens,
    onChangePasswordClick: () -> Unit,
    onChangePinClick: () -> Unit,
) {
    Surface(
        color = colors.permukaan,
        shape = RoundedCornerShape(ProfileDimens.cardRadius),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ProfileSecurityRow(
                title = "Ubah kata sandi",
                subtitle = if (isOwner) "Dipakai saat masuk dengan email" else "Dipakai saat masuk dengan nama pengguna",
                colors = colors,
                onClick = onChangePasswordClick,
                testTag = "profile-menu-password",
            )
            ProfileCardDivider(colors = colors)
            ProfileSecurityRow(
                title = "Ubah PIN",
                subtitle = if (isOwner) "6 angka untuk buka kunci dan persetujuan pemilik" else "6 angka untuk buka kunci aplikasi",
                colors = colors,
                onClick = onChangePinClick,
                testTag = "profile-menu-pin",
            )
        }
    }
}

@Composable
private fun ProfileSecurityRow(
    title: String,
    subtitle: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ProfileDimens.securityRowMinHeight)
            .background(if (isPressed) colors.hover else colors.permukaan)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = profileTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.teks,
                ),
            )
            Text(
                text = subtitle,
                style = profileTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.teksKedua,
                ),
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = colors.teksKedua,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ProfileLogoutCard(
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Surface(
        color = if (isPressed) colors.latarMerah else colors.permukaan,
        shape = RoundedCornerShape(ProfileDimens.cardRadius),
        border = BorderStroke(1.dp, colors.garis),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ProfileDimens.cardRadius))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .testTag("profile-logout-btn"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ProfileDimens.logoutRowMinHeight)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Logout,
                contentDescription = null,
                tint = colors.merah,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Keluar",
                style = profileTextStyle(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.merah,
                ),
            )
        }
    }
}

@Composable
private fun ProfileCardDivider(colors: DagaraColorTokens) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.garis),
    )
}

@Preview(name = "Detail Profil Pemilik HP Terang", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
internal fun ProfileOwnerPhoneLightPreview() {
    DagaraTheme {
        ProfileScreen(
            model = ProfileScreenUiModel(
                userName = "Hendra Wijaya",
                role = "OWNER",
                email = "hendra@usaha.id",
                userId = "OWN-540",
                storeName = "Toko Baja Utama",
            ),
            onBack = {},
            onEditProfileClick = {},
            onCopyUserId = {},
            onChangePasswordClick = {},
            onChangePinClick = {},
            onLogoutClick = {},
            showOwnerSidebar = false,
        )
    }
}

@Preview(name = "Detail Profil Kasir HP Gelap", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
internal fun ProfileCashierPhoneDarkPreview() {
    DagaraTheme(darkTheme = true) {
        ProfileScreen(
            model = ProfileScreenUiModel(
                userName = "Sari Lestari",
                role = "KASIR",
                username = "sari",
                userId = "KSR-213",
                storeName = "Toko Baja Utama",
            ),
            onBack = {},
            onEditProfileClick = null,
            onCopyUserId = {},
            onChangePasswordClick = {},
            onChangePinClick = {},
            onLogoutClick = {},
            showOwnerSidebar = false,
        )
    }
}

@Preview(name = "Detail Profil Pemilik Tablet Terang", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
internal fun ProfileOwnerTabletLightPreview() {
    DagaraTheme {
        ProfileScreen(
            model = ProfileScreenUiModel(
                userName = "Hendra Wijaya",
                role = "OWNER",
                email = "hendra@usaha.id",
                userId = "OWN-540",
                storeName = "Toko Baja Utama",
            ),
            onBack = {},
            onEditProfileClick = {},
            onCopyUserId = {},
            onChangePasswordClick = {},
            onChangePinClick = {},
            onLogoutClick = {},
        )
    }
}

@Preview(name = "Detail Profil Pemilik Tablet Gelap", widthDp = 1180, heightDp = 820, showBackground = true)
@Composable
internal fun ProfileOwnerTabletDarkPreview() {
    DagaraTheme(darkTheme = true) {
        ProfileScreen(
            model = ProfileScreenUiModel(
                userName = "Hendra Wijaya",
                role = "OWNER",
                email = "hendra@usaha.id",
                userId = "OWN-540",
                storeName = "Toko Baja Utama",
            ),
            onBack = {},
            onEditProfileClick = {},
            onCopyUserId = {},
            onChangePasswordClick = {},
            onChangePinClick = {},
            onLogoutClick = {},
        )
    }
}
