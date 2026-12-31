package id.dagara.app.ui.settings.pages

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.hours.BusinessDay
import id.dagara.app.data.hours.ShiftPermit
import id.dagara.app.data.hours.ShiftPermitDuration
import id.dagara.app.data.hours.jakarta
import id.dagara.app.data.hours.weekHours
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.settings.BusinessHoursUiState
import id.dagara.app.ui.settings.ShiftPermitUiState
import id.dagara.app.ui.settings.hoursLabel
import id.dagara.app.ui.settings.toForm
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.io.File
import java.time.DayOfWeek
import java.time.LocalTime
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
class BusinessHoursPageTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val hours = weekHours("08:00", "21:00", DayOfWeek.SUNDAY).toForm()
        .withDay(BusinessDay(DayOfWeek.SATURDAY, isClosed = false, LocalTime.of(18, 0), LocalTime.of(2, 0)))
    private var state by mutableStateOf(BusinessHoursUiState(isLoading = false, isLoaded = true, form = hours, saved = hours))

    private var granted = 0
    private var revoked = 0
    private val permit = ShiftPermitUiState(
        isAvailable = true,
        now = jakarta("2027-01-01 22:30:00"),
        granted = ShiftPermit("p1", ShiftPermitDuration.TWO_HOURS, jakarta("2027-01-01 23:15:00"), "Budi"),
    )

    private val sidebar = ProdukSidebarModel("Hendra Wijaya", "OWNER", "TB Maju Jaya", isPrinterConfigured = true, onOpenDestination = {})

    private fun show(colors: DagaraColorTokens = LightDagaraColors, withSidebar: Boolean = false) {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDagaraColors provides colors,
                LocalAdminDestinationNavigator provides { _: AdminDestination -> },
            ) {
                SettingsPageFrame("Jam buka toko", sidebar.takeIf { withSidebar }, colors, onBack = {}) { isTablet ->
                    BusinessHoursContent(state, isTablet, colors, { change -> state = state.copy(form = state.form.change()) }, {})
                    if (state.permit.isAvailable) ShiftPermitCard(state.permit, colors, {}, { granted++ }, { revoked++ })
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun capture(name: String) = composeRule.onAllNodes(isRoot()).onLast().captureRoboImage(
        file = File("build/roborazzi/jam_buka_$name.png").apply { parentFile?.mkdirs() },
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    private fun openDay(day: DayOfWeek) {
        composeRule.onNodeWithTag("settings-business-day-${day.name}").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `mati menyembunyikan daftar hari`() {
        state = state.copy(form = hours.copy(isEnabled = false))
        show()

        composeRule.onAllNodesWithText("Senin").assertCountEquals(0)
        composeRule.onNodeWithTag("settings-business-hours-enabled").performClick()
        composeRule.onNodeWithText("Senin").assertIsDisplayed()
        composeRule.onNodeWithText("18.00–02.00 sampai besok").assertIsDisplayed()
    }

    @Test
    fun `samakan dari lembar hari melewati hari libur`() {
        show()
        openDay(DayOfWeek.MONDAY)
        composeRule.onNodeWithTag("settings-business-day-open").performTextReplacement("07.30")
        composeRule.onNodeWithTag("settings-business-day-close").performTextReplacement("0730")
        composeRule.onNodeWithTag("settings-business-day-copy").performClick()
        composeRule.onNodeWithText("Jam tutup tidak boleh sama dengan jam buka.").assertIsDisplayed()

        composeRule.onNodeWithTag("settings-business-day-close").performTextReplacement("1700")
        composeRule.onNodeWithTag("settings-business-day-copy").performClick()
        composeRule.waitForIdle()

        assertEquals(List(6) { "07.30–17.00" } + "Libur", state.form.days.map { it.hoursLabel() })
    }

    @Test
    fun `semua hari libur diberi peringatan`() {
        state = state.copy(form = hours.copy(days = DayOfWeek.entries.map { BusinessDay(it, isClosed = true) }))
        show()

        composeRule.onNodeWithText("Semua hari libur, jadi kasir tidak bisa buka shift tanpa izin kamu.").assertIsDisplayed()
    }

    @Test
    fun `kartu izin berganti antara pilihan dan sisa waktu`() {
        state = state.copy(permit = permit.copy(granted = null))
        show()
        composeRule.onNodeWithTag("settings-shift-permit-grant").performScrollTo().performClick()

        state = state.copy(permit = permit)
        composeRule.onNodeWithText("Sisa 45 menit, sampai 23.15").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings-shift-permit-revoke").performScrollTo().performClick()
        assertEquals(1 to 1, granted to revoked)
    }

    private fun capturePage(name: String, colors: DagaraColorTokens, withSidebar: Boolean = false) {
        state = state.copy(permit = permit.copy(granted = null))
        show(colors, withSidebar)
        capture(name)
        state = state.copy(permit = permit)
        composeRule.waitForIdle()
        capture("${name}_izin")
        openDay(DayOfWeek.SATURDAY)
        capture("${name}_hari")
    }

    @Test fun hpTerang() = capturePage("hp_terang", LightDagaraColors)
    @Test fun hpGelap() = capturePage("hp_gelap", DarkDagaraColors)
    @Test @Config(qualifiers = TABLET) fun tabletTerang() = capturePage("tablet_terang", LightDagaraColors, withSidebar = true)
    @Test @Config(qualifiers = TABLET) fun tabletGelap() = capturePage("tablet_gelap", DarkDagaraColors, withSidebar = true)
}
