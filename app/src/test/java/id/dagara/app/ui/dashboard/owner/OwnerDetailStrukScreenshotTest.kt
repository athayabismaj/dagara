package id.dagara.app.ui.dashboard.owner

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import id.dagara.app.ui.salestransactions.CetakStrukPreviewDialog
import id.dagara.app.ui.salestransactions.DeliveryOrderPhonePratinjauPreview
import id.dagara.app.ui.salestransactions.DeliveryOrderPhonePreview
import id.dagara.app.ui.salestransactions.DeliveryOrderScreen
import id.dagara.app.ui.salestransactions.DeliveryOrderTabletPreview
import id.dagara.app.ui.salestransactions.WhatsAppReceiptDialog
import id.dagara.app.ui.salestransactions.sampleDeliveryOrderPreviewTransaction
import id.dagara.app.ui.theme.TbterminalappTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OwnerDetailStrukScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureDetailStrukPhone() {
        composeRule.setContent {
            OwnerDetailStrukPhonePreview()
        }
        val output = File("build/roborazzi/detail_struk_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureDetailStrukHutangPhone() {
        composeRule.setContent {
            OwnerDetailStrukHutangPhonePreview()
        }
        val output = File("build/roborazzi/detail_struk_hutang_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureDetailStrukTablet() {
        composeRule.setContent {
            OwnerDetailStrukTabletPreview()
        }
        val output = File("build/roborazzi/detail_struk_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureWhatsAppBottomSheetPhone() {
        composeRule.setContent {
            TbterminalappTheme {
                WhatsAppReceiptDialog(
                    transaction = sampleReferenceReceiptLunas(),
                    onDismissRequest = {},
                    onSend = {}
                )
            }
        }
        val output = File("build/roborazzi/modal_whatsapp_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureCetakStrukBottomSheetPhone() {
        composeRule.setContent {
            TbterminalappTheme {
                CetakStrukPreviewDialog(
                    transaction = sampleReferenceReceiptLunas(),
                    onDismiss = {}
                )
            }
        }
        val output = File("build/roborazzi/modal_cetak_struk_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureDeliveryOrderPhone() {
        composeRule.setContent {
            DeliveryOrderPhonePreview()
        }
        val output = File("build/roborazzi/surat_jalan_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun captureDeliveryOrderPhonePratinjau() {
        composeRule.setContent {
            DeliveryOrderPhonePratinjauPreview()
        }
        val output = File("build/roborazzi/surat_jalan_pratinjau_ponsel.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureDeliveryOrderTablet() {
        composeRule.setContent {
            DeliveryOrderTabletPreview()
        }
        val output = File("build/roborazzi/surat_jalan_tablet.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }

    @Test
    @Config(qualifiers = "w1024dp-h768dp-mdpi")
    fun captureDeliveryOrderTabletTerisiDanBanyakItem() {
        val sample = sampleDeliveryOrderPreviewTransaction().copy(
            receiptId = "TRX-20261129-0042",
            customerName = "Pak Andi Wijaya",
            notes = "[PENGIRIMAN] Telp: 0812-8472-9315 | Alamat: Jl. Raya Terminal No. 12, Sidoarjo | Armada: Truk engkel · Pak Joko | Nopol: W 8821 UY | Ongkir: Rp 120.000 | Instruksi: Hubungi sebelum tiba"
        )
        composeRule.setContent {
            TbterminalappTheme {
                DeliveryOrderScreen(
                    transaction = sample,
                    role = "OWNER",
                    showOwnerNavRail = true,
                    onBack = {}
                )
            }
        }
        val output = File("build/roborazzi/surat_jalan_tablet_terisi.png").apply { parentFile?.mkdirs() }
        composeRule.onRoot().captureRoboImage(
            file = output,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)
        )
    }
}
