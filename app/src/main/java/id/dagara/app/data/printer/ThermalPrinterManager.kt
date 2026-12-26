package id.dagara.app.data.printer

import android.content.Context
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.StoreSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ThermalPrinterManager(
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val receiptMediaLocalCache: ReceiptMediaLocalCache? = null,
    private val tenantIdProvider: () -> String? = { null },
) {

    suspend fun getAvailablePrinters(context: Context, type: PrinterConnectionType): List<PrinterDeviceItem> {
        return withContext(Dispatchers.IO) {
            when (type) {
                PrinterConnectionType.BLUETOOTH -> BluetoothPrinterDriver.getPairedDevices(context)
                PrinterConnectionType.USB -> UsbPrinterDriver.getConnectedUsbPrinters(context)
                PrinterConnectionType.SYSTEM -> emptyList()
            }
        }
    }

    suspend fun printReceipt(
        context: Context,
        transaction: CashTransactionDetail,
        storeSettings: StoreSettings? = null,
    ): PrinterResult = printReceiptWithSender(context, transaction, storeSettings) { bytes, prefs ->
        sendDataToConfiguredPrinter(context, prefs.printerConnectionType, prefs.printerBluetoothAddress, bytes)
    }

    internal suspend fun printReceiptWithSender(
        context: Context,
        transaction: CashTransactionDetail,
        storeSettings: StoreSettings? = null,
        sender: suspend (bytes: ByteArray, prefs: DevicePreferences) -> PrinterResult,
    ): PrinterResult = withContext(Dispatchers.IO) {
        val prefs = localAppSettingsDataSource.getDevicePreferences()

        if (prefs.printerConnectionType == "SYSTEM") {
            // Caller should open Android Print Framework dialog
            return@withContext PrinterResult.Error("USE_SYSTEM_PRINT", PrinterErrorReason.SYSTEM_ONLY)
        }

        val cachedConfig = if (storeSettings == null) localAppSettingsDataSource.getCachedStoreConfig() else null
        val resolvedStoreName = storeSettings?.storeName ?: cachedConfig?.storeName.orEmpty()
        val resolvedAddress = storeSettings?.address ?: cachedConfig?.address.orEmpty()
        val resolvedPhone = storeSettings?.phone ?: cachedConfig?.phone.orEmpty()
        val resolvedHeader = storeSettings?.receiptHeader ?: cachedConfig?.receiptHeader.orEmpty()
        val resolvedFooter = (storeSettings?.receiptFooter ?: cachedConfig?.receiptFooter).orEmpty()
            .ifBlank { "Terima kasih telah berbelanja." }

        val extras = runCatching { localAppSettingsDataSource.getReceiptIdentityExtras() }.getOrNull()
        val bankLines = id.dagara.app.data.sync.catalog.CatalogSyncRepository
            .decodeBankAccounts(extras?.bankAccountsJson)
            .map { ReceiptBankLine(it.bankName, it.accountNumber, it.accountHolder) }

        val tenantId = tenantIdProvider() ?: runCatching { localAppSettingsDataSource.getActiveTenantId() }.getOrNull()
        val outletId = storeSettings?.outletId?.takeIf(String::isNotBlank) ?: extras?.outletId

        val logoImage = if (extras?.showLogoOnReceipt == true && receiptMediaLocalCache != null && !outletId.isNullOrBlank()) {
            val file = receiptMediaLocalCache.getFile(tenantId, outletId, ReceiptMediaKind.LOGO)
            runCatching { ReceiptBitmapRasterizer.rasterizeLogoFile(file, prefs.paperSize) }.getOrNull()
        } else {
            null
        }
        val qrisImage = if (receiptMediaLocalCache != null && !outletId.isNullOrBlank()) {
            val file = receiptMediaLocalCache.getFile(tenantId, outletId, ReceiptMediaKind.QRIS)
            runCatching { ReceiptBitmapRasterizer.rasterizeQrisFile(file, prefs.paperSize) }.getOrNull()
        } else {
            null
        }

        val receiptBytes = ReceiptEscPosFormatter.buildReceiptBytes(
            transaction = transaction,
            storeName = resolvedStoreName,
            storeAddress = resolvedAddress,
            storePhone = resolvedPhone,
            receiptHeader = resolvedHeader,
            receiptFooter = resolvedFooter,
            paperSize = prefs.paperSize,
            openDrawer = prefs.openCashDrawer,
            autoCut = prefs.autoCutPaper,
            bankAccounts = bankLines,
            logoImage = logoImage,
            qrisImage = qrisImage,
        )

        val result = sender(receiptBytes, prefs)
        if (result is PrinterResult.Error && (logoImage != null || qrisImage != null)) {
            // Fallback aman: jika cetak dengan gambar gagal (printer tidak dukung GS v 0 dsb.),
            // ulangi cetak dengan struk teks lengkap tanpa gambar.
            val textOnlyBytes = ReceiptEscPosFormatter.buildReceiptBytes(
                transaction = transaction,
                storeName = resolvedStoreName,
                storeAddress = resolvedAddress,
                storePhone = resolvedPhone,
                receiptHeader = resolvedHeader,
                receiptFooter = resolvedFooter,
                paperSize = prefs.paperSize,
                openDrawer = prefs.openCashDrawer,
                autoCut = prefs.autoCutPaper,
                bankAccounts = bankLines,
                logoImage = null,
                qrisImage = null,
            )
            return@withContext sender(textOnlyBytes, prefs)
        }
        result
    }

    suspend fun printTestReceipt(
        context: Context,
        storeSettings: StoreSettings? = null
    ): PrinterResult = withContext(Dispatchers.IO) {
        val prefs = localAppSettingsDataSource.getDevicePreferences()

        if (prefs.printerConnectionType == "SYSTEM") {
            return@withContext PrinterResult.Error("USE_SYSTEM_PRINT")
        }

        val resolvedStoreName = storeSettings?.storeName
            ?: localAppSettingsDataSource.getCachedStoreConfig().storeName
        val testBytes = ReceiptEscPosFormatter.buildTestReceipt(
            storeName = resolvedStoreName,
            paperSize = prefs.paperSize,
            openDrawer = prefs.openCashDrawer,
            autoCut = prefs.autoCutPaper
        )

        sendDataToConfiguredPrinter(context, prefs.printerConnectionType, prefs.printerBluetoothAddress, testBytes)
    }

    suspend fun testOpenCashDrawer(context: Context): PrinterResult = withContext(Dispatchers.IO) {
        val prefs = localAppSettingsDataSource.getDevicePreferences()
        if (prefs.printerConnectionType == "SYSTEM") {
            return@withContext PrinterResult.Error("Buka laci kasir hanya didukung pada printer thermal Bluetooth atau USB.")
        }
        val pulseBytes = ReceiptEscPosFormatter.buildCashDrawerPulse()
        sendDataToConfiguredPrinter(context, prefs.printerConnectionType, prefs.printerBluetoothAddress, pulseBytes)
    }

    suspend fun printCustomBytes(context: Context, data: ByteArray): PrinterResult = withContext(Dispatchers.IO) {
        val prefs = localAppSettingsDataSource.getDevicePreferences()
        if (prefs.printerConnectionType == "SYSTEM") {
            return@withContext PrinterResult.Error("Pencetakan label / slip thermal membutuhkan printer Bluetooth atau USB.")
        }
        sendDataToConfiguredPrinter(context, prefs.printerConnectionType, prefs.printerBluetoothAddress, data)
    }

    suspend fun getPrinterPreferences(): DevicePreferences = withContext(Dispatchers.IO) {
        localAppSettingsDataSource.getDevicePreferences()
    }

    suspend fun getPaperSize(): String = getPrinterPreferences().paperSize

    /** Sambungan ke printer yang dipilih di Pengaturan, untuk kiriman bertahap seperti label. */
    suspend fun openConfiguredPrinter(context: Context): PrinterOpenResult {
        val prefs = getPrinterPreferences()
        return open(context, prefs.printerConnectionType, prefs.printerBluetoothAddress)
    }

    private suspend fun sendDataToConfiguredPrinter(
        context: Context,
        connectionType: String,
        address: String,
        data: ByteArray,
    ): PrinterResult = open(context, connectionType, address).sendOnce(data)

    private suspend fun open(context: Context, connectionType: String, address: String): PrinterOpenResult =
        when (connectionType) {
            "BLUETOOTH" -> if (address.isBlank()) {
                failed("Printer Bluetooth belum dipilih. Silakan pilih printer di menu Pengaturan.", PrinterErrorReason.NOT_CONFIGURED)
            } else {
                BluetoothPrinterDriver.open(context, address)
            }
            "USB" -> {
                // Tanpa pilihan, pakai printer USB pertama yang terpasang.
                val target = address.ifBlank { UsbPrinterDriver.getConnectedUsbPrinters(context).firstOrNull()?.address }
                if (target == null) {
                    failed("Tidak ada printer USB yang terdeteksi. Pastikan kabel OTG terhubung.", PrinterErrorReason.NOT_CONFIGURED)
                } else {
                    UsbPrinterDriver.open(context, target)
                }
            }
            "SYSTEM" -> failed(
                "Pencetakan label / slip thermal membutuhkan printer Bluetooth atau USB.",
                PrinterErrorReason.SYSTEM_ONLY,
            )
            else -> failed("Tipe koneksi printer tidak dikenali: $connectionType", PrinterErrorReason.OTHER)
        }.let(PrinterRecovery::guard)

    private fun failed(message: String, reason: PrinterErrorReason) = PrinterOpenResult.Failed(PrinterResult.Error(message, reason))
}
