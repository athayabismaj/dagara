package id.dagara.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dagara.app.DagaraApplication
import id.dagara.app.data.sync.OfflineStatus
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
import kotlinx.coroutines.launch

@Composable
internal fun EditProfileRoute(
    fallbackName: String,
    fallbackRole: String,
    fallbackEmail: String?,
    profileViewModel: ProfileViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onLogout: () -> Unit,
    isOnlineOverride: Boolean? = null,
) {
    val uiState by profileViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val switchTenantClick = LocalOwnerSwitchTenant.current
    val lockScreenClick = LocalOwnerLockScreen.current
    val scope = rememberCoroutineScope()

    val isOwnerRole = (uiState.profile?.role ?: fallbackRole).trim().equals("OWNER", ignoreCase = true)
    LaunchedEffect(isOwnerRole) {
        if (!isOwnerRole) {
            onBack()
        }
    }
    if (!isOwnerRole) return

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
    val storeIdentityName = LocalStoreIdentity.current.displayStoreName()
    var storeName by remember(storeIdentityName) { mutableStateOf(storeIdentityName) }
    LaunchedEffect(appContainer) {
        val cached = runCatching { settingsDataSource?.getCachedStoreConfig()?.storeName }.getOrNull()
        resolveProfileStoreName(cached)?.let { storeName = it }
    }

    val isOnline = isOnlineOverride
        ?: (appContainer?.networkMonitor?.isOnline() ?: offlineStatus.isInternetOnline)

    val initialName = remember(uiState.profile?.name, fallbackName) {
        (uiState.profile?.name?.takeIf { it.isNotBlank() } ?: fallbackName).trim()
    }
    val emailDisplay = remember(uiState.profile?.email, fallbackEmail) {
        (uiState.profile?.email?.takeIf { it.isNotBlank() } ?: fallbackEmail).orEmpty().trim()
    }

    var nameInput by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var nameFieldError by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var toastState by remember { mutableStateOf<ProfileToastState?>(null) }
    var nextToastId by remember { mutableLongStateOf(1L) }

    val hasChanges = nameInput.trim() != initialName

    LaunchedEffect(uiState.profileUpdated) {
        if (uiState.profileUpdated) {
            profileViewModel.consumeProfileUpdated()
            onSaved()
        }
    }

    fun requestCancel() {
        if (uiState.isSaving) return
        if (nameInput.trim() != initialName) {
            showDiscardDialog = true
        } else {
            profileViewModel.clearMessage()
            onBack()
        }
    }

    BackHandler(enabled = !uiState.isSaving) {
        requestCancel()
    }

    fun handleSave() {
        val trimmed = nameInput.trim()
        if (uiState.isSaving || trimmed == initialName) return
        val validationError = when {
            trimmed.isBlank() -> "Wajib diisi."
            trimmed.length !in 2..100 -> "Nama harus terdiri dari 2 sampai 100 karakter."
            else -> null
        }
        if (validationError != null) {
            nameFieldError = validationError
            return
        }
        if (!isOnline) {
            toastState = ProfileToastState(
                id = nextToastId++,
                message = "Butuh koneksi internet.",
                tone = ProfileToastTone.INFO,
            )
            return
        }
        nameFieldError = null
        profileViewModel.updateOwnerName(trimmed)
    }

    val colors = rememberDagaraColors()
    val reduceMotion = rememberProfileReduceMotion()

    Box(modifier = Modifier.fillMaxSize()) {
        EditProfileScreen(
            name = nameInput,
            initialName = initialName,
            email = emailDisplay,
            storeName = storeName,
            isLoading = uiState.isLoading && uiState.profile == null,
            isSaving = uiState.isSaving,
            nameError = nameFieldError,
            saveError = uiState.error,
            isLandscapeSidebarCollapsed = sidebarCollapsed,
            onToggleLandscapeSidebarCollapsed = {
                scope.launch { settingsDataSource?.setOwnerSidebarCollapsed(!sidebarCollapsed) }
            },
            onNameChange = { updated ->
                nameInput = updated
                nameFieldError = null
                if (uiState.error != null) profileViewModel.clearMessage()
            },
            onSaveClick = { handleSave() },
            onBack = { requestCancel() },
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
            onLogoutClick = { showLogoutDialog = true },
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
    }

    if (showDiscardDialog) {
        ProfileConfirmDialog(
            title = "Buang perubahan?",
            message = "Perubahan yang belum disimpan akan hilang.",
            confirmLabel = "Buang",
            dismissLabel = "Lanjut ubah",
            isDanger = true,
            colors = colors,
            onDismiss = { showDiscardDialog = false },
            onConfirm = {
                showDiscardDialog = false
                profileViewModel.clearMessage()
                onBack()
            },
            dialogTestTag = "edit-profile-discard-dialog",
            dismissTestTag = "edit-profile-discard-cancel",
            confirmTestTag = "edit-profile-discard-confirm",
        )
    }

    if (showLogoutDialog) {
        ProfileLogoutConfirmDialog(
            isBusy = uiState.isSaving,
            onDismiss = { if (!uiState.isSaving) showLogoutDialog = false },
            onConfirm = {
                showLogoutDialog = false
                onLogout()
            },
            colors = colors,
        )
    }
}

@Composable
internal fun EditProfileScreen(
    name: String,
    initialName: String,
    email: String,
    storeName: String = "",
    isLoading: Boolean = false,
    isSaving: Boolean = false,
    nameError: String? = null,
    saveError: String? = null,
    isLandscapeSidebarCollapsed: Boolean = false,
    onToggleLandscapeSidebarCollapsed: () -> Unit = {},
    onNameChange: (String) -> Unit,
    onSaveClick: () -> Unit,
    onBack: () -> Unit,
    onSwitchTenant: (() -> Unit)? = null,
    onSelectPrimaryTab: (DashboardNavDestination) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onLockScreenClick: (() -> Unit)? = null,
    onLogoutClick: () -> Unit = {},
    showOwnerSidebar: Boolean = true,
    colors: DagaraColorTokens = rememberDagaraColors(),
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val shadowThresholdPx = with(density) { 4.dp.toPx() }
    val hasChanges = name.trim() != initialName.trim()
    val avatarInitials = remember(name, initialName) {
        formatProfileInitials(name.ifBlank { initialName })
    }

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

        Row(modifier = Modifier.fillMaxSize()) {
            if (showOwnerSidebar && isTablet) {
                val isSidebarRail = if (layoutMode == OwnerBerandaLayoutMode.TABLET_PORTRAIT) true else isLandscapeSidebarCollapsed
                OwnerSidebarPanel(
                    userName = initialName.ifBlank { "Pemilik Toko" },
                    role = "OWNER",
                    storeName = storeName,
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
                    onProfileClick = onBack,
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
                    title = "Ubah profil",
                    isTablet = isTablet,
                    isScrolled = scrollState.value > shadowThresholdPx,
                    colors = colors,
                    onBack = onBack,
                    backTestTag = "edit-profile-back-btn",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(
                            start = if (isPhone) ProfileDimens.phoneHorizontalPadding else ProfileDimens.tabletHorizontalPadding,
                            top = if (isPhone) 16.dp else 24.dp,
                            end = if (isPhone) ProfileDimens.phoneHorizontalPadding else ProfileDimens.tabletHorizontalPadding,
                            bottom = ProfileDimens.bottomPadding,
                        ),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .then(
                                if (isTablet) {
                                    Modifier.widthIn(max = ProfileDimens.editProfileTabletMaxWidth)
                                } else {
                                    Modifier
                                }
                            )
                            .fillMaxWidth()
                            .alpha(if (isSaving) 0.6f else 1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))

                        // Tombol kamera/foto profil disembunyikan sampai backend mendukung foto profil.
                        ProfileAvatarCircle(
                            initials = avatarInitials,
                            size = ProfileDimens.avatarEditSize,
                            fontSize = 28.sp,
                            lineHeight = 36.sp,
                            colors = colors,
                            modifier = Modifier.testTag("edit-profile-avatar"),
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        ProfileFormField(
                            label = "Nama lengkap",
                            value = name,
                            onValueChange = onNameChange,
                            colors = colors,
                            errorMessage = nameError,
                            enabled = !isLoading && !isSaving,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    onSaveClick()
                                },
                            ),
                            fieldTestTag = "edit-profile-name",
                            clearTestTag = "edit-profile-name-clear",
                            errorTestTag = "edit-profile-name-error",
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        ProfileFormField(
                            label = "Email",
                            value = email.ifBlank { "-" },
                            onValueChange = {},
                            colors = colors,
                            helperText = "Perubahan email belum tersedia.",
                            enabled = false,
                            readOnly = true,
                            fieldTestTag = "edit-profile-email",
                        )

                        if (!saveError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            ProfileErrorMessageRow(
                                message = saveError,
                                colors = colors,
                                testTag = "edit-profile-save-error",
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        } else {
                            Spacer(modifier = Modifier.height(24.dp))
                        }

                        ProfilePrimaryButton(
                            text = "Simpan perubahan",
                            loadingText = "Menyimpan…",
                            isLoading = isSaving,
                            enabled = !isLoading && hasChanges,
                            colors = colors,
                            onClick = {
                                focusManager.clearFocus()
                                onSaveClick()
                            },
                            testTag = "edit-profile-save",
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    enabled = !isSaving,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onBack,
                                )
                                .padding(horizontal = 12.dp)
                                .testTag("edit-profile-cancel"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Batal",
                                style = profileTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.tautan,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Ubah Profil HP Terang", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
internal fun EditProfilePhoneLightPreview() {
    DagaraTheme {
        EditProfileScreen(
            name = "Hendra Wijaya",
            initialName = "Hendra Wijaya",
            email = "hendra@usaha.id",
            storeName = "Toko Baja Utama",
            onNameChange = {},
            onSaveClick = {},
            onBack = {},
            showOwnerSidebar = false,
        )
    }
}

@Preview(name = "Ubah Profil Tablet Gelap", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
internal fun EditProfileTabletDarkPreview() {
    DagaraTheme(darkTheme = true) {
        EditProfileScreen(
            name = "Hendra Wijaya",
            initialName = "Hendra Wijaya",
            email = "hendra@usaha.id",
            storeName = "Toko Baja Utama",
            onNameChange = {},
            onSaveClick = {},
            onBack = {},
        )
    }
}
