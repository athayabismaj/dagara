package id.dagara.app.ui.settings.pages

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.settings.IdentityField
import id.dagara.app.ui.settings.StoreIdentityUiState
import id.dagara.app.ui.settings.assertNotCut
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
internal class StoreIdentityScreenTest(private val size: String, private val qualifiers: String, private val isDark: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val filled = StoreIdentityUiState(
        isLoading = false, isLoaded = true,
        businessName = "Maju Jaya", storeName = "TB Maju Jaya", branchLabel = "Cabang Barat", phone = "0812-3456-7890",
        address = "Jl. Raya Bekasi Timur No. 128, RT 004/RW 009, Rawamangun, Jakarta Timur",
        businessCode = "MAJU", timezone = "Asia/Jakarta",
    )
    private val empty = filled.copy(branchLabel = "", phone = "", address = "")

    private var state by mutableStateOf(filled)

    private fun show(initial: StoreIdentityUiState, actions: StoreIdentityActions = StoreIdentityActions(), fontScale: Float = 1f) {
        state = initial
        RuntimeEnvironment.setQualifiers(if (isDark) qualifiers.replace("-mdpi", "-night-mdpi") else qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        val colors = if (isDark) DarkDagaraColors else LightDagaraColors
        val sidebar = ProdukSidebarModel("Hendra Wijaya", "OWNER", "TB Maju Jaya", isPrinterConfigured = true, onOpenDestination = {})
        rule.setContent {
            DagaraTheme(darkTheme = isDark) {
                CompositionLocalProvider(LocalDagaraColors provides colors) {
                    SettingsPageFrame("Identitas toko", sidebar.takeIf { size != "hp" }, colors, onBack = {}) { isTablet ->
                        StoreIdentityContent(state, isTablet, colors, actions)
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun capture(name: String) = rule.onAllNodes(isRoot()).onLast().captureRoboImage(
        file = File("build/roborazzi/identitas_${name}_${size}_${if (isDark) "gelap" else "terang"}.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    private fun logoFile(): String {
        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply { color = Color.rgb(20, 60, 50) }
        canvas.drawRect(30f, 90f, 210f, 210f, paint)
        canvas.drawRect(70f, 30f, 170f, 90f, paint)
        val file = folder.newFile("logo.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.absolutePath
    }

    @Test
    fun `tiap baris menampilkan nilainya dan membuka lembar data itu saja`() {
        val opened = mutableListOf<IdentityField>()
        show(filled, StoreIdentityActions(onOpen = { opened += it }))

        IdentityField.entries.forEach { field ->
            rule.onNodeWithTag("identity-row-${field.name}-value", useUnmergedTree = true).performScrollTo().assertTextEquals(filled.value(field))
            rule.onNodeWithTag("identity-row-${field.name}").performClick()
        }
        assertEquals(IdentityField.entries.toList(), opened)
        rule.onNodeWithText("PNG atau JPEG, maksimal 512 KB.").performScrollTo().assertIsDisplayed()
        capture("terisi")
    }

    @Test
    fun `lembar hanya berisi satu kolom dengan pesan salah di bawahnya`() {
        var saves = 0
        var typed = ""
        show(filled, StoreIdentityActions(onSave = { saves++ }, onType = { typed = it }))

        IdentityField.entries.forEach { field ->
            state = filled.copy(editing = field, draft = filled.value(field), fieldError = "Pesan ${field.name}")
            rule.waitForIdle()
            rule.onAllNodesWithTag("identity-input").assertCountEquals(1)
            rule.onNodeWithText("Pesan ${field.name}").assertIsDisplayed()
        }
        rule.onNodeWithTag("identity-sheet-submit").performScrollTo().performClick()
        assertEquals(1, saves)
        assertEquals("", typed)

        state = filled.copy(editing = IdentityField.PHONE, draft = "0899", fieldError = id.dagara.app.ui.settings.IDENTITY_NEEDS_INTERNET)
        rule.waitForIdle()
        capture("lembar_offline")
    }

    @Test
    fun `yang kosong tertulis belum diisi`() {
        show(empty)

        listOf(IdentityField.BRANCH, IdentityField.PHONE, IdentityField.ADDRESS).forEach {
            rule.onNodeWithTag("identity-row-${it.name}-value", useUnmergedTree = true).performScrollTo().assertTextEquals("Belum diisi")
        }
        rule.onNodeWithText("Unggah logo").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithTag("identity-delete-logo").assertCountEquals(0)
        capture("kosong")
    }

    @Test
    fun `logo yang ada bisa diganti atau dihapus setelah ditanya`() {
        var deletes = 0
        show(filled.copy(logoFilePath = logoFile()), StoreIdentityActions(onDeleteLogo = { deletes++ }))
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Logo toko").fetchSemanticsNodes().isNotEmpty() }

        rule.onNodeWithText("Ganti").performScrollTo().assertIsDisplayed()
        capture("logo")
        rule.onNodeWithTag("identity-delete-logo").performClick()
        assertEquals(0, deletes)
        rule.onNodeWithTag("identity-delete-logo-confirm").performClick()
        assertEquals(1, deletes)
    }

    @Test
    fun `kode usaha bisa disalin, zona waktu hanya dibaca`() {
        show(filled)

        rule.onNodeWithText("Dipakai kasir untuk masuk").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("identity-copy-code").performScrollTo().performClick()
        rule.onNodeWithText("Tersalin").assertIsDisplayed()
        rule.onNodeWithTag("identity-timezone-value", useUnmergedTree = true).assertTextEquals("Asia/Jakarta")
    }

    @Test
    fun `tanpa internet data terakhir tetap tampil dengan keterangan`() {
        show(filled.copy(isStale = true))

        rule.onNodeWithTag("identity-stale").assertIsDisplayed()
        capture("offline")
    }

    @Test
    fun `huruf besar tidak memotong nama baris`() {
        show(filled, fontScale = 1.5f)

        (IdentityField.entries.map { it.label } + listOf("Kode usaha", "Zona waktu", "Dipakai kasir untuk masuk")).forEach { rule.assertNotCut(it) }
        capture("huruf_besar")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran(): List<Array<Any>> = listOf(false, true).flatMap { isDark ->
            listOf(
                arrayOf<Any>("hp", "w390dp-h1100dp-port-mdpi", isDark),
                arrayOf<Any>("tablet_tegak", "w820dp-h1180dp-port-mdpi", isDark),
                arrayOf<Any>("tablet_datar", "w1180dp-h820dp-land-mdpi", isDark),
            )
        }
    }
}
