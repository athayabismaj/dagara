package id.dagara.app.ui.syncreviews

import android.app.Application
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.data.repository.v1.SyncReviewRecordedTime
import id.dagara.app.ui.syncreviews.components.SyncReviewSheetActions
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DarkDagaraColors
import id.dagara.app.ui.theme.LightDagaraColors
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w390dp-h844dp-mdpi"
private const val PHONE_NIGHT = "w390dp-h844dp-night-mdpi"
private const val TABLET = "w1180dp-h820dp-mdpi"
private const val TABLET_NIGHT = "w1180dp-h820dp-night-mdpi"

/** Screenshot Roborazzi "Perlu ditinjau": `app/build/roborazzi/perlu_ditinjau_*.png`. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerSyncReviewScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun capture(name: String, colors: DagaraColorTokens, detail: SyncReviewDetailState? = null) {
        composeRule.setContent {
            OwnerSyncReviewScreen(
                sampleSyncReviewList().copy(detail = detail),
                SyncReviewListActions(),
                SyncReviewSheetActions(),
                today = LocalDate.of(2026, 12, 24),
                colors = colors,
            )
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(isRoot()).onLast().captureRoboImage(
            file = File("build/roborazzi/perlu_ditinjau_$name.png").apply { parentFile?.mkdirs() },
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private val counted = SyncReviewStockCheck.Done(
        "o-1",
        listOf(CountedAfterSale("p-1", "Semen Tiga Roda 50 kg", LocalDate.of(2026, 12, 24), BigDecimal("4"), "sak", BigDecimal("12"), false)),
    )
    private val detail = SyncReviewDetailState(sampleSyncReview(), isLoading = false, stockCheck = SyncReviewStockCheck.Done("o-1"))
    private val accept = detail.copy(
        review = sampleSyncReview(
            reason = "OFFLINE_TIME_IN_FUTURE",
            recordedTime = SyncReviewRecordedTime(LocalDate.of(2026, 12, 24), "x", "1 Feb 2027, 10.00", isServerReceiveTime = true),
        ),
        step = SyncReviewStep.ACCEPT,
        note = "Sudah dicek ke kasir",
        stockCheck = counted,
    )

    @Test @Config(qualifiers = PHONE) fun listPhone() = capture("daftar_hp_terang", LightDagaraColors)

    @Test @Config(qualifiers = PHONE_NIGHT) fun listPhoneDark() = capture("daftar_hp_gelap", DarkDagaraColors)

    @Test @Config(qualifiers = TABLET) fun listTablet() = capture("daftar_tablet_terang", LightDagaraColors)

    @Test @Config(qualifiers = TABLET_NIGHT) fun listTabletDark() = capture("daftar_tablet_gelap", DarkDagaraColors)

    @Test @Config(qualifiers = PHONE) fun detailPhone() = capture("detail_hp_terang", LightDagaraColors, detail)

    @Test @Config(qualifiers = PHONE_NIGHT) fun detailPhoneDark() = capture("detail_hp_gelap", DarkDagaraColors, detail)

    @Test @Config(qualifiers = TABLET) fun detailTablet() = capture("detail_tablet_terang", LightDagaraColors, detail)

    @Test @Config(qualifiers = PHONE) fun acceptPhone() = capture("terima_hp_terang", LightDagaraColors, accept)

    @Test @Config(qualifiers = PHONE_NIGHT) fun acceptPhoneDark() = capture("terima_hp_gelap", DarkDagaraColors, accept)

    @Test @Config(qualifiers = TABLET_NIGHT) fun acceptTabletDark() = capture("terima_tablet_gelap", DarkDagaraColors, accept)

    @Test
    @Config(qualifiers = PHONE)
    fun uncertainPhone() = capture("belum_pasti_hp_terang", LightDagaraColors, accept.copy(issue = uncertainIssue, stockCheck = SyncReviewStockCheck.Done("o-1")))

    @Test
    @Config(qualifiers = PHONE)
    fun notAcceptablePhone() = capture(
        "tidak_bisa_hp_terang",
        LightDagaraColors,
        detail.copy(
            review = sampleSyncReview(reason = "OFFLINE_CONTENT_REJECTED", problems = listOf("Jumlah barang ke-2 tidak terbaca (tertulis \"dua\")")),
            canAccept = false,
            issue = SyncReviewIssue(
                SyncReviewIssueKind.NOT_ACCEPTABLE,
                "Data ini tidak bisa diterima. Salin isinya di bawah bila perlu dicatat manual, lalu pilih Jangan catat.",
                listOf("Total nota tidak sama dengan jumlah barangnya"),
            ),
        ),
    )
}
