package id.dagara.app.ui.onboarding

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class OwnerOnboardingShortcutTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `tombol logo membuka Identitas toko dan tombol QRIS membuka Cara bayar`() {
        val opened = mutableListOf<AppRoute>()
        compose.setContent {
            DagaraTheme {
                Screen(OwnerOnboardingUiState(isLoading = false, currentStep = OnboardingWizardStep.OUTLET_AND_RECEIPT)) {
                    opened += it
                }
            }
        }

        compose.onNodeWithText("Atur logo").performScrollTo()
        compose.onNodeWithTag("onboarding-open-logo").performClick()
        compose.onNodeWithText("Atur QRIS & rekening").performScrollTo()
        compose.onNodeWithTag("onboarding-open-payment").performClick()

        assertEquals(listOf(AppRoute.AdminStoreSettings, AppRoute.AdminPaymentSettings), opened)
        val owner = SessionUser(userId = "u-1", name = "Hendra", role = "OWNER", isActive = true)
        opened.forEach { assertTrue(it.route, AppRouteAccessPolicy.isAllowed(it.route, owner)) }
    }

    @androidx.compose.runtime.Composable
    private fun Screen(state: OwnerOnboardingUiState, onOpenPage: (AppRoute) -> Unit) {
        OwnerOnboardingScreen(
            uiState = state,
            onClose = {},
            onSelectStep = {},
            onSkipStep = {},
            onOpenPage = onOpenPage,
            onTenantNameChanged = {},
            onSaveTenantName = {},
            onTaxEnabledChanged = {},
            onTaxRateChanged = {},
            onTaxModeChanged = {},
            onTaxLabelChanged = {},
            onCashRoundingUnitChanged = {},
            onCashRoundingRuleChanged = {},
            onSaveTaxAndAdvance = {},
            onStoreNameChanged = {},
            onAddressChanged = {},
            onPhoneChanged = {},
            onReceiptHeaderChanged = {},
            onReceiptFooterChanged = {},
            onSaveOutletAndAdvance = {},
            onCashierNameChanged = {},
            onCashierUsernameChanged = {},
            onCashierPasswordChanged = {},
            onCashierPinChanged = {},
            onCashierEmailChanged = {},
            onOutletSelected = {},
            onCreateCashierAndAdvance = {},
            onSelectTerminalChoice = {},
            onTerminalCodeChanged = {},
            onTerminalLabelChanged = {},
            onRegisterThisDeviceAsTerminal = {},
        )
    }
}
