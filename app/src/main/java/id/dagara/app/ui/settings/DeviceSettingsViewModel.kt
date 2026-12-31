package id.dagara.app.ui.settings

import id.dagara.app.ui.kasir.shared.printProblemText
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.printer.PrinterConnectionType
import id.dagara.app.data.printer.PrinterDeviceItem
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.ThermalPrinterManager
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.ui.barcode.BarcodeFeedbackHelper
import id.dagara.app.ui.common.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class DeviceSettingsForm(
    val paperSize: String = "58mm",
    val connectionType: PrinterConnectionType = PrinterConnectionType.BLUETOOTH,
    val printerAddress: String = "",
    val printerName: String = "",
    val autoPrintReceipt: Boolean = false,
    val autoCutPaper: Boolean = true,
    val openCashDrawer: Boolean = false,
    val scannerSound: Boolean = true,
    val scannerVibrate: Boolean = true,
) {
    fun samePrinterAs(other: DeviceSettingsForm): Boolean =
        connectionType == other.connectionType && printerAddress == other.printerAddress && paperSize == other.paperSize
}

internal data class DeviceSettingsUiState(
    val isLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val form: DeviceSettingsForm = DeviceSettingsForm(),
    val saved: DeviceSettingsForm = DeviceSettingsForm(),
    val availablePrinters: List<PrinterDeviceItem> = emptyList(),
    val isScanningPrinters: Boolean = false,
    val isTesting: Boolean = false,
    val error: String? = null,
    val isSaved: Boolean = false,
) {
    val hasChanges: Boolean get() = form != saved
}

/** Pengaturan yang hanya berlaku di HP ini: printer dan pemindai. */
internal class DeviceSettingsViewModel(
    private val localSettings: LocalAppSettingsDataSource,
    private val printerManager: ThermalPrinterManager,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DeviceSettingsUiState())
    val uiState: StateFlow<DeviceSettingsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val preferences = runSuspendCatching { localSettings.getDevicePreferences() }.getOrNull()
            if (preferences == null) {
                _uiState.update { it.copy(error = "Pengaturan printer gagal dimuat. Coba lagi.") }
                return@launch
            }
            applyScannerFeedback(preferences)
            val form = preferences.toForm()
            _uiState.update { it.copy(isLoaded = true, form = form, saved = form, error = null) }
        }
    }

    fun edit(change: DeviceSettingsForm.() -> DeviceSettingsForm) =
        _uiState.update { it.copy(form = it.form.change(), error = null) }

    fun selectPrinter(device: PrinterDeviceItem) = edit { copy(printerAddress = device.address, printerName = device.name) }

    fun selectConnection(type: PrinterConnectionType) {
        edit { copy(connectionType = type) }
        _uiState.update { it.copy(availablePrinters = emptyList()) }
    }

    fun save() {
        val state = _uiState.value
        if (!state.isLoaded || state.isSaving) return
        viewModelScope.launch { persist(state.form) }
    }

    fun scanPrinters(context: Context) {
        if (_uiState.value.isScanningPrinters) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningPrinters = true, error = null) }
            val devices = runSuspendCatching {
                printerManager.getAvailablePrinters(context, _uiState.value.form.connectionType)
            }.getOrNull()
            _uiState.update {
                when {
                    devices == null -> it.copy(
                        isScanningPrinters = false,
                        error = "Printer gagal dicari. Pastikan Bluetooth menyala dan izinnya diberikan.",
                    )
                    devices.isEmpty() -> it.copy(
                        isScanningPrinters = false,
                        availablePrinters = devices,
                        error = "Printer tidak ditemukan. Pastikan printer menyala dan sudah dipasangkan.",
                    )
                    else -> it.copy(isScanningPrinters = false, availablePrinters = devices)
                }
            }
        }
    }

    fun testPrint(context: Context) = testPrinter(
        failure = "Struk uji coba gagal dicetak. Periksa printer lalu coba lagi.",
    ) {
        val store = localSettings.getCachedStoreConfig()
        if (_uiState.value.saved.connectionType == PrinterConnectionType.SYSTEM) {
            if (launchAndroidPrintDialog(context, _uiState.value.saved.paperSize, store.storeName)) {
                PrinterResult.Success
            } else {
                PrinterResult.Error("Printer bawaan Android tidak tersedia di perangkat ini.")
            }
        } else {
            printerManager.printTestReceipt(
                context,
                StoreSettings(
                    storeName = store.storeName,
                    address = store.address,
                    phone = store.phone,
                    receiptHeader = store.receiptHeader,
                    receiptFooter = store.receiptFooter,
                    printerSize = _uiState.value.saved.paperSize,
                ),
            )
        }
    }

    fun testCashDrawer(context: Context) = testPrinter(
        failure = "Laci gagal dibuka. Periksa printer lalu coba lagi.",
    ) { printerManager.testOpenCashDrawer(context) }

    fun consumeSaved() = _uiState.update { it.copy(isSaved = false) }

    private fun testPrinter(failure: String, action: suspend () -> PrinterResult) {
        val state = _uiState.value
        if (state.isTesting || !state.isLoaded) return
        if (!state.form.samePrinterAs(state.saved)) {
            _uiState.update { it.copy(error = "Simpan dulu pilihan printer, lalu coba lagi.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTesting = true, error = null) }
            val result = runSuspendCatching { action() }.getOrNull()
            _uiState.update {
                when (result) {
                    is PrinterResult.Success -> it.copy(isTesting = false)
                    is PrinterResult.Error -> it.copy(isTesting = false, error = printProblemText(result.reason))
                    null -> it.copy(isTesting = false, error = failure)
                }
            }
        }
    }

    private suspend fun persist(form: DeviceSettingsForm) {
        _uiState.update { it.copy(isSaving = true, error = null) }
        val saved = runSuspendCatching {
            form.applyTo(localSettings.getDevicePreferences()).also { localSettings.setPrinterPreferences(it) }
        }.getOrNull()
        if (saved == null) {
            _uiState.update { it.copy(isSaving = false, error = "Pengaturan printer gagal disimpan. Coba lagi.") }
            return
        }
        applyScannerFeedback(saved)
        _uiState.update { it.copy(isSaving = false, saved = form, isSaved = true) }
    }

    private fun applyScannerFeedback(preferences: DevicePreferences) {
        BarcodeFeedbackHelper.isSoundEnabled = preferences.scannerSoundFeedback
        BarcodeFeedbackHelper.isVibrateEnabled = preferences.scannerVibrateFeedback
    }

    private fun DevicePreferences.toForm() = DeviceSettingsForm(
        paperSize = paperSize,
        connectionType = PrinterConnectionType.entries.firstOrNull { it.name == printerConnectionType }
            ?: PrinterConnectionType.BLUETOOTH,
        printerAddress = printerBluetoothAddress,
        printerName = printerBluetoothName,
        autoPrintReceipt = autoPrintReceipt,
        autoCutPaper = autoCutPaper,
        openCashDrawer = openCashDrawer,
        scannerSound = scannerSoundFeedback,
        scannerVibrate = scannerVibrateFeedback,
    )

    /** Menyalin dari nilai tersimpan supaya pengaturan yang tidak tampil di halaman ini tidak berubah. */
    private fun DeviceSettingsForm.applyTo(current: DevicePreferences) = current.copy(
        paperSize = paperSize,
        printerConnectionType = connectionType.name,
        printerBluetoothAddress = printerAddress,
        printerBluetoothName = printerName,
        autoPrintReceipt = autoPrintReceipt,
        autoCutPaper = autoCutPaper,
        openCashDrawer = openCashDrawer,
        scannerSoundFeedback = scannerSound,
        scannerVibrateFeedback = scannerVibrate,
    )

    companion object {
        fun factory(
            localSettings: LocalAppSettingsDataSource,
            printerManager: ThermalPrinterManager,
        ): ViewModelProvider.Factory = viewModelFactory { DeviceSettingsViewModel(localSettings, printerManager) }
    }
}
