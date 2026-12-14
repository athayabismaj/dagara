package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.ui.auth.AlertType
import id.dagara.app.ui.auth.AppAlert
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.suppliers.SupplierUiState
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.TbterminalappTheme

private val SupplierActiveDotColor = Color(0xFF1F9D63)

internal enum class TambahSupplierServerTarget {
    NONE,
    NAME,
    PHONE,
    PAYMENT_TERM,
    NETWORK_TOAST,
    GENERIC_TOAST
}

internal fun validateOwnerSupplierName(rawName: String): String? {
    val trimmed = rawName.trim()
    return when {
        trimmed.isEmpty() -> "Nama supplier wajib diisi."
        trimmed.length < 2 -> "Nama supplier minimal 2 karakter."
        trimmed.length > 120 -> "Nama supplier maksimal 120 karakter."
        else -> null
    }
}

internal fun validateOwnerSupplierPhone(rawPhone: String): String? {
    val trimmed = rawPhone.trim()
    if (trimmed.isEmpty()) return null
    val digits = trimmed.filter(Char::isDigit)
    return if (digits.length in 7..15) null else "Nomor telepon tidak valid."
}

internal fun classifySupplierSaveError(message: String?): TambahSupplierServerTarget {
    if (message.isNullOrBlank()) return TambahSupplierServerTarget.NONE
    val lower = message.lowercase()
    val isSuccess = listOf("berhasil", "disimpan").all { it in lower }
    if (isSuccess) return TambahSupplierServerTarget.NONE
    if (UserFacingErrorMapper.isNetworkOrServerMessage(message)) return TambahSupplierServerTarget.NETWORK_TOAST
    val isPhone = listOf("hp", "telepon", "nomor", "phone").any { it in lower }
    if (isPhone) return TambahSupplierServerTarget.PHONE
    val isTerm = listOf("termin", "payment").any { it in lower }
    if (isTerm) return TambahSupplierServerTarget.PAYMENT_TERM
    val isName = listOf("nama", "name", "duplikat", "sudah ada", "terdaftar").any { it in lower }
    if (isName) return TambahSupplierServerTarget.NAME
    return TambahSupplierServerTarget.GENERIC_TOAST
}

@Composable
internal fun OwnerTambahSupplierRoute(
    uiState: SupplierUiState,
    onNameChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onPaymentTermChanged: (String) -> Unit,
    onSave: () -> Unit,
    onSavedReset: () -> Unit,
    onCancel: () -> Unit,
    onDashboardClick: () -> Unit,
    onDismissMessage: () -> Unit
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val navigateBack: () -> Unit = onCancel
    val isEditMode = uiState.editingSupplier != null
    val editKey = uiState.editingSupplier?.id ?: "new"

    val initialName by rememberSaveable(editKey) { mutableStateOf(uiState.nameInput) }
    val initialPhone by rememberSaveable(editKey) { mutableStateOf(uiState.phoneInput) }
    val initialTerm by rememberSaveable(editKey) { mutableStateOf(uiState.paymentTermInput) }
    val initialAddress by rememberSaveable(editKey) { mutableStateOf(uiState.addressInput) }

    var nameErrorLocal by remember(editKey) { mutableStateOf<String?>(null) }
    var phoneErrorLocal by remember(editKey) { mutableStateOf<String?>(null) }
    var termErrorLocal by remember(editKey) { mutableStateOf<String?>(null) }
    var nameBlurValidated by remember(editKey) { mutableStateOf(false) }
    var phoneBlurValidated by remember(editKey) { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var pendingNavAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var dismissedToast by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) {
            OwnerSupplierToastBridge.setPendingSuccess(
                if (isEditMode) "Perubahan supplier disimpan" else "Supplier ditambahkan"
            )
            onSavedReset()
            onCancel()
        }
    }

    LaunchedEffect(uiState.message) {
        dismissedToast = false
    }

    val hasChanges = if (isEditMode) {
        uiState.nameInput != initialName ||
            uiState.phoneInput != initialPhone ||
            uiState.paymentTermInput != initialTerm ||
            uiState.addressInput != initialAddress
    } else {
        uiState.nameInput.isNotEmpty() ||
            uiState.phoneInput.isNotEmpty() ||
            uiState.addressInput.isNotEmpty() ||
            (uiState.paymentTermInput.isNotEmpty() && uiState.paymentTermInput != "30")
    }

    fun requestLeave(target: () -> Unit) {
        if (uiState.isSaving) return
        if (hasChanges) {
            pendingNavAction = target
            showDiscardDialog = true
        } else {
            onCancel()
            if (target !== onCancel) target()
        }
    }

    BackHandler(enabled = !uiState.isSaving) {
        requestLeave(navigateBack)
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
                DashboardNavDestination.MENU -> navigateBack()
            }
        }
        requestLeave(target)
    }

    fun submitForm() {
        if (uiState.isSaving) return
        val nameErr = validateOwnerSupplierName(uiState.nameInput)
        val phoneErr = validateOwnerSupplierPhone(uiState.phoneInput)
        nameErrorLocal = nameErr
        phoneErrorLocal = phoneErr
        termErrorLocal = null
        if (nameErr != null || phoneErr != null) {
            return
        }
        if (uiState.paymentTermInput.isBlank()) {
            onPaymentTermChanged("0")
        }
        onSave()
    }

    val serverTarget = classifySupplierSaveError(uiState.message)
    val effectiveNameError = nameErrorLocal
        ?: if (serverTarget == TambahSupplierServerTarget.NAME) uiState.message else null
    val effectivePhoneError = phoneErrorLocal
        ?: if (serverTarget == TambahSupplierServerTarget.PHONE) uiState.message else null
    val effectiveTermError = termErrorLocal
        ?: if (serverTarget == TambahSupplierServerTarget.PAYMENT_TERM) uiState.message else null

    Box(modifier = Modifier.fillMaxSize()) {
        OwnerTambahSupplierScreen(
            name = uiState.nameInput,
            phone = uiState.phoneInput,
            paymentTermDigits = uiState.paymentTermInput,
            address = uiState.addressInput,
            nameError = effectiveNameError,
            phoneError = effectivePhoneError,
            paymentTermError = effectiveTermError,
            isSaving = uiState.isSaving,
            isEditMode = isEditMode,
            hasChanges = hasChanges,
            onNameChange = { value ->
                val clipped = value.take(120)
                onNameChanged(clipped)
                if (nameBlurValidated || nameErrorLocal != null) {
                    nameErrorLocal = validateOwnerSupplierName(clipped)
                }
            },
            onNameBlur = {
                nameBlurValidated = true
                if (uiState.nameInput.isNotEmpty() || nameErrorLocal != null) {
                    nameErrorLocal = validateOwnerSupplierName(uiState.nameInput)
                }
            },
            onPhoneChange = { value ->
                val filtered = value.filter { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }.take(20)
                onPhoneChanged(filtered)
                if (phoneBlurValidated || phoneErrorLocal != null) {
                    phoneErrorLocal = validateOwnerSupplierPhone(filtered)
                }
            },
            onPhoneBlur = {
                phoneBlurValidated = true
                phoneErrorLocal = validateOwnerSupplierPhone(uiState.phoneInput)
            },
            onPaymentTermChange = { raw ->
                val digits = raw.filter(Char::isDigit).take(4)
                val clamped = digits.toIntOrNull()?.let { value ->
                    if (value > 3650) "3650" else value.toString()
                }.orEmpty()
                termErrorLocal = null
                onPaymentTermChanged(clamped)
            },
            onAddressChange = { value ->
                onAddressChanged(value.take(500))
            },
            onBack = { requestLeave(navigateBack) },
            onSubmit = ::submitForm,
            onNavSelect = ::handleNavSelect
        )

        val showNetworkToast = serverTarget == TambahSupplierServerTarget.NETWORK_TOAST && !dismissedToast
        val showGenericToast = serverTarget == TambahSupplierServerTarget.GENERIC_TOAST && !dismissedToast
        if (showNetworkToast || showGenericToast) {
            AppAlert(
                type = AlertType.Error,
                title = if (showNetworkToast) "Tidak dapat terhubung" else "Gagal menyimpan supplier",
                message = uiState.message.orEmpty(),
                actionLabel = if (showNetworkToast) "Coba lagi" else null,
                isRetrying = uiState.isSaving,
                onAction = { submitForm() },
                visible = true,
                onDismiss = {
                    dismissedToast = true
                    onDismissMessage()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .zIndex(99f)
                    .testTag("tambah-supplier-error-toast")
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
                val target = pendingNavAction ?: navigateBack
                pendingNavAction = null
                onCancel()
                if (target !== onCancel) target()
            },
            title = if (isEditMode) "Buang perubahan?" else "Buang data supplier?",
            message = if (isEditMode) {
                "Perubahan yang belum disimpan akan hilang."
            } else {
                "Data yang sudah diisi akan hilang."
            },
            dialogTestTag = "discard-supplier-dialog",
            continueTestTag = "discard-supplier-continue",
            discardTestTag = "discard-supplier-confirm"
        )
    }
}

@Composable
internal fun OwnerTambahSupplierScreen(
    name: String,
    phone: String,
    paymentTermDigits: String,
    address: String,
    nameError: String? = null,
    phoneError: String? = null,
    paymentTermError: String? = null,
    addressError: String? = null,
    isSaving: Boolean = false,
    onNameChange: (String) -> Unit,
    onNameBlur: () -> Unit = {},
    onPhoneChange: (String) -> Unit,
    onPhoneBlur: () -> Unit = {},
    onPaymentTermChange: (String) -> Unit,
    onAddressChange: (String) -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    isEditMode: Boolean = false,
    hasChanges: Boolean = true,
    forceNameFocusBorderForPreview: Boolean = false
) {
    val pageTitle = if (isEditMode) "Edit supplier" else "Tambah supplier"
    val buttonLabel = if (isEditMode) "Simpan perubahan" else "Simpan supplier"
    val isSaveEnabled = name.trim().length >= 2 &&
        !isSaving &&
        (!isEditMode || hasChanges)

    val focusManager = LocalFocusManager.current
    val heroTitle = if (isEditMode) "Edit supplier" else "Supplier baru"
    val heroSubtitle = if (isEditMode) {
        "Perbarui informasi kontak, termin bayar, atau alamat supplier."
    } else {
        "Dipakai untuk mencatat pembelian, termin bayar, dan stok masuk."
    }
    val heroChecks = if (isEditMode) {
        listOf(
            "Nama supplier wajib terisi",
            "Perubahan termin bayar langsung berlaku",
            "Data kontak terhubung ke riwayat pembelian"
        )
    } else {
        listOf(
            "Hanya nama supplier yang wajib diisi",
            "Termin pembayaran bisa diubah nanti",
            "Terhubung ke stok masuk & hutang supplier"
        )
    }

    OwnerSecondaryFormScaffold(
        title = pageTitle,
        topBar = {
            OwnerSecondaryBackTopBar(
                title = pageTitle,
                onBack = onBack,
                backTestTag = "tambah-supplier-back-btn"
            )
        },
        tabletHeroContent = {
            OwnerSecondaryFormHeroPanel(
                icon = OwnerIcons.Truck,
                heroTitle = heroTitle,
                heroSubtitle = heroSubtitle,
                heroChecks = heroChecks
            )
        },
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.MENU,
        modifier = modifier,
        bottomBar = { isTablet ->
            if (isTablet) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 40.dp, top = 12.dp, end = 32.dp, bottom = 24.dp)
                ) {
                    SaveCustomerButton(
                        enabled = isSaveEnabled,
                        isSaving = isSaving,
                        onClick = onSubmit,
                        label = buttonLabel,
                        buttonTestTag = "tambah-supplier-save",
                        loadingTestTag = "tambah-supplier-loading"
                    )
                }
            } else {
                StickyActionBar(
                    enabled = isSaveEnabled,
                    isSaving = isSaving,
                    onSaveClick = onSubmit,
                    buttonLabel = buttonLabel,
                    buttonTestTag = "tambah-supplier-save",
                    loadingTestTag = "tambah-supplier-loading"
                )
            }
        }
    ) { isTablet ->
        Text(
            text = "Data supplier",
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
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
                    label = "Nama supplier",
                    value = name,
                    onValueChange = onNameChange,
                    placeholder = "Contoh: PT Sumber Bangunan",
                    errorText = nameError,
                    enabled = !isSaving,
                    forceFocusedBorder = forceNameFocusBorderForPreview,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Right) }
                    ),
                    onBlur = onNameBlur,
                    modifier = Modifier.weight(1f),
                    testTag = "tambah-supplier-name"
                )

                FormField(
                    label = "Nomor telepon",
                    optional = true,
                    value = phone,
                    onValueChange = onPhoneChange,
                    placeholder = "0812 3456 7890",
                    errorText = phoneError,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    ),
                    onBlur = onPhoneBlur,
                    modifier = Modifier.weight(1f),
                    testTag = "tambah-supplier-phone"
                )
            }
        } else {
            FormField(
                label = "Nama supplier",
                value = name,
                onValueChange = onNameChange,
                placeholder = "Contoh: PT Sumber Bangunan",
                errorText = nameError,
                enabled = !isSaving,
                forceFocusedBorder = forceNameFocusBorderForPreview,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                onBlur = onNameBlur,
                testTag = "tambah-supplier-name"
            )

            Spacer(modifier = Modifier.height(20.dp))

            FormField(
                label = "Nomor telepon",
                optional = true,
                value = phone,
                onValueChange = onPhoneChange,
                placeholder = "0812 3456 7890",
                errorText = phoneError,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                onBlur = onPhoneBlur,
                testTag = "tambah-supplier-phone"
            )
        }

        Text(
            text = "Pembayaran",
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = OwnerTextPrimary
            ),
            modifier = Modifier
                .padding(top = 28.dp, bottom = 12.dp)
                .cssLineBoxHeight(20.dp)
                .semantics { heading() }
        )

        FormField(
            label = "Termin pembayaran",
            value = paymentTermDigits,
            onValueChange = onPaymentTermChange,
            placeholder = "30",
            suffixText = "hari",
            errorText = paymentTermError,
            enabled = !isSaving,
            tabularNumbers = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
            modifier = if (isTablet) Modifier.fillMaxWidth(0.5f) else Modifier.fillMaxWidth(),
            testTag = "tambah-supplier-payment-term"
        )

        Text(
            text = "Biarkan 0 jika pembelian ke supplier selalu bayar tunai.",
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        FormField(
            label = "Alamat",
            optional = true,
            value = address,
            onValueChange = onAddressChange,
            placeholder = "Jalan, nomor, kecamatan",
            errorText = addressError,
            enabled = !isSaving,
            singleLine = false,
            fieldHeight = if (isTablet) 72.dp else 96.dp,
            multilineTopPadding = if (isTablet) 14.dp else 16.dp,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Default
            ),
            testTag = "tambah-supplier-address"
        )
    }
}

@Preview(
    name = "OwnerTambahSupplierPhone",
    showBackground = true,
    widthDp = 390,
    heightDp = 844
)
@Composable
internal fun OwnerTambahSupplierPhonePreview() {
    TbterminalappTheme {
        OwnerTambahSupplierScreen(
            name = "",
            phone = "",
            paymentTermDigits = "30",
            address = "",
            onNameChange = {},
            onPhoneChange = {},
            onPaymentTermChange = {},
            onAddressChange = {},
            onBack = {},
            onSubmit = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "OwnerTambahSupplierTablet",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerTambahSupplierTabletPreview() {
    TbterminalappTheme {
        OwnerTambahSupplierScreen(
            name = "",
            phone = "",
            paymentTermDigits = "30",
            address = "",
            onNameChange = {},
            onPhoneChange = {},
            onPaymentTermChange = {},
            onAddressChange = {},
            onBack = {},
            onSubmit = {},
            onNavSelect = {}
        )
    }
}
