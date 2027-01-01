package id.dagara.app.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.v1.OnboardingItemKey
import id.dagara.app.navigation.AppRoute
import id.dagara.app.ui.components.AppAlertDialog
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.TbBackground
import id.dagara.app.ui.theme.TbError
import id.dagara.app.ui.theme.TbGreen
import id.dagara.app.ui.theme.TbGreenLight
import id.dagara.app.ui.theme.TbOutline
import id.dagara.app.ui.theme.TbSurface
import id.dagara.app.ui.theme.TbSurfaceMuted
import id.dagara.app.ui.theme.TbText
import id.dagara.app.ui.theme.TbTextMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OwnerOnboardingScreen(
    uiState: OwnerOnboardingUiState,
    onClose: () -> Unit,
    onSelectStep: (OnboardingWizardStep) -> Unit,
    onSkipStep: () -> Unit,
    onOpenPage: (AppRoute) -> Unit,
    onTenantNameChanged: (String) -> Unit,
    onSaveTenantName: () -> Unit,
    onTaxEnabledChanged: (Boolean) -> Unit,
    onTaxRateChanged: (String) -> Unit,
    onTaxModeChanged: (String) -> Unit,
    onTaxLabelChanged: (String) -> Unit,
    onCashRoundingUnitChanged: (Int) -> Unit,
    onCashRoundingRuleChanged: (String) -> Unit,
    onSaveTaxAndAdvance: () -> Unit,
    onStoreNameChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onReceiptHeaderChanged: (String) -> Unit,
    onReceiptFooterChanged: (String) -> Unit,
    onSaveOutletAndAdvance: () -> Unit,
    onCashierNameChanged: (String) -> Unit,
    onCashierUsernameChanged: (String) -> Unit,
    onCashierPasswordChanged: (String) -> Unit,
    onCashierPinChanged: (String) -> Unit,
    onCashierEmailChanged: (String) -> Unit,
    onOutletSelected: (String) -> Unit,
    onCreateCashierAndAdvance: () -> Unit,
    onSelectTerminalChoice: (TerminalSetupChoice) -> Unit,
    onTerminalCodeChanged: (String) -> Unit,
    onTerminalLabelChanged: (String) -> Unit,
    onRegisterThisDeviceAsTerminal: () -> Unit,
) {
    var showConfirmRenameDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = TbBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Penyiapan Toko",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TbText,
                        )
                        val status = uiState.onboardingStatus
                        if (status != null && status.totalRequired > 0) {
                            Text(
                                text = "Syarat siap pakai: ${status.completedRequired}/${status.totalRequired}",
                                fontSize = 11.sp,
                                color = TbTextMuted,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                            tint = TbText,
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = onClose,
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier.testTag("onboarding-later-button"),
                    ) {
                        Text("Nanti", color = TbTextMuted, fontSize = 13.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TbSurface),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Step indicator & clickable tabs
            StepProgressHeader(
                currentStep = uiState.currentStep,
                onSelectStep = onSelectStep,
            )

            if (uiState.isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Brand)
                    Spacer(Modifier.width(10.dp))
                    Text("Memuat status penyiapan toko...", fontSize = 13.sp, color = TbTextMuted)
                }
            }

            if (!uiState.error.isNullOrBlank()) {
                FeedbackBanner(text = uiState.error, isError = true)
            }
            if (!uiState.message.isNullOrBlank()) {
                FeedbackBanner(text = uiState.message, isError = false)
            }

            Surface(
                color = TbSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TbOutline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Langkah ${uiState.currentStep.stepNumber} dari 4 • ${uiState.currentStep.title}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TbText,
                    )
                    Text(
                        text = uiState.currentStep.subtitle,
                        fontSize = 12.sp,
                        color = TbTextMuted,
                    )
                    HorizontalDivider(color = TbOutline)

                    when (uiState.currentStep) {
                        OnboardingWizardStep.PROFILE_AND_TAX -> Step1ProfileAndTax(
                            uiState = uiState,
                            onTenantNameChanged = onTenantNameChanged,
                            onRequestSaveTenantName = { showConfirmRenameDialog = true },
                            onTaxEnabledChanged = onTaxEnabledChanged,
                            onTaxRateChanged = onTaxRateChanged,
                            onTaxModeChanged = onTaxModeChanged,
                            onTaxLabelChanged = onTaxLabelChanged,
                            onCashRoundingUnitChanged = onCashRoundingUnitChanged,
                            onCashRoundingRuleChanged = onCashRoundingRuleChanged,
                            onSaveTaxAndAdvance = onSaveTaxAndAdvance,
                            onSkip = onSkipStep,
                        )
                        OnboardingWizardStep.OUTLET_AND_RECEIPT -> Step2OutletAndReceipt(
                            uiState = uiState,
                            onStoreNameChanged = onStoreNameChanged,
                            onAddressChanged = onAddressChanged,
                            onPhoneChanged = onPhoneChanged,
                            onReceiptHeaderChanged = onReceiptHeaderChanged,
                            onReceiptFooterChanged = onReceiptFooterChanged,
                            onOpenPage = onOpenPage,
                            onSaveOutletAndAdvance = onSaveOutletAndAdvance,
                            onSkip = onSkipStep,
                        )
                        OnboardingWizardStep.FIRST_CASHIER -> Step3FirstCashier(
                            uiState = uiState,
                            onCashierNameChanged = onCashierNameChanged,
                            onCashierUsernameChanged = onCashierUsernameChanged,
                            onCashierPasswordChanged = onCashierPasswordChanged,
                            onCashierPinChanged = onCashierPinChanged,
                            onCashierEmailChanged = onCashierEmailChanged,
                            onOutletSelected = onOutletSelected,
                            onCreateCashierAndAdvance = onCreateCashierAndAdvance,
                            onSkip = onSkipStep,
                        )
                        OnboardingWizardStep.FIRST_TERMINAL -> Step4FirstTerminal(
                            uiState = uiState,
                            onSelectTerminalChoice = onSelectTerminalChoice,
                            onTerminalCodeChanged = onTerminalCodeChanged,
                            onTerminalLabelChanged = onTerminalLabelChanged,
                            onRegisterThisDeviceAsTerminal = onRegisterThisDeviceAsTerminal,
                            onFinish = onClose,
                        )
                    }
                }
            }
        }
    }

    if (showConfirmRenameDialog) {
        AppAlertDialog(
            title = "Ubah Nama Usaha?",
            message = "Nama usaha '${uiState.tenantNameInput.trim()}' akan disimpan dan ditampilkan di aplikasi.",
            onDismiss = { showConfirmRenameDialog = false },
            confirmText = "Simpan",
            onConfirm = {
                showConfirmRenameDialog = false
                onSaveTenantName()
            },
            dismissText = "Batal",
        )
    }
}

@Composable
private fun StepProgressHeader(
    currentStep: OnboardingWizardStep,
    onSelectStep: (OnboardingWizardStep) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LinearProgressIndicator(
            progress = { currentStep.stepNumber / 4f },
            color = Brand,
            trackColor = TbOutline,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OnboardingWizardStep.entries.forEach { step ->
                val selected = step == currentStep
                FilterChip(
                    selected = selected,
                    onClick = { onSelectStep(step) },
                    label = {
                        Text(
                            text = "${step.stepNumber}. ${step.title.substringBefore(" ")}",
                            fontSize = 11.sp,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BrandTint,
                        selectedLabelColor = Brand,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FeedbackBanner(text: String, isError: Boolean) {
    Surface(
        color = if (isError) TbError.copy(alpha = 0.08f) else TbGreenLight,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isError) TbError.copy(alpha = 0.3f) else TbGreen.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = if (isError) TbError else TbGreen,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun Step1ProfileAndTax(
    uiState: OwnerOnboardingUiState,
    onTenantNameChanged: (String) -> Unit,
    onRequestSaveTenantName: () -> Unit,
    onTaxEnabledChanged: (Boolean) -> Unit,
    onTaxRateChanged: (String) -> Unit,
    onTaxModeChanged: (String) -> Unit,
    onTaxLabelChanged: (String) -> Unit,
    onCashRoundingUnitChanged: (Int) -> Unit,
    onCashRoundingRuleChanged: (String) -> Unit,
    onSaveTaxAndAdvance: () -> Unit,
    onSkip: () -> Unit,
) {
    OutlinedTextField(
        value = uiState.tenantNameInput,
        onValueChange = onTenantNameChanged,
        label = { Text("Nama usaha / perusahaan") },
        singleLine = true,
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )
    if (uiState.tenantCode.isNotBlank() || uiState.timezone.isNotBlank()) {
        Text(
            text = "Kode Usaha: ${uiState.tenantCode.ifBlank { "-" }} • Zona Waktu: ${uiState.timezone}",
            fontSize = 11.sp,
            color = TbTextMuted,
        )
    }
    if (uiState.hasTenantNameChanges) {
        OutlinedButton(
            onClick = onRequestSaveTenantName,
            enabled = !uiState.isSubmitting && uiState.tenantNameInput.trim().isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Simpan Nama Usaha", color = Brand)
        }
    }

    HorizontalDivider(color = TbOutline)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Terapkan pajak penjualan", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TbText)
            Text("Aktifkan bila harga dikenakan PPN atau pajak daerah", fontSize = 11.sp, color = TbTextMuted)
        }
        Switch(
            checked = uiState.taxEnabled,
            onCheckedChange = onTaxEnabledChanged,
            enabled = !uiState.isSubmitting,
        )
    }

    if (uiState.taxEnabled) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = uiState.taxRateInput,
                onValueChange = onTaxRateChanged,
                label = { Text("Tarif (%)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = uiState.taxLabel,
                onValueChange = onTaxLabelChanged,
                label = { Text("Label pajak") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("EXCLUDE" to "Tambah ke total", "INCLUDE" to "Sudah termasuk harga").forEach { (code, label) ->
                FilterChip(
                    selected = uiState.taxMode == code,
                    onClick = { onTaxModeChanged(code) },
                    label = { Text(label, fontSize = 12.sp) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    Text("Pembulatan uang tunai", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TbText)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(0 to "Tidak ada", 100 to "Rp100", 500 to "Rp500", 1000 to "Rp1.000").forEach { (unit, label) ->
            FilterChip(
                selected = uiState.cashRoundingUnit == unit,
                onClick = { onCashRoundingUnitChanged(unit) },
                label = { Text(label, fontSize = 11.sp) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    if (uiState.cashRoundingUnit > 0) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("NEAREST" to "Terdekat", "DOWN" to "Ke bawah", "UP" to "Ke atas").forEach { (rule, label) ->
                FilterChip(
                    selected = uiState.cashRoundingRule == rule,
                    onClick = { onCashRoundingRuleChanged(rule) },
                    label = { Text(label, fontSize = 11.sp) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    StepActionRow(
        primaryLabel = "Simpan & Lanjut",
        isSubmitting = uiState.isSubmitting,
        onPrimary = onSaveTaxAndAdvance,
        onSkip = onSkip,
    )
}

@Composable
private fun Step2OutletAndReceipt(
    uiState: OwnerOnboardingUiState,
    onStoreNameChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onReceiptHeaderChanged: (String) -> Unit,
    onReceiptFooterChanged: (String) -> Unit,
    onOpenPage: (AppRoute) -> Unit,
    onSaveOutletAndAdvance: () -> Unit,
    onSkip: () -> Unit,
) {
    OutlinedTextField(
        value = uiState.storeNameInput,
        onValueChange = onStoreNameChanged,
        label = { Text("Nama outlet / toko di struk") },
        singleLine = true,
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = uiState.addressInput,
        onValueChange = onAddressChanged,
        label = { Text("Alamat toko (opsional)") },
        maxLines = 2,
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = uiState.phoneInput,
        onValueChange = onPhoneChanged,
        label = { Text("Telepon toko (opsional)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = uiState.receiptHeaderInput,
        onValueChange = onReceiptHeaderChanged,
        label = { Text("Header struk (opsional)") },
        singleLine = true,
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = uiState.receiptFooterInput,
        onValueChange = onReceiptFooterChanged,
        label = { Text("Footer struk, mis. Terima kasih (opsional)") },
        singleLine = true,
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )

    SettingsShortcutButton(
        label = "Atur logo",
        icon = Icons.Outlined.Image,
        enabled = !uiState.isSubmitting,
        onClick = { onOpenPage(AppRoute.AdminStoreSettings) },
        testTag = "onboarding-open-logo",
    )
    SettingsShortcutButton(
        label = "Atur QRIS & rekening",
        icon = Icons.Outlined.QrCode2,
        enabled = !uiState.isSubmitting,
        onClick = { onOpenPage(AppRoute.AdminPaymentSettings) },
        testTag = "onboarding-open-payment",
    )

    StepActionRow(
        primaryLabel = "Simpan & Lanjut",
        isSubmitting = uiState.isSubmitting,
        onPrimary = onSaveOutletAndAdvance,
        onSkip = onSkip,
    )
}

@Composable
private fun SettingsShortcutButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TbOutline),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = Brand)
        Spacer(Modifier.width(8.dp))
        Text(label, color = Brand, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Step3FirstCashier(
    uiState: OwnerOnboardingUiState,
    onCashierNameChanged: (String) -> Unit,
    onCashierUsernameChanged: (String) -> Unit,
    onCashierPasswordChanged: (String) -> Unit,
    onCashierPinChanged: (String) -> Unit,
    onCashierEmailChanged: (String) -> Unit,
    onOutletSelected: (String) -> Unit,
    onCreateCashierAndAdvance: () -> Unit,
    onSkip: () -> Unit,
) {
    if (uiState.cashierCreatedSuccess || uiState.onboardingStatus?.isDone(OnboardingItemKey.HAS_CASHIER) == true) {
        Surface(
            color = TbGreenLight,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = TbGreen, modifier = Modifier.size(18.dp))
                Text("Akun kasir aktif sudah tersedia.", fontSize = 13.sp, color = TbGreen, fontWeight = FontWeight.Medium)
            }
        }
    }

    OutlinedTextField(
        value = uiState.cashierNameInput,
        onValueChange = onCashierNameChanged,
        label = { Text("Nama lengkap kasir") },
        singleLine = true,
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = uiState.cashierUsernameInput,
        onValueChange = onCashierUsernameChanged,
        label = { Text("Username kasir") },
        singleLine = true,
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = uiState.cashierPasswordInput,
            onValueChange = onCashierPasswordChanged,
            label = { Text("Password (min 8)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            enabled = !uiState.isSubmitting,
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = uiState.cashierPinInput,
            onValueChange = onCashierPinChanged,
            label = { Text("PIN (6 digit)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            enabled = !uiState.isSubmitting,
            modifier = Modifier.weight(1f),
        )
    }
    OutlinedTextField(
        value = uiState.cashierEmailInput,
        onValueChange = onCashierEmailChanged,
        label = { Text("Email kasir (opsional)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        enabled = !uiState.isSubmitting,
        modifier = Modifier.fillMaxWidth(),
    )
    if (uiState.outlets.size > 1) {
        Text("Outlet penempatan", fontSize = 12.sp, color = TbTextMuted)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            uiState.outlets.forEach { outlet ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOutletSelected(outlet.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = uiState.selectedOutletId == outlet.id,
                        onClick = { onOutletSelected(outlet.id) },
                    )
                    Text("${outlet.name} (${outlet.code})", fontSize = 13.sp, color = TbText)
                }
            }
        }
    }

    StepActionRow(
        primaryLabel = "Buat Kasir & Lanjut",
        isSubmitting = uiState.isSubmitting,
        onPrimary = onCreateCashierAndAdvance,
        onSkip = onSkip,
    )
}

@Composable
private fun Step4FirstTerminal(
    uiState: OwnerOnboardingUiState,
    onSelectTerminalChoice: (TerminalSetupChoice) -> Unit,
    onTerminalCodeChanged: (String) -> Unit,
    onTerminalLabelChanged: (String) -> Unit,
    onRegisterThisDeviceAsTerminal: () -> Unit,
    onFinish: () -> Unit,
) {
    if (uiState.thisDeviceTerminal != null) {
        Surface(
            color = TbGreenLight,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = TbGreen, modifier = Modifier.size(18.dp))
                Text(
                    text = "HP ini sudah terdaftar sebagai Terminal ${uiState.thisDeviceTerminal.terminalCode}" +
                        uiState.thisDeviceTerminal.label?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty(),
                    fontSize = 12.sp,
                    color = TbGreen,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    Text(
        text = "Pilih cara pendaftaran terminal kasir:",
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = TbText,
    )

    // Option A: Daftarkan HP ini sebagai terminal kasir
    Surface(
        color = if (uiState.terminalChoice == TerminalSetupChoice.THIS_PHONE) BrandTint else TbSurfaceMuted,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (uiState.terminalChoice == TerminalSetupChoice.THIS_PHONE) Brand else TbOutline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !uiState.isSubmitting) {
                onSelectTerminalChoice(TerminalSetupChoice.THIS_PHONE)
            }
            .testTag("onboarding-terminal-choice-this-phone"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RadioButton(
                selected = uiState.terminalChoice == TerminalSetupChoice.THIS_PHONE,
                onClick = { onSelectTerminalChoice(TerminalSetupChoice.THIS_PHONE) },
            )
            Icon(Icons.Outlined.Smartphone, contentDescription = null, tint = Brand, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Daftarkan HP ini sebagai terminal kasir",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TbText,
                )
                Text(
                    text = "Cocok bila perangkat ini juga akan dipakai langsung untuk transaksi POS.",
                    fontSize = 11.sp,
                    color = TbTextMuted,
                )
            }
        }
    }

    if (uiState.terminalChoice == TerminalSetupChoice.THIS_PHONE) {
        OutlinedTextField(
            value = uiState.terminalCodeInput,
            onValueChange = onTerminalCodeChanged,
            label = { Text("Kode Terminal (2 digit, tersedia: ${uiState.nextAvailableTerminalCode.ifBlank { "-"}})") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            enabled = !uiState.isSubmitting,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding-terminal-code-input"),
        )
        OutlinedTextField(
            value = uiState.terminalLabelInput,
            onValueChange = onTerminalLabelChanged,
            label = { Text("Nama / label terminal, mis. Kasir Depan (opsional)") },
            singleLine = true,
            enabled = !uiState.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    // Option B: Daftarkan HP kasir nanti
    Surface(
        color = if (uiState.terminalChoice == TerminalSetupChoice.CASHIER_LATER) BrandTint else TbSurfaceMuted,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (uiState.terminalChoice == TerminalSetupChoice.CASHIER_LATER) Brand else TbOutline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !uiState.isSubmitting) {
                onSelectTerminalChoice(TerminalSetupChoice.CASHIER_LATER)
            }
            .testTag("onboarding-terminal-choice-later"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RadioButton(
                selected = uiState.terminalChoice == TerminalSetupChoice.CASHIER_LATER,
                onClick = { onSelectTerminalChoice(TerminalSetupChoice.CASHIER_LATER) },
            )
            Icon(Icons.Outlined.Devices, contentDescription = null, tint = Brand, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Daftarkan HP kasir nanti",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TbText,
                )
                Text(
                    text = "Pilih ini jika HP kasir terpisah dari HP pemilik toko.",
                    fontSize = 11.sp,
                    color = TbTextMuted,
                )
            }
        }
    }

    if (uiState.terminalChoice == TerminalSetupChoice.CASHIER_LATER) {
        Surface(
            color = TbSurfaceMuted,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, TbOutline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding-terminal-later-guide"),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Cara mendaftarkan HP kasir nanti:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TbText,
                )
                Text(
                    text = "1. Masuk dengan akun pemilik di HP kasir, atau minta kasir menyalin nomor perangkat dari HP-nya.",
                    fontSize = 11.sp,
                    color = TbTextMuted,
                )
                Text(
                    text = "2. Buka Pengaturan, HP kasir, lalu daftarkan perangkat dengan kode (mis. ${uiState.nextAvailableTerminalCode.ifBlank { "01" }}).",
                    fontSize = 11.sp,
                    color = TbTextMuted,
                )
                Text(
                    text = "3. Setelah aktif, kasir dapat langsung membuka shift dan mencatat transaksi.",
                    fontSize = 11.sp,
                    color = TbTextMuted,
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(
            onClick = onFinish,
            enabled = !uiState.isSubmitting,
            modifier = Modifier
                .weight(1f)
                .testTag("onboarding-skip-button"),
        ) {
            Text(if (uiState.terminalChoice == TerminalSetupChoice.CASHIER_LATER) "Selesai" else "Lewati")
        }
        if (uiState.terminalChoice == TerminalSetupChoice.THIS_PHONE) {
            Button(
                onClick = onRegisterThisDeviceAsTerminal,
                enabled = !uiState.isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                modifier = Modifier
                    .weight(1f)
                    .testTag("onboarding-register-terminal-button"),
            ) {
                Text(if (uiState.isSubmitting) "Menyimpan..." else "Daftarkan & Selesai")
            }
        }
    }
}

@Composable
private fun StepActionRow(
    primaryLabel: String,
    isSubmitting: Boolean,
    onPrimary: () -> Unit,
    onSkip: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(
            onClick = onSkip,
            enabled = !isSubmitting,
            modifier = Modifier
                .weight(1f)
                .testTag("onboarding-skip-button"),
        ) {
            Text("Lewati")
        }
        Button(
            onClick = onPrimary,
            enabled = !isSubmitting,
            colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
            modifier = Modifier
                .weight(1f)
                .testTag("onboarding-primary-button"),
        ) {
            Text(if (isSubmitting) "Menyimpan..." else primaryLabel)
        }
    }
}
