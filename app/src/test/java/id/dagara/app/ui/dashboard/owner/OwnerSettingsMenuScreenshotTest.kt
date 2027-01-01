package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import id.dagara.app.ui.settings.assertCompactRows
import id.dagara.app.ui.settings.assertGroupTitlesAreHeadings
import id.dagara.app.ui.settings.assertNotCut
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Menu Pengaturan pemilik setinggi isinya, supaya semua baris terlihat dalam satu gambar. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
internal class OwnerSettingsMenuScreenshotTest(private val size: String, private val qualifiers: String, private val isDark: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private fun show(name: String, state: OwnerSettingsUiState, fontScale: Float = 1f, onItemClick: (OwnerSettingsItemId) -> Unit = {}) {
        RuntimeEnvironment.setQualifiers(if (isDark) qualifiers.replace("-mdpi", "-night-mdpi") else qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        val colors = if (isDark) DarkDagaraColors else LightDagaraColors
        rule.setContent {
            DagaraTheme(darkTheme = isDark) {
                CompositionLocalProvider(LocalDagaraColors provides colors) {
                    OwnerSettingsScreen(state = state, onItemClick = onItemClick, colors = colors)
                }
            }
        }
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(
            file = File("build/roborazzi/pengaturan_${name}_${size}_${if (isDark) "gelap" else "terang"}.png").apply { parentFile?.mkdirs() },
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test
    fun `semua baris terlihat dan membuka halamannya`() {
        val opened = mutableListOf<OwnerSettingsItemId>()
        val sample = sampleOwnerSettingsUiState()
        show("menu", sample.copy(unsentCount = 3, values = sample.values.copy(reviewCount = 2))) { opened += it }

        val rows = buildOwnerSettingsSections(sample).flatMap { it.items }.map { it.id }
        (rows - OwnerSettingsItemId.LOGOUT).forEach { rule.onNodeWithTag("owner-settings-item-${it.name}").performScrollTo().assertIsDisplayed().performClick() }
        assertEquals(rows - OwnerSettingsItemId.LOGOUT, opened)
        rule.onNodeWithTag("owner-settings-item-LOGOUT").performScrollTo().assertIsDisplayed()
        assertEquals(OwnerSettingsItemId.entries.toSet(), rows.toSet())
        rule.assertGroupTitlesAreHeadings("Toko", "Pembayaran", "Struk & printer", "Karyawan", "Akun", "Aplikasi")
    }

    @Test
    fun `baris ringkas, penjelasan satu baris, dan dua kolom hanya bila cukup lebar`() {
        val sample = sampleOwnerSettingsUiState()
        val state = sample.copy(unsentCount = 3, values = sample.values.copy(reviewCount = 2))
        show("menu_ringkas", state)

        val rows = buildOwnerSettingsSections(state).flatMap { it.items }
        rule.assertCompactRows(*rows.map { "owner-settings-item-${it.id.name}" }.toTypedArray())
        rows.forEach { row -> row.subtitle?.let { rule.assertNotCut(it, maxLines = 1) } }

        fun titleBounds(title: String) = rule.onNodeWithTag("settings-group-title-$title").fetchSemanticsNode().boundsInRoot
        val toko = titleBounds("Toko")
        val karyawan = titleBounds("Karyawan")
        if (size == "tablet_datar") {
            assertEquals(toko.top, karyawan.top)
            assertTrue(karyawan.left > toko.right)
        } else {
            assertEquals(toko.left, karyawan.left)
            assertTrue(karyawan.top > titleBounds("Struk & printer").bottom)
        }
    }

    @Test
    fun `nama panjang dan huruf besar tetap terbaca`() {
        val sample = sampleOwnerSettingsUiState()
        val store = sample.values.store?.copy(name = "Toko Bangunan Sumber Rejeki Makmur Abadi Jaya Sentosa")
        val state = sample.copy(unsentCount = 3, values = sample.values.copy(store = store, reviewCount = 2))
        show("menu_huruf_besar", state, fontScale = 1.5f)

        buildOwnerSettingsSections(state).flatMap { it.items }.forEach { row ->
            // "Keluar" juga tertulis di sidebar tablet.
            if (row.id != OwnerSettingsItemId.LOGOUT) rule.assertNotCut(row.title)
            row.subtitle?.let { rule.assertNotCut(it) }
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran(): List<Array<Any>> = listOf(false, true).flatMap { isDark ->
            listOf(
                arrayOf<Any>("hp", "w390dp-h1800dp-port-mdpi", isDark),
                arrayOf<Any>("hp_sempit", "w360dp-h1800dp-port-mdpi", isDark),
                arrayOf<Any>("tablet_tegak", "w820dp-h1800dp-port-mdpi", isDark),
                arrayOf<Any>("tablet_datar", "w1180dp-h820dp-land-mdpi", isDark),
            )
        }
    }
}
