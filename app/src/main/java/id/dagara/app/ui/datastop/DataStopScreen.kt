package id.dagara.app.ui.datastop

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import id.dagara.app.BuildConfig
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.local.database.DatabaseStopReason
import id.dagara.app.data.local.database.RescueSummary
import id.dagara.app.data.local.isolation.TenantRecoveryVerifierMode
import id.dagara.app.ui.settings.ProfileFormField
import id.dagara.app.ui.settings.ProfilePrimaryButton
import id.dagara.app.ui.settings.pages.SettingsOutlineButton
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.rememberDagaraColors

/** Pengganti seluruh aplikasi selama database tidak bisa dibuka. */
@Composable
internal fun DataStopRoute(reason: DatabaseStopReason, container: AppContainer) {
    val viewModel: DataStopViewModel = viewModel(
        key = "data-stop-$reason",
        factory = viewModelFactory {
            initializer {
                DataStopViewModel(
                    reason = reason,
                    gate = container.databaseGate,
                    copy = container.databaseRescueCopy,
                    pinVerifier = container.databaseRescuePinVerifier,
                    tenantId = container.sessionManager.readSessionUser()?.tenantId,
                    appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    deviceId = { container.deviceIdProvider.deviceId },
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsState()
    val resolver = LocalContext.current.contentResolver
    var fileName by remember { mutableStateOf("") }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) viewModel.save(fileName, { resolver.openOutputStream(uri, "wt") }, { resolver.openInputStream(uri) })
    }
    DataStopScreen(
        state = state,
        onSubmitPin = viewModel::submitPin,
        onSave = {
            fileName = viewModel.suggestedFileName()
            saver.launch(fileName)
        },
        onRetry = viewModel::retry,
    )
}

@Composable
internal fun DataStopScreen(state: DataStopUiState, onSubmitPin: (String) -> Unit, onSave: () -> Unit, onRetry: () -> Unit) {
    val colors = rememberDagaraColors()
    // PIN hanya hidup di memori dan dibuang begitu dikirim.
    var pin by remember { mutableStateOf("") }
    DisposableEffect(Unit) { onDispose { pin = "" } }
    Box(
        modifier = Modifier.fillMaxSize().background(colors.latar).safeDrawingPadding().testTag("data-stop"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Data di HP ini belum bisa dibuka",
                style = profileTextStyle(20.sp, 28.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.semantics { heading() },
            )
            StopText(state.reason.explanation(), colors)
            if (state.canCopy) {
                StopText(state.countText(), colors, isStrong = true, modifier = Modifier.testTag("data-stop-count"))
                StopText("Jangan hapus aplikasi atau datanya, dan jangan catat ulang transaksi yang sudah dibuat.", colors)
            }
            if (state.needsPin) PinField(state, pin, colors) { pin = it }
            state.savedFileName?.let {
                StopText(
                    "Salinan \"$it\" sudah tersimpan dan bisa dibaca. Isinya memuat transaksi dan pelanggan, jadi serahkan hanya " +
                        "kepada pemilik atau bantuan Dagara.",
                    colors,
                    modifier = Modifier.testTag("data-stop-saved"),
                )
            }
            state.error?.let { Text(it, style = profileTextStyle(14.sp, 20.sp, color = colors.merah), modifier = Modifier.testTag("data-stop-error")) }
            if (state.canCopy) {
                ProfilePrimaryButton(
                    text = if (state.needsPin) "Lanjut" else "Simpan salinan",
                    loadingText = "Tunggu…",
                    isLoading = state.isBusy,
                    enabled = !state.needsPin || (!state.isPinLocked && pin.length in PIN_LENGTH),
                    colors = colors,
                    onClick = {
                        if (state.needsPin) {
                            val submitted = pin
                            pin = ""
                            onSubmitPin(submitted)
                        } else {
                            onSave()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "data-stop-save",
                )
            }
            SettingsOutlineButton(
                "Coba lagi", onRetry, colors, Modifier.fillMaxWidth().testTag("data-stop-retry"), enabled = !state.isBusy,
            )
        }
    }
}

@Composable
private fun PinField(state: DataStopUiState, pin: String, colors: DagaraColorTokens, onChange: (String) -> Unit) = ProfileFormField(
    label = if (state.pinOwner == TenantRecoveryVerifierMode.OWNER_REQUIRED) "PIN pemilik untuk menyimpan salinan" else "PIN untuk menyimpan salinan",
    value = pin,
    onValueChange = { raw -> if (raw.length <= PIN_LENGTH.last && raw.all(Char::isDigit)) onChange(raw) },
    colors = colors,
    enabled = !state.isBusy && !state.isPinLocked,
    isPassword = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    fieldTestTag = "data-stop-pin",
    modifier = Modifier.fillMaxWidth(),
)

@Composable
private fun StopText(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier, isStrong: Boolean = false) = Text(
    text,
    style = profileTextStyle(14.sp, 20.sp, if (isStrong) FontWeight.SemiBold else FontWeight.Normal, colors.teks),
    modifier = modifier,
)

private fun DatabaseStopReason.explanation(): String = when (this) {
    DatabaseStopReason.UPDATE_FAILED ->
        "Pembaruan aplikasi gagal menyiapkan data. Data lamamu masih utuh dan tidak ada yang dihapus. Simpan salinannya, lalu pasang " +
            "versi perbaikan di atas aplikasi ini. Data akan terbuka lagi."
    DatabaseStopReason.NEWER_VERSION ->
        "Data di HP ini dibuat oleh versi aplikasi yang lebih baru. Tidak ada yang dihapus. Pasang lagi versi terbaru, dan datanya " +
            "langsung bisa dipakai."
    DatabaseStopReason.DAMAGED ->
        "Berkas data di HP ini rusak. Aplikasi berhenti supaya tidak ada yang tertimpa. Simpan salinannya, lalu hubungi bantuan."
    DatabaseStopReason.MISSING ->
        "Berkas data di HP ini hilang, jadi tidak ada yang bisa disalin. Hubungi bantuan dulu. Untuk mulai lagi, buka Pengaturan " +
            "Android, pilih aplikasi Dagara, lalu hapus datanya dan masuk kembali."
    DatabaseStopReason.CANNOT_OPEN ->
        "Penyimpanan HP mungkin penuh. Tidak ada data yang dihapus. Kosongkan ruang penyimpanan, lalu tekan Coba lagi."
}

private fun DataStopUiState.countText(): String {
    if (isCounting) return "Menghitung data yang belum terkirim…"
    val counts = summary ?: return "Jumlah data yang belum terkirim tidak bisa dihitung di HP ini."
    val parts = listOfNotNull(
        "${counts.unsent} belum terkirim".takeIf { counts.unsent > 0 },
        "${counts.parked} transaksi diparkir".takeIf { counts.parked > 0 },
        "${counts.uncertain} belum pasti".takeIf { counts.uncertain > 0 },
        "${counts.openShifts} shift masih buka".takeIf { counts.openShifts > 0 },
    )
    return if (parts.isEmpty()) "Semua data sudah terkirim." else "Masih ada di HP ini: ${parts.joinToString(", ")}."
}

private val PIN_LENGTH = 4..6

@Preview(showBackground = true)
@Composable
private fun DataStopScreenPreview() = DagaraTheme {
    DataStopScreen(
        DataStopUiState(
            DatabaseStopReason.UPDATE_FAILED, RescueSummary(unsent = 3, parked = 2, uncertain = 1, openShifts = 1), isCounting = false,
            pinOwner = TenantRecoveryVerifierMode.OWNER_REQUIRED,
        ),
        onSubmitPin = {}, onSave = {}, onRetry = {},
    )
}
