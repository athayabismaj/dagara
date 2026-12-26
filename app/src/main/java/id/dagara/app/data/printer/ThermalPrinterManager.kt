package id.dagara.app.data.printer

import android.content.Context
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.media.ReceiptMediaKind
import id.dagara.app.data.media.ReceiptMediaLocalCache
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.StoreSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class ThermalPrinterManager(
    private val localAppSettingsDataSource: LocalAppSettingsDataSource,
    private val receiptMediaLocalCache: ReceiptMediaLocalCache? = null,
    private val tenantIdProvider: () -> String? = { null },
    private val driver: PrinterDriver = ThermalPrinterDriver,
    limits: PrinterLimits = PrinterLimits(),
) {
    private val gate = PrinterGate(limits = limits)
    private val health = PrinterHealth()

    /** Printer yang gagal saat terakhir dipakai; `null` bila berhasil atau belum pernah dipakai sejak aplikasi dibuka. */
    val problem: StateFlow<PrinterProblem?> = health.problem

    /** Cetakan yang diminta sekarang harus menunggu label selesai. */
    val isPrintingLabels: StateFlow<Boolean> = gate.isPrintingLabels

    suspend fun getAvailablePrinters(context: Context, type: PrinterConnectionType): List<PrinterDeviceItem> {
        return withContext(Dispatchers.IO) {
            when (type) {
                PrinterConnectionType.BLUETOOTH -> BluetoothPrinterDriver.getPairedDevices(context)
                PrinterConnectionType.USB -> UsbPrinterDriver.getConnectedUsbPrinters(context)
                PrinterConnectionType.SYSTEM -> emptyList()
            }
        }
    }

    /** Struk untuk kertas dan setelan potong di HP ini. */
    suspend fun receiptBytes(transaction: CashTransactionDetail, isReprint: Boolean = false): ByteArray = withContext(Dispatchers.IO) {
        val prefs = localAppSettingsDataSource.getDevicePreferences()
        val store = localAppSettingsDataSource.getCachedStoreConfig()
        val extras = runCatching { localAppSettingsDataSource.getReceiptIdentityExtras() }.getOrNull()
        val bankLines = id.dagara.app.data.sync.catalog.CatalogSyncRepository
            .decodeBankAccounts(extras?.bankAccountsJson)
            .map { ReceiptBankLine(it.bankName, it.accountNumber, it.accountHolder) }

        val tenantId = tenantIdProvider() ?: runCatching { localAppSettingsDataSource.getActiveTenantId() }.getOrNull()
        val outletId = extras?.outletId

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

        ReceiptEscPosFormatter.buildReceiptBytes(
            transaction = transaction,
            storeName = store.storeName,
            storeAddress = store.address.orEmpty(),
            storePhone = store.phone.orEmpty(),
            receiptHeader = store.receiptHeader.orEmpty(),
            receiptFooter = store.receiptFooter.orEmpty().ifBlank { "Terima kasih telah berbelanja." },
            paperSize = prefs.paperSize,
            autoCut = prefs.autoCutPaper,
            bankAccounts = bankLines,
            logoImage = logoImage,
            qrisImage = qrisImage,
            isReprint = isReprint,
        )
    }

    suspend fun printTestReceipt(
        context: Context,
        storeSettings: StoreSettings? = null
    ): PrinterResult = withContext(Dispatchers.IO) {
        val prefs = localAppSettingsDataSource.getDevicePreferences()

        if (prefs.printerConnectionType == SYSTEM) return@withContext systemOnly()

        val resolvedStoreName = storeSettings?.storeName
            ?: localAppSettingsDataSource.getCachedStoreConfig().storeName
        val testBytes = ReceiptEscPosFormatter.buildTestReceipt(
            storeName = resolvedStoreName,
            paperSize = prefs.paperSize,
            autoCut = prefs.autoCutPaper
        )

        open(context, prefs).sendOnce(testBytes)
    }

    suspend fun testOpenCashDrawer(context: Context): PrinterResult = withContext(Dispatchers.IO) {
        val prefs = localAppSettingsDataSource.getDevicePreferences()
        if (prefs.printerConnectionType == SYSTEM) {
            return@withContext systemOnly("Buka laci kasir hanya didukung pada printer thermal Bluetooth atau USB.")
        }
        open(context, prefs).sendOnce(ReceiptEscPosFormatter.buildCashDrawerPulse())
    }

    /** Membuka laci uang; `null` bila setelannya mati atau printernya tidak punya laci. */
    suspend fun openCashDrawer(context: Context): PrinterResult? = withContext(Dispatchers.IO) {
        val prefs = localAppSettingsDataSource.getDevicePreferences()
        if (prefs.usesCashDrawer) open(context, prefs).sendOnce(ReceiptEscPosFormatter.buildCashDrawerPulse()) else null
    }

    suspend fun printCustomBytes(context: Context, data: ByteArray): PrinterResult = withContext(Dispatchers.IO) {
        openConfiguredPrinter(context).sendOnce(data)
    }

    suspend fun getPrinterPreferences(): DevicePreferences = withContext(Dispatchers.IO) {
        localAppSettingsDataSource.getDevicePreferences()
    }

    suspend fun getPaperSize(): String = getPrinterPreferences().paperSize

    /** Sambungan ke printer yang dipilih di Pengaturan. Pekerjaan cetak lain menunggu sampai sambungan ini ditutup. */
    suspend fun openConfiguredPrinter(context: Context, isLabel: Boolean = false): PrinterOpenResult =
        open(context, getPrinterPreferences(), isLabel)

    private suspend fun open(context: Context, prefs: DevicePreferences, isLabel: Boolean = false): PrinterOpenResult {
        val opened = gate.open(isLabel) {
            driver.open(context, prefs.printerConnectionType, prefs.printerBluetoothAddress).let(PrinterRecovery::guard)
        }
        return health.watch(opened, prefs)
    }

    /** Printer bawaan Android dipakai lewat dialog cetaknya, bukan lewat perintah thermal. */
    private fun systemOnly(message: String = "Cetak lewat dialog Android.") =
        PrinterResult.Error(message, PrinterErrorReason.SYSTEM_ONLY)

    private companion object {
        const val SYSTEM = "SYSTEM"
    }
}
