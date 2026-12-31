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
import java.io.File
import org.junit.Assert.assertEquals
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
    }

    @Test
    fun `nama panjang dan huruf besar tetap terbaca`() {
        val sample = sampleOwnerSettingsUiState()
        val store = sample.values.store?.copy(name = "Toko Bangunan Sumber Rejeki Makmur Abadi Jaya Sentosa")
        show("menu_huruf_besar", sample.copy(values = sample.values.copy(store = store)), fontScale = 1.5f)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} gelap={2}")
        fun ukuran(): List<Array<Any>> = listOf(false, true).flatMap { isDark ->
            listOf(
                arrayOf<Any>("hp", "w390dp-h1800dp-port-mdpi", isDark),
                arrayOf<Any>("tablet_tegak", "w820dp-h1800dp-port-mdpi", isDark),
                arrayOf<Any>("tablet_datar", "w1180dp-h820dp-land-mdpi", isDark),
            )
        }
    }
}
