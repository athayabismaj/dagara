package id.dagara.app.ui.managerapproval

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.components.AppAlertDialog
import id.dagara.app.ui.components.AppModalPrimaryButton
import id.dagara.app.ui.components.AppModalSecondaryButton
import id.dagara.app.ui.dashboard.owner.ownerTextStyle
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.SurfaceWhite
import kotlinx.coroutines.launch

data class OwnerPinSetupBridge(
    val isActiveSessionOwner: Boolean,
    val isCurrentUserPinConfirmed: suspend () -> Boolean,
    val createOwnerPin: suspend (currentPassword: String, newPin: String) -> RepositoryResult<Unit>,
)

internal val LocalOwnerPinSetupBridge = staticCompositionLocalOf<OwnerPinSetupBridge?> { null }

@Composable
fun ManagerApprovalDialog(
    context: ManagerApprovalContext,
    repository: ManagerApprovalRepository,
    onDismiss: () -> Unit,
    onApproved: (ManagerApprovalGrant) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ManagerApprovalViewModel = viewModel(
        key = "manager-approval-${context.action}-${context.resourceId}",
        factory = ManagerApprovalViewModel.factory(context, repository),
    ),
    canCreateOwnerPinOnDemand: Boolean? = null,
    onCreateOwnerPin: (suspend (currentPassword: String, newPin: String) -> RepositoryResult<Unit>)? = null,
) {
    ManagerApprovalDialogContent(
        context = context,
        repository = repository,
        onDismiss = onDismiss,
        onApproved = onApproved,
        modifier = modifier,
        viewModel = viewModel,
        canCreateOwnerPinOnDemand = canCreateOwnerPinOnDemand,
        onCreateOwnerPin = onCreateOwnerPin,
        wrapInAlertDialog = true,
        autoFocusUsername = true,
    )
}

@Composable
internal fun ManagerApprovalDialogContent(
    context: ManagerApprovalContext,
    repository: ManagerApprovalRepository,
    onDismiss: () -> Unit,
    onApproved: (ManagerApprovalGrant) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ManagerApprovalViewModel = viewModel(
        key = "manager-approval-${context.action}-${context.resourceId}",
        factory = ManagerApprovalViewModel.factory(context, repository),
    ),
    canCreateOwnerPinOnDemand: Boolean? = null,
    onCreateOwnerPin: (suspend (currentPassword: String, newPin: String) -> RepositoryResult<Unit>)? = null,
    wrapInAlertDialog: Boolean = true,
    autoFocusUsername: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val bridge = LocalOwnerPinSetupBridge.current
    val createPinAction = onCreateOwnerPin ?: bridge?.createOwnerPin
    var canOfferPinSetup by remember(canCreateOwnerPinOnDemand, bridge) {
        mutableStateOf(canCreateOwnerPinOnDemand == true)
    }
    var showCreatePinDialog by remember { mutableStateOf(false) }
    var pinCreatedMessage by remember { mutableStateOf<String?>(null) }
    val usernameFocus = remember { FocusRequester() }
    val pinFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val submitting = state.phase == ManagerApprovalUiPhase.SUBMITTING

    LaunchedEffect(canCreateOwnerPinOnDemand, bridge) {
        if (canCreateOwnerPinOnDemand == null && bridge != null && bridge.isActiveSessionOwner) {
            canOfferPinSetup = !runCatching { bridge.isCurrentUserPinConfirmed() }.getOrDefault(true)
        }
    }

    LaunchedEffect(state.errorMessage, canCreateOwnerPinOnDemand, bridge) {
        val error = state.errorMessage ?: return@LaunchedEffect
        val allowSetup = canCreateOwnerPinOnDemand ?: (bridge?.isActiveSessionOwner == true)
        if (allowSetup && isPinNotSetApprovalError("", error)) {
            canOfferPinSetup = true
        }
    }

    LaunchedEffect(state.grant?.approvalId) {
        val grant = state.grant ?: return@LaunchedEffect
        viewModel.acknowledgeSuccess()
        onApproved(grant)
        onDismiss()
    }

    fun dismissSafely() {
        if (submitting) return
        focusManager.clearFocus(force = true)
        viewModel.clearSensitiveData()
        onDismiss()
    }

    val dialogBody: @Composable () -> Unit = {
        if (autoFocusUsername) {
            LaunchedEffect(Unit) {
                runCatching { usernameFocus.requestFocus() }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Tindakan",
                    style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Muted)
                )
                Text(
                    text = context.action.displayName,
                    style = ownerTextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                )
            }
            val currentError = state.errorMessage
            val isUsernameError = currentError != null && (
                currentError.contains("akun", ignoreCase = true) ||
                    currentError.contains("username", ignoreCase = true) ||
                ((currentError.contains("owner", ignoreCase = true) ||
                    currentError.contains("pemilik", ignoreCase = true) ||
                    currentError.contains("manager", ignoreCase = true)) &&
                    !currentError.contains("PIN", ignoreCase = true))
                )
            val isPinError = currentError != null && !isUsernameError

            OutlinedTextField(
                value = state.approverUsername,
                onValueChange = viewModel::onUsernameChanged,
                enabled = !submitting,
                label = { Text("Akun pemilik") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                singleLine = true,
                isError = isUsernameError,
                supportingText = if (isUsernameError) {
                    {
                        Text(
                            text = currentError.orEmpty(),
                            style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = FieldErrorColor)
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { pinFocus.requestFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(usernameFocus).testTag("approval-username-input"),
                shape = RoundedCornerShape(12.dp),
            )
            OutlinedTextField(
                value = state.approverPin,
                onValueChange = viewModel::onPinChanged,
                enabled = !submitting,
                label = { Text("PIN pemilik") },
                leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                isError = isPinError,
                supportingText = if (isPinError) {
                    {
                        Text(
                            text = currentError.orEmpty(),
                            style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = FieldErrorColor)
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = {
                    focusManager.clearFocus()
                    viewModel.submit()
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(pinFocus).testTag("approval-pin-input"),
                shape = RoundedCornerShape(12.dp),
            )
            Text(
                text = "PIN hanya digunakan untuk verifikasi dan tidak disimpan pada perangkat.",
                style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = Muted)
            )
            if (pinCreatedMessage != null) {
                Text(
                    text = pinCreatedMessage.orEmpty(),
                    style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Brand)
                )
            }
            if (canOfferPinSetup && createPinAction != null) {
                TextButton(
                    onClick = { showCreatePinDialog = true },
                    enabled = !submitting,
                    modifier = Modifier.testTag("approval-create-pin-button"),
                ) {
                    Text(
                        text = "Belum punya PIN? Buat PIN",
                        style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Brand)
                    )
                }
            }
        }
    }

    if (wrapInAlertDialog) {
        AppAlertDialog(
            title = "Persetujuan pemilik diperlukan",
            onDismiss = ::dismissSafely,
            confirmText = if (submitting) "Memverifikasi" else "Setujui",
            onConfirm = {
                focusManager.clearFocus()
                viewModel.submit()
            },
            dismissText = "Batal",
            onDismissClick = ::dismissSafely,
            icon = Icons.Outlined.AdminPanelSettings,
            iconTint = Brand,
            iconBackgroundColor = BrandTint,
            confirmEnabled = !submitting,
            isLoading = submitting,
            dismissOnClickOutside = !submitting,
            modifier = modifier,
            confirmTestTag = "approval-submit-button"
        ) {
            dialogBody()
        }
    } else {
        Surface(
            modifier = modifier,
            color = SurfaceWhite,
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Persetujuan pemilik diperlukan",
                    style = ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )
                dialogBody()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppModalSecondaryButton(
                        text = "Batal",
                        onClick = ::dismissSafely,
                        enabled = !submitting,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    AppModalPrimaryButton(
                        text = "Setujui",
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.submit()
                        },
                        enabled = !submitting,
                        isLoading = submitting,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                        testTag = "approval-submit-button"
                    )
                }
            }
        }
    }

    if (showCreatePinDialog && createPinAction != null) {
        OnDemandOwnerPinCreateDialog(
            onDismiss = { showCreatePinDialog = false },
            onPinCreated = {
                showCreatePinDialog = false
                canOfferPinSetup = false
                pinCreatedMessage = "PIN berhasil dibuat. Masukkan PIN baru untuk menyetujui."
            },
            onSubmit = createPinAction,
            wrapInAlertDialog = wrapInAlertDialog,
        )
    }
}

@Composable
private fun OnDemandOwnerPinCreateDialog(
    onDismiss: () -> Unit,
    onPinCreated: () -> Unit,
    onSubmit: suspend (currentPassword: String, newPin: String) -> RepositoryResult<Unit>,
    wrapInAlertDialog: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    var currentPassword by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun clearSensitive() {
        currentPassword = ""
        newPin = ""
        confirmPin = ""
    }

    DisposableEffect(Unit) {
        onDispose { clearSensitive() }
    }

    val handleSubmit: () -> Unit = {
        val newPinError = CredentialValidator.validateNewPin(
            pin = newPin,
            requiredMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
            formatMessage = "PIN baru harus terdiri dari ${CredentialValidator.PIN_EXACT_LENGTH} digit angka.",
        )
        if (currentPassword.isBlank()) {
            errorMessage = "Kata sandi saat ini wajib diisi."
        } else if (newPinError != null) {
            errorMessage = newPinError
        } else if (newPin != confirmPin) {
            errorMessage = "Konfirmasi PIN tidak cocok."
        } else {
            val passwordSnap = currentPassword
            val pinSnap = newPin
            clearSensitive()
            isSaving = true
            errorMessage = null
            scope.launch {
                when (val res = onSubmit(passwordSnap, pinSnap)) {
                    is RepositoryResult.Success -> {
                        isSaving = false
                        onPinCreated()
                    }
                    is RepositoryResult.Error -> {
                        isSaving = false
                        errorMessage = res.message
                    }
                    is RepositoryResult.Exception -> {
                        isSaving = false
                        errorMessage = "PIN belum tersimpan. Periksa internet, lalu coba lagi."
                    }
                }
            }
        }
    }

    val createBody: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Buat 6 digit PIN pemilik untuk persetujuan dan kunci layar.",
                style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
            )
            OutlinedTextField(
                value = currentPassword,
                onValueChange = {
                    currentPassword = it
                    errorMessage = null
                },
                enabled = !isSaving,
                label = { Text("Masukkan password akun Anda untuk konfirmasi") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("approval-create-pin-password"),
            )
            OutlinedTextField(
                value = newPin,
                onValueChange = {
                    newPin = it.filter(Char::isDigit).take(CredentialValidator.PIN_MAX_LENGTH)
                    errorMessage = null
                },
                enabled = !isSaving,
                label = { Text("PIN baru (6 digit)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Next,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("approval-create-pin-new"),
            )
            OutlinedTextField(
                value = confirmPin,
                onValueChange = {
                    confirmPin = it.filter(Char::isDigit).take(CredentialValidator.PIN_MAX_LENGTH)
                    errorMessage = null
                },
                enabled = !isSaving,
                label = { Text("Konfirmasi PIN baru") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = ImeAction.Done,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("approval-create-pin-confirm"),
            )
            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = ownerTextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = FieldErrorColor)
                )
            }
        }
    }

    if (wrapInAlertDialog) {
        AppAlertDialog(
            title = "Buat PIN pemilik",
            onDismiss = {
                if (!isSaving) {
                    clearSensitive()
                    onDismiss()
                }
            },
            confirmText = "Simpan PIN",
            onConfirm = handleSubmit,
            dismissText = "Batal",
            onDismissClick = {
                clearSensitive()
                onDismiss()
            },
            confirmEnabled = !isSaving,
            isLoading = isSaving,
            dismissOnClickOutside = !isSaving,
            dialogTestTag = "approval-create-pin-dialog",
            confirmTestTag = "approval-create-pin-submit"
        ) {
            createBody()
        }
    } else {
        Surface(
            modifier = Modifier.testTag("approval-create-pin-dialog"),
            color = SurfaceWhite,
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Buat PIN pemilik",
                    style = ownerTextStyle(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    )
                )
                createBody()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppModalSecondaryButton(
                        text = "Batal",
                        onClick = {
                            clearSensitive()
                            onDismiss()
                        },
                        enabled = !isSaving,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    AppModalPrimaryButton(
                        text = "Simpan PIN",
                        onClick = handleSubmit,
                        enabled = !isSaving,
                        isLoading = isSaving,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                        testTag = "approval-create-pin-submit"
                    )
                }
            }
        }
    }
}

