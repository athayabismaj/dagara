package com.tbterminal.app.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import com.tbterminal.app.ui.components.AppSheetFooter
import com.tbterminal.app.ui.components.AppSheetModal
import com.tbterminal.app.ui.dashboard.owner.OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION
import com.tbterminal.app.ui.dashboard.owner.ownerTextStyle
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Muted
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import com.tbterminal.app.data.validation.CredentialValidator
import com.tbterminal.app.ui.auth.BiometricPromptMode
import com.tbterminal.app.ui.auth.MaxPinLength
import com.tbterminal.app.ui.auth.resolveOwnerBiometricMode
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.tbterminal.app.ui.components.TopFloatingCapsule
import kotlinx.coroutines.delay
import com.tbterminal.app.data.printer.PrinterConnectionType
import com.tbterminal.app.data.printer.PrinterDeviceItem
import com.tbterminal.app.navigation.AppAccessPolicy
import com.tbterminal.app.navigation.AppCapability
import com.tbterminal.app.ui.components.SkeletonCard
import com.tbterminal.app.ui.theme.TbterminalappTheme

private val Brand500 = Color(0xFF256B57)
private val Brand600 = Color(0xFF1E5847)
private val Brand100 = Color(0xFFE8F2EE)
private val Brand50 = Color(0xFFF2F7F5)
private val BackgroundColor = Color(0xFFF8FAF9)
private val SurfaceMuted = Color(0xFFF8FAFB)
private val Slate900 = Color(0xFF0F172A)
private val Slate800 = Color(0xFF1E293B)
private val Slate700 = Color(0xFF334155)
private val Slate600 = Color(0xFF475569)
private val Slate500 = Color(0xFF64748B)
private val Slate400 = Color(0xFF94A3B8)
private val Slate300 = Color(0xFFCBD5E1)
private val Slate200 = Color(0xFFE2E8F0)
private val Slate100 = Color(0xFFF1F5F9)

enum class SettingsPage(val key: String, val title: String, val subtitle: String) {
    STORE("store", "Identitas toko", "Nama dan informasi kontak toko"),
    RECEIPT("receipt", "Tampilan struk", "Teks pembuka dan penutup struk"),
    DEVICE("device", "Perangkat & printer", "Printer thermal, laci kasir, dan terminal"),
}

internal fun visibleSettingsPages(role: String): List<SettingsPage> = buildList {
    if (AppAccessPolicy.can(role, AppCapability.STORE_SETTINGS)) {
        add(SettingsPage.STORE)
    }
    if (AppAccessPolicy.can(role, AppCapability.DEVICE_SETTINGS) || AppAccessPolicy.can(role, AppCapability.STORE_SETTINGS)) {
        add(SettingsPage.DEVICE)
    }
    if (AppAccessPolicy.can(role, AppCapability.STORE_SETTINGS)) {
        add(SettingsPage.RECEIPT)
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun SharedSettingsScreen(
    role: String,
    selectedPage: SettingsPage?,
    onPageSelected: (SettingsPage) -> Unit,
    onPageBack: () -> Unit,
    uiState: SettingsUiState,
    onReload: () -> Unit,
    onSaveStoreSettings: () -> Unit,
    onSaveLocalPreferences: () -> Unit,
    onStoreNameChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onReceiptHeaderChanged: (String) -> Unit,
    onReceiptFooterChanged: (String) -> Unit,
    onTaxEnabledChanged: (Boolean) -> Unit = {},
    onTaxRateChanged: (String) -> Unit = {},
    onTaxModeChanged: (String) -> Unit = {},
    onTaxLabelChanged: (String) -> Unit = {},
    onStoreNpwpChanged: (String) -> Unit = {},
    onCashierDiscountLimitChanged: (String) -> Unit = {},
    onCashRoundingUnitChanged: (Int) -> Unit = {},
    onCashRoundingRuleChanged: (String) -> Unit = {},
    onOfflinePinValidDaysChanged: (String) -> Unit = {},
    onManagerApprovalTtlChanged: (String) -> Unit = {},
    onUpdateTenantName: ((String) -> Unit)? = null,
    onPrinterSizeChanged: (String) -> Unit,
    onCashToleranceChanged: (String) -> Unit,
    onAutoLockMinutesChanged: (String) -> Unit,
    onOwnerBiometricUnlockChanged: (Boolean) -> Unit = {},
    onDismissPinSetupDialog: () -> Unit = {},
    onSubmitCreatePinForLock: (String, String, String) -> Unit = { _, _, _ -> },
    onSubmitVerifyExistingPinForLock: (String) -> Unit = {},
    isDeviceBiometricAvailable: Boolean? = null,
    onAutoPrintReceiptChanged: (Boolean) -> Unit,
    onSelectPrinter: () -> Unit,
    onPrinterConnectionTypeChanged: (PrinterConnectionType) -> Unit = {},
    onPrinterDeviceSelected: (PrinterDeviceItem) -> Unit = {},
    onAutoCutPaperChanged: (Boolean) -> Unit = {},
    onOpenCashDrawerChanged: (Boolean) -> Unit = {},
    onScannerSoundFeedbackChanged: (Boolean) -> Unit = {},
    onScannerVibrateFeedbackChanged: (Boolean) -> Unit = {},
    onScanPrinters: () -> Unit = {},
    onTestPrint: () -> Unit = {},
    onTestCashDrawer: () -> Unit = {},
    onDismissMessage: () -> Unit = {},
    terminalActions: TerminalCardActions? = null,
    receiptMediaActions: ReceiptMediaActions? = null,
    bankAccountActions: BankAccountActions? = null,
    showHeader: Boolean = false,
    headerTitle: String = "Pengaturan",
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val pages = visibleSettingsPages(role)
    val currentPage = (selectedPage ?: pages.firstOrNull())?.takeIf { it in pages }
    val handleBack: () -> Unit = {
        onBack?.invoke() ?: onPageBack()
    }
    BackHandler(enabled = onBack != null, onBack = handleBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BackgroundColor)
            .testTag("settings-screen"),
    ) {
        if (showHeader) {
            SettingsScreenHeader(
                title = currentPage?.title ?: headerTitle,
                onBack = if (onBack != null) handleBack else null,
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val wide = maxWidth >= 840.dp
            val pagePadding = if (wide) 28.dp else 20.dp

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 1180.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = pagePadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (uiState.isLoading) {
                SettingsLoading(wide)
            } else if (currentPage == null) {
                if (uiState.error != null && uiState.storeName.isBlank()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                        OutlinedButton(
                            onClick = onReload,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Brand500),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand500),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Muat Ulang Pengaturan")
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = if (wide) 980.dp else 720.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        when (currentPage) {
                            SettingsPage.STORE -> StoreIdentityPanel(
                                uiState = uiState,
                                wide = wide,
                                onStoreNameChanged = onStoreNameChanged,
                                onAddressChanged = onAddressChanged,
                                onPhoneChanged = onPhoneChanged,
                                onTaxEnabledChanged = onTaxEnabledChanged,
                                onTaxRateChanged = onTaxRateChanged,
                                onTaxModeChanged = onTaxModeChanged,
                                onTaxLabelChanged = onTaxLabelChanged,
                                onStoreNpwpChanged = onStoreNpwpChanged,
                                onCashierDiscountLimitChanged = onCashierDiscountLimitChanged,
                                onCashRoundingUnitChanged = onCashRoundingUnitChanged,
                                onCashRoundingRuleChanged = onCashRoundingRuleChanged,
                                onOfflinePinValidDaysChanged = onOfflinePinValidDaysChanged,
                                onManagerApprovalTtlChanged = onManagerApprovalTtlChanged,
                                onUpdateTenantName = onUpdateTenantName,
                                onSave = onSaveStoreSettings,
                            )
                            SettingsPage.RECEIPT -> ReceiptPanel(
                                uiState = uiState,
                                wide = wide,
                                onReceiptHeaderChanged = onReceiptHeaderChanged,
                                onReceiptFooterChanged = onReceiptFooterChanged,
                                onSave = onSaveStoreSettings,
                                receiptMediaActions = receiptMediaActions,
                                bankAccountActions = bankAccountActions,
                            )
                            SettingsPage.DEVICE -> DevicePanel(
                                role = role,
                                uiState = uiState,
                                wide = wide,
                                onPrinterSizeChanged = onPrinterSizeChanged,
                                onCashToleranceChanged = onCashToleranceChanged,
                                onAutoLockMinutesChanged = onAutoLockMinutesChanged,
                                onOwnerBiometricUnlockChanged = onOwnerBiometricUnlockChanged,
                                isDeviceBiometricAvailable = isDeviceBiometricAvailable,
                                onAutoPrintReceiptChanged = onAutoPrintReceiptChanged,
                                onPrinterConnectionTypeChanged = onPrinterConnectionTypeChanged,
                                onPrinterDeviceSelected = onPrinterDeviceSelected,
                                onAutoCutPaperChanged = onAutoCutPaperChanged,
                                onOpenCashDrawerChanged = onOpenCashDrawerChanged,
                                onScannerSoundFeedbackChanged = onScannerSoundFeedbackChanged,
                                onScannerVibrateFeedbackChanged = onScannerVibrateFeedbackChanged,
                                onScanPrinters = onScanPrinters,
                                onTestPrint = onTestPrint,
                                onTestCashDrawer = onTestCashDrawer,
                                onSelectPrinter = onSelectPrinter,
                                onSave = onSaveLocalPreferences,
                                terminalActions = terminalActions,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Top Floating Capsule Notification (Zero Layout Shift)
        TopFloatingCapsule(
            message = uiState.message,
            error = uiState.error,
            onDismiss = onDismissMessage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .zIndex(99f),
        )
    }
    }

    if (uiState.showPinSetupDialog) {
        PinSetupForScreenLockDialog(
            isSubmitting = uiState.isPinSetupSubmitting,
            errorMessage = uiState.pinSetupError,
            onDismiss = onDismissPinSetupDialog,
            onCreatePin = onSubmitCreatePinForLock,
            onVerifyExistingPin = onSubmitVerifyExistingPinForLock,
        )
    }
}

@Composable
private fun SettingsScreenHeader(
    title: String = "Pengaturan",
    onBack: (() -> Unit)? = null,
) {
    Surface(
        color = Color.White.copy(alpha = 0.95f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color(0xFF334155),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    letterSpacing = (-0.2).sp,
                )
            }
            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)
        }
    }
}

@Composable
private fun StoreIdentityPanel(
    uiState: SettingsUiState,
    wide: Boolean,
    onStoreNameChanged: (String) -> Unit,
    onAddressChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onTaxEnabledChanged: (Boolean) -> Unit,
    onTaxRateChanged: (String) -> Unit,
    onTaxModeChanged: (String) -> Unit,
    onTaxLabelChanged: (String) -> Unit,
    onStoreNpwpChanged: (String) -> Unit,
    onCashierDiscountLimitChanged: (String) -> Unit,
    onCashRoundingUnitChanged: (Int) -> Unit,
    onCashRoundingRuleChanged: (String) -> Unit,
    onOfflinePinValidDaysChanged: (String) -> Unit = {},
    onManagerApprovalTtlChanged: (String) -> Unit = {},
    onUpdateTenantName: ((String) -> Unit)? = null,
    onSave: () -> Unit,
) {
    var showTaxConfirmDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings-section-store"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BusinessProfileAndTimezoneReadOnlyCard(
            tenantName = uiState.tenantName,
            tenantCode = uiState.tenantCode,
            outletCode = uiState.outletCode,
            timezone = uiState.timezone,
            isUpdatingTenantName = uiState.isUpdatingTenantName,
            onUpdateTenantName = onUpdateTenantName,
        )

        // Header Store Profile Preview Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Slate200),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Avatar with active checkmark
                Box(modifier = Modifier.size(56.dp)) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brand100)
                            .border(1.dp, Brand500.copy(alpha = 0.2f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storefront,
                            contentDescription = null,
                            tint = Brand500,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(Brand500),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = uiState.storeName.ifBlank { "Nama toko belum diatur" },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            color = Brand100,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = "Aktif",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Brand500,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "Profil utama & identitas struk kasir",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = Slate500,
                    )
                }
            }
        }

        // Form Container
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Slate200),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Receipt Preview / Sync Hint Badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF4F9F6))
                        .border(1.dp, Color(0xFFDCEBE3), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                        contentDescription = null,
                        tint = Brand500,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Digunakan otomatis pada kop struk & faktur cetak",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Brand500,
                    )
                }

                // Fields
                val isStoreNameError = uiState.error?.contains("Nama toko", ignoreCase = true) == true
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        StoreInputField(
                            label = "Nama Toko",
                            value = uiState.storeName,
                            onValueChange = onStoreNameChanged,
                            placeholder = "Masukkan nama toko",
                            leadingIcon = Icons.Outlined.Storefront,
                            isError = isStoreNameError,
                            supportingText = if (isStoreNameError) "Nama toko tidak boleh kosong" else null,
                            modifier = Modifier.weight(1f),
                        )
                        StoreInputField(
                            label = "Nomor Telepon",
                            value = uiState.phone,
                            onValueChange = onPhoneChanged,
                            placeholder = "Nomor WhatsApp / Kasir",
                            leadingIcon = Icons.Outlined.Phone,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    StoreInputField(
                        label = "Nama Toko",
                        value = uiState.storeName,
                        onValueChange = onStoreNameChanged,
                        placeholder = "Masukkan nama toko",
                        leadingIcon = Icons.Outlined.Storefront,
                        isError = isStoreNameError,
                        supportingText = if (isStoreNameError) "Nama toko tidak boleh kosong" else null,
                    )
                    StoreInputField(
                        label = "Nomor Telepon",
                        value = uiState.phone,
                        onValueChange = onPhoneChanged,
                        placeholder = "Nomor WhatsApp / Kasir",
                        leadingIcon = Icons.Outlined.Phone,
                    )
                }

                StoreInputField(
                    label = "Alamat Toko",
                    value = uiState.address,
                    onValueChange = onAddressChanged,
                    placeholder = "Alamat lengkap toko",
                    leadingIcon = Icons.Outlined.Place,
                    minLines = 2,
                )

                HorizontalDivider(color = Slate200)

                // Pengaturan Pajak / PPN (On/Off + Mode)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Pajak Penjualan (PPN)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900,
                        )
                        Text(
                            text = if (uiState.taxEnabled) {
                                "Aktif (${uiState.taxLabel.ifBlank { "PPN" }} ${uiState.taxRateInput.ifBlank { "0" }}% • ${if (uiState.taxMode == "INCLUDE") "Sudah termasuk harga" else "Ditambahkan di akhir"})"
                            } else {
                                "Nonaktif (cocok untuk toko non-PKP)"
                            },
                            fontSize = 12.sp,
                            color = Slate500,
                        )
                    }
                    Switch(
                        checked = uiState.taxEnabled,
                        onCheckedChange = onTaxEnabledChanged,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Brand500,
                        ),
                    )
                }

                if (uiState.taxEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Mode Perhitungan Pajak",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Slate700,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    "EXCLUDE" to "Exclude (+ di akhir)",
                                    "INCLUDE" to "Include (Termasuk harga)"
                                ).forEach { (modeKey, modeLabel) ->
                                    val selected = uiState.taxMode == modeKey
                                    Surface(
                                        onClick = { onTaxModeChanged(modeKey) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) Brand50 else Color(0xFFF8FAFC),
                                        border = BorderStroke(
                                            if (selected) 1.5.dp else 1.dp,
                                            if (selected) Brand500 else Slate200
                                        ),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = modeLabel,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Brand500 else Slate600,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StoreInputField(
                                label = "Tarif (%)",
                                value = uiState.taxRateInput,
                                onValueChange = onTaxRateChanged,
                                placeholder = "11",
                                leadingIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                modifier = Modifier.weight(1f),
                            )
                            StoreInputField(
                                label = "Label Pajak",
                                value = uiState.taxLabel,
                                onValueChange = onTaxLabelChanged,
                                placeholder = "PPN",
                                leadingIcon = Icons.Outlined.Storefront,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        StoreInputField(
                            label = "NPWP Toko (Opsional)",
                            value = uiState.storeNpwp,
                            onValueChange = onStoreNpwpChanged,
                            placeholder = "00.000.000.0-000.000",
                            leadingIcon = Icons.Outlined.PointOfSale,
                        )
                    }
                }

                HorizontalDivider(color = Slate200)

                // Pembulatan Tunai Kasir
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Pembulatan Nominal Tunai",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900,
                        )
                        Text(
                            text = "Berlaku saat transaksi memakai pembayaran Tunai agar kas laci rapi.",
                            fontSize = 12.sp,
                            color = Slate500,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            0 to "Nonaktif",
                            100 to "Rp 100",
                            500 to "Rp 500",
                            1000 to "Rp 1.000"
                        ).forEach { (unit, label) ->
                            val selected = uiState.cashRoundingUnit == unit
                            Surface(
                                onClick = { onCashRoundingUnitChanged(unit) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Brand50 else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) Brand500 else Slate200
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Brand500 else Slate600,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }

                    if (uiState.cashRoundingUnit > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                "NEAREST" to "Terdekat",
                                "DOWN" to "Ke Bawah",
                                "UP" to "Ke Atas"
                            ).forEach { (ruleKey, ruleLabel) ->
                                val selected = uiState.cashRoundingRule == ruleKey
                                Surface(
                                    onClick = { onCashRoundingRuleChanged(ruleKey) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) Brand50 else Color(0xFFF8FAFC),
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) Brand500 else Slate200
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = ruleLabel,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Brand500 else Slate600,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Slate200)

                // Batas Diskon Kasir tanpa Approval
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Kontrol Diskon Kasir",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900,
                        )
                        Text(
                            text = "Diskon melebihi persentase ini otomatis meminta persetujuan (PIN/login) Owner di kasir.",
                            fontSize = 12.sp,
                            color = Slate500,
                        )
                    }
                    val isDiscountLimitError = uiState.error?.contains("Batas diskon kasir", ignoreCase = true) == true
                    StoreInputField(
                        label = "Batas Diskon Kasir Tanpa Approval (%)",
                        value = uiState.cashierDiscountLimitInput,
                        onValueChange = onCashierDiscountLimitChanged,
                        placeholder = "10",
                        leadingIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        isError = isDiscountLimitError,
                        supportingText = if (isDiscountLimitError) uiState.error else "Nilai 0 - 100 (default 10%). Isi 0 jika semua diskon wajib approval.",
                    )
                }

                SecurityPolicyFieldsSection(
                    offlinePinValidDaysInput = uiState.offlinePinValidDaysInput,
                    managerApprovalTtlInput = uiState.managerApprovalTtlInput,
                    onOfflinePinValidDaysChanged = onOfflinePinValidDaysChanged,
                    onManagerApprovalTtlChanged = onManagerApprovalTtlChanged,
                )

                // Submit Action CTA
                Button(
                    onClick = {
                        if (uiState.hasTaxChanges) {
                            showTaxConfirmDialog = true
                        } else {
                            onSave()
                        }
                    },
                    enabled = !uiState.isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Brand500,
                        contentColor = Color.White,
                        disabledContainerColor = Slate200,
                        disabledContentColor = Slate400,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings-store-save"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (uiState.isSaving) "Menyimpan..." else "Simpan Perubahan",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }
        }
    }

    if (showTaxConfirmDialog) {
        TaxSettingsConfirmDialog(
            onDismiss = { showTaxConfirmDialog = false },
            onConfirm = {
                showTaxConfirmDialog = false
                onSave()
            },
        )
    }
}

@Composable
private fun StoreInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isError) Color(0xFFDC2626) else Slate900,
        )

        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    fontSize = 14.sp,
                    color = Slate400,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (isError) Color(0xFFDC2626) else Slate400,
                    modifier = Modifier.size(18.dp),
                )
            },
            isError = isError,
            supportingText = supportingText?.let { text ->
                {
                    Text(
                        text = text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFDC2626),
                    )
                }
            },
            minLines = minLines,
            singleLine = minLines == 1,
            shape = RoundedCornerShape(12.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = if (isError) Color(0xFFFFF5F5) else Color.White,
                unfocusedContainerColor = if (isError) Color(0xFFFFF5F5) else Color(0xFFF8FAF9),
                disabledContainerColor = Color(0xFFF8FAF9),
                errorContainerColor = Color(0xFFFFF5F5),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                focusedTextColor = Slate900,
                unfocusedTextColor = Slate900,
                errorTextColor = Slate900,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (isError) Color(0xFFEF4444) else Slate200,
                    RoundedCornerShape(12.dp),
                ),
        )
    }
}

@Composable
private fun ReceiptHeaderCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Slate200),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brand100),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                    contentDescription = null,
                    tint = Brand500,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Tampilan Struk Kasir",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Slate900,
                    )
                    Surface(
                        color = Brand100,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "Nota Thermal",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Brand500,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = "Atur teks informasi toko dan pesan yang tercetak pada nota penjualan.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = Slate500,
                )
            }
        }
    }
}

@Composable
private fun ReceiptPanel(
    uiState: SettingsUiState,
    wide: Boolean,
    onReceiptHeaderChanged: (String) -> Unit,
    onReceiptFooterChanged: (String) -> Unit,
    onSave: () -> Unit,
    receiptMediaActions: ReceiptMediaActions? = null,
    bankAccountActions: BankAccountActions? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings-section-receipt"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ReceiptHeaderCard()

        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (receiptMediaActions != null) {
                        ReceiptMediaSection(uiState = uiState, actions = receiptMediaActions)
                    }
                    if (bankAccountActions != null) {
                        BankAccountsSection(uiState = uiState, actions = bankAccountActions)
                    }
                    ReceiptEditorCard(
                        uiState = uiState,
                        onReceiptHeaderChanged = onReceiptHeaderChanged,
                        onReceiptFooterChanged = onReceiptFooterChanged,
                    )
                    ReceiptSaveActionSection(
                        isSaving = uiState.isSaving,
                        onSave = onSave,
                    )
                }

                ReceiptPreview(
                    uiState = uiState,
                    modifier = Modifier.weight(0.9f),
                )
            }
        } else {
            if (receiptMediaActions != null) {
                ReceiptMediaSection(uiState = uiState, actions = receiptMediaActions)
            }
            if (bankAccountActions != null) {
                BankAccountsSection(uiState = uiState, actions = bankAccountActions)
            }
            ReceiptEditorCard(
                uiState = uiState,
                onReceiptHeaderChanged = onReceiptHeaderChanged,
                onReceiptFooterChanged = onReceiptFooterChanged,
            )
            ReceiptPreview(
                uiState = uiState,
            )
            ReceiptSaveActionSection(
                isSaving = uiState.isSaving,
                onSave = onSave,
            )
        }
    }
}

@Composable
private fun ReceiptEditorCard(
    uiState: SettingsUiState,
    onReceiptHeaderChanged: (String) -> Unit,
    onReceiptFooterChanged: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Slate200),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Teks atas (Kop struk)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Slate700,
                )
                TextField(
                    value = uiState.receiptHeader,
                    onValueChange = onReceiptHeaderChanged,
                    placeholder = {
                        Text(
                            text = "Contoh: Nama usaha / kop struk",
                            fontSize = 14.sp,
                            color = Slate400,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color(0xFFF8FAF9),
                        disabledContainerColor = Color(0xFFF8FAF9),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedTextColor = Slate900,
                        unfocusedTextColor = Slate900,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Slate200, RoundedCornerShape(12.dp)),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Teks bawah (Pesan penutup)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Slate700,
                )
                TextField(
                    value = uiState.receiptFooter,
                    onValueChange = onReceiptFooterChanged,
                    placeholder = {
                        Text(
                            text = "Contoh: Terima kasih atas kunjungan Anda",
                            fontSize = 14.sp,
                            color = Slate400,
                        )
                    },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color(0xFFF8FAF9),
                        disabledContainerColor = Color(0xFFF8FAF9),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedTextColor = Slate900,
                        unfocusedTextColor = Slate900,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Slate200, RoundedCornerShape(12.dp)),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF8FAFC))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Print,
                    contentDescription = null,
                    tint = Slate400,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Lebar kertas struk: ${uiState.printerSize} (dapat disesuaikan di Perangkat & printer)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                    color = Slate500,
                )
            }
        }
    }
}

@Composable
private fun ReceiptPreview(
    uiState: SettingsUiState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.testTag("settings-receipt-preview"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Pratinjau Hasil Cetak",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Slate700,
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Brand100,
            ) {
                Text(
                    text = "KERTAS ${if (uiState.printerSize == "80mm") "80MM" else "58MM"}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Brand500,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFF1F5F9))
                .border(1.dp, Slate200.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 2.dp, bottomEnd = 2.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Slate200.copy(alpha = 0.8f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Header Nota
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ReceiptPreviewMediaHeader(uiState = uiState)
                        val previewTitle = (uiState.receiptHeader.ifBlank { uiState.storeName }).trim()
                        if (previewTitle.isNotBlank()) {
                            Text(
                                text = previewTitle.uppercase(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Slate900,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center,
                                letterSpacing = 0.5.sp,
                            )
                        }
                        if (uiState.address.isNotBlank()) {
                            Text(
                                text = uiState.address.trim(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Normal,
                                color = Slate500,
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (uiState.phone.isNotBlank()) {
                            Text(
                                text = uiState.phone.trim().let {
                                    if (it.startsWith("Telp")) it else "Telp: $it"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Normal,
                                color = Slate400,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    DashedDivider(color = Slate300)

                    // Info Transaksi
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "24/10/2026 14:32",
                            fontSize = 10.sp,
                            color = Slate500,
                        )
                        Text(
                            text = "#TRX-0982",
                            fontSize = 10.sp,
                            color = Slate500,
                        )
                    }

                    // Baris Item Transaksi
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ReceiptRowItem("1x Semen Merdeka", "Rp50.000")
                        ReceiptRowItem("2x Paku 5cm", "Rp20.000")
                    }

                    DashedDivider(color = Slate300)

                    // Rincian Pembayaran
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ReceiptTotalItem("TOTAL", "Rp70.000", isBold = true)
                        ReceiptTotalItem("TUNAI", "Rp100.000", isBold = false)
                        ReceiptTotalItem("KEMBALI", "Rp30.000", isBold = false)
                    }

                    DashedDivider(color = Slate300)

                    ReceiptPreviewBankAndQrisFooter(uiState = uiState)

                    // Pesan Penutup / Footer Nota
                    Text(
                        text = "\"${uiState.receiptFooter.ifBlank { "Terima kasih atas kunjungan Anda" }}\"",
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Italic,
                        color = Slate500,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        lineHeight = 15.sp,
                    )

                    Spacer(Modifier.height(4.dp))
                    DashedDivider(color = Slate300, dashWidth = 2.dp, gapWidth = 2.dp)
                }
            }
        }
    }
}

@Composable
private fun ReceiptRowItem(name: String, price: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            fontSize = 11.sp,
            color = Slate800,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = price,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Slate900,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun ReceiptTotalItem(label: String, value: String, isBold: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = if (isBold) 11.sp else 10.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (isBold) Slate900 else Slate600,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = value,
            fontSize = if (isBold) 11.sp else 10.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (isBold) Slate900 else Slate600,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun DashedDivider(
    color: Color = Slate300,
    dashWidth: Dp = 4.dp,
    gapWidth: Dp = 4.dp,
    strokeWidth: Dp = 1.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(strokeWidth),
    ) {
        val dashPx = dashWidth.toPx()
        val gapPx = gapWidth.toPx()
        val strokePx = strokeWidth.toPx()
        var currentX = 0f
        while (currentX < size.width) {
            drawLine(
                color = color,
                start = Offset(currentX, size.height / 2),
                end = Offset(
                    (currentX + dashPx).coerceAtMost(size.width),
                    size.height / 2,
                ),
                strokeWidth = strokePx,
            )
            currentX += dashPx + gapPx
        }
    }
}

@Composable
private fun ReceiptSaveActionSection(
    isSaving: Boolean,
    onSave: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            onClick = onSave,
            enabled = !isSaving,
            colors = ButtonDefaults.buttonColors(
                containerColor = Brand500,
                contentColor = Color.White,
                disabledContainerColor = Slate200,
                disabledContentColor = Slate400,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings-receipt-save"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Save,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isSaving) "Menyimpan..." else "Simpan tampilan struk",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
        Text(
            text = "Perubahan teks struk otomatis diterapkan pada printer Bluetooth saat cetak nota.",
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            color = Slate400,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            lineHeight = 16.sp,
        )
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
private fun DevicePanel(
    role: String,
    uiState: SettingsUiState,
    wide: Boolean,
    onPrinterSizeChanged: (String) -> Unit,
    onCashToleranceChanged: (String) -> Unit,
    onAutoLockMinutesChanged: (String) -> Unit,
    onOwnerBiometricUnlockChanged: (Boolean) -> Unit = {},
    isDeviceBiometricAvailable: Boolean? = null,
    onAutoPrintReceiptChanged: (Boolean) -> Unit,
    onPrinterConnectionTypeChanged: (PrinterConnectionType) -> Unit,
    onPrinterDeviceSelected: (PrinterDeviceItem) -> Unit,
    onAutoCutPaperChanged: (Boolean) -> Unit,
    onOpenCashDrawerChanged: (Boolean) -> Unit,
    onScannerSoundFeedbackChanged: (Boolean) -> Unit = {},
    onScannerVibrateFeedbackChanged: (Boolean) -> Unit = {},
    onScanPrinters: () -> Unit,
    onTestPrint: () -> Unit,
    onTestCashDrawer: () -> Unit,
    onSelectPrinter: () -> Unit,
    onSave: () -> Unit,
    terminalActions: TerminalCardActions? = null,
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            onScanPrinters()
        }
    }

    val checkAndScanBluetooth: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasConnect = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            val hasScan = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED

            if (hasConnect && hasScan) {
                onScanPrinters()
            } else {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_SCAN
                    )
                )
            }
        } else {
            onScanPrinters()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings-section-device"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DeviceHeaderCard()

        if (terminalActions != null) {
            TerminalRegistrationCard(
                role = role,
                uiState = uiState,
                actions = terminalActions,
            )
        }

        PrinterConnectionCard(
            uiState = uiState,
            onPrinterConnectionTypeChanged = onPrinterConnectionTypeChanged,
            onPrinterDeviceSelected = onPrinterDeviceSelected,
            onScanBluetooth = checkAndScanBluetooth,
            onScanUsb = onScanPrinters,
            onSelectSystemPrinter = onSelectPrinter,
            onPrinterSizeChanged = onPrinterSizeChanged,
        )

        HardwareOptionsCard(
            autoCutPaper = uiState.autoCutPaper,
            openCashDrawer = uiState.openCashDrawer,
            autoPrintReceipt = uiState.autoPrintReceipt,
            scannerSoundFeedback = uiState.scannerSoundFeedback,
            scannerVibrateFeedback = uiState.scannerVibrateFeedback,
            onAutoCutPaperChanged = onAutoCutPaperChanged,
            onOpenCashDrawerChanged = onOpenCashDrawerChanged,
            onAutoPrintReceiptChanged = onAutoPrintReceiptChanged,
            onScannerSoundFeedbackChanged = onScannerSoundFeedbackChanged,
            onScannerVibrateFeedbackChanged = onScannerVibrateFeedbackChanged,
        )

        HardwareTestCard(
            isPrintingTest = uiState.isPrintingTest,
            onTestPrint = onTestPrint,
            onTestCashDrawer = onTestCashDrawer,
        )

        val cashToleranceError = if (uiState.error?.contains("Toleransi", ignoreCase = true) == true) "Harus berupa angka positif" else null
        val autoLockError = if (uiState.error?.contains("kunci", ignoreCase = true) == true) uiState.error else null
        val isOwnerRole = role.trim().equals("OWNER", ignoreCase = true)
        val biometricAvailable = isDeviceBiometricAvailable
            ?: remember(context) { resolveOwnerBiometricMode(context) != BiometricPromptMode.UNAVAILABLE }

        TerminalPreferencesCard(
            isOwnerRole = isOwnerRole,
            cashTolerance = uiState.cashTolerance,
            autoLockMinutes = uiState.autoLockMinutes,
            ownerBiometricUnlock = uiState.ownerBiometricUnlock,
            biometricAvailable = biometricAvailable,
            cashToleranceError = cashToleranceError,
            autoLockError = autoLockError,
            onCashToleranceChanged = onCashToleranceChanged,
            onAutoLockMinutesChanged = onAutoLockMinutesChanged,
            onOwnerBiometricUnlockChanged = onOwnerBiometricUnlockChanged,
        )

        DeviceSaveButton(
            isSaving = uiState.isSaving,
            onSave = onSave,
        )
    }
}

@Composable
private fun DeviceHeaderCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Slate200),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brand100),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Print,
                    contentDescription = null,
                    tint = Brand500,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Perangkat Kasir",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Slate900,
                    )
                    Surface(
                        color = Brand100,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = "ESC/POS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Brand500,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = "Preferensi printer thermal dan terminal kasir.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = Slate500,
                )
            }
        }
    }
}

@Composable
private fun PrinterConnectionCard(
    uiState: SettingsUiState,
    onPrinterConnectionTypeChanged: (PrinterConnectionType) -> Unit,
    onPrinterDeviceSelected: (PrinterDeviceItem) -> Unit,
    onScanBluetooth: () -> Unit,
    onScanUsb: () -> Unit,
    onSelectSystemPrinter: () -> Unit,
    onPrinterSizeChanged: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Slate200),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Tipe Koneksi
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "TIPE KONEKSI PRINTER",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Slate700,
                    letterSpacing = 0.5.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ConnectionTypeOption(
                        label = "Bluetooth",
                        isSelected = uiState.printerConnectionType == PrinterConnectionType.BLUETOOTH,
                        onClick = { onPrinterConnectionTypeChanged(PrinterConnectionType.BLUETOOTH) },
                        modifier = Modifier.weight(1f),
                    )
                    ConnectionTypeOption(
                        label = "USB OTG",
                        isSelected = uiState.printerConnectionType == PrinterConnectionType.USB,
                        onClick = { onPrinterConnectionTypeChanged(PrinterConnectionType.USB) },
                        modifier = Modifier.weight(1f),
                    )
                    ConnectionTypeOption(
                        label = "Spooler OS",
                        isSelected = uiState.printerConnectionType == PrinterConnectionType.SYSTEM,
                        onClick = { onPrinterConnectionTypeChanged(PrinterConnectionType.SYSTEM) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Selected Device Status Box
            when (uiState.printerConnectionType) {
                PrinterConnectionType.BLUETOOTH -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceMuted)
                            .border(1.dp, Slate200, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "PRINTER BLUETOOTH AKTIF",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Brand500,
                                    letterSpacing = 0.5.sp,
                                )
                                Text(
                                    text = uiState.printerBluetoothName.ifBlank { "Belum ada printer dipilih" },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (uiState.printerBluetoothName.isNotBlank()) Slate900 else Slate600,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (uiState.printerBluetoothAddress.isNotBlank()) {
                                    Text(
                                        text = uiState.printerBluetoothAddress,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = Slate400,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brand100)
                                    .border(1.dp, Brand500.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                    .clickable(enabled = !uiState.isScanningPrinters, onClick = onScanBluetooth)
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (uiState.isScanningPrinters) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 2.dp,
                                            color = Brand500,
                                        )
                                        Text(
                                            text = "Memindai...",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Brand500,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Search,
                                            contentDescription = null,
                                            tint = Brand500,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Pindai",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Brand500,
                                        )
                                    }
                                }
                            }
                        }

                        if (uiState.availablePrinters.isNotEmpty()) {
                            HorizontalDivider(color = Slate200, thickness = 1.dp)
                            Text(
                                text = "Pilih printer Bluetooth yang tersedia:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Slate600,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                uiState.availablePrinters.forEach { device ->
                                    val isSelected = device.address == uiState.printerBluetoothAddress
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSelected) Brand100 else Color.White)
                                            .border(
                                                1.dp,
                                                if (isSelected) Brand500 else Slate200,
                                                RoundedCornerShape(10.dp),
                                            )
                                            .clickable { onPrinterDeviceSelected(device) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = device.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Slate900,
                                            )
                                            Text(
                                                text = device.address,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Normal,
                                                color = Slate500,
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "Terpilih",
                                                tint = Brand500,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                PrinterConnectionType.USB -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceMuted)
                            .border(1.dp, Slate200, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "PRINTER USB OTG",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Brand500,
                                    letterSpacing = 0.5.sp,
                                )
                                Text(
                                    text = if (uiState.availablePrinters.isNotEmpty()) {
                                        uiState.availablePrinters.first().name
                                    } else {
                                        "Koneksikan kabel adaptor OTG USB"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate800,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Hubungkan kabel data printer thermal kasir via adaptor OTG USB.",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = Slate500,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brand100)
                                    .border(1.dp, Brand500.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                    .clickable(enabled = !uiState.isScanningPrinters, onClick = onScanUsb)
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (uiState.isScanningPrinters) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 2.dp,
                                            color = Brand500,
                                        )
                                        Text(
                                            text = "Mendeteksi...",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Brand500,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Search,
                                            contentDescription = null,
                                            tint = Brand500,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "Deteksi USB",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Brand500,
                                        )
                                    }
                                }
                            }
                        }

                        if (uiState.availablePrinters.isNotEmpty()) {
                            HorizontalDivider(color = Slate200, thickness = 1.dp)
                            Text(
                                text = "Daftar USB printer terdeteksi:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Slate600,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                uiState.availablePrinters.forEach { device ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White)
                                            .border(1.dp, Slate200, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text(
                                                text = device.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Slate900,
                                            )
                                            Text(
                                                text = device.address,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Normal,
                                                color = Slate500,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                PrinterConnectionType.SYSTEM -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceMuted)
                            .border(1.dp, Slate200, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "ANDROID PRINT SPOOLER",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Brand500,
                                    letterSpacing = 0.5.sp,
                                )
                                Text(
                                    text = uiState.selectedPrinterName.ifBlank { "Android Print Service" },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Gunakan dialog cetak sistem bawaan Android.",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = Slate500,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brand100)
                                    .border(1.dp, Brand500.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                    .clickable(onClick = onSelectSystemPrinter)
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Print,
                                        contentDescription = null,
                                        tint = Brand500,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Pilih",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Brand500,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Ukuran Kertas Thermal
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider(color = Slate100, thickness = 1.dp)
                Text(
                    text = "UKURAN KERTAS THERMAL",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Slate700,
                    letterSpacing = 0.5.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PaperSizeOption(
                        label = "58 mm (Standar)",
                        isSelected = uiState.printerSize == "58mm",
                        onClick = { onPrinterSizeChanged("58mm") },
                        modifier = Modifier.weight(1f),
                    )
                    PaperSizeOption(
                        label = "80 mm (Lebar)",
                        isSelected = uiState.printerSize == "80mm",
                        onClick = { onPrinterSizeChanged("80mm") },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionTypeOption(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) Brand100 else SurfaceMuted)
            .border(
                1.dp,
                if (isSelected) Brand500 else Slate200,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = Brand500,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) Brand500 else Slate600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PaperSizeOption(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) Brand100 else SurfaceMuted)
            .border(
                1.dp,
                if (isSelected) Brand500 else Slate200,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = Brand500,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) Brand500 else Slate600,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HardwareOptionsCard(
    autoCutPaper: Boolean,
    openCashDrawer: Boolean,
    autoPrintReceipt: Boolean,
    scannerSoundFeedback: Boolean = true,
    scannerVibrateFeedback: Boolean = true,
    onAutoCutPaperChanged: (Boolean) -> Unit,
    onOpenCashDrawerChanged: (Boolean) -> Unit,
    onAutoPrintReceiptChanged: (Boolean) -> Unit,
    onScannerSoundFeedbackChanged: (Boolean) -> Unit = {},
    onScannerVibrateFeedbackChanged: (Boolean) -> Unit = {},
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Slate200),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "OPSI PERANGKAT KERAS KASIR",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Slate700,
                letterSpacing = 0.5.sp,
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                HardwareSwitchItem(
                    title = "Potong kertas otomatis (Auto-cutter)",
                    subtitle = "Kirim sinyal potong kertas ESC/POS setelah struk selesai dicetak.",
                    checked = autoCutPaper,
                    onCheckedChange = onAutoCutPaperChanged,
                )
                HorizontalDivider(color = Slate100, thickness = 1.dp, modifier = Modifier.padding(vertical = 12.dp))
                HardwareSwitchItem(
                    title = "Buka laci kasir otomatis (Cash Drawer)",
                    subtitle = "Kirim sinyal kick-out pulse (ESC p) ke RJ11 laci uang saat pembayaran tunai selesai.",
                    checked = openCashDrawer,
                    onCheckedChange = onOpenCashDrawerChanged,
                )
                HorizontalDivider(color = Slate100, thickness = 1.dp, modifier = Modifier.padding(vertical = 12.dp))
                HardwareSwitchItem(
                    title = "Cetak struk otomatis",
                    subtitle = "Kirim instruksi cetak seketika transaksi kasir berhasil diselesaikan.",
                    checked = autoPrintReceipt,
                    onCheckedChange = onAutoPrintReceiptChanged,
                )
                HorizontalDivider(color = Slate100, thickness = 1.dp, modifier = Modifier.padding(vertical = 12.dp))
                HardwareSwitchItem(
                    title = "Suara bip pemindai barcode",
                    subtitle = "Bunyikan nada konfirmasi instan saat barcode produk berhasil dipindai kasir.",
                    checked = scannerSoundFeedback,
                    onCheckedChange = onScannerSoundFeedbackChanged,
                )
                HorizontalDivider(color = Slate100, thickness = 1.dp, modifier = Modifier.padding(vertical = 12.dp))
                HardwareSwitchItem(
                    title = "Getar pemindai barcode (Haptic)",
                    subtitle = "Berikan getaran halus perangkat saat kamera atau scanner membaca barcode.",
                    checked = scannerVibrateFeedback,
                    onCheckedChange = onScannerVibrateFeedbackChanged,
                )
            }
        }
    }
}

@Composable
private fun HardwareSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    switchTestTag: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Slate800 else Slate400,
                lineHeight = 18.sp,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
                color = Slate500,
                lineHeight = 16.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Brand500,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Slate300,
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun HardwareTestCard(
    isPrintingTest: Boolean,
    onTestPrint: () -> Unit,
    onTestCashDrawer: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Slate200),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "UJI COBA PERANGKAT KERAS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Slate700,
                letterSpacing = 0.5.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Test Print
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceMuted)
                        .border(1.dp, Slate200, RoundedCornerShape(12.dp))
                        .clickable(enabled = !isPrintingTest, onClick = onTestPrint)
                        .padding(vertical = 11.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isPrintingTest) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = Brand500,
                            )
                            Text(
                                text = "Mencetak...",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Slate700,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Print,
                                contentDescription = null,
                                tint = Brand500,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Uji Cetak Struk",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Slate700,
                            )
                        }
                    }
                }

                // Test Cash Drawer
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceMuted)
                        .border(1.dp, Slate200, RoundedCornerShape(12.dp))
                        .clickable(onClick = onTestCashDrawer)
                        .padding(vertical = 11.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PointOfSale,
                            contentDescription = null,
                            tint = Brand500,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Uji Buka Laci",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate700,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalPreferencesCard(
    isOwnerRole: Boolean,
    cashTolerance: String,
    autoLockMinutes: String,
    ownerBiometricUnlock: Boolean,
    biometricAvailable: Boolean,
    cashToleranceError: String? = null,
    autoLockError: String? = null,
    onCashToleranceChanged: (String) -> Unit,
    onAutoLockMinutesChanged: (String) -> Unit,
    onOwnerBiometricUnlockChanged: (Boolean) -> Unit,
) {
    val autoLockOptions = listOf(
        "0" to "Mati",
        "1" to "1 menit",
        "5" to "5 menit",
        "15" to "15 menit",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Slate200),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "PREFERENSI TERMINAL",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Slate700,
                letterSpacing = 0.5.sp,
            )

            // Box 1: Toleransi selisih
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (cashToleranceError != null) Color(0xFFFEF2F2) else SurfaceMuted)
                        .border(
                            1.dp,
                            if (cashToleranceError != null) Color(0xFFEF4444) else Slate200,
                            RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Toleransi selisih",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (cashToleranceError != null) Color(0xFFDC2626) else Slate500,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Rp",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (cashToleranceError != null) Color(0xFFDC2626) else Slate400,
                        )
                        BasicTextField(
                            value = cashTolerance,
                            onValueChange = onCashToleranceChanged,
                            textStyle = TextStyle(
                                fontFamily = com.tbterminal.app.ui.theme.KawanSans,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Slate900,
                            ),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (cashToleranceError != null) {
                    Text(
                        text = cashToleranceError,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFDC2626),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            // Box 2: Kunci layar saat tidak dipakai
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Kunci layar saat tidak dipakai",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Slate800,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    autoLockOptions.forEach { (minutesValue, label) ->
                        ConnectionTypeOption(
                            label = label,
                            isSelected = autoLockMinutes == minutesValue,
                            onClick = { onAutoLockMinutesChanged(minutesValue) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings-autolock-$minutesValue"),
                        )
                    }
                }
                if (autoLockError != null) {
                    Text(
                        text = autoLockError,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFDC2626),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            if (isOwnerRole) {
                HorizontalDivider(color = Slate100, thickness = 1.dp)
                HardwareSwitchItem(
                    title = "Buka kunci dengan biometrik",
                    subtitle = "Semua sidik jari/wajah yang terdaftar di HP ini dapat membuka aplikasi.",
                    checked = ownerBiometricUnlock && autoLockMinutes != "0",
                    enabled = autoLockMinutes != "0" && biometricAvailable,
                    onCheckedChange = onOwnerBiometricUnlockChanged,
                    switchTestTag = "settings-owner-biometric-toggle",
                )
            }
        }
    }
}

@Composable
private fun PinSetupForScreenLockDialog(
    isSubmitting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onCreatePin: (currentPassword: String, newPin: String, confirmPin: String) -> Unit,
    onVerifyExistingPin: (pin: String) -> Unit,
) {
    var modeCreate by remember { mutableStateOf(true) }
    var currentPassword by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var existingPin by remember { mutableStateOf("") }

    fun clearInputs() {
        currentPassword = ""
        newPin = ""
        confirmPin = ""
        existingPin = ""
    }

    DisposableEffect(Unit) {
        onDispose { clearInputs() }
    }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            clearInputs()
        }
    }

    AppSheetModal(
        title = if (modeCreate) "Buat PIN kunci layar" else "Verifikasi PIN saat ini",
        subtitle = "Kunci layar membutuhkan PIN untuk membuka aplikasi kembali.",
        onDismiss = {
            if (!isSubmitting) {
                clearInputs()
                onDismiss()
            }
        },
        dismissOnClickOutside = !isSubmitting,
        maxPhoneHeightFraction = OWNER_FILTER_MAX_PHONE_HEIGHT_FRACTION,
        sheetTestTag = "settings-pin-setup-dialog",
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = if (isSubmitting) "Memproses..." else "Simpan",
                onPrimaryClick = {
                    if (modeCreate) {
                        val pwd = currentPassword
                        val pin = newPin
                        val confirm = confirmPin
                        clearInputs()
                        onCreatePin(pwd, pin, confirm)
                    } else {
                        val pin = existingPin
                        clearInputs()
                        onVerifyExistingPin(pin)
                    }
                },
                secondaryText = "Batal",
                onSecondaryClick = {
                    clearInputs()
                    onDismiss()
                },
                primaryEnabled = !isSubmitting,
                secondaryEnabled = !isSubmitting,
                isLoading = isSubmitting,
                secondaryTestTag = "settings-pin-setup-cancel",
                primaryTestTag = "settings-pin-setup-submit"
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConnectionTypeOption(
                    label = "Buat PIN baru",
                    isSelected = modeCreate,
                    onClick = { if (!isSubmitting) modeCreate = true },
                    modifier = Modifier.weight(1f).testTag("settings-pin-mode-create"),
                )
                ConnectionTypeOption(
                    label = "Sudah punya PIN",
                    isSelected = !modeCreate,
                    onClick = { if (!isSubmitting) modeCreate = false },
                    modifier = Modifier.weight(1f).testTag("settings-pin-mode-verify"),
                )
            }

            if (modeCreate) {
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    enabled = !isSubmitting,
                    label = { Text("Masukkan password akun Anda untuk konfirmasi") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("settings-pin-create-password"),
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter(Char::isDigit).take(MaxPinLength) },
                    enabled = !isSubmitting,
                    label = { Text("PIN baru (4–6 digit)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("settings-pin-create-new"),
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it.filter(Char::isDigit).take(MaxPinLength) },
                    enabled = !isSubmitting,
                    label = { Text("Konfirmasi PIN baru") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("settings-pin-create-confirm"),
                )
            } else {
                OutlinedTextField(
                    value = existingPin,
                    onValueChange = {
                        existingPin = it.filter(Char::isDigit).take(CredentialValidator.PIN_MAX_LENGTH)
                    },
                    enabled = !isSubmitting,
                    label = { Text("Masukkan PIN Anda (4–6 digit)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("settings-pin-verify-input"),
                )
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage,
                    style = ownerTextStyle(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = FieldErrorColor
                    ),
                    modifier = Modifier.testTag("settings-pin-setup-error"),
                )
            }
        }
    }
}

@Composable
private fun DeviceSaveButton(
    isSaving: Boolean,
    onSave: () -> Unit,
) {
    Button(
        onClick = onSave,
        enabled = !isSaving,
        colors = ButtonDefaults.buttonColors(
            containerColor = Brand500,
            contentColor = Color.White,
            disabledContainerColor = Brand500.copy(alpha = 0.5f),
            disabledContentColor = Color.White.copy(alpha = 0.7f),
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("settings-device-save"),
    ) {
        if (isSaving) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color.White,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Menyimpan...",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Simpan pengaturan perangkat",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun settingsCardColor(): Color =
    if (isSystemInDarkTheme()) MaterialTheme.colorScheme.surface else Color.White

@Composable
private fun SettingsLoading(wide: Boolean) {
    val skeleton: @Composable (Modifier) -> Unit = { skeletonModifier ->
        Column(
            modifier = skeletonModifier.testTag("settings-skeleton"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SkeletonCard()
            SkeletonCard()
        }
    }
    if (wide) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            skeleton(Modifier.weight(1f))
            skeleton(Modifier.weight(1f))
        }
    } else {
        skeleton(Modifier.fillMaxWidth())
    }
}

@Preview(name = "Pengaturan - Phone", widthDp = 390, heightDp = 844, showBackground = true)
@Preview(name = "Pengaturan - Tablet", widthDp = 1180, heightDp = 800, showBackground = true)
@Composable
private fun SharedSettingsScreenPreview() {
    TbterminalappTheme {
        SharedSettingsScreen(
            role = "OWNER",
            selectedPage = null,
            onPageSelected = {},
            onPageBack = {},
            uiState = SettingsUiState(storeName = "Toko Contoh", phone = "0800-0000-0000"),
            onReload = {}, onSaveStoreSettings = {}, onSaveLocalPreferences = {},
            onStoreNameChanged = {}, onAddressChanged = {}, onPhoneChanged = {},
            onReceiptHeaderChanged = {}, onReceiptFooterChanged = {}, onPrinterSizeChanged = {},
            onCashToleranceChanged = {}, onAutoLockMinutesChanged = {},
            onAutoPrintReceiptChanged = {}, onSelectPrinter = {},
        )
    }
}
