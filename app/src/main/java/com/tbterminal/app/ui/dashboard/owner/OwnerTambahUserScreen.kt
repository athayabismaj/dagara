package com.tbterminal.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.tbterminal.app.data.model.OutletOption
import com.tbterminal.app.data.model.UserRole
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.data.validation.CredentialValidator
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import com.tbterminal.app.ui.users.AddUserUiState
import com.tbterminal.app.ui.users.EditUserUiState

private val EMAIL_PATTERN = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

internal enum class TambahUserServerTarget {
    NONE,
    FULL_NAME,
    USERNAME,
    EMAIL,
    PASSWORD,
    PIN,
    NETWORK_TOAST,
    GENERIC_TOAST
}

internal fun classifyUserSaveError(message: String?): TambahUserServerTarget {
    if (message.isNullOrBlank()) return TambahUserServerTarget.NONE
    val lower = message.lowercase()
    if (UserFacingErrorMapper.isNetworkOrServerMessage(message)) return TambahUserServerTarget.NETWORK_TOAST
    if ("username" in lower) return TambahUserServerTarget.USERNAME
    if ("email" in lower) return TambahUserServerTarget.EMAIL
    if ("password" in lower || "kata sandi" in lower) return TambahUserServerTarget.PASSWORD
    if ("pin" in lower) return TambahUserServerTarget.PIN
    val isName = listOf("nama", "name", "duplikat", "sudah ada").any { it in lower }
    if (isName) return TambahUserServerTarget.FULL_NAME
    return TambahUserServerTarget.GENERIC_TOAST
}

internal fun validateOwnerUserFullName(raw: String): String? {
    val trimmed = raw.trim()
    return when {
        trimmed.isEmpty() -> "Nama lengkap wajib diisi"
        trimmed.length < 2 -> "Minimal 2 karakter"
        else -> null
    }
}

internal fun validateOwnerUsername(raw: String): String? {
    val trimmed = raw.trim()
    return when {
        trimmed.isEmpty() -> "Username wajib diisi"
        trimmed.any(Char::isWhitespace) -> "Username tidak boleh mengandung spasi"
        trimmed.length < 3 -> "Minimal 3 karakter"
        else -> null
    }
}

internal fun validateOwnerUserEmail(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return if (!EMAIL_PATTERN.matches(trimmed)) "Format email tidak valid" else null
}

internal fun validateOwnerUserPassword(raw: String): String? {
    return CredentialValidator.validatePassword(
        password = raw,
        requiredMessage = "Password wajib diisi",
        minMessage = "Password minimal ${CredentialValidator.PASSWORD_MIN_LENGTH} karakter",
        maxMessage = "Password maksimal ${CredentialValidator.PASSWORD_MAX_LENGTH} karakter"
    )
}

internal fun validateOwnerUserPin(raw: String): String? {
    return CredentialValidator.validatePin(
        pin = raw,
        requiredMessage = "PIN akses wajib diisi",
        nonDigitMessage = "PIN harus ${CredentialValidator.PIN_MIN_LENGTH}–${CredentialValidator.PIN_MAX_LENGTH} digit angka",
        lengthMessage = "PIN harus ${CredentialValidator.PIN_MIN_LENGTH}–${CredentialValidator.PIN_MAX_LENGTH} digit angka"
    )
}

private fun List<UserRole>.toRoleRadioOptions(): List<RadioCardOption<String>> {
    return map { role ->
        val normalized = role.name.trim().uppercase()
        val (title, subtitle) = when (normalized) {
            "OWNER" -> "Pemilik" to "Akses penuh pengaturan usaha"
            "KASIR" -> "Kasir" to "Transaksi kasir & cek stok"
            else -> role.name.lowercase().replaceFirstChar(Char::uppercase) to "Hak akses ${role.name.lowercase()}"
        }
        RadioCardOption(
            value = role.id,
            title = title,
            subtitle = subtitle,
            testTag = "user-role-${role.name.lowercase()}"
        )
    }
}

@Composable
internal fun OwnerTambahUserRoute(
    uiState: AddUserUiState,
    onFullNameChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onPinChanged: (String) -> Unit,
    onRoleSelected: (String) -> Unit,
    onOutletSelected: (String) -> Unit = {},
    onSave: () -> Unit,
    onRetryRoles: () -> Unit,
    onBack: () -> Unit,
    onDashboardClick: () -> Unit
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val initialRoleId by rememberSaveable { mutableStateOf(uiState.selectedRoleId) }
    val initialOutletId by rememberSaveable { mutableStateOf(uiState.selectedOutletId) }

    var nameErrorLocal by remember { mutableStateOf<String?>(null) }
    var usernameErrorLocal by remember { mutableStateOf<String?>(null) }
    var emailErrorLocal by remember { mutableStateOf<String?>(null) }
    var passwordErrorLocal by remember { mutableStateOf<String?>(null) }
    var pinErrorLocal by remember { mutableStateOf<String?>(null) }
    var nameBlurValidated by remember { mutableStateOf(false) }
    var usernameBlurValidated by remember { mutableStateOf(false) }
    var emailBlurValidated by remember { mutableStateOf(false) }
    var passwordBlurValidated by remember { mutableStateOf(false) }
    var pinBlurValidated by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var pendingNavAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var dismissedToast by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.errorMessage) {
        dismissedToast = false
    }

    val hasChanges = uiState.fullName.isNotEmpty() ||
        uiState.username.isNotEmpty() ||
        uiState.email.isNotEmpty() ||
        uiState.password.isNotEmpty() ||
        uiState.pin.isNotEmpty() ||
        (initialRoleId != null && uiState.selectedRoleId != initialRoleId) ||
        (uiState.outlets.size > 1 && initialOutletId != null && uiState.selectedOutletId != initialOutletId)

    fun requestLeave(target: () -> Unit) {
        if (uiState.isSubmitting) return
        if (hasChanges) {
            pendingNavAction = target
            showDiscardDialog = true
        } else {
            target()
        }
    }

    BackHandler(enabled = !uiState.isSubmitting) {
        requestLeave(onBack)
    }

    fun handleNavSelect(destination: DashboardNavDestination) {
        val target: () -> Unit = {
            when (destination) {
                DashboardNavDestination.BERANDA ->
                    destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
                DashboardNavDestination.TRANSAKSI ->
                    destinationNavigator?.invoke(AdminDestination.TransactionsHub)
                DashboardNavDestination.KEUANGAN ->
                    destinationNavigator?.invoke(AdminDestination.FinanceHub)
                DashboardNavDestination.STOK ->
                    destinationNavigator?.invoke(AdminDestination.StockHub)
                DashboardNavDestination.MENU -> onBack()
            }
        }
        requestLeave(target)
    }

    fun submitForm() {
        if (uiState.isSubmitting) return
        val nameErr = validateOwnerUserFullName(uiState.fullName)
        val userErr = validateOwnerUsername(uiState.username)
        val mailErr = validateOwnerUserEmail(uiState.email)
        val passErr = validateOwnerUserPassword(uiState.password)
        val pinErr = validateOwnerUserPin(uiState.pin)
        nameErrorLocal = nameErr
        usernameErrorLocal = userErr
        emailErrorLocal = mailErr
        passwordErrorLocal = passErr
        pinErrorLocal = pinErr
        if (nameErr != null || userErr != null || mailErr != null || passErr != null || pinErr != null) {
            return
        }
        onSave()
    }

    val isInitialRoleError = uiState.roles.isEmpty() && !uiState.isLoadingRoles && uiState.errorMessage != null
    val serverTarget = if (uiState.roles.isNotEmpty()) classifyUserSaveError(uiState.errorMessage) else TambahUserServerTarget.NONE

    Box(modifier = Modifier.fillMaxSize()) {
        OwnerUserFormScreen(
            isEditMode = false,
            isLoadingInitial = uiState.isLoadingRoles && uiState.roles.isEmpty(),
            initialLoadError = if (isInitialRoleError) uiState.errorMessage else null,
            roles = uiState.roles,
            selectedRoleId = uiState.selectedRoleId,
            outlets = uiState.outlets,
            selectedOutletId = uiState.selectedOutletId,
            fullName = uiState.fullName,
            username = uiState.username,
            email = uiState.email,
            password = uiState.password,
            pin = uiState.pin,
            fullNameError = nameErrorLocal ?: if (serverTarget == TambahUserServerTarget.FULL_NAME) uiState.errorMessage else null,
            usernameError = usernameErrorLocal ?: if (serverTarget == TambahUserServerTarget.USERNAME) uiState.errorMessage else null,
            emailError = emailErrorLocal ?: if (serverTarget == TambahUserServerTarget.EMAIL) uiState.errorMessage else null,
            passwordError = passwordErrorLocal ?: if (serverTarget == TambahUserServerTarget.PASSWORD) uiState.errorMessage else null,
            pinError = pinErrorLocal ?: if (serverTarget == TambahUserServerTarget.PIN) uiState.errorMessage else null,
            isSaving = uiState.isSubmitting,
            hasChanges = hasChanges,
            onRoleSelected = onRoleSelected,
            onOutletSelected = onOutletSelected,
            onFullNameChange = { value ->
                val clipped = value.take(120)
                onFullNameChanged(clipped)
                if (nameBlurValidated || nameErrorLocal != null) {
                    nameErrorLocal = validateOwnerUserFullName(clipped)
                }
            },
            onFullNameBlur = {
                nameBlurValidated = true
                if (uiState.fullName.isNotEmpty() || nameErrorLocal != null) {
                    nameErrorLocal = validateOwnerUserFullName(uiState.fullName)
                }
            },
            onUsernameChange = { value ->
                val clipped = value.take(60)
                onUsernameChanged(clipped)
                if (usernameBlurValidated || usernameErrorLocal != null) {
                    usernameErrorLocal = validateOwnerUsername(clipped)
                }
            },
            onUsernameBlur = {
                usernameBlurValidated = true
                if (uiState.username.isNotEmpty() || usernameErrorLocal != null) {
                    usernameErrorLocal = validateOwnerUsername(uiState.username)
                }
            },
            onEmailChange = { value ->
                val clipped = value.take(120)
                onEmailChanged(clipped)
                if (emailBlurValidated || emailErrorLocal != null) {
                    emailErrorLocal = validateOwnerUserEmail(clipped)
                }
            },
            onEmailBlur = {
                emailBlurValidated = true
                emailErrorLocal = validateOwnerUserEmail(uiState.email)
            },
            onPasswordChange = { value ->
                val clipped = value.take(100)
                onPasswordChanged(clipped)
                if (passwordBlurValidated || passwordErrorLocal != null) {
                    passwordErrorLocal = validateOwnerUserPassword(clipped)
                }
            },
            onPasswordBlur = {
                passwordBlurValidated = true
                if (uiState.password.isNotEmpty() || passwordErrorLocal != null) {
                    passwordErrorLocal = validateOwnerUserPassword(uiState.password)
                }
            },
            onPinChange = { value ->
                val digits = value.filter(Char::isDigit).take(6)
                onPinChanged(digits)
                if (pinBlurValidated || pinErrorLocal != null) {
                    pinErrorLocal = validateOwnerUserPin(digits)
                }
            },
            onPinBlur = {
                pinBlurValidated = true
                if (uiState.pin.isNotEmpty() || pinErrorLocal != null) {
                    pinErrorLocal = validateOwnerUserPin(uiState.pin)
                }
            },
            onRetryInitialLoad = onRetryRoles,
            onBack = { requestLeave(onBack) },
            onSubmit = ::submitForm,
            onNavSelect = ::handleNavSelect
        )

        val showNetworkToast = serverTarget == TambahUserServerTarget.NETWORK_TOAST && !dismissedToast
        val showGenericToast = serverTarget == TambahUserServerTarget.GENERIC_TOAST && !dismissedToast
        if (showNetworkToast || showGenericToast) {
            AppAlert(
                type = AlertType.Error,
                title = if (showNetworkToast) "Tidak dapat terhubung" else "Gagal menyimpan pengguna",
                message = uiState.errorMessage.orEmpty(),
                actionLabel = if (showNetworkToast) "Coba lagi" else null,
                isRetrying = uiState.isSubmitting,
                onAction = { submitForm() },
                visible = true,
                onDismiss = { dismissedToast = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .zIndex(99f)
                    .testTag("tambah-user-error-toast")
            )
        }
    }

    if (showDiscardDialog) {
        DiscardCustomerDialog(
            onContinueEditing = {
                showDiscardDialog = false
                pendingNavAction = null
            },
            onDiscard = {
                showDiscardDialog = false
                val target = pendingNavAction ?: onBack
                pendingNavAction = null
                target()
            },
            title = "Buang data pengguna?",
            message = "Data yang sudah diisi akan hilang.",
            dialogTestTag = "discard-user-dialog",
            continueTestTag = "discard-user-continue",
            discardTestTag = "discard-user-confirm"
        )
    }
}

@Composable
internal fun OwnerEditUserRoute(
    uiState: EditUserUiState,
    onFullNameChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onRoleSelected: (String) -> Unit,
    onOutletSelected: (String) -> Unit = {},
    onSave: () -> Unit,
    onRetryLoad: () -> Unit,
    onBack: () -> Unit,
    onDashboardClick: () -> Unit
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val preloaded = !uiState.isLoadingUser &&
        !uiState.isLoadingRoles &&
        uiState.errorMessage == null &&
        uiState.fullName.isNotEmpty()

    var hasLoadedInitial by rememberSaveable { mutableStateOf(preloaded) }
    var initialRoleId by rememberSaveable { mutableStateOf(if (preloaded) uiState.selectedRoleId else null) }
    var initialOutletId by rememberSaveable { mutableStateOf(if (preloaded) uiState.selectedOutletId else null) }
    var initialFullName by rememberSaveable { mutableStateOf(if (preloaded) uiState.fullName else "") }
    var initialUsername by rememberSaveable { mutableStateOf(if (preloaded) uiState.username else "") }
    var initialEmail by rememberSaveable { mutableStateOf(if (preloaded) uiState.email else "") }

    LaunchedEffect(uiState.isLoadingUser, uiState.isLoadingRoles, uiState.fullName, uiState.selectedRoleId, uiState.selectedOutletId) {
        if (!hasLoadedInitial && !uiState.isLoadingUser && !uiState.isLoadingRoles && uiState.fullName.isNotEmpty()) {
            initialRoleId = uiState.selectedRoleId
            initialOutletId = uiState.selectedOutletId
            initialFullName = uiState.fullName
            initialUsername = uiState.username
            initialEmail = uiState.email
            hasLoadedInitial = true
        }
    }

    var nameErrorLocal by remember { mutableStateOf<String?>(null) }
    var usernameErrorLocal by remember { mutableStateOf<String?>(null) }
    var emailErrorLocal by remember { mutableStateOf<String?>(null) }
    var nameBlurValidated by remember { mutableStateOf(false) }
    var usernameBlurValidated by remember { mutableStateOf(false) }
    var emailBlurValidated by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var pendingNavAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var dismissedToast by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.errorMessage) {
        dismissedToast = false
    }

    val hasChanges = hasLoadedInitial && (
        uiState.selectedRoleId != initialRoleId ||
            (uiState.outlets.size > 1 && uiState.selectedOutletId != initialOutletId) ||
            uiState.fullName != initialFullName ||
            uiState.username != initialUsername ||
            uiState.email != initialEmail
        )

    fun requestLeave(target: () -> Unit) {
        if (uiState.isSubmitting) return
        if (hasChanges) {
            pendingNavAction = target
            showDiscardDialog = true
        } else {
            target()
        }
    }

    BackHandler(enabled = !uiState.isSubmitting) {
        requestLeave(onBack)
    }

    fun handleNavSelect(destination: DashboardNavDestination) {
        val target: () -> Unit = {
            when (destination) {
                DashboardNavDestination.BERANDA ->
                    destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
                DashboardNavDestination.TRANSAKSI ->
                    destinationNavigator?.invoke(AdminDestination.TransactionsHub)
                DashboardNavDestination.KEUANGAN ->
                    destinationNavigator?.invoke(AdminDestination.FinanceHub)
                DashboardNavDestination.STOK ->
                    destinationNavigator?.invoke(AdminDestination.StockHub)
                DashboardNavDestination.MENU -> onBack()
            }
        }
        requestLeave(target)
    }

    fun submitForm() {
        if (uiState.isSubmitting) return
        val nameErr = validateOwnerUserFullName(uiState.fullName)
        val userErr = validateOwnerUsername(uiState.username)
        val mailErr = validateOwnerUserEmail(uiState.email)
        nameErrorLocal = nameErr
        usernameErrorLocal = userErr
        emailErrorLocal = mailErr
        if (nameErr != null || userErr != null || mailErr != null) {
            return
        }
        onSave()
    }

    val isLoadingInitial = uiState.isLoadingUser || uiState.isLoadingRoles
    val initialLoadError = if (!hasLoadedInitial && !isLoadingInitial && uiState.errorMessage != null) {
        uiState.errorMessage
    } else {
        null
    }
    val serverTarget = if (hasLoadedInitial) classifyUserSaveError(uiState.errorMessage) else TambahUserServerTarget.NONE

    Box(modifier = Modifier.fillMaxSize()) {
        OwnerUserFormScreen(
            isEditMode = true,
            isLoadingInitial = isLoadingInitial && !hasLoadedInitial,
            initialLoadError = initialLoadError,
            roles = uiState.roles,
            selectedRoleId = uiState.selectedRoleId,
            outlets = uiState.outlets,
            selectedOutletId = uiState.selectedOutletId,
            fullName = uiState.fullName,
            username = uiState.username,
            email = uiState.email,
            password = "",
            pin = "",
            fullNameError = nameErrorLocal ?: if (serverTarget == TambahUserServerTarget.FULL_NAME) uiState.errorMessage else null,
            usernameError = usernameErrorLocal ?: if (serverTarget == TambahUserServerTarget.USERNAME) uiState.errorMessage else null,
            emailError = emailErrorLocal ?: if (serverTarget == TambahUserServerTarget.EMAIL) uiState.errorMessage else null,
            passwordError = null,
            pinError = null,
            isSaving = uiState.isSubmitting,
            hasChanges = hasChanges,
            onRoleSelected = onRoleSelected,
            onOutletSelected = onOutletSelected,
            onFullNameChange = { value ->
                val clipped = value.take(120)
                onFullNameChanged(clipped)
                if (nameBlurValidated || nameErrorLocal != null) {
                    nameErrorLocal = validateOwnerUserFullName(clipped)
                }
            },
            onFullNameBlur = {
                nameBlurValidated = true
                if (uiState.fullName.isNotEmpty() || nameErrorLocal != null) {
                    nameErrorLocal = validateOwnerUserFullName(uiState.fullName)
                }
            },
            onUsernameChange = { value ->
                val clipped = value.take(60)
                onUsernameChanged(clipped)
                if (usernameBlurValidated || usernameErrorLocal != null) {
                    usernameErrorLocal = validateOwnerUsername(clipped)
                }
            },
            onUsernameBlur = {
                usernameBlurValidated = true
                if (uiState.username.isNotEmpty() || usernameErrorLocal != null) {
                    usernameErrorLocal = validateOwnerUsername(uiState.username)
                }
            },
            onEmailChange = { value ->
                val clipped = value.take(120)
                onEmailChanged(clipped)
                if (emailBlurValidated || emailErrorLocal != null) {
                    emailErrorLocal = validateOwnerUserEmail(clipped)
                }
            },
            onEmailBlur = {
                emailBlurValidated = true
                emailErrorLocal = validateOwnerUserEmail(uiState.email)
            },
            onPasswordChange = {},
            onPinChange = {},
            onRetryInitialLoad = onRetryLoad,
            onBack = { requestLeave(onBack) },
            onSubmit = ::submitForm,
            onNavSelect = ::handleNavSelect
        )

        val showNetworkToast = serverTarget == TambahUserServerTarget.NETWORK_TOAST && !dismissedToast
        val showGenericToast = serverTarget == TambahUserServerTarget.GENERIC_TOAST && !dismissedToast
        if (showNetworkToast || showGenericToast) {
            AppAlert(
                type = AlertType.Error,
                title = if (showNetworkToast) "Tidak dapat terhubung" else "Gagal menyimpan perubahan",
                message = uiState.errorMessage.orEmpty(),
                actionLabel = if (showNetworkToast) "Coba lagi" else null,
                isRetrying = uiState.isSubmitting,
                onAction = { submitForm() },
                visible = true,
                onDismiss = { dismissedToast = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .zIndex(99f)
                    .testTag("tambah-user-error-toast")
            )
        }
    }

    if (showDiscardDialog) {
        DiscardCustomerDialog(
            onContinueEditing = {
                showDiscardDialog = false
                pendingNavAction = null
            },
            onDiscard = {
                showDiscardDialog = false
                val target = pendingNavAction ?: onBack
                pendingNavAction = null
                target()
            },
            title = "Buang perubahan?",
            message = "Perubahan yang belum disimpan akan hilang.",
            dialogTestTag = "discard-user-dialog",
            continueTestTag = "discard-user-continue",
            discardTestTag = "discard-user-confirm"
        )
    }
}

@Composable
internal fun OwnerUserFormScreen(
    isEditMode: Boolean,
    isLoadingInitial: Boolean = false,
    initialLoadError: String? = null,
    roles: List<UserRole>,
    selectedRoleId: String?,
    outlets: List<OutletOption> = emptyList(),
    selectedOutletId: String? = null,
    fullName: String,
    username: String,
    email: String,
    password: String,
    pin: String,
    fullNameError: String? = null,
    usernameError: String? = null,
    emailError: String? = null,
    passwordError: String? = null,
    pinError: String? = null,
    isSaving: Boolean = false,
    hasChanges: Boolean = true,
    onRoleSelected: (String) -> Unit,
    onOutletSelected: (String) -> Unit = {},
    onFullNameChange: (String) -> Unit,
    onFullNameBlur: () -> Unit = {},
    onUsernameChange: (String) -> Unit,
    onUsernameBlur: () -> Unit = {},
    onEmailChange: (String) -> Unit,
    onEmailBlur: () -> Unit = {},
    onPasswordChange: (String) -> Unit,
    onPasswordBlur: () -> Unit = {},
    onPinChange: (String) -> Unit,
    onPinBlur: () -> Unit = {},
    onRetryInitialLoad: () -> Unit = {},
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val pageTitle = if (isEditMode) "Edit pengguna" else "Tambah pengguna"
    val buttonLabel = if (isEditMode) "Simpan perubahan" else "Simpan pengguna"
    val isSaveEnabled = !isLoadingInitial &&
        initialLoadError == null &&
        fullName.trim().length >= 2 &&
        username.trim().length >= 3 &&
        selectedRoleId != null &&
        (isEditMode || (CredentialValidator.isValidPasswordLength(password) && CredentialValidator.isValidPin(pin))) &&
        !isSaving &&
        (!isEditMode || hasChanges)

    val heroTitle = if (isEditMode) "Edit pengguna" else "Pengguna baru"
    val heroSubtitle = if (isEditMode) {
        "Perbarui nama, username, email, atau peran akses akun staf."
    } else {
        "Tambahkan akun admin atau kasir dengan hak akses dan PIN kasir."
    }
    val heroChecks = if (isEditMode) {
        listOf(
            "Perubahan peran langsung berlaku",
            "Password dan PIN bisa diubah dari halaman detail",
            "Akun bisa dinonaktifkan kapan saja"
        )
    } else {
        listOf(
            "Pilih peran Admin atau Kasir",
            "Password 8–72 karakter",
            "PIN 4–6 digit dipakai untuk buka layar kasir"
        )
    }

    OwnerSecondaryFormScaffold(
        title = pageTitle,
        modifier = modifier,
        activeNavDestination = DashboardNavDestination.MENU,
        onNavSelect = onNavSelect,
        topBar = {
            OwnerSecondaryBackTopBar(
                title = pageTitle,
                onBack = onBack,
                backTestTag = "tambah-user-back-btn"
            )
        },
        tabletHeroContent = {
            OwnerSecondaryFormHeroPanel(
                icon = OwnerIcons.UserSingle,
                heroTitle = heroTitle,
                heroSubtitle = heroSubtitle,
                heroChecks = heroChecks
            )
        },
        bottomBar = { isTablet ->
            if (isTablet) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 32.dp, top = 12.dp, end = 32.dp, bottom = 24.dp)
                ) {
                    SaveCustomerButton(
                        enabled = isSaveEnabled,
                        isSaving = isSaving,
                        onClick = onSubmit,
                        label = buttonLabel,
                        buttonTestTag = "tambah-user-save",
                        loadingTestTag = "tambah-user-loading"
                    )
                }
            } else {
                StickyActionBar(
                    enabled = isSaveEnabled,
                    isSaving = isSaving,
                    onSaveClick = onSubmit,
                    buttonLabel = buttonLabel,
                    buttonTestTag = "tambah-user-save",
                    loadingTestTag = "tambah-user-loading"
                )
            }
        }
    ) { isTablet ->
        UserFormFieldsColumn(
            isEditMode = isEditMode,
            isLoadingInitial = isLoadingInitial,
            initialLoadError = initialLoadError,
            roles = roles,
            selectedRoleId = selectedRoleId,
            outlets = outlets,
            selectedOutletId = selectedOutletId,
            fullName = fullName,
            username = username,
            email = email,
            password = password,
            pin = pin,
            fullNameError = fullNameError,
            usernameError = usernameError,
            emailError = emailError,
            passwordError = passwordError,
            pinError = pinError,
            isSaving = isSaving,
            onRoleSelected = onRoleSelected,
            onOutletSelected = onOutletSelected,
            onFullNameChange = onFullNameChange,
            onFullNameBlur = onFullNameBlur,
            onUsernameChange = onUsernameChange,
            onUsernameBlur = onUsernameBlur,
            onEmailChange = onEmailChange,
            onEmailBlur = onEmailBlur,
            onPasswordChange = onPasswordChange,
            onPasswordBlur = onPasswordBlur,
            onPinChange = onPinChange,
            onPinBlur = onPinBlur,
            onRetryInitialLoad = onRetryInitialLoad,
            isTablet = isTablet
        )
    }
}

@Composable
private fun UserFormFieldsColumn(
    isEditMode: Boolean,
    isLoadingInitial: Boolean,
    initialLoadError: String?,
    roles: List<UserRole>,
    selectedRoleId: String?,
    outlets: List<OutletOption> = emptyList(),
    selectedOutletId: String? = null,
    fullName: String,
    username: String,
    email: String,
    password: String,
    pin: String,
    fullNameError: String?,
    usernameError: String?,
    emailError: String?,
    passwordError: String?,
    pinError: String?,
    isSaving: Boolean,
    onRoleSelected: (String) -> Unit,
    onOutletSelected: (String) -> Unit = {},
    onFullNameChange: (String) -> Unit,
    onFullNameBlur: () -> Unit,
    onUsernameChange: (String) -> Unit,
    onUsernameBlur: () -> Unit,
    onEmailChange: (String) -> Unit,
    onEmailBlur: () -> Unit,
    onPasswordChange: (String) -> Unit,
    onPasswordBlur: () -> Unit,
    onPinChange: (String) -> Unit,
    onPinBlur: () -> Unit,
    onRetryInitialLoad: () -> Unit,
    isTablet: Boolean
) {
    when {
        isLoadingInitial -> CustomerFormSkeleton(modifier = Modifier.testTag("tambah-user-loading-skeleton"))
        initialLoadError != null -> UserEmptyCenteredError(
            message = initialLoadError,
            onRetry = onRetryInitialLoad
        )
        else -> {
            val focusManager = LocalFocusManager.current
            var showPassword by remember { mutableStateOf(false) }
            var showPin by remember { mutableStateOf(false) }
            val roleOptions = remember(roles) { roles.toRoleRadioOptions() }

            Text(
                text = "Peran pengguna",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .cssLineBoxHeight(20.dp)
                    .semantics { heading() }
            )

            RadioCardGroup(
                options = roleOptions,
                selected = selectedRoleId.orEmpty(),
                onSelect = { if (!isSaving) onRoleSelected(it) },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth()
            )

            if (outlets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Outlet penugasan",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .cssLineBoxHeight(20.dp)
                        .semantics { heading() }
                )

                val outletOptions = remember(outlets) {
                    outlets.map { outlet ->
                        RadioCardOption(
                            value = outlet.id,
                            title = outlet.name,
                            subtitle = if (outlet.code.isNotBlank()) "Kode: ${outlet.code}" else "Outlet operasional",
                            testTag = "user-outlet-${outlet.id}",
                        )
                    }
                }
                RadioCardGroup(
                    options = outletOptions,
                    selected = selectedOutletId.orEmpty(),
                    onSelect = { if (!isSaving) onOutletSelected(it) },
                    enabled = !isSaving && outlets.size > 1,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Data pengguna",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .cssLineBoxHeight(20.dp)
                    .semantics { heading() }
            )

            if (isTablet) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    FormField(
                        label = "Nama lengkap",
                        value = fullName,
                        onValueChange = onFullNameChange,
                        placeholder = "Contoh: Nama karyawan",
                        errorText = fullNameError,
                        enabled = !isSaving,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Right) }
                        ),
                        onBlur = onFullNameBlur,
                        modifier = Modifier.weight(1f),
                        testTag = "tambah-user-fullname"
                    )

                    FormField(
                        label = "Username",
                        value = username,
                        onValueChange = onUsernameChange,
                        placeholder = "mis. nama.pengguna",
                        errorText = usernameError,
                        enabled = !isSaving,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        onBlur = onUsernameBlur,
                        modifier = Modifier.weight(1f),
                        testTag = "tambah-user-username"
                    )
                }
            } else {
                FormField(
                    label = "Nama lengkap",
                    value = fullName,
                    onValueChange = onFullNameChange,
                    placeholder = "Contoh: Nama karyawan",
                    errorText = fullNameError,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    ),
                    onBlur = onFullNameBlur,
                    testTag = "tambah-user-fullname"
                )

                Spacer(modifier = Modifier.height(16.dp))

                FormField(
                    label = "Username",
                    value = username,
                    onValueChange = onUsernameChange,
                    placeholder = "cth. budi.kasir",
                    errorText = usernameError,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    ),
                    onBlur = onUsernameBlur,
                    testTag = "tambah-user-username"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            FormField(
                label = "Email",
                optional = true,
                value = email,
                onValueChange = onEmailChange,
                placeholder = "mis. nama@toko.id",
                errorText = emailError,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = if (isEditMode) ImeAction.Done else ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    onDone = { focusManager.clearFocus() }
                ),
                onBlur = onEmailBlur,
                testTag = "tambah-user-email"
            )

            if (!isEditMode) {
                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Keamanan akun",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .cssLineBoxHeight(20.dp)
                        .semantics { heading() }
                )

                if (isTablet) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        PasswordFormField(
                            label = "Password",
                            value = password,
                            onValueChange = onPasswordChange,
                            placeholder = "8–72 karakter",
                            visible = showPassword,
                            onToggleVisibility = { showPassword = !showPassword },
                            errorText = passwordError,
                            enabled = !isSaving,
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next,
                            onNext = { focusManager.moveFocus(FocusDirection.Right) },
                            onBlur = onPasswordBlur,
                            modifier = Modifier.weight(1f),
                            testTag = "tambah-user-password",
                            toggleContentDescription = "Tampilkan password"
                        )

                        PasswordFormField(
                            label = "PIN akses (4–6 digit)",
                            value = pin,
                            onValueChange = onPinChange,
                            placeholder = "4–6 angka PIN",
                            visible = showPin,
                            onToggleVisibility = { showPin = !showPin },
                            errorText = pinError,
                            helperText = "Untuk buka layar kasir cepat.",
                            enabled = !isSaving,
                            tabularNumbers = true,
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done,
                            onDone = { focusManager.clearFocus() },
                            onBlur = onPinBlur,
                            modifier = Modifier.weight(1f),
                            testTag = "tambah-user-pin",
                            toggleContentDescription = "Tampilkan PIN"
                        )
                    }
                } else {
                    PasswordFormField(
                        label = "Password",
                        value = password,
                        onValueChange = onPasswordChange,
                        placeholder = "8–72 karakter",
                        visible = showPassword,
                        onToggleVisibility = { showPassword = !showPassword },
                        errorText = passwordError,
                        enabled = !isSaving,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        onBlur = onPasswordBlur,
                        testTag = "tambah-user-password",
                        toggleContentDescription = "Tampilkan password"
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    PasswordFormField(
                        label = "PIN akses (4–6 digit)",
                        value = pin,
                        onValueChange = onPinChange,
                        placeholder = "4–6 angka PIN",
                        visible = showPin,
                        onToggleVisibility = { showPin = !showPin },
                        errorText = pinError,
                        helperText = "Digunakan untuk membuka layar kasir dengan cepat.",
                        enabled = !isSaving,
                        tabularNumbers = true,
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                        onDone = { focusManager.clearFocus() },
                        onBlur = onPinBlur,
                        testTag = "tambah-user-pin",
                        toggleContentDescription = "Tampilkan PIN"
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    errorText: String?,
    enabled: Boolean,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    testTag: String,
    toggleContentDescription: String,
    modifier: Modifier = Modifier,
    helperText: String? = null,
    tabularNumbers: Boolean = false,
    onNext: (() -> Unit)? = null,
    onDone: (() -> Unit)? = null,
    onBlur: () -> Unit
) {
    FormField(
        label = label,
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        helperText = helperText,
        errorText = errorText,
        enabled = enabled,
        tabularNumbers = tabularNumbers,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onNext = { onNext?.invoke() },
            onDone = { onDone?.invoke() }
        ),
        onBlur = onBlur,
        trailingContent = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onToggleVisibility
                    )
                    .semantics { contentDescription = toggleContentDescription },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = Muted,
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        modifier = modifier,
        testTag = testTag
    )
}

private fun sampleUserRoles(): List<UserRole> = listOf(
    UserRole(id = "r-kasir", name = "KASIR")
)

@Preview(
    name = "OwnerTambahUserPhone",
    showBackground = true,
    widthDp = 390,
    heightDp = 920
)
@Composable
internal fun OwnerTambahUserPhonePreview() {
    TbterminalappTheme {
        OwnerUserFormScreen(
            isEditMode = false,
            roles = sampleUserRoles(),
            selectedRoleId = "r-kasir",
            fullName = "",
            username = "",
            email = "",
            password = "",
            pin = "",
            onRoleSelected = {},
            onFullNameChange = {},
            onUsernameChange = {},
            onEmailChange = {},
            onPasswordChange = {},
            onPinChange = {},
            onBack = {},
            onSubmit = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "OwnerTambahUserTablet",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerTambahUserTabletPreview() {
    TbterminalappTheme {
        OwnerUserFormScreen(
            isEditMode = false,
            roles = sampleUserRoles(),
            selectedRoleId = "r-kasir",
            fullName = "Andi Pratama",
            username = "andi.kasir",
            email = "andi@toko.id",
            password = "",
            pin = "",
            onRoleSelected = {},
            onFullNameChange = {},
            onUsernameChange = {},
            onEmailChange = {},
            onPasswordChange = {},
            onPinChange = {},
            onBack = {},
            onSubmit = {},
            onNavSelect = {}
        )
    }
}
