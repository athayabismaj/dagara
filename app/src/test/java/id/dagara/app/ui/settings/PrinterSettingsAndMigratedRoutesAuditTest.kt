package id.dagara.app.ui.settings

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.model.AuditLogItem
import id.dagara.app.data.model.AuditLogPage
import id.dagara.app.data.model.AuthenticatedSession
import id.dagara.app.data.model.CreateUserCommand
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.UpdateUserCommand
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.model.UserProfile
import id.dagara.app.data.model.UserRole
import id.dagara.app.data.printer.BluetoothPrinterDriver
import id.dagara.app.data.printer.PrinterResult
import id.dagara.app.data.printer.UsbPrinterDriver
import id.dagara.app.data.remote.NetworkModule
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.dto.TerminalV1Dto
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.AuditLogRepository
import id.dagara.app.data.repository.v1.SecurityEventPage
import id.dagara.app.data.sync.BackendStatus
import id.dagara.app.data.sync.OfflineStatus
import id.dagara.app.ui.audit.AdminOperationalAuditRoute
import id.dagara.app.ui.audit.AdminOperationalAuditViewModel
import id.dagara.app.ui.auth.BiometricPromptMode
import id.dagara.app.ui.auth.resolveOwnerBiometricMode
import id.dagara.app.ui.dashboard.BackofficeAccountBottomSheet
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.dashboard.cashier.CashierAccountBottomSheet
import id.dagara.app.ui.dashboard.cashier.CashierMenuScreen
import id.dagara.app.ui.dashboard.owner.OwnerSettingsRoute
import id.dagara.app.ui.security.ActiveSessionsRoute
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.users.OwnerAddUserScreen
import id.dagara.app.ui.users.OwnerEditUserScreen
import id.dagara.app.ui.users.OwnerUserDetailRouteScreen
import id.dagara.app.ui.users.OwnerUserManagementScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class PrinterSettingsAndMigratedRoutesAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun printerDrivers_missingOrThrowingSystemServices_doNotCrash() = runBlocking {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val noServiceContext = object : ContextWrapper(baseContext) {
            override fun getSystemService(name: String): Any? {
                return if (name == Context.USB_SERVICE || name == Context.BLUETOOTH_SERVICE) null else super.getSystemService(name)
            }
        }
        assertTrue(UsbPrinterDriver.getConnectedUsbPrinters(noServiceContext).isEmpty())
        assertTrue(UsbPrinterDriver.print(noServiceContext, "Epson USB", byteArrayOf(0x1B, 0x40)) is PrinterResult.Error)
        assertTrue(BluetoothPrinterDriver.getPairedDevices(noServiceContext).isEmpty())
        assertTrue(BluetoothPrinterDriver.print(noServiceContext, "00:11:22:33:44:55", byteArrayOf(0x1B, 0x40)) is PrinterResult.Error)

        val throwingContext = object : ContextWrapper(baseContext) {
            override fun getSystemService(name: String): Any? {
                if (name == Context.USB_SERVICE || name == Context.BLUETOOTH_SERVICE || name == Context.KEYGUARD_SERVICE) {
                    throw SecurityException("Service restricted")
                }
                return super.getSystemService(name)
            }
        }
        assertTrue(UsbPrinterDriver.getConnectedUsbPrinters(throwingContext).isEmpty())
        assertTrue(BluetoothPrinterDriver.getPairedDevices(throwingContext).isEmpty())
        assertTrue(BluetoothPrinterDriver.print(baseContext, "INVALID_MAC", byteArrayOf(0x1B, 0x40)) is PrinterResult.Error)
        assertEquals(BiometricPromptMode.UNAVAILABLE, resolveOwnerBiometricMode(throwingContext))
    }

    @Test
    fun ownerTerminalDto_nullableOrMissingFields_deserializesCleanly() {
        val dto = NetworkModule.NETWORK_JSON.decodeFromString(
            TerminalV1Dto.serializer(),
            """{"terminalCode":"01","deviceId":"dev-1","lastSeenAt":null,"appVersion":null}"""
        )
        assertEquals("01", dto.terminalCode)
        assertEquals("dev-1", dto.deviceId)
        assertEquals("", dto.label)
        assertEquals(null, dto.lastSeenAt)
        assertEquals(null, dto.appVersion)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun printerRow_inBothAccountSheets_opensDeviceSettings() {
        var backofficeDeviceClicks = 0
        var cashierDeviceClicks = 0
        var activeStep by mutableIntStateOf(0)
        composeRule.setContent {
            DagaraTheme {
                when (activeStep) {
                    0 -> BackofficeAccountBottomSheet(
                        userName = "Owner Toko",
                        role = "OWNER",
                        offlineStatus = OfflineStatus(backendStatus = BackendStatus.CONNECTED),
                        devicePreferences = DevicePreferences(),
                        onDismiss = {},
                        onProfileClick = {},
                        onSettingsClick = {},
                        onDeviceSettingsClick = { backofficeDeviceClicks++ },
                        onLogout = {},
                    )
                    1 -> CashierAccountBottomSheet(
                        userName = "Budi Kasir",
                        offlineStatus = OfflineStatus(backendStatus = BackendStatus.CONNECTED),
                        hasActiveShift = true,
                        onDismiss = {},
                        onChangePin = {},
                        onLockScreen = {},
                        onSwitchCashier = {},
                        onSettingsClick = { cashierDeviceClicks++ },
                        onLogout = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Perangkat & printer").performClick()
        assertEquals(1, backofficeDeviceClicks)
        activeStep = 1
        composeRule.onNodeWithText("Perangkat & printer").performClick()
        assertEquals(1, cashierDeviceClicks)
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun migratedScreens_formerlyUsingRemovedApis_allComposeWithoutCrash() {
        val fakeAuthRepo = FakeAuditAuthRepository()
        val fakeUserRepo = FakeAuditUserRepository()
        val fakeAuditRepo = FakeAuditLogRepository()

        val auditVm = AdminOperationalAuditViewModel(auditLogRepository = fakeAuditRepo, userRepository = fakeUserRepo)
        val ownerProfileVm = ProfileViewModel(fakeAuthRepo)
        val cashierProfileVm = ProfileViewModel(fakeAuthRepo)
        var routeStep by mutableIntStateOf(2)

        composeRule.setContent {
            DagaraTheme {
                when (routeStep) {
                    2 -> CompositionLocalProvider(LocalAdminDestinationNavigator provides { _: AdminDestination -> }) {
                        OwnerSettingsRoute(
                            name = "Owner",
                            role = "OWNER",
                            onDashboardClick = {},
                            onTransactionsClick = {},
                            onFinanceClick = {},
                            onStockClick = {},
                            onProfileClick = {},
                            onLogout = {},
                        )
                    }
                    3 -> CashierMenuScreen(
                        name = "Budi Kasir",
                        role = "KASIR",
                        authRepository = fakeAuthRepo,
                        onLogout = {},
                    )
                    4 -> ProfileRoute(
                        fallbackName = "Owner",
                        fallbackRole = "OWNER",
                        profileViewModel = ownerProfileVm,
                        onBack = {},
                        onEditProfileClick = {},
                        onLogout = {},
                    )
                    5 -> ProfileRoute(
                        fallbackName = "Budi Kasir",
                        fallbackRole = "KASIR",
                        profileViewModel = cashierProfileVm,
                        onBack = {},
                        onEditProfileClick = null,
                        onLogout = {},
                    )
                    6 -> OwnerUserManagementScreen(
                        name = "Owner",
                        role = "OWNER",
                        onDashboardClick = {},
                        onAddUserClick = {},
                        onEditUserClick = {},
                        onBackClick = {},
                        onLogout = {},
                        userRepository = fakeUserRepo,
                    )
                    7 -> OwnerUserDetailRouteScreen(
                        userId = "mbr-kasir-1",
                        userRepository = fakeUserRepo,
                        onDashboardClick = {},
                        onBackToUsers = {},
                        onEditUserClick = {},
                    )
                    8 -> OwnerAddUserScreen(
                        name = "Owner",
                        role = "OWNER",
                        onDashboardClick = {},
                        onUserManagementClick = {},
                        onSecurityLogClick = {},
                        onLogout = {},
                        userRepository = fakeUserRepo,
                    )
                    9 -> OwnerEditUserScreen(
                        name = "Owner",
                        role = "OWNER",
                        userId = "mbr-kasir-1",
                        onDashboardClick = {},
                        onUserManagementClick = {},
                        onSecurityLogClick = {},
                        onLogout = {},
                        userRepository = fakeUserRepo,
                    )
                    10 -> AdminOperationalAuditRoute(
                        name = "Owner",
                        role = "OWNER",
                        onDashboardClick = {},
                        onProductsClick = {},
                        onAddProductClick = {},
                        onProductCategoriesClick = {},
                        onProductUnitsClick = {},
                        onCashReconciliationClick = {},
                        onSalesTransactionsClick = {},
                        onReportsClick = {},
                        onPriceManagementClick = {},
                        onStockOpnameClick = {},
                        onStockOpnameFormClick = {},
                        onIncomingGoodsClick = {},
                        onIncomingGoodsFormClick = {},
                        onSupplierDebtsClick = {},
                        onReceivablesClick = {},
                        onCustomersClick = {},
                        onOperationalAuditClick = {},
                        onUserManagementClick = {},
                        onSecurityLogClick = {},
                        onProfileClick = {},
                        onSettingsClick = {},
                        onLogout = {},
                        viewModel = auditVm,
                    )
                    11 -> ActiveSessionsRoute(
                        authRepository = fakeAuthRepo,
                        onBack = {},
                        onLoggedOutAll = {},
                    )
                }
            }
        }

        // B. OwnerSettingsRoute & CashierMenuScreen
        composeRule.onNodeWithTag("owner-settings-item-USERS_ACCESS").performScrollTo().assertIsDisplayed()
        routeStep = 3
        composeRule.waitForIdle()

        // C. Profiles
        routeStep = 4
        composeRule.onAllNodesWithText("Pemilik").onFirst().assertIsDisplayed()
        routeStep = 5
        composeRule.onAllNodesWithText("Profil").onFirst().assertIsDisplayed()

        // D. User Management routes (List, Detail, Add, Edit)
        routeStep = 6
        composeRule.onNodeWithText("Budi Kasir").assertIsDisplayed()
        routeStep = 7
        composeRule.onAllNodesWithText("Budi Kasir").onFirst().assertIsDisplayed()
        routeStep = 8
        composeRule.waitForIdle()
        routeStep = 9
        composeRule.waitForIdle()

        // E. Audit & Active Sessions
        routeStep = 10
        composeRule.waitForIdle()
        routeStep = 11
        composeRule.waitForIdle()
    }

    private class FakeAuditAuthRepository : AuthRepository {
        override suspend fun login(username: String, password: String): RepositoryResult<AuthenticatedSession> =
            RepositoryResult.Error("UNSUPPORTED", "unused")

        override suspend fun unlock(pin: String): RepositoryResult<PinUnlockResult> =
            RepositoryResult.Success(PinUnlockResult.Unlocked)

        override suspend fun resetPinWithPassword(currentPassword: String, newPin: String): RepositoryResult<Unit> =
            RepositoryResult.Success(Unit)

        override suspend fun getProfile(): RepositoryResult<UserProfile> =
            RepositoryResult.Success(
                UserProfile(
                    id = "usr-1",
                    username = "owner",
                    name = "Owner",
                    role = "OWNER",
                    email = "owner@toko.id",
                    isActive = true,
                    joinedAt = "2026-01-01T00:00:00Z",
                    lastLoginAt = "2026-01-01T00:00:00Z",
                )
            )

        override suspend fun changeMyPassword(oldPassword: String, newPassword: String): RepositoryResult<Unit> =
            RepositoryResult.Success(Unit)

        override suspend fun changeMyPin(oldPin: String, newPin: String): RepositoryResult<Unit> =
            RepositoryResult.Success(Unit)

        override suspend fun getActiveSessions(): RepositoryResult<List<DeviceSessionDto>> =
            RepositoryResult.Success(
                listOf(
                    DeviceSessionDto(
                        familyId = "fam-1",
                        deviceId = "dev-1",
                        clientType = "ANDROID",
                        terminalCode = "T1",
                        terminalLabel = "Kasir Utama",
                        createdAt = "2026-01-01T00:00:00Z",
                        lastUsedAt = "2026-01-01T00:00:00Z",
                        expiresAt = "2026-02-01T00:00:00Z",
                        current = true,
                    )
                )
            )
    }

    private class FakeAuditUserRepository : UserRepository {
        private val sampleUser = ManagedUser(
            id = "mbr-kasir-1",
            roleId = "KASIR",
            roleName = "Kasir",
            name = "Budi Kasir",
            username = "budi_kasir",
            email = "budi@toko.id",
            isActive = true,
            lastLogin = "2026-01-01T00:00:00Z",
            createdAt = "2026-01-01T00:00:00Z",
            userId = "usr-kasir-1",
        )
        override suspend fun getUsers(page: Int, limit: Int, search: String?): RepositoryResult<UserPage> =
            RepositoryResult.Success(UserPage(listOf(sampleUser), 1, 1, 100, 1))

        override suspend fun getUserById(userId: String): RepositoryResult<ManagedUser?> =
            RepositoryResult.Success(sampleUser.takeIf { it.id == userId })

        override suspend fun getRoles(): RepositoryResult<List<UserRole>> =
            RepositoryResult.Success(listOf(UserRole("KASIR", "Kasir")))

        override suspend fun createUser(command: CreateUserCommand): RepositoryResult<ManagedUser> =
            RepositoryResult.Success(sampleUser)

        override suspend fun updateUser(userId: String, command: UpdateUserCommand): RepositoryResult<ManagedUser> =
            RepositoryResult.Success(sampleUser)

        override suspend fun deactivateUser(userId: String): RepositoryResult<Unit> =
            RepositoryResult.Success(Unit)
    }

    private class FakeAuditLogRepository : AuditLogRepository {
        override suspend fun getAuditLogs(
            page: Int,
            limit: Int,
            action: String?,
            entityType: String?,
            userId: String?,
            startDate: String?,
            endDate: String?,
        ): RepositoryResult<AuditLogPage> = RepositoryResult.Success(
            AuditLogPage(
                data = listOf(
                    AuditLogItem(
                        id = "aud-1",
                        actorUserId = "usr-1",
                        actorName = "Owner",
                        actorRole = "OWNER",
                        action = "LOGIN",
                        schemaName = "public",
                        tableName = "sessions",
                        recordId = "mbr-1",
                        ipAddress = null,
                        oldData = null,
                        newData = null,
                        activityLabel = "Login",
                        createdAt = "2026-01-01T00:00:00Z",
                    )
                ),
                total = 1,
                page = 1,
                limit = 20,
                totalPages = 1,
            )
        )

        override suspend fun getSecurityEvents(
            page: Int,
            limit: Int,
            event: String?,
            userId: String?,
            startDate: String?,
            endDate: String?,
        ): RepositoryResult<SecurityEventPage> = RepositoryResult.Success(
            SecurityEventPage(emptyList(), 0, 1, 20, 1)
        )
    }
}
