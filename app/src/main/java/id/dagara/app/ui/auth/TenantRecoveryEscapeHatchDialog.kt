package id.dagara.app.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.TbTerminalApplication
import id.dagara.app.data.local.isolation.LocalTenantEmergencyExporter
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.data.local.isolation.TenantLocalIsolationManager
import id.dagara.app.data.local.isolation.TenantRecoveryEscapeHatchController
import id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier
import id.dagara.app.data.local.isolation.TenantRecoveryStep
import id.dagara.app.data.local.isolation.TenantRecoveryVerifierMode
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.KawanSans
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.RadiusControl
import id.dagara.app.ui.theme.SurfaceWhite
import kotlinx.coroutines.launch

data class TenantRecoveryDependencies(
    val pinVerifier: TenantRecoveryPinVerifier,
    val exporter: LocalTenantEmergencyExporter,
    val isolationManager: TenantLocalIsolationManager,
)

internal val LocalTenantRecoveryDependencies =
    staticCompositionLocalOf<TenantRecoveryDependencies?> { null }

@Composable
fun TenantRecoveryEscapeHatchDialog(
    blocked: TenantIsolationResult.Blocked,
    dependencies: TenantRecoveryDependencies? = null,
    onCompleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resolvedDeps = dependencies
        ?: LocalTenantRecoveryDependencies.current
        ?: remember(context) {
            (context.applicationContext as? TbTerminalApplication)?.appContainer?.let { container ->
                TenantRecoveryDependencies(
                    pinVerifier = container.tenantRecoveryPinVerifier,
                    exporter = container.localTenantEmergencyExporter,
                    isolationManager = container.tenantLocalIsolationManager,
                )
            }
        }

    if (resolvedDeps == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = SurfaceWhite,
            title = {
                Text(
                    text = "Ekspor & Hapus Data Usaha Lama",
                    fontFamily = KawanSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Ink,
                )
            },
            text = {
                Text(
                    text = TenantRecoveryEscapeHatchController.LAST_RESORT_GUIDANCE,
                    fontFamily = KawanSans,
                    fontSize = 14.sp,
                    color = Ink,
                )
            },
            confirmButton = {
                Button(onClick = onDismiss) {
                    Text("Tutup", fontFamily = KawanSans)
                }
            },
        )
        return
    }

    val controller = remember(blocked, resolvedDeps) {
        TenantRecoveryEscapeHatchController(
            blocked = blocked,
            pinVerifier = resolvedDeps.pinVerifier,
            exporter = resolvedDeps.exporter,
            isolationManager = resolvedDeps.isolationManager,
        )
    }
    val uiState by controller.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var pinInput by remember { mutableStateOf("") }
    var suggestedFileName by remember { mutableStateOf(controller.suggestedExportFileName()) }

    DisposableEffect(Unit) {
        onDispose { pinInput = "" }
    }

    LaunchedEffect(controller) {
        controller.initialize()
    }

    LaunchedEffect(uiState.step) {
        if (uiState.step == TenantRecoveryStep.COMPLETED) {
            pinInput = ""
            onCompleted()
        }
    }

    val safLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) {
            controller.onSafCancelled()
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            controller.exportToSafStream(suggestedFileName) {
                context.contentResolver.openOutputStream(uri, "wt")
            }
        }
    }

    val storeLabel = blocked.currentTenantName?.takeIf(String::isNotBlank)
        ?: blocked.currentTenantCode?.takeIf(String::isNotBlank)
        ?: "usaha sebelumnya"

    AlertDialog(
        onDismissRequest = {
            if (!uiState.isBusy) {
                pinInput = ""
                onDismiss()
            }
        },
        containerColor = SurfaceWhite,
        title = {
            Text(
                text = "Ekspor & Hapus Data \"$storeLabel\"",
                fontFamily = KawanSans,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (uiState.step) {
                    TenantRecoveryStep.LOADING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Brand,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Memeriksa verifier PIN...", fontFamily = KawanSans, fontSize = 13.sp, color = Muted)
                        }
                    }

                    TenantRecoveryStep.NO_VERIFIER -> {
                        if (!uiState.errorMessage.isNullOrBlank()) {
                            Text(
                                text = uiState.errorMessage.orEmpty(),
                                fontFamily = KawanSans,
                                fontSize = 13.sp,
                                color = FieldErrorColor,
                            )
                        }
                        Text(
                            text = uiState.lastResortGuidance ?: TenantRecoveryEscapeHatchController.LAST_RESORT_GUIDANCE,
                            fontFamily = KawanSans,
                            fontSize = 14.sp,
                            color = Ink,
                            modifier = Modifier.testTag("tenant-recovery-last-resort-guidance"),
                        )
                    }

                    TenantRecoveryStep.VERIFY_PIN -> {
                        val pinPrompt = if (uiState.verifierMode == TenantRecoveryVerifierMode.OWNER_REQUIRED) {
                            "Langkah 1 dari 3: Masukkan PIN Pemilik usaha \"$storeLabel\" yang tersimpan offline di perangkat ini untuk membuka ekspor dan penghapusan."
                        } else {
                            "Langkah 1 dari 3: Masukkan PIN pengguna usaha \"$storeLabel\" yang pernah login di perangkat ini untuk membuka ekspor dan penghapusan."
                        }
                        Text(
                            text = pinPrompt,
                            fontFamily = KawanSans,
                            fontSize = 13.sp,
                            color = Ink,
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { raw ->
                                if (raw.length <= 6 && raw.all { it.isDigit() }) {
                                    pinInput = raw
                                }
                            },
                            label = { Text("PIN Usaha Lama (4-6 digit)") },
                            singleLine = true,
                            enabled = !uiState.isBusy && !uiState.isLockedOut,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tenant-recovery-pin-input"),
                        )
                    }

                    TenantRecoveryStep.EXPORT_REQUIRED -> {
                        Text(
                            text = "Langkah 2 dari 3: Ekspor wajib seluruh data lokal yang belum tersinkron (tanpa token/PIN/kata sandi) ke file JSON sebelum penghapusan.",
                            fontFamily = KawanSans,
                            fontSize = 13.sp,
                            color = Ink,
                        )
                        uiState.verifiedByLabel?.let { label ->
                            Text(
                                text = "PIN terverifikasi ($label).",
                                fontFamily = KawanSans,
                                fontSize = 12.sp,
                                color = Muted,
                            )
                        }
                    }

                    TenantRecoveryStep.CONFIRM_DELETE -> {
                        Text(
                            text = "Langkah 3 dari 3: File cadangan \"${uiState.exportedFileName.orEmpty()}\" berhasil disimpan. Ketik HAPUS untuk menghapus permanen data lokal usaha \"$storeLabel\" dari perangkat ini.",
                            fontFamily = KawanSans,
                            fontSize = 13.sp,
                            color = Ink,
                        )
                        OutlinedTextField(
                            value = uiState.confirmationInput,
                            onValueChange = controller::onConfirmationInputChanged,
                            label = { Text("Ketik HAPUS") },
                            placeholder = { Text("HAPUS") },
                            singleLine = true,
                            enabled = !uiState.isBusy,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tenant-recovery-confirm-input"),
                        )
                    }

                    TenantRecoveryStep.COMPLETED -> {
                        Text(
                            text = "Data usaha sebelumnya telah dihapus.",
                            fontFamily = KawanSans,
                            fontSize = 14.sp,
                            color = Ink,
                        )
                    }
                }

                if (uiState.step != TenantRecoveryStep.NO_VERIFIER && !uiState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = uiState.errorMessage.orEmpty(),
                        fontFamily = KawanSans,
                        fontSize = 12.sp,
                        color = FieldErrorColor,
                        modifier = Modifier.testTag("tenant-recovery-error"),
                    )
                }
            }
        },
        confirmButton = {
            when (uiState.step) {
                TenantRecoveryStep.VERIFY_PIN -> {
                    Button(
                        onClick = {
                            val submitted = pinInput
                            pinInput = ""
                            scope.launch {
                                controller.submitPin(submitted)
                            }
                        },
                        enabled = !uiState.isBusy && !uiState.isLockedOut && pinInput.length in 4..6,
                        shape = RoundedCornerShape(RadiusControl),
                        colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                    ) {
                        Text("Verifikasi PIN", fontFamily = KawanSans)
                    }
                }

                TenantRecoveryStep.EXPORT_REQUIRED -> {
                    Button(
                        onClick = {
                            val nextName = controller.suggestedExportFileName()
                            suggestedFileName = nextName
                            safLauncher.launch(nextName)
                        },
                        enabled = uiState.canTriggerExport,
                        shape = RoundedCornerShape(RadiusControl),
                        colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                    ) {
                        Text("Simpan File Ekspor", fontFamily = KawanSans)
                    }
                }

                TenantRecoveryStep.CONFIRM_DELETE -> {
                    Button(
                        onClick = {
                            scope.launch {
                                controller.confirmDelete()
                            }
                        },
                        enabled = uiState.canConfirmDelete,
                        shape = RoundedCornerShape(RadiusControl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFB91C1C),
                            contentColor = Color.White,
                        ),
                    ) {
                        Text("Hapus Data Lama", fontFamily = KawanSans)
                    }
                }

                TenantRecoveryStep.NO_VERIFIER,
                TenantRecoveryStep.LOADING,
                TenantRecoveryStep.COMPLETED -> {
                    Button(
                        onClick = {
                            pinInput = ""
                            onDismiss()
                        },
                        shape = RoundedCornerShape(RadiusControl),
                        colors = ButtonDefaults.buttonColors(containerColor = Brand, contentColor = OnBrand),
                    ) {
                        Text("Tutup", fontFamily = KawanSans)
                    }
                }
            }
        },
        dismissButton = {
            if (uiState.step == TenantRecoveryStep.VERIFY_PIN ||
                uiState.step == TenantRecoveryStep.EXPORT_REQUIRED ||
                uiState.step == TenantRecoveryStep.CONFIRM_DELETE
            ) {
                TextButton(
                    onClick = {
                        pinInput = ""
                        onDismiss()
                    },
                    enabled = !uiState.isBusy,
                ) {
                    Text("Batal", fontFamily = KawanSans, color = Ink)
                }
            }
        },
    )
}
