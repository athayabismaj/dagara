package id.dagara.app.ui.cash

import android.app.Application
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.ui.cash.components.PettyCashDialog
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = Application::class)
class PettyCashDialogUncertainTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `isian terkunci dan tombolnya Periksa lagi`() {
        var checked = 0
        compose.setContent {
            DagaraTheme {
                PettyCashDialog(
                    selectedType = CashMovementType.CASH_OUT, amountInput = "20000", categoryInput = "Bensin Armada",
                    descriptionInput = "Antar semen", isUncertain = true, errorMessage = "Kas keluar Rp 20.000 belum pasti tersimpan.",
                    onTypeChanged = {}, onAmountChanged = {}, onCategoryChanged = {}, onDescriptionChanged = {}, onDismiss = {}, onConfirm = { checked++ },
                )
            }
        }
        listOf("20000", "Antar semen", "+10rb", "Air / galon", "Kas masuk").forEach { compose.onNodeWithText(it).assertIsNotEnabled() }
        compose.onNodeWithText("Tutup").assertIsEnabled()
        compose.onNodeWithText("Periksa lagi").assertIsEnabled().performClick()
        assertEquals(1, checked)
    }
}
