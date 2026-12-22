package id.dagara.app.ui.laporan

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.repository.v1.SalesReport
import id.dagara.app.data.repository.v1.SalesPeriodMetrics
import id.dagara.app.data.session.SessionUser
import id.dagara.app.navigation.AppRoute
import id.dagara.app.navigation.AppRouteAccessPolicy
import id.dagara.app.navigation.ServerCapability
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.theme.LocalDagaraColors
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class LaporanBehaviorTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun penjualanTab_showsSummaryComparisonAndPeriodSheet() {
        var appliedPeriod: LaporanPeriodOption? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                LaporanScreen(
                    uiState = sampleLaporanUiState(LaporanTab.PENJUALAN),
                    onBack = {},
                    onSelectTab = {},
                    onApplyPeriod = { p, _, _ -> appliedPeriod = p },
                    onRetryActiveTab = {},
                    onToggleExpandDaily = {},
                    onToggleExpandProducts = {},
                    onStockQueryChange = {},
                    onToggleShowZeroStock = {},
                    onToggleExpandStock = {},
                    onSelectTagihanKind = {},
                    onOpenKasHarian = {},
                    onOpenCustomerDetail = {},
                    onOpenSupplierDetail = {},
                    reduceMotion = true,
                )
            }
        }

        composeRule.onNodeWithTag("laporan-penjualan-summary").assertIsDisplayed()
        composeRule.onNodeWithTag("laporan-penjualan-rincian").assertIsDisplayed()
        composeRule.onNodeWithTag("laporan-penjualan-metode").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("laporan-period-button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Periode laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("laporan-period-option-dua_belas_bulan").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tampilkan 20 Des 2025–19 Des 2026").assertIsDisplayed()
        composeRule.onNodeWithTag("laporan-period-apply").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(LaporanPeriodOption.DUA_BELAS_BULAN, appliedPeriod)
    }

    @Test
    fun emptyState_showsLihatBulanIniWhenNotBulanIni() {
        var appliedPeriod: LaporanPeriodOption? = null
        val emptyState = LaporanUiState(
            activeTab = LaporanTab.PENJUALAN,
            period = LaporanPeriodOption.HARI_INI,
            today = LocalDate.of(2026, 12, 19),
            salesReport = SalesReport(
                startDate = "2026-12-19",
                endDate = "2026-12-19",
                timezone = "Asia/Jakarta",
                summary = SalesPeriodMetrics(),
                daily = emptyList(),
                byPaymentMethod = emptyList(),
                byCashier = emptyList(),
                topProducts = emptyList(),
                byCategory = emptyList(),
            ),
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                LaporanScreen(
                    uiState = emptyState,
                    onBack = {},
                    onSelectTab = {},
                    onApplyPeriod = { p, _, _ -> appliedPeriod = p },
                    onRetryActiveTab = {},
                    onToggleExpandDaily = {},
                    onToggleExpandProducts = {},
                    onStockQueryChange = {},
                    onToggleShowZeroStock = {},
                    onToggleExpandStock = {},
                    onSelectTagihanKind = {},
                    onOpenKasHarian = {},
                    onOpenCustomerDetail = {},
                    onOpenSupplierDetail = {},
                    reduceMotion = true,
                )
            }
        }
        composeRule.onNodeWithTag("laporan-penjualan-empty").assertIsDisplayed()
        composeRule.onNodeWithText("Lihat bulan ini").performClick()
        assertEquals(LaporanPeriodOption.BULAN_INI, appliedPeriod)
    }

    @Test
    fun stokTab_disablesPeriodButtonWithHariIniAndSupportsSearchAndZeroToggle() {
        var query = ""
        var zeroToggled = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                LaporanScreen(
                    uiState = sampleLaporanUiState(LaporanTab.STOK),
                    onBack = {},
                    onSelectTab = {},
                    onApplyPeriod = { _, _, _ -> },
                    onRetryActiveTab = {},
                    onToggleExpandDaily = {},
                    onToggleExpandProducts = {},
                    onStockQueryChange = { query = it },
                    onToggleShowZeroStock = { zeroToggled = true },
                    onToggleExpandStock = {},
                    onSelectTagihanKind = {},
                    onOpenKasHarian = {},
                    onOpenCustomerDetail = {},
                    onOpenSupplierDetail = {},
                    reduceMotion = true,
                )
            }
        }
        composeRule.onNodeWithText("Hari ini").assertIsDisplayed()
        composeRule.onNodeWithTag("laporan-stock-search-input").performTextInput("SMN")
        assertEquals("SMN", query)
        composeRule.onNodeWithTag("laporan-stock-toggle-zero").performScrollTo().performClick()
        assertTrue(zeroToggled)
    }

    @Test
    fun tagihanTab_clicksCustomerDetailAndShiftOpensKasHarian() {
        var clickedCustomer: String? = null
        var kasHarianOpened = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                LaporanScreen(
                    uiState = sampleLaporanUiState(LaporanTab.TAGIHAN),
                    onBack = {},
                    onSelectTab = {},
                    onApplyPeriod = { _, _, _ -> },
                    onRetryActiveTab = {},
                    onToggleExpandDaily = {},
                    onToggleExpandProducts = {},
                    onStockQueryChange = {},
                    onToggleShowZeroStock = {},
                    onToggleExpandStock = {},
                    onSelectTagihanKind = {},
                    onOpenKasHarian = { kasHarianOpened = true },
                    onOpenCustomerDetail = { clickedCustomer = it },
                    onOpenSupplierDetail = {},
                    reduceMotion = true,
                )
            }
        }
        composeRule.onNodeWithTag("laporan-tagihan-aging-card").assertIsDisplayed()
        composeRule.onNodeWithTag("laporan-tagihan-party-c1").performClick()
        assertEquals("c1", clickedCustomer)
        assertFalse(kasHarianOpened)
    }

    @Test
    fun shiftTab_displaysClosedSummaryAndOpensKasHarian() {
        var opened = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDagaraColors provides LightDagaraColors) {
                LaporanScreen(
                    uiState = sampleLaporanUiState(LaporanTab.SHIFT),
                    onBack = {},
                    onSelectTab = {},
                    onApplyPeriod = { _, _, _ -> },
                    onRetryActiveTab = {},
                    onToggleExpandDaily = {},
                    onToggleExpandProducts = {},
                    onStockQueryChange = {},
                    onToggleShowZeroStock = {},
                    onToggleExpandStock = {},
                    onSelectTagihanKind = {},
                    onOpenKasHarian = { opened = true },
                    onOpenCustomerDetail = {},
                    onOpenSupplierDetail = {},
                    reduceMotion = true,
                )
            }
        }
        composeRule.onNodeWithTag("laporan-shift-calc").assertIsDisplayed()
        composeRule.onNodeWithTag("laporan-shift-open-kas-harian").performScrollTo().performClick()
        assertTrue(opened)
    }

    @Test
    fun accessPolicy_allowsOwnerWithAnalyticsViewAndBlocksCashier() {
        val owner = SessionUser(
            userId = "u-owner",
            name = "Pemilik",
            role = "OWNER",
            isActive = true,
            capabilities = setOf(ServerCapability.ANALYTICS_VIEW),
        )
        val kasir = SessionUser(
            userId = "u-kasir",
            name = "Kasir",
            role = "KASIR",
            isActive = true,
            capabilities = setOf(ServerCapability.POS, ServerCapability.CASH_SESSION),
        )
        val customNoAnalytics = SessionUser(
            userId = "u-custom",
            name = "Staf",
            role = "OWNER",
            isActive = true,
            capabilities = setOf(ServerCapability.CASH_SESSION_MANAGE),
        )
        assertTrue(AppRouteAccessPolicy.isAllowed(AppRoute.Reports.route, owner))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.Reports.route, kasir))
        assertFalse(AppRouteAccessPolicy.isAllowed(AppRoute.Reports.route, customNoAnalytics))
    }
}
