package id.dagara.app.ui.components.offline

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import id.dagara.app.ui.theme.TbterminalappTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class OfflineStatusComponentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersAllFourB3OfflineComponents() {
        val sampleTimestampMillis = 1_764_384_900_000L // 29 Nov 2025 09:55 WIB (atau tanggal sesuai format)
        val expectedTimestamp = formatOfflineTimestamp(sampleTimestampMillis)

        composeRule.setContent {
            TbterminalappTheme {
                Column {
                    CatalogDiscountOfflineBadge()
                    CachedCreditLimitInfoRow(
                        remainingLimit = BigDecimal("4250000"),
                        cachedAtMillis = sampleTimestampMillis,
                    )
                    UnsyncedCustomerBadge()
                    OfflineDataTimestampLabel(timestampMillis = sampleTimestampMillis)
                    OfflineDataTimestampLabel(label = "Data offline per 29 Nov 10:15")
                }
            }
        }

        composeRule.onNodeWithTag("badge-catalog-discount").assertIsDisplayed()
        composeRule.onNodeWithText("Diskon katalog").assertIsDisplayed()

        composeRule.onNodeWithTag("cached-credit-limit-row").assertIsDisplayed()
        composeRule.onNodeWithText("Batas kredit: Rp 4.250.000 · data per $expectedTimestamp")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("badge-unsynced-customer").assertIsDisplayed()
        composeRule.onNodeWithText("Belum tersinkron").assertIsDisplayed()

        composeRule.onNodeWithText("Data per $expectedTimestamp").assertIsDisplayed()
        composeRule.onNodeWithText("Data offline per 29 Nov 10:15").assertIsDisplayed()
    }
}
