package id.dagara.app.ui.help

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.settings.pages.SettingsPageFrame
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class HelpPageTest {
    @get:Rule
    val rule = createComposeRule()

    private var guideOpened = 0
    private val messaged = mutableListOf<String>()
    private val clipboard = object : ClipboardManager {
        var copied: AnnotatedString? = null
        override fun getText() = copied
        override fun setText(annotatedString: AnnotatedString) {
            copied = annotatedString
        }
    }

    private fun show(
        isOwner: Boolean,
        whatsApp: String? = "6281234567890",
        info: SupportInfo = previewSupportInfo,
        isInfoReady: Boolean = true,
    ) = rule.setContent {
        CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors, LocalClipboardManager provides clipboard) {
            SettingsPageFrame("Bantuan & info", sidebar = null, colors = LightDagaraColors, onBack = {}) {
                val openGuide: () -> Unit = { guideOpened++ }
                HelpContent(
                    "1.0.0", info, isInfoReady, whatsApp, null, LightDagaraColors, isOwner,
                    onSetupGuideClick = openGuide.takeIf { isOwner },
                    onWhatsAppClick = { messaged += it },
                )
            }
        }
    }

    private fun top(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    @Test
    fun ownerSeesEveryRowInOrder() {
        show(isOwner = true)
        val rows = listOf(
            "Versi aplikasi", "HP ini", "Kode usaha", "Nomor kasir", "Panduan memulai", "HP hilang?", "Hubungi kami", "Info untuk bantuan",
        )

        assertEquals(rows, rows.sortedBy(::top))
        rule.onNodeWithTag("help-version").assertTextContains("1.0.0")
        rule.onNodeWithTag("help-phone").assertTextContains("Samsung SM-A155F, Android 14")
        rule.onNodeWithTag("help-business-code").assertTextContains("MAJUJAYA")
        rule.onNodeWithTag("help-cashier-number").assertTextContains("01")
    }

    @Test
    fun cashierSeesNoOwnerRows() {
        show(isOwner = false)

        listOf("Panduan memulai", "HP hilang?").forEach { rule.onNodeWithText(it).assertDoesNotExist() }
        listOf("Versi aplikasi", "HP ini", "Kode usaha", "Nomor kasir", "Hubungi kami", "Info untuk bantuan").forEach {
            rule.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun theUpdateCheckIsNotOfferedWhileItDoesNotWork() {
        show(isOwner = true)

        rule.onNodeWithText("Pembaruan", substring = true).assertDoesNotExist()
        assertEquals(0, rule.onAllNodesWithText("Cek").fetchSemanticsNodes().size)
    }

    @Test
    fun contactShowsOnlyWithANumberAndOpensThatNumber() {
        show(isOwner = true)
        rule.onNodeWithTag("help-whatsapp").performScrollTo().performClick()
        assertEquals(listOf("6281234567890"), messaged)
    }

    @Test
    fun withoutANumberThereIsNoContactRow() {
        show(isOwner = true, whatsApp = null)
        rule.onNodeWithText("Hubungi kami").assertDoesNotExist()
        rule.onNodeWithTag("help-whatsapp").assertDoesNotExist()
    }

    @Test
    fun copyPutsOnlyTheApprovedInfoOnTheClipboard() {
        show(isOwner = true)
        rule.onNodeWithTag("help-copy").performScrollTo().performClick()

        assertEquals(previewSupportInfo.asText(), clipboard.copied?.text)
    }

    @Test
    fun infoCannotBeSentBeforeTheUnsentCountIsKnown() {
        show(isOwner = false, isInfoReady = false)
        listOf("help-copy", "help-whatsapp").forEach { rule.onNodeWithTag(it).performScrollTo().assertIsNotEnabled() }
    }

    @Test
    fun guideAndLostPhoneOpenFromTheirButtons() {
        show(isOwner = true)
        rule.onNodeWithTag("help-setup-guide").performScrollTo().performClick()
        assertEquals(1, guideOpened)

        rule.onNodeWithTag("help-lost-phone").performScrollTo().performClick()
        rule.onNodeWithTag("help-lost-phone-dialog").assertIsDisplayed()
        rule.onNodeWithText("segera ganti kata sandi di Profil", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Tutup").performClick()
        rule.onNodeWithTag("help-lost-phone-dialog").assertDoesNotExist()
    }

    @Test
    fun buttonsAreLargeEnoughAndUnknownValuesAreNotGuessed() {
        show(isOwner = true, info = previewSupportInfo.copy(businessCode = "", deviceCode = ""))
        listOf("help-setup-guide", "help-lost-phone", "help-whatsapp", "help-copy").forEach {
            rule.onNodeWithTag(it).assertHeightIsAtLeast(48.dp)
        }
        rule.onNodeWithTag("help-business-code").assertTextContains("Belum ada")
        rule.onNodeWithTag("help-cashier-number").assertTextContains("Belum ada")
    }
}
