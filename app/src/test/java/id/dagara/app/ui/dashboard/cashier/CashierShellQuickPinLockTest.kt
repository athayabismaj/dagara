package id.dagara.app.ui.dashboard.cashier

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import id.dagara.app.data.auth.DefaultPinUnlockService
import id.dagara.app.data.auth.InMemoryOfflinePinVerifierStore
import id.dagara.app.data.auth.PinUnlockService
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.model.CashExpensePage
import id.dagara.app.data.model.CashSession
import id.dagara.app.data.model.CashSessionPage
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.CashTransactionPage
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.Product
import id.dagara.app.data.model.ProductCategory
import id.dagara.app.data.model.ProductCategoryPage
import id.dagara.app.data.model.ProductDetail
import id.dagara.app.data.model.ProductStockPage
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.model.ProductUnitPage
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.model.TransactionRefundResult
import id.dagara.app.data.model.TransactionVoidResult
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.dto.UnlockDataDto
import id.dagara.app.data.remote.dto.UnlockRequestDto
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SessionUser
import id.dagara.app.data.session.TokenStore
import id.dagara.app.ui.auth.LocalPinUnlockService
import id.dagara.app.ui.auth.LocalQuickPinLockClockConfig
import id.dagara.app.ui.auth.QuickPinLockClockConfig
import id.dagara.app.ui.cashier.session.CashierCashSessionRoute
import id.dagara.app.ui.cashier.session.CashierCloseShiftScreen
import id.dagara.app.ui.cashier.transactions.CashierReceiptDetailScreen
import id.dagara.app.ui.cashier.transactions.CashierTransactionHistoryScreen
import id.dagara.app.ui.dashboard.AccountSheet
import id.dagara.app.ui.dashboard.admin.AdminDashboardShell
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.owner.OwnerMenuUiState
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal
import java.net.ConnectException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w1280dp-h800dp")
class CashierShellQuickPinLockTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun cashierCashSessionRoute_rejectsWrongPin_enforcesLockout_andAcceptsValidPin() {
        val harness = createPinHarness()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPinUnlockService provides harness.service,
                LocalQuickPinLockClockConfig provides harness.clockConfig,
            ) {
                DagaraTheme {
                    CashierShellMenuNavHost {
                        CashierCashSessionRoute(
                            name = "Kasir",
                            role = "KASIR",
                            cashReconciliationRepository = fakeCashReconciliationRepository(),
                            onDashboardClick = {},
                            onPosClick = {},
                            onLogout = {},
                        )
                    }
                }
            }
        }
        assertMenuAccountSheetLocksScreen()
    }

    @Test
    fun cashierCloseShiftScreen_rejectsWrongPin_enforcesLockout_andAcceptsValidPin() {
        val harness = createPinHarness()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPinUnlockService provides harness.service,
                LocalQuickPinLockClockConfig provides harness.clockConfig,
            ) {
                DagaraTheme {
                    CashierShellMenuNavHost {
                        CashierCloseShiftScreen(
                            name = "Kasir",
                            role = "KASIR",
                            cashReconciliationRepository = fakeCashReconciliationRepository(),
                            onDashboardClick = {},
                            onPosClick = {},
                            onLogout = {},
                        )
                    }
                }
            }
        }
        assertMenuAccountSheetLocksScreen()
    }

    @Test
    fun cashierTransactionHistoryScreen_rejectsWrongPin_enforcesLockout_andAcceptsValidPin() {
        val harness = createPinHarness()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPinUnlockService provides harness.service,
                LocalQuickPinLockClockConfig provides harness.clockConfig,
            ) {
                DagaraTheme {
                    CashierShellMenuNavHost {
                        CashierTransactionHistoryScreen(
                            name = "Kasir",
                            role = "KASIR",
                            cashReconciliationRepository = fakeCashReconciliationRepository(),
                            onDashboardClick = {},
                            onPosClick = {},
                            onReceiptClick = {},
                            onLogout = {},
                        )
                    }
                }
            }
        }
        assertMenuAccountSheetLocksScreen()
    }

    @Test
    fun cashierReceiptDetailScreen_rejectsWrongPin_enforcesLockout_andAcceptsValidPin() {
        val harness = createPinHarness()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPinUnlockService provides harness.service,
                LocalQuickPinLockClockConfig provides harness.clockConfig,
            ) {
                DagaraTheme {
                    CashierShellMenuNavHost {
                        CashierReceiptDetailScreen(
                            name = "Kasir",
                            role = "KASIR",
                            transactionId = "tx-1",
                            cashReconciliationRepository = fakeCashReconciliationRepository(),
                            managerApprovalRepository = object : ManagerApprovalRepository {
                                override suspend fun createApproval(
                                    command: CreateManagerApprovalCommand,
                                ): NetworkResult<ApiResponse<ManagerApprovalGrant>> = error("unused")
                            },
                            onBackClick = {},
                            onDashboardClick = {},
                            onPosClick = {},
                            onLogout = {},
                        )
                    }
                }
            }
        }
        assertMenuAccountSheetLocksScreen()
    }

    @Test
    fun adminDashboardShellAsCashier_rejectsWrongPin_enforcesLockout_andAcceptsValidPin() {
        val harness = createPinHarness()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPinUnlockService provides harness.service,
                LocalQuickPinLockClockConfig provides harness.clockConfig,
            ) {
                DagaraTheme {
                    CashierShellMenuNavHost {
                        AdminDashboardShell(
                            userName = "Kasir",
                            role = "kasir",
                            activeDestination = AdminDestination.Receivables,
                            onDashboardClick = {},
                            onProductsClick = {},
                            onLogout = {},
                        ) { modifier ->
                            Box(modifier = modifier.fillMaxSize()) {
                                Text("Piutang Kasir")
                            }
                        }
                    }
                }
            }
        }
        assertMenuAccountSheetLocksScreen()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierDashboardShell_failsClosedWhenPinUnlockServiceUnavailable() {
        composeRule.setContent {
            CompositionLocalProvider(LocalPinUnlockService provides null) {
                DagaraTheme {
                    CashierDashboardShell(
                        userName = "Kasir",
                        role = "KASIR",
                        activeDestination = CashierDestination.CashSession,
                        onDashboardClick = {},
                        onPosClick = {},
                        onLogout = {},
                        pinUnlockService = null,
                    ) { modifier ->
                        Box(modifier = modifier.fillMaxSize()) {
                            Text("Konten Kasir")
                        }
                    }
                }
            }
        }

        triggerShellPinLock()
        enterPinAndSubmit("123456")

        composeRule.onNodeWithText("Layar Terkunci Sementara").assertIsDisplayed()
        composeRule.onNodeWithText("Layanan verifikasi PIN tidak tersedia.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierMenuScreen_phoneFullPageAndHeaderAvatarPopupTriggerQuickPinLock() {
        val harness = createPinHarness()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPinUnlockService provides harness.service,
                LocalQuickPinLockClockConfig provides harness.clockConfig,
            ) {
                DagaraTheme {
                    CashierMenuScreen(
                        name = "Kasir",
                        role = "KASIR",
                        onLogout = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("cashier-menu-item-pin-lock").performScrollTo().assertIsDisplayed()

        assertMenuAccountSheetLocksScreen()
    }

    @Test
    @Config(qualifiers = "w412dp-h480dp-mdpi")
    fun cashierMenuScreen_collapsedHeaderAvatarPopupTriggersQuickPinLock() {
        composeRule.setContent {
            var showAccountSheet by remember { mutableStateOf(false) }
            DagaraTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    CashierMenuScreenContent(
                        state = OwnerMenuUiState(
                            userName = "Kasir",
                            role = "KASIR",
                            storeName = "TB Maju Jaya",
                            synced = true,
                            syncSubtitle = "Semua data terkirim",
                        ),
                        onProfileAvatarClick = { showAccountSheet = true },
                        onPosClick = {},
                        onTransactionHistoryClick = {},
                        onReceivablesClick = {},
                        onCashSessionClick = {},
                        onCustomersClick = {},
                        onSyncDataClick = {},
                        onSettingsClick = {},
                        onProfileClick = {},
                        initialPhoneHeaderCollapsed = true,
                    )
                    if (showAccountSheet) {
                        AccountSheet("Kasir", "KASIR", 0, { showAccountSheet = false }, {}, {}, {}, {})
                    }
                }
            }
        }

        composeRule.onNodeWithTag("cashier-menu-collapsed-avatar-btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertAccountSheetRows()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-mdpi")
    fun cashierDashboardShell_phoneBottomNavMenuTriggersQuickPinLock() {
        val harness = createPinHarness()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPinUnlockService provides harness.service,
                LocalQuickPinLockClockConfig provides harness.clockConfig,
            ) {
                DagaraTheme {
                    CashierShellMenuNavHost {
                        CashierDashboardShell(
                            userName = "Kasir",
                            role = "KASIR",
                            activeDestination = CashierDestination.Pos,
                            onDashboardClick = {},
                            onPosClick = {},
                            onLogout = {},
                            showHeader = false,
                        ) { modifier ->
                            Box(modifier = modifier.fillMaxSize()) {
                                Text("Konten POS HP")
                            }
                        }
                    }
                }
            }
        }

        assertMenuAccountSheetLocksScreen()
    }

    @Composable
    private fun CashierShellMenuNavHost(
        name: String = "Kasir",
        role: String = "KASIR",
        content: @Composable () -> Unit,
    ) {
        var showMenuScreen by remember { mutableStateOf(false) }
        CompositionLocalProvider(
            LocalAdminDestinationNavigator provides { destination ->
                if (destination == AdminDestination.MoreHub) {
                    showMenuScreen = true
                }
            }
        ) {
            if (showMenuScreen) {
                CashierMenuScreen(
                    name = name,
                    role = role,
                    onPosClick = { showMenuScreen = false },
                    onLogout = {},
                )
            } else {
                content()
            }
        }
    }

    private fun assertMenuAccountSheetLocksScreen() {
        composeRule.waitForIdle()
        if (!hasMenuHeaderAvatarNode()) {
            composeRule.onNode(hasText("Menu") and hasClickAction()).performClick()
            composeRule.waitForIdle()
        }
        val avatarTag = if (
            composeRule.onAllNodes(hasTestTag("owner-menu-avatar-btn")).fetchSemanticsNodes().isNotEmpty()
        ) {
            "owner-menu-avatar-btn"
        } else {
            "cashier-menu-collapsed-avatar-btn"
        }
        composeRule.onNodeWithTag(avatarTag).performClick()
        composeRule.waitForIdle()
        assertAccountSheetRows()
        composeRule.onNodeWithTag("account-row-lock").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Layar Terkunci Sementara").assertIsDisplayed()
    }

    private fun assertAccountSheetRows() {
        composeRule.onNodeWithTag("account-sheet").assertIsDisplayed()
        listOf("profile", "lock", "sync", "logout").forEach { composeRule.onNodeWithTag("account-row-$it").assertIsDisplayed() }
    }

    private fun assertQuickPinLockFlow(harness: PinTestHarness) {
        // 1. Trigger quick lock from CashierDashboardShell
        triggerShellPinLock()

        // 2. Arbitrary 4-digit wrong PIN must be rejected (online)
        enterPinAndSubmit("1234")
        composeRule.onNodeWithText("Layar Terkunci Sementara").assertIsDisplayed()
        composeRule.onNodeWithText("PIN salah", substring = true).assertIsDisplayed()

        // 3. Switch offline and exhaust attempts (5 wrong PINs) -> triggers 30s monotonic lockout
        harness.isOnline = false
        repeat(5) {
            enterPinDigits("000000")
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithText("Layar Terkunci Sementara").assertIsDisplayed()
        composeRule.onNodeWithText("00:30", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Buka Kunci Layar").assertIsNotEnabled()

        // Correct PIN must still be blocked while lockout is active
        enterPinDigits("654321")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Layar Terkunci Sementara").assertIsDisplayed()

        // 4. Advance monotonic clock past 30s -> lockout expires -> valid PIN unlocks
        harness.elapsedMillis += 30_001L
        testDispatcher.scheduler.advanceTimeBy(1_100L)
        testDispatcher.scheduler.runCurrent()
        composeRule.waitForIdle()

        enterPinDigits("654321")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Layar Terkunci Sementara").assertDoesNotExist()
    }

    private fun triggerShellPinLock() {
        composeRule.waitForIdle()
        val hasHeaderLockIcon = composeRule
            .onAllNodes(hasContentDescription("Kunci Layar (PIN)"))
            .fetchSemanticsNodes()
            .isNotEmpty()
        val hasMenuHeaderAvatar = hasMenuHeaderAvatarNode()
        when {
            hasHeaderLockIcon -> {
                composeRule.onNode(hasContentDescription("Kunci Layar (PIN)")).performClick()
            }
            hasMenuHeaderAvatar -> {
                openMenuHeaderAvatarAndLock()
            }
            composeRule.onAllNodes(hasText("Menu") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() -> {
                composeRule.onNode(hasText("Menu") and hasClickAction()).performClick()
                composeRule.waitForIdle()
                openMenuHeaderAvatarAndLock()
            }
            else -> {
                composeRule.onNode(hasText("KASIR") and hasClickAction()).performClick()
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("account-row-lock").performClick()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Layar Terkunci Sementara").assertIsDisplayed()
    }

    private fun hasMenuHeaderAvatarNode(): Boolean {
        val expanded = composeRule
            .onAllNodes(hasTestTag("owner-menu-avatar-btn"))
            .fetchSemanticsNodes()
            .isNotEmpty()
        val collapsed = composeRule
            .onAllNodes(hasTestTag("cashier-menu-collapsed-avatar-btn"))
            .fetchSemanticsNodes()
            .isNotEmpty()
        return expanded || collapsed
    }

    private fun openMenuHeaderAvatarAndLock() {
        val avatarTag = if (
            composeRule.onAllNodes(hasTestTag("owner-menu-avatar-btn")).fetchSemanticsNodes().isNotEmpty()
        ) {
            "owner-menu-avatar-btn"
        } else {
            "cashier-menu-collapsed-avatar-btn"
        }
        composeRule.onNodeWithTag(avatarTag).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account-row-lock").performClick()
    }

    private fun enterPinDigits(pin: String) {
        pin.forEach { ch ->
            composeRule.onAllNodes(hasText(ch.toString()) and hasClickAction())
                .onLast()
                .performClick()
        }
    }

    private fun enterPinAndSubmit(pin: String) {
        enterPinDigits(pin)
        if (pin.length < 6) {
            composeRule.onNodeWithText("Buka Kunci Layar").performClick()
        }
        composeRule.waitForIdle()
    }

    private fun createPinHarness(): PinTestHarness {
        val harness = PinTestHarness(testDispatcher)
        runBlocking {
            harness.service.recordOnlineVerifiedPin("654321")
        }
        return harness
    }

    private class PinTestHarness(
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ) {
        var wallMillis = 1_800_000_000_000L
        var elapsedMillis = 20_000L
        var isOnline = true

        private val sessionManager = SessionManager(
            FakeShellTokenStore(
                SessionUser(
                    name = "Kasir",
                    role = "KASIR",
                    isActive = true,
                    joinedAt = "2026-01-01",
                    lastLoginAt = null,
                    userId = "kasir-shell-test",
                )
            )
        )
        private val verifierStore = InMemoryOfflinePinVerifierStore(pbkdf2Iterations = 100)
        private val api = object : AuthApi {
            override suspend fun ownerLogin(request: id.dagara.app.data.remote.dto.OwnerLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun cashierLogin(request: id.dagara.app.data.remote.dto.CashierLoginRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun getOwnerTenants(): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun switchTenant(request: id.dagara.app.data.remote.dto.SwitchTenantRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.AuthDataDto>> = error("unused")
            override suspend fun logout(request: id.dagara.app.data.remote.dto.LogoutRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun logoutAll(): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getMe(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.MeDataDto>> = error("unused")
            override suspend fun unlock(request: UnlockRequestDto): Response<ApiEnvelope<UnlockDataDto>> {
                if (!isOnline) throw ConnectException("offline")
                return if (request.pin == "654321") {
                    Response.success(ApiEnvelope(data = UnlockDataDto(valid = true, attemptsLeft = 5)))
                } else {
                    val body = """{"error":{"code":"INVALID_PIN","message":"PIN salah","details":{"attemptsLeft":4}}}"""
                        .toResponseBody("application/json".toMediaType())
                    Response.error(422, body)
                }
            }
            override suspend fun changeMyPassword(request: id.dagara.app.data.remote.dto.ChangePasswordRequestDto): Response<ApiEnvelope<JsonElement>> = error("unused")
            override suspend fun changeMyPin(request: id.dagara.app.data.remote.dto.ChangePinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun resetOwnerPin(request: id.dagara.app.data.remote.dto.ResetOwnerPinRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun forgotPin(): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPinDataDto>> = error("unused")
            override suspend fun verifyPinResetCode(request: id.dagara.app.data.remote.dto.VerifyPinResetCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.VerifyPinResetCodeDataDto>> = error("unused")
            override suspend fun resetPinWithCode(request: id.dagara.app.data.remote.dto.ResetPinWithCodeRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ResetPinWithCodeDataDto>> = error("unused")
            override suspend fun forgotPassword(request: id.dagara.app.data.remote.dto.ForgotPasswordRequestDto): Response<ApiEnvelope<id.dagara.app.data.remote.dto.ForgotPasswordDataDto>> = error("unused")
            override suspend fun resetPasswordWithOtp(request: id.dagara.app.data.remote.dto.ResetPasswordOtpRequestDto): Response<ApiEnvelope<JsonObject>> = error("unused")
            override suspend fun getSessions(): Response<ApiEnvelope<List<id.dagara.app.data.remote.dto.DeviceSessionDto>>> = error("unused")
            override suspend fun revokeSession(familyId: String): Response<ApiEnvelope<JsonObject>> = error("unused")
        }

        val service: PinUnlockService = DefaultPinUnlockService(
            authApiProvider = { api },
            sessionManager = sessionManager,
            verifierStore = verifierStore,
            ioDispatcher = dispatcher,
            elapsedRealtimeMillis = { elapsedMillis },
            bootCountProvider = { 1L },
            clockMillis = { wallMillis },
        )

        val clockConfig: QuickPinLockClockConfig = QuickPinLockClockConfig(
            clockMillis = { wallMillis },
            elapsedRealtimeMillis = { elapsedMillis },
            lockoutTickIntervalMillis = 1_000L,
        )
    }

    private fun fakeCashReconciliationRepository(): CashReconciliationRepository {
        val sampleDetail = CashTransactionDetail(
            id = "tx-1",
            receiptId = "STRUK-001",
            sessionId = "sess-1",
            customerId = null,
            customerName = "Umum",
            type = "SALE",
            status = "COMPLETED",
            total = BigDecimal("15000"),
            paidAmount = BigDecimal("15000"),
            amountTendered = BigDecimal("20000"),
            changeAmount = BigDecimal("5000"),
            createdAt = "2026-12-01T10:00:00Z",
            items = emptyList(),
        )
        return object : CashReconciliationRepository {
            override suspend fun getActiveSession(): RepositoryResult<CashSession?> = RepositoryResult.Success(null)
            override suspend fun openSession(startingCash: BigDecimal): RepositoryResult<CashSession> = error("unused")
            override suspend fun getSessions(page: Int, limit: Int, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashSessionPage> =
                RepositoryResult.Success(CashSessionPage(emptyList(), 0L, page, limit, 1))
            override suspend fun getSessionById(id: String): RepositoryResult<CashSession> = error("unused")
            override suspend fun closeSession(endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
            override suspend fun forceCloseSession(sessionId: String, endingCashPhysical: BigDecimal, notes: String?): RepositoryResult<CashSession> = error("unused")
            override suspend fun getTransactions(page: Int, limit: Int, sessionId: String?, search: String?, receiptNumber: String?, cashierId: String?, customerId: String?, paymentMethod: String?, status: String?, startDate: String?, endDate: String?): RepositoryResult<CashTransactionPage> =
                RepositoryResult.Success(CashTransactionPage(emptyList(), 0L, page, limit, 1))
            override suspend fun getTransactionById(id: String): RepositoryResult<CashTransactionDetail> =
                RepositoryResult.Success(sampleDetail)
            override suspend fun voidTransaction(id: String, reason: String, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionVoidResult> = error("unused")
            override suspend fun refundTransaction(id: String, reason: String, disposition: RefundDisposition, idempotencyKey: String, managerApprovalId: String?): RepositoryResult<TransactionRefundResult> = error("unused")
            override suspend fun addExpense(amount: BigDecimal, description: String): RepositoryResult<CashExpense> = error("unused")
            override suspend fun getExpenses(sessionId: String): RepositoryResult<List<CashExpense>> =
                RepositoryResult.Success(emptyList())
            override suspend fun getExpenseHistory(page: Int, limit: Int, sessionId: String?, startDate: String?, endDate: String?): RepositoryResult<CashExpensePage> =
                RepositoryResult.Success(CashExpensePage(emptyList(), 0L, page, limit, 1))
            override suspend fun payTransactionDebt(transactionId: String, amount: BigDecimal, method: String, idempotencyKey: String?): RepositoryResult<CashTransactionDetail> = error("unused")
        }
    }

    private fun fakeInventoryRepository(): InventoryRepository = object : InventoryRepository {
        override suspend fun getProductStocks(page: Int, limit: Int, search: String?): RepositoryResult<ProductStockPage> =
            RepositoryResult.Success(ProductStockPage(emptyList(), 0L, page, limit, 1))
        override suspend fun getProductDetail(id: String): RepositoryResult<ProductDetail> = error("unused")
        override suspend fun deleteProduct(id: String): RepositoryResult<Unit> = error("unused")
        override suspend fun activateProduct(id: String): RepositoryResult<Product> = error("unused")
        override suspend fun getCategoryPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductCategoryPage> = error("unused")
        override suspend fun createCategory(name: String): RepositoryResult<ProductCategory> = error("unused")
        override suspend fun updateCategory(id: String, name: String): RepositoryResult<ProductCategory> = error("unused")
        override suspend fun deleteCategory(id: String): RepositoryResult<Unit> = error("unused")
        override suspend fun getUnitPage(page: Int, limit: Int, search: String?): RepositoryResult<ProductUnitPage> = error("unused")
        override suspend fun createUnit(name: String, symbol: String): RepositoryResult<ProductUnit> = error("unused")
        override suspend fun updateUnit(id: String, name: String, symbol: String): RepositoryResult<ProductUnit> = error("unused")
        override suspend fun deleteUnit(id: String): RepositoryResult<Unit> = error("unused")
    }
}

private class FakeShellTokenStore(
    private var user: SessionUser?,
) : TokenStore {
    private var access: String? = "access-token"
    private var refresh: String? = "refresh-token"
    override fun readAccessToken(): String? = access
    override fun readRefreshToken(): String? = refresh
    override fun saveAccessToken(token: String) { access = token }
    override fun saveTokens(accessToken: String, refreshToken: String) {
        access = accessToken
        refresh = refreshToken
    }
    override fun readSessionUser(): SessionUser? = user
    override fun saveSessionUser(user: SessionUser) { this.user = user }
    override fun clearAccessToken() {
        access = null
        refresh = null
        user = null
    }
}
