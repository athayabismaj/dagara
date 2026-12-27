package id.dagara.app.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import id.dagara.app.DagaraApplication
import id.dagara.app.data.local.isolation.LocalTenantEmergencyExporter
import id.dagara.app.data.local.isolation.TenantIsolationResult
import id.dagara.app.data.local.isolation.TenantLocalIsolationManager
import id.dagara.app.data.local.isolation.TenantRecoveryEscapeHatchController
import id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier
import id.dagara.app.data.local.isolation.TenantRecoveryStep
import id.dagara.app.data.local.isolation.TenantRecoveryUiState
import id.dagara.app.data.local.isolation.TenantRecoveryVerifierMode
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.pages.SettingsLoading
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

data class TenantRecoveryDependencies(
    val pinVerifier: TenantRecoveryPinVerifier,
    val exporter: LocalTenantEmergencyExporter,
    val isolationManager: TenantLocalIsolationManager,
)

internal val LocalTenantRecoveryDependencies =
    staticCompositionLocalOf<TenantRecoveryDependencies?> { null }

/** Tiga langkah: PIN usaha lama, simpan salinan data, lalu ketik HAPUS. */
@Composable
fun TenantRecoveryEscapeHatchDialog(
    blocked: TenantIsolationResult.Blocked,
    dependencies: TenantRecoveryDependencies? = null,
    onCompleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = rememberDagaraColors()
    val resolvedDeps = dependencies
        ?: LocalTenantRecoveryDependencies.current
        ?: remember(context) {
            (context.applicationContext as? DagaraApplication)?.appContainer?.let { container ->
                TenantRecoveryDependencies(
                    pinVerifier = container.tenantRecoveryPinVerifier,
                    exporter = container.localTenantEmergencyExporter,
                    isolationManager = container.tenantLocalIsolationManager,
                )
            }
        }

    if (resolvedDeps == null) {
        TenantRecoveryContent(
            state = TenantRecoveryUiState(step = TenantRecoveryStep.NO_VERIFIER),
            storeLabel = blocked.storeLabel(),
            colors = colors,
            onDismiss = onDismiss,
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
    val state by controller.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var fileName by remember { mutableStateOf(controller.suggestedExportFileName()) }

    LaunchedEffect(controller) { controller.initialize() }
    LaunchedEffect(state.step) {
        if (state.step == TenantRecoveryStep.COMPLETED) onCompleted()
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) {
            controller.onSafCancelled()
        } else {
            val resolver = context.contentResolver
            scope.launch(Dispatchers.IO) {
                controller.exportToSafStream(
                    fileName = fileName,
                    inputStreamProvider = { resolver.openInputStream(uri) },
                    outputStreamProvider = { resolver.openOutputStream(uri, "wt") },
                )
            }
        }
    }

    TenantRecoveryContent(
        state = state,
        storeLabel = blocked.storeLabel(),
        colors = colors,
        onDismiss = onDismiss,
        onSubmitPin = { pin -> scope.launch { controller.submitPin(pin) } },
        onSaveCopy = {
            fileName = controller.suggestedExportFileName()
            saveLauncher.launch(fileName)
        },
        onConfirmationChange = controller::onConfirmationInputChanged,
        onDelete = { scope.launch(Dispatchers.IO) { controller.confirmDelete() } },
    )
}

@Composable
internal fun TenantRecoveryContent(
    state: TenantRecoveryUiState,
    storeLabel: String,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onSubmitPin: (String) -> Unit = {},
    onSaveCopy: () -> Unit = {},
    onConfirmationChange: (String) -> Unit = {},
    onDelete: () -> Unit = {},
) {
    // PIN hanya hidup di memori dan dibuang begitu dikirim atau dialog ditutup.
    var pin by remember { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose { pin = "" } }

    val confirmLabel = when (state.step) {
        TenantRecoveryStep.VERIFY_PIN -> "Lanjut"
        TenantRecoveryStep.EXPORT_REQUIRED -> "Simpan salinan"
        TenantRecoveryStep.CONFIRM_DELETE -> "Hapus dari HP ini"
        TenantRecoveryStep.LOADING, TenantRecoveryStep.NO_VERIFIER, TenantRecoveryStep.COMPLETED -> "Tutup"
    }
    val confirmEnabled = when (state.step) {
        TenantRecoveryStep.VERIFY_PIN -> !state.isBusy && !state.isLockedOut && pin.length in PIN_LENGTH
        TenantRecoveryStep.EXPORT_REQUIRED -> state.canTriggerExport
        TenantRecoveryStep.CONFIRM_DELETE -> state.canConfirmDelete
        else -> true
    }
    TenantDialog(
        title = "Simpan salinan lalu hapus",
        colors = colors,
        onDismiss = onDismiss,
        confirmLabel = confirmLabel,
        confirmEnabled = confirmEnabled,
        isDanger = state.step == TenantRecoveryStep.CONFIRM_DELETE,
        dismissLabel = "Batal".takeIf { confirmLabel != "Tutup" },
        canDismiss = !state.isBusy,
        onConfirm = {
            when (state.step) {
                TenantRecoveryStep.VERIFY_PIN -> {
                    val submitted = pin
                    pin = ""
                    onSubmitPin(submitted)
                }
                TenantRecoveryStep.EXPORT_REQUIRED -> onSaveCopy()
                TenantRecoveryStep.CONFIRM_DELETE -> onDelete()
                else -> onDismiss()
            }
        },
    ) {
        when (state.step) {
            TenantRecoveryStep.LOADING -> SettingsLoading(colors)
            TenantRecoveryStep.NO_VERIFIER -> TenantDialogText(
                text = state.lastResortGuidance ?: TenantRecoveryEscapeHatchController.LAST_RESORT_GUIDANCE,
                colors = colors,
                modifier = Modifier.testTag("tenant-recovery-last-resort-guidance"),
            )
            TenantRecoveryStep.VERIFY_PIN -> {
                val who = if (state.verifierMode == TenantRecoveryVerifierMode.OWNER_REQUIRED) "pemilik" else "pengguna"
                TenantDialogText("Langkah 1 dari 3. Masukkan PIN $who $storeLabel yang pernah masuk di HP ini.", colors)
                ProfileFormField(
                    label = "PIN (4–6 angka)",
                    value = pin,
                    onValueChange = { raw -> if (raw.length <= PIN_LENGTH.last && raw.all(Char::isDigit)) pin = raw },
                    colors = colors,
                    enabled = !state.isBusy && !state.isLockedOut,
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    fieldTestTag = "tenant-recovery-pin-input",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            TenantRecoveryStep.EXPORT_REQUIRED -> TenantDialogText(
                "Langkah 2 dari 3. Simpan salinan semua data $storeLabel yang belum terkirim, termasuk transaksi diparkir. Berkasnya memuat transaksi " +
                    "dan pelanggan, jadi simpan di tempat yang aman. Data di HP ini belum dihapus.",
                colors,
            )
            TenantRecoveryStep.CONFIRM_DELETE -> {
                TenantDialogText(
                    "Langkah 3 dari 3. Salinan \"${state.exportedFileName.orEmpty()}\" sudah tersimpan dan bisa dibaca. " +
                        "Setelah dihapus, data $storeLabel di HP ini tidak bisa dikirim lagi dari aplikasi. Ketik HAPUS untuk melanjutkan.",
                    colors,
                )
                ProfileFormField(
                    label = "Ketik HAPUS",
                    value = state.confirmationInput,
                    onValueChange = onConfirmationChange,
                    colors = colors,
                    enabled = !state.isBusy,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    fieldTestTag = "tenant-recovery-confirm-input",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            TenantRecoveryStep.COMPLETED -> TenantDialogText("Data $storeLabel sudah dihapus dari HP ini.", colors)
        }
        state.errorMessage?.takeIf(String::isNotBlank)?.let {
            TenantDialogText(it, colors, Modifier.testTag("tenant-recovery-error"), color = colors.merah)
        }
    }
}

private fun TenantIsolationResult.Blocked.storeLabel(): String =
    listOf(currentTenantName, currentTenantCode).firstOrNull { !it.isNullOrBlank() }?.let { "usaha $it" } ?: "usaha sebelumnya"

private val PIN_LENGTH = 4..6
