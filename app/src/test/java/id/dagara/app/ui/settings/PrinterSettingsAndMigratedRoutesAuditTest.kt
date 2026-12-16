package id.dagara.app.ui.settings

import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.ContextWrapper
import android.hardware.usb.UsbManager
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
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.DevicePreferences
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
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
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.TerminalV1Api
import id.dagara.app.data.repository.AuthRepository
import id.dagara.app.data.repository.PinUnlockResult
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.AuditLogRepository
import id.dagara.app.data.repository.v1.SecurityEventPage
import id.dagara.app.data.repository.v1.V1StoreSettingsRepository
import id.dagara.app.data.repository.v1.V1TerminalRepository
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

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
    fun menuPrinter_ownerAndCashierSettings_andAccountSheets_openAndOperateWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val server = startSettingsMockServer()
        try {
            val localDataSource = LocalAppSettingsDataSource(db.appSettingDao())
            val retrofit = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(OkHttpClient())
                .addConverterFactory(NetworkModule.NETWORK_JSON.asConverterFactory("application/json".toMediaType()))
                .build()
            val settingsApi = retrofit.create(SettingsV1Api::class.java)
            val outletApi = retrofit.create(OutletV1Api::class.java)
            val terminalApi = retrofit.create(TerminalV1Api::class.java)
            val storeRepo = V1StoreSettingsRepository({ settingsApi }, { outletApi }, localDataSource)
            val terminalRepo = V1TerminalRepository({ terminalApi }, { "dev-test-1" })
            val terminalManager = TerminalReceiptSequenceManager(
                database = db,
                localAppSettingsDataSource = localDataSource,
                deviceIdProvider = { "dev-test-1" },
                terminalApiProvider = { terminalApi },
            )

            // 1. Single setContent root switching through account sheets, Owner Printer settings, & Cashier Printer settings
            var backofficeDeviceClicks = 0
            var cashierDeviceClicks = 0
            val settingsVm = SettingsViewModel(
                storeSettingsRepository = storeRepo,
                localAppSettingsDataSource = localDataSource,
                loadRemoteSettings = true,
                terminalReceiptSequenceManager = terminalManager,
                userRole = "OWNER",
                terminalRepository = terminalRepo,
            )
            val cashierVm = SettingsViewModel(
                storeSettingsRepository = storeRepo,
                localAppSettingsDataSource = localDataSource,
                loadRemoteSettings = false,
                terminalReceiptSequenceManager = terminalManager,
                userRole = "KASIR",
            )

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
                        1 -> AdminSettingsScreen(
                            name = "Owner Toko",
                            role = "OWNER",
                            storeSettingsRepository = storeRepo,
                            localAppSettingsDataSource = localDataSource,
                            terminalReceiptSequenceManager = terminalManager,
                            terminalRepository = terminalRepo,
                            initialPage = SettingsPage.DEVICE,
                            viewModel = settingsVm,
                        )
                        2 -> CashierSettingsScreen(
                            userName = "Budi Kasir",
                            role = "KASIR",
                            storeSettingsRepository = storeRepo,
                            localAppSettingsDataSource = localDataSource,
                            terminalReceiptSequenceManager = terminalManager,
                            viewModel = cashierVm,
                        )
                        3 -> CashierAccountBottomSheet(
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
            val deadlineMs = System.currentTimeMillis() + 5_000L
            while (System.currentTimeMillis() < deadlineMs &&
                (settingsVm.uiState.value.isLoading ||
                    settingsVm.uiState.value.isTerminalSyncing ||
                    settingsVm.uiState.value.registeredTerminals.size < 2)
            ) {
                composeRule.waitForIdle()
                Thread.sleep(20)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings-section-device").assertIsDisplayed()
            composeRule.onNodeWithText("Perangkat Kasir").assertIsDisplayed()

            // Switch connection types Bluetooth -> USB OTG -> Spooler OS & interact
            composeRule.onNodeWithText("USB OTG").performScrollTo().performClick()
            composeRule.onNodeWithText("PRINTER USB OTG").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Deteksi USB").performScrollTo().performClick()

            composeRule.onNodeWithText("Spooler OS").performScrollTo().performClick()
            composeRule.onNodeWithText("ANDROID PRINT SPOOLER").performScrollTo().assertIsDisplayed()

            composeRule.onNodeWithText("Bluetooth").performScrollTo().performClick()
            composeRule.onNodeWithText("PRINTER BLUETOOTH AKTIF").performScrollTo().assertIsDisplayed()

            composeRule.onNodeWithText("Simpan pengaturan perangkat").performScrollTo().performClick()
            composeRule.waitForIdle()

            // Verify registered terminal management rows (formerly FlowRow NoSuchMethodError crash) render safely
            composeRule.onNodeWithTag("owner-terminal-row-T1").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("terminal-rename-T1").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("owner-terminal-row-T2").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("terminal-reassign-T2").performScrollTo().assertIsDisplayed()

            activeStep = 2
            composeRule.onNodeWithTag("settings-section-device").assertIsDisplayed()

            activeStep = 3
            composeRule.onNodeWithText("Perangkat & printer").performClick()
            assertEquals(1, cashierDeviceClicks)
        } finally {
            db.close()
            server.shutdown()
        }
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun migratedScreens_formerlyUsingRemovedApis_allComposeWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, TbTerminalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val server = startSettingsMockServer()
        try {
            val localDataSource = LocalAppSettingsDataSource(db.appSettingDao())
            val retrofit = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(OkHttpClient())
                .addConverterFactory(NetworkModule.NETWORK_JSON.asConverterFactory("application/json".toMediaType()))
                .build()
            val settingsApi = retrofit.create(SettingsV1Api::class.java)
            val outletApi = retrofit.create(OutletV1Api::class.java)
            val terminalApi = retrofit.create(TerminalV1Api::class.java)
            val storeRepo = V1StoreSettingsRepository({ settingsApi }, { outletApi }, localDataSource)
            val terminalRepo = V1TerminalRepository({ terminalApi }, { "dev-test-1" })
            val fakeAuthRepo = FakeAuditAuthRepository()
            val fakeUserRepo = FakeAuditUserRepository()
            val fakeAuditRepo = FakeAuditLogRepository()

            val settingsVm = SettingsViewModel(storeRepo, localDataSource, loadRemoteSettings = true, userRole = "OWNER", terminalRepository = terminalRepo)
            val auditVm = AdminOperationalAuditViewModel(auditLogRepository = fakeAuditRepo, userRepository = fakeUserRepo)
            val ownerProfileVm = ProfileViewModel(fakeAuthRepo)
            val cashierProfileVm = ProfileViewModel(fakeAuthRepo)
            var routeStep by mutableIntStateOf(0)

            composeRule.setContent {
                DagaraTheme {
                    when (routeStep) {
                        0 -> AdminSettingsScreen(
                            name = "Owner",
                            role = "OWNER",
                            storeSettingsRepository = storeRepo,
                            localAppSettingsDataSource = localDataSource,
                            initialPage = SettingsPage.STORE,
                            viewModel = settingsVm,
                        )
                        1 -> AdminSettingsScreen(
                            name = "Owner",
                            role = "OWNER",
                            storeSettingsRepository = storeRepo,
                            localAppSettingsDataSource = localDataSource,
                            initialPage = SettingsPage.RECEIPT,
                            viewModel = settingsVm,
                        )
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

            // A. Store & Receipt settings
            composeRule.onAllNodesWithText("Identitas toko").onFirst().assertIsDisplayed()
            routeStep = 1
            composeRule.onAllNodesWithText("Tampilan struk").onFirst().assertIsDisplayed()

            // B. OwnerSettingsRoute & CashierMenuScreen
            routeStep = 2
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
        } finally {
            db.close()
            server.shutdown()
        }
    }

    private fun startSettingsMockServer(): MockWebServer {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.requestUrl?.encodedPath) {
                    "/api/v1/settings" -> MockResponse().setResponseCode(200).setBody(
                        """{"data":{"tenantId":"ten-1","cashierDiscountLimitPct":10.0,"taxEnabled":true,"taxRate":11.0,"taxMode":"EXCLUDE","taxLabel":"PPN","npwp":"123","cashRoundingUnit":0,"cashRoundingRule":"NEAREST","offlinePinValidDays":7,"managerApprovalTtlMinutes":5,"updatedAt":"2026-01-01T00:00:00Z","outlet":{"id":"out-1","code":"MAIN","name":"TB Maju","address":"Jl. Baja 1","phone":"08123","receiptHeader":"Selamat datang","receiptFooter":"Terima kasih","showLogoOnReceipt":false,"bankAccounts":[]}},"meta":null}"""
                    )
                    "/api/v1/terminals/me" -> MockResponse().setResponseCode(200).setBody(
                        """{"data":{"id":"term-1","outletId":"out-1","terminalCode":"T1","deviceId":"dev-test-1","label":"Kasir Utama","isActive":true,"lastSeenAt":null,"appVersion":null,"createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z"},"meta":null}"""
                    )
                    "/api/v1/terminals" -> MockResponse().setResponseCode(200).setBody(
                        """{"data":[{"id":"term-1","outletId":"out-1","terminalCode":"T1","deviceId":"dev-test-1","label":"Kasir Utama","isActive":true},{"id":"term-2","outletId":"out-1","terminalCode":"T2","deviceId":"dev-other-2","label":"Kasir Cadillac","isActive":true}],"meta":null}"""
                    )
                    else -> MockResponse().setResponseCode(404).setBody("""{"error":{"code":"NOT_FOUND","message":"Not found"}}""")
                }
            }
        }
        server.start()
        return server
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
