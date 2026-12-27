package id.dagara.app.ui.datastop

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.local.database.DatabaseFiles
import id.dagara.app.data.local.database.DatabaseGate
import id.dagara.app.data.local.database.DatabaseRescueCopy
import id.dagara.app.data.local.database.DatabaseStopReason
import id.dagara.app.data.local.database.RescueSummary
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.database.testContext
import id.dagara.app.data.local.isolation.TenantRecoveryPinVerifier
import id.dagara.app.data.local.isolation.TenantRecoveryVerifierMode
import id.dagara.app.ui.theme.DagaraTheme
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w360dp-h720dp-xhdpi")
class DataStopTest {
    @get:Rule val folder = TemporaryFolder()

    @get:Rule val composeRule = createComposeRule()
    private val dispatcher = UnconfinedTestDispatcher()
    private val pins = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)

    /** Berkas rusak sungguhan di pintu database yang sungguhan. */
    private val files by lazy {
        DatabaseFiles(testContext.getDatabasePath("rusak.db").also { it.parentFile!!.mkdirs(); it.writeBytes(ByteArray(9_000) { 9 }) }, folder.root)
    }
    private var good = false
    private val gate by lazy {
        DatabaseGate(files, dispatcher) {
            TbTerminalDatabase.open(testContext, name = if (good) "baik.db" else "rusak.db")
        }
    }
    private val saved = ByteArrayOutputStream()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun rememberPin(role: String, pin: String = "246810") = pins.saveTenantRecoveryVerifier(
        pins.deriveVerifierRecord(
            userId = "$role-1", pin = pin, verifiedAtMillis = 1L, verifiedAtElapsedMillis = 1L, verifiedAtBootCount = 1L,
        )!!.copy(tenantId = "usaha", role = role),
    )

    private fun open(tenantId: String? = "usaha"): DataStopViewModel {
        runBlocking { assertFalse(gate.open()) }
        return DataStopViewModel(
            reason = DatabaseStopReason.DAMAGED,
            gate = gate,
            copy = DatabaseRescueCopy(files, folder.root.resolve("kerja")),
            pinVerifier = TenantRecoveryPinVerifier(pins, dispatcher, dispatcher, { 5L }, { 5L }, revokesAtMaxAttempts = false),
            tenantId = tenantId,
            appVersion = "1.0.0 (1)",
            deviceId = { "device-test" },
            ioDispatcher = dispatcher,
        )
    }

    private fun DataStopViewModel.save() = save("salinan.zip", { saved }, { ByteArrayInputStream(saved.toByteArray()) })

    @Test
    fun copyNeedsTheOwnersPinWhenThePhoneKnowsIt() {
        rememberPin("OWNER")
        rememberPin("KASIR", pin = "1111")
        val stop = open()
        assertEquals(TenantRecoveryVerifierMode.OWNER_REQUIRED, stop.uiState.value.pinOwner)

        stop.save()
        assertEquals("tanpa PIN tidak ada yang ditulis", 0, saved.size())
        stop.submitPin("1111")
        stop.save()
        assertEquals(0, saved.size())

        stop.submitPin("246810")
        stop.save()
        assertEquals("salinan.zip", stop.uiState.value.savedFileName)
        assertTrue(saved.size() > 0)
    }

    /** Mencoba PIN sampai habis tidak boleh membuka jalan "tidak ada PIN". */
    @Test
    fun guessingThePinNeverUnlocksTheCopy() {
        rememberPin("KASIR")
        repeat(30) { open().submitPin("0000") }

        val stop = open()
        stop.save()

        assertTrue(stop.uiState.value.needsPin)
        assertEquals(0, saved.size())
    }

    @Test
    fun phoneWithoutAKnownPinIsNotADeadEnd() {
        val stop = open(tenantId = null)

        stop.save()

        assertEquals("salinan.zip", stop.uiState.value.savedFileName)
    }

    @Test
    fun failedSaveSaysSoAndRetryOpensTheApp() {
        val stop = open(tenantId = null)
        stop.save("salinan.zip", { null }, { null })
        assertNull(stop.uiState.value.savedFileName)
        assertTrue(stop.uiState.value.error!!.startsWith("Salinan gagal disimpan"))

        stop.retry()
        assertTrue(stop.uiState.value.error!!.startsWith("Data masih belum bisa dibuka"))

        good = true
        stop.retry()
        assertNull(stop.uiState.value.error)
        assertTrue(runBlocking { gate.open() })
    }

    private fun show(state: DataStopUiState, dark: Boolean = false, onSubmitPin: (String) -> Unit = {}) = composeRule.setContent {
        DagaraTheme(darkTheme = dark) { DataStopScreen(state, onSubmitPin = onSubmitPin, onSave = {}, onRetry = {}) }
    }

    private val sample = DataStopUiState(
        DatabaseStopReason.UPDATE_FAILED, RescueSummary(unsent = 3, parked = 2, uncertain = 1, openShifts = 1), isCounting = false,
        pinOwner = TenantRecoveryVerifierMode.OWNER_REQUIRED,
    )

    @Test
    fun screenAsksForThePinAndForgetsIt() {
        var sent: String? = null
        show(sample) { sent = it }
        composeRule.onNodeWithText("Masih ada di HP ini: 3 belum terkirim, 2 transaksi diparkir, 1 belum pasti, 1 shift masih buka.").assertIsDisplayed()
        composeRule.onNodeWithTag("data-stop-save").assertIsNotEnabled()

        composeRule.onNodeWithTag("data-stop-pin").performTextInput("246810")
        composeRule.onNodeWithTag("data-stop-save").performClick()

        assertEquals("246810", sent)
        composeRule.onNodeWithTag("data-stop-save").assertIsNotEnabled()
        capture("data_stop_pin")
    }

    @Test
    fun missingFileOffersNoCopy() {
        show(DataStopUiState(DatabaseStopReason.MISSING, isCounting = false), dark = true)

        composeRule.onAllNodesWithText("Simpan salinan").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        composeRule.onNodeWithTag("data-stop-retry").assertIsDisplayed()
        capture("data_stop_hilang_gelap")
    }

    @Test
    fun savedCopyIsNamedOnTheScreen() {
        show(sample.copy(isPinVerified = true, savedFileName = "dagara-penyelamatan-20261227-2100.zip"), dark = true)

        composeRule.onNodeWithTag("data-stop-saved").assertExists()
        capture("data_stop_tersimpan_gelap")
    }

    private fun capture(name: String) = composeRule.onRoot().captureRoboImage(
        file = File("build/roborazzi/$name.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )
}
