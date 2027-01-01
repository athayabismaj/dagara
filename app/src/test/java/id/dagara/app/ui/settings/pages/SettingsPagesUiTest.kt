package id.dagara.app.ui.settings.pages

import android.app.Application
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.local.database.CachedStoreConfig
import id.dagara.app.ui.common.LocalReceiptIdentity
import id.dagara.app.ui.common.LocalStoreIdentity
import id.dagara.app.ui.common.ReceiptIdentityUi
import id.dagara.app.data.model.PosTerminalDto
import id.dagara.app.data.printer.PrinterConnectionType
import id.dagara.app.data.repository.v1.BankAccount
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.help.HelpContent
import id.dagara.app.ui.help.previewSupportInfo
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.settings.BankAccountsUiState
import id.dagara.app.ui.settings.CashierDeviceUiState
import id.dagara.app.ui.settings.ScreenLockForm
import id.dagara.app.ui.settings.ScreenLockUiState
import id.dagara.app.ui.settings.DeviceSettingsUiState
import id.dagara.app.ui.settings.ReceiptMediaUiState
import id.dagara.app.ui.settings.StoreSettingsForm
import id.dagara.app.ui.settings.StoreSettingsUiState
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w390dp-h844dp-mdpi"
private const val TABLET = "w1180dp-h820dp-mdpi"

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = PHONE)
class SettingsPagesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val storeState = StoreSettingsForm(
        storeName = "TB Maju Jaya",
        branchLabel = "Cabang Barat",
        address = "Jl. Raya Bekasi No. 12",
        phone = "0812-3456-7890",
        receiptHeader = "TB Maju Jaya",
        receiptFooter = "Terima kasih",
        taxEnabled = true,
        cashRoundingUnit = 100,
    ).let { StoreSettingsUiState(isLoading = false, isLoaded = true, form = it, saved = it) }

    private val sidebar = ProdukSidebarModel(
        userName = "Hendra Wijaya",
        role = "OWNER",
        storeName = "TB Maju Jaya",
        isPrinterConfigured = true,
        onOpenDestination = {},
    )

    private var deviceState by mutableStateOf(DeviceSettingsUiState(isLoaded = true))
    private val deviceActions = DeviceSettingsActions({}, { change -> deviceState = deviceState.copy(form = deviceState.form.change()) }, {}, {}, {}, {}, {}, {})
    private var lockState by mutableStateOf(ScreenLockUiState(isLoaded = true))
    private val lockActions = ScreenLockActions({}, { change -> lockState = lockState.copy(form = lockState.form.change()) }, {}, {}, { _, _, _ -> }, {})
    private val terminalActions = CashierDeviceActions({}, { _, _ -> }, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
    private val devices = CashierDeviceUiState(
        deviceId = "android-1a2b3c4d",
        ownCode = "01",
        ownLabel = "Kasir depan",
        devices = listOf(
            PosTerminalDto("t1", "01", "android-1a2b3c4d", "Kasir depan", lastSeenAt = "2026-12-25T03:32:00Z"),
            PosTerminalDto("t2", "02", "android-lama", "Kasir gudang", isActive = false),
        ),
    )

    private fun show(
        title: String,
        colors: DagaraColorTokens = LightDagaraColors,
        withSidebar: Boolean = false,
        hasUnsavedChanges: Boolean = false,
        onBack: () -> Unit = {},
        content: @Composable ColumnScope.(Boolean) -> Unit,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDagaraColors provides colors,
                LocalAdminDestinationNavigator provides { _: AdminDestination -> },
            ) {
                SettingsPageFrame(title, sidebar.takeIf { withSidebar }, colors, onBack, hasUnsavedChanges = hasUnsavedChanges, content = content)
            }
        }
        composeRule.waitForIdle()
    }

    private fun capture(name: String) = composeRule.onRoot().captureRoboImage(
        file = File("build/roborazzi/pengaturan_$name.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    @Composable
    private fun ColumnScope.Device(isOwner: Boolean, colors: DagaraColorTokens) =
        DeviceSettingsContent(deviceState, deviceActions, isOwner, colors)

    @Composable
    private fun ColumnScope.Lock(isOwner: Boolean, isTablet: Boolean, colors: DagaraColorTokens) =
        ScreenLockContent(lockState, lockActions, isOwner, canUseBiometric = true, isTablet = isTablet, colors = colors)

    // ─── Perilaku ─────────────────────────────────────────────────────────────

    @Test
    fun ownerBiometricNeedsAutoLockAndNeverShowsForCashier() {
        lockState = ScreenLockUiState(isLoaded = true, form = ScreenLockForm(autoLockMinutes = 0))
        var isOwner by mutableStateOf(true)
        show("Kunci aplikasi") { Lock(isOwner, it, LightDagaraColors) }

        listOf("0", "1", "5", "15").forEach { composeRule.onNodeWithTag("settings-autolock-$it").performScrollTo().assertIsDisplayed() }
        composeRule.onNodeWithTag("settings-owner-biometric-toggle").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("settings-autolock-5").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings-owner-biometric-toggle").performScrollTo().assertIsEnabled()

        isOwner = false
        composeRule.onNodeWithTag("settings-owner-biometric-toggle").assertDoesNotExist()
    }

    @Test
    fun hiddenAndRemovedDeviceOptionsAreNotShown() {
        show("Printer & pemindai") { Device(isOwner = true, colors = LightDagaraColors) }

        listOf("Toleransi selisih kas", "Spooler OS", "Kunci otomatis", "HP ini").forEach { composeRule.onNodeWithText(it).assertDoesNotExist() }
        composeRule.onNodeWithTag("settings-printer-${PrinterConnectionType.SYSTEM.name}").assertIsDisplayed()
    }

    @Test
    fun autoPrintIsOffUntilChosenAndUnavailableForTheAndroidPrinter() {
        deviceState = DeviceSettingsUiState(isLoaded = true)
        show("Printer & pemindai") { Device(isOwner = false, colors = LightDagaraColors) }
        val toggle = composeRule.onNodeWithTag("settings-auto-print")
        toggle.performScrollTo().assertIsOff().performClick()
        toggle.assertIsOn()

        deviceState = deviceState.copy(form = deviceState.form.copy(connectionType = PrinterConnectionType.SYSTEM))
        composeRule.waitForIdle()
        toggle.performScrollTo().assertIsOff().assertIsNotEnabled()
        composeRule.onNodeWithText("Tidak tersedia untuk printer bawaan Android", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun leavingWithUnsavedChangesAsksFirst() {
        var backCount = 0
        show("Identitas toko", hasUnsavedChanges = true, onBack = { backCount++ }) {}

        composeRule.onNodeWithTag("settings-back").performClick()
        assertEquals(0, backCount)
        composeRule.onNodeWithTag("settings-discard-confirm").performClick()
        assertEquals(1, backCount)
    }

    @Test
    fun leavingWithoutChangesGoesStraightBack() {
        var backCount = 0
        show("Identitas toko", onBack = { backCount++ }) {}

        composeRule.onNodeWithTag("settings-back").performClick()
        assertEquals(1, backCount)
    }

    @Test
    fun receiptPageOnlySwitchesTheLogoAndLinksToStoreIdentity() {
        var identity by mutableStateOf(ReceiptIdentityUi())
        var opened = 0
        val shown = mutableListOf<Boolean>()
        show("Tampilan struk") {
            CompositionLocalProvider(
                LocalReceiptIdentity provides identity,
                LocalStoreIdentity provides CachedStoreConfig(storeName = "TB Nama Baru"),
            ) {
                ReceiptTextContent(storeState, ReceiptMediaUiState(isLoaded = true), { shown += it }, { opened++ }, LightDagaraColors, { _, _ -> }, {})
            }
        }

        listOf("Unggah logo", "Ganti logo", "Hapus").forEach { composeRule.onNodeWithText(it).assertDoesNotExist() }
        composeRule.onNodeWithText("Belum ada logo.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("receipt-show-logo-switch").assertIsNotEnabled()
        composeRule.onNodeWithTag("receipt-edit-logo").performScrollTo().performClick()
        assertEquals(1, opened)

        identity = ReceiptIdentityUi(receiptLogoUrl = "/api/v1/outlets/o/receipt-logo")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("receipt-show-logo-switch").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf(true), shown)
        // Contoh struk memakai identitas terbaru, bukan isian yang dimuat sebelum nama toko diubah.
        composeRule.onNodeWithText("0812-3456-7890").assertDoesNotExist()
    }

    // ─── Gambar ───────────────────────────────────────────────────────────────

    private fun captureDevice(name: String, colors: DagaraColorTokens, withSidebar: Boolean = false) {
        show("Printer & pemindai", colors, withSidebar) { Device(isOwner = true, colors = colors) }
        capture(name)
    }

    private fun captureLock(name: String, colors: DagaraColorTokens, withSidebar: Boolean = false) {
        show("Kunci aplikasi", colors, withSidebar) { Lock(isOwner = true, isTablet = it, colors = colors) }
        capture(name)
    }

    private fun captureHelp(name: String, colors: DagaraColorTokens, withSidebar: Boolean = false) {
        show("Bantuan & info", colors, withSidebar) {
            HelpContent("1.0.0", previewSupportInfo, true, "6281234567890", null, colors, isOwner = true, onSetupGuideClick = {}, onWhatsAppClick = {})
        }
        capture(name)
    }

    private fun captureTax(name: String, colors: DagaraColorTokens) {
        show("Pajak", colors) { TaxSettingsContent(storeState, colors, { _, _ -> }, {}) }
        capture(name)
    }

    private fun captureDiscount(name: String, colors: DagaraColorTokens, withSidebar: Boolean = false) {
        show("Diskon kasir", colors, withSidebar) { CashierDiscountContent(storeState, colors, { _, _ -> }, {}) }
        capture(name)
    }

    private fun captureRounding(name: String, colors: DagaraColorTokens, withSidebar: Boolean = false) {
        show("Pembulatan tunai", colors, withSidebar) { CashRoundingContent(storeState, colors, { _, _ -> }, {}) }
        capture(name)
    }

    private fun captureReceipt(name: String, colors: DagaraColorTokens) {
        show("Tampilan struk", colors) {
            ReceiptTextContent(storeState, ReceiptMediaUiState(isLoaded = true), {}, {}, colors, { _, _ -> }, {})
        }
        capture(name)
    }

    private fun capturePayment(name: String, colors: DagaraColorTokens, withSidebar: Boolean = false) {
        val accounts = listOf(
            BankAccount("b1", bankName = "BCA", accountNumber = "1234567890", accountHolder = "Hendra Wijaya"),
            BankAccount("b2", bankName = "Mandiri", accountNumber = "9876543210", accountHolder = "Hendra Wijaya", showOnReceipt = false),
        )
        show("Cara bayar", colors, withSidebar) {
            QrisContent(ReceiptMediaUiState(isLoaded = true), ImageActions({}, {}), {}, colors)
            BankAccountsContent(
                BankAccountsUiState(isLoading = false, accounts = accounts),
                BankAccountActions({}, {}, { _, _ -> }, {}, { _, _ -> }, { _, _ -> }), it, colors,
            )
        }
        capture(name)
    }

    private fun captureCashierDevices(name: String, colors: DagaraColorTokens, withSidebar: Boolean = false) {
        show("HP kasir", colors, withSidebar) { CashierDevicesContent(devices, terminalActions, it, "Asia/Jakarta", colors) }
        capture(name)
    }

    @Test fun pajakHpTerang() = captureTax("pajak_hp_terang", LightDagaraColors)
    @Test fun pajakHpGelap() = captureTax("pajak_hp_gelap", DarkDagaraColors)
    @Test fun diskonHpTerang() = captureDiscount("diskon_hp_terang", LightDagaraColors)
    @Test fun diskonHpGelap() = captureDiscount("diskon_hp_gelap", DarkDagaraColors)
    @Test fun pembulatanHpTerang() = captureRounding("pembulatan_hp_terang", LightDagaraColors)
    @Test fun pembulatanHpGelap() = captureRounding("pembulatan_hp_gelap", DarkDagaraColors)
    @Test fun strukHpTerang() = captureReceipt("struk_hp_terang", LightDagaraColors)
    @Test fun strukHpGelap() = captureReceipt("struk_hp_gelap", DarkDagaraColors)
    @Test fun pembayaranHpTerang() = capturePayment("pembayaran_hp_terang", LightDagaraColors)
    @Test fun pembayaranHpGelap() = capturePayment("pembayaran_hp_gelap", DarkDagaraColors)
    @Test fun perangkatKasirHpTerang() = captureCashierDevices("perangkat_kasir_hp_terang", LightDagaraColors)
    @Test fun perangkatKasirHpGelap() = captureCashierDevices("perangkat_kasir_hp_gelap", DarkDagaraColors)
    @Test fun printerHpTerang() = captureDevice("printer_hp_terang", LightDagaraColors)
    @Test fun printerHpGelap() = captureDevice("printer_hp_gelap", DarkDagaraColors)
    @Test fun kunciHpTerang() = captureLock("kunci_hp_terang", LightDagaraColors)
    @Test fun kunciHpGelap() = captureLock("kunci_hp_gelap", DarkDagaraColors)
    @Test fun bantuanHpTerang() = captureHelp("bantuan_hp_terang", LightDagaraColors)
    @Test fun bantuanHpGelap() = captureHelp("bantuan_hp_gelap", DarkDagaraColors)

    @Test @Config(qualifiers = TABLET) fun printerTablet() = captureDevice("printer_tablet_gelap", DarkDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun diskonTabletTerang() = captureDiscount("diskon_tablet_terang", LightDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun diskonTabletGelap() = captureDiscount("diskon_tablet_gelap", DarkDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun pembulatanTabletTerang() = captureRounding("pembulatan_tablet_terang", LightDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun pembulatanTabletGelap() = captureRounding("pembulatan_tablet_gelap", DarkDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun perangkatKasirTabletTerang() = captureCashierDevices("perangkat_kasir_tablet_terang", LightDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun perangkatKasirTabletGelap() = captureCashierDevices("perangkat_kasir_tablet_gelap", DarkDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun pembayaranTabletTerang() = capturePayment("pembayaran_tablet_terang", LightDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun pembayaranTabletGelap() = capturePayment("pembayaran_tablet_gelap", DarkDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun bantuanTablet() = captureHelp("bantuan_tablet_terang", LightDagaraColors, withSidebar = true)
}
