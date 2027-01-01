package id.dagara.app.ui.onboarding

import id.dagara.app.data.model.CreateUserCommand
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.OutletOption
import id.dagara.app.data.model.PosTerminalDto
import id.dagara.app.data.model.ReassignTerminalResponseDto
import id.dagara.app.data.model.StoreSettings
import id.dagara.app.data.model.UpdateStoreSettingsCommand
import id.dagara.app.data.model.UpdateUserCommand
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.model.UserRole
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.v1.OnboardingChecklistItem
import id.dagara.app.data.repository.v1.OnboardingItemKey
import id.dagara.app.data.repository.v1.OnboardingRepository
import id.dagara.app.data.repository.v1.OnboardingStatus
import id.dagara.app.data.repository.v1.StoreSettingsRepository
import id.dagara.app.data.repository.v1.TenantProfile
import id.dagara.app.data.repository.v1.TerminalDeviceHistoryPage
import id.dagara.app.data.repository.v1.TerminalRepository
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerOnboardingViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoad_prefillsNextAvailableCodeNotHardcoded01_andDefaultsToNoChoice() = runTest {
        val terminalRepo = FakeOnboardingTerminalRepository(
            terminals = mutableListOf(
                PosTerminalDto("t1", "01", "dev-other-1", "Kasir 1", isActive = true),
                PosTerminalDto("t2", "02", "dev-other-2", "Kasir 2", isActive = true),
            )
        )
        val vm = buildViewModel(terminalRepo = terminalRepo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(TerminalSetupChoice.NONE, state.terminalChoice)
        assertEquals("03", state.nextAvailableTerminalCode)
        assertEquals("03", state.terminalCodeInput)
    }

    @Test
    fun terminalCodeConflict_refreshesTerminalsSuggestsNextAvailableCode_andSurfacesMessage() = runTest {
        val terminalRepo = FakeOnboardingTerminalRepository(
            terminals = mutableListOf(
                PosTerminalDto("t1", "01", "dev-1", "Kasir 1", isActive = true),
            ),
            nextRegisterError = RepositoryResult.Error(
                code = ApiErrorCodes.TERMINAL_CODE_TAKEN,
                message = "Kode dipakai",
                httpStatus = 409,
            ),
            terminalsOnRefresh = mutableListOf(
                PosTerminalDto("t1", "01", "dev-1", "Kasir 1", isActive = true),
                PosTerminalDto("t2", "02", "dev-2", "Kasir 2", isActive = true),
            ),
        )
        val vm = buildViewModel(terminalRepo = terminalRepo)
        advanceUntilIdle()
        assertEquals("02", vm.uiState.value.terminalCodeInput)

        vm.selectStep(OnboardingWizardStep.FIRST_TERMINAL)
        vm.selectTerminalSetupChoice(TerminalSetupChoice.THIS_PHONE)
        var finished = false
        vm.registerThisDeviceAsTerminal { finished = true }
        advanceUntilIdle()

        assertFalse(finished)
        assertEquals("03", vm.uiState.value.nextAvailableTerminalCode)
        assertEquals("03", vm.uiState.value.terminalCodeInput)
        assertTrue(vm.uiState.value.error?.contains("03") == true)
    }

    @Test
    fun skipAllSteps_advancesThroughFourStepsAndFinishes() = runTest {
        val vm = buildViewModel()
        advanceUntilIdle()

        var finished = false
        assertEquals(OnboardingWizardStep.PROFILE_AND_TAX, vm.uiState.value.currentStep)
        vm.skipCurrentStep { finished = true }
        assertEquals(OnboardingWizardStep.OUTLET_AND_RECEIPT, vm.uiState.value.currentStep)
        vm.skipCurrentStep { finished = true }
        assertEquals(OnboardingWizardStep.FIRST_CASHIER, vm.uiState.value.currentStep)
        vm.skipCurrentStep { finished = true }
        assertEquals(OnboardingWizardStep.FIRST_TERMINAL, vm.uiState.value.currentStep)
        assertFalse(finished)
        vm.skipCurrentStep { finished = true }
        assertTrue(finished)
    }

    @Test
    fun createCashier_clearsSensitivePasswordAndPinAndAdvancesToStep4() = runTest {
        val userRepo = FakeOnboardingUserRepository()
        val vm = buildViewModel(userRepo = userRepo)
        advanceUntilIdle()

        vm.selectStep(OnboardingWizardStep.FIRST_CASHIER)
        vm.onCashierNameChanged("Siti Kasir")
        vm.onCashierUsernameChanged("siti.kasir")
        vm.onCashierPasswordChanged("Password#2026")
        vm.onCashierPinChanged("123456")
        vm.createFirstCashierAndAdvance()
        assertEquals("PIN terlalu mudah ditebak. Pilih yang lain.", vm.uiState.value.error)

        vm.onCashierPinChanged("246810")
        vm.createFirstCashierAndAdvance()
        advanceUntilIdle()

        assertEquals(OnboardingWizardStep.FIRST_TERMINAL, vm.uiState.value.currentStep)
        assertTrue(vm.uiState.value.cashierCreatedSuccess)
        assertEquals("", vm.uiState.value.cashierPasswordInput)
        assertEquals("", vm.uiState.value.cashierPinInput)
        assertEquals("KASIR", userRepo.lastCreatedCommand?.roleId)
    }

    @Test
    fun returningFromSettings_followsNewValues_keepsTypedOnes_andDoesNotOverwriteOnSave() = runTest {
        val settingsRepo = FakeOnboardingStoreSettingsRepository()
        val vm = buildViewModel(settingsRepo = settingsRepo)
        advanceUntilIdle()
        vm.selectStep(OnboardingWizardStep.OUTLET_AND_RECEIPT)
        vm.onPhoneChanged("0899")

        // Diubah lewat Identitas toko sementara Panduan memulai masih terbuka di belakangnya.
        settingsRepo.current = settingsRepo.current.copy(
            storeName = "TB Baru",
            address = "Jl. Baru 1",
            phone = "0800",
            tenantName = "PT Baru",
        )
        vm.refreshOnReturn()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(OnboardingWizardStep.OUTLET_AND_RECEIPT, state.currentStep)
        assertEquals("TB Baru", state.storeNameInput)
        assertEquals("Jl. Baru 1", state.addressInput)
        assertEquals("0899", state.phoneInput)
        assertEquals("PT Baru", state.tenantNameInput)
        assertEquals("PT Baru", state.baselineTenantName)

        vm.saveOutletAndAdvance()
        advanceUntilIdle()
        assertEquals("TB Baru", settingsRepo.current.storeName)
        assertEquals("Jl. Baru 1", settingsRepo.current.address)
        assertEquals("0899", settingsRepo.current.phone)
    }

    private fun buildViewModel(
        onboardingRepo: OnboardingRepository = FakeOnboardingRepository(),
        settingsRepo: StoreSettingsRepository = FakeOnboardingStoreSettingsRepository(),
        userRepo: UserRepository = FakeOnboardingUserRepository(),
        terminalRepo: TerminalRepository = FakeOnboardingTerminalRepository(),
    ) = OwnerOnboardingViewModel(
        onboardingRepository = onboardingRepo,
        storeSettingsRepository = settingsRepo,
        userRepository = userRepo,
        terminalRepository = terminalRepo,
        tenantIdProvider = { "ten-1" },
        deviceIdProvider = { "android-owner-1" },
    )

    private class FakeOnboardingRepository : OnboardingRepository {
        override suspend fun getStatus(): RepositoryResult<OnboardingStatus> =
            RepositoryResult.Success(
                OnboardingStatus(
                    ready = false,
                    completedRequired = 1,
                    totalRequired = 4,
                    items = listOf(
                        OnboardingChecklistItem(OnboardingItemKey.OUTLET_IDENTITY, done = true, required = true, detail = "TB Maju"),
                        OnboardingChecklistItem(OnboardingItemKey.HAS_TERMINAL, done = false, required = true, detail = "Belum ada"),
                    ),
                )
            )
    }

    private class FakeOnboardingStoreSettingsRepository : StoreSettingsRepository {
        var current = StoreSettings(
            id = "out-1",
            storeName = "TB Maju Pusat",
            tenantName = "PT Maju",
            tenantCode = "MAJU",
            timezone = "Asia/Jakarta",
            outletId = "out-1",
            outletCode = "01",
            taxEnabled = true,
            taxRate = BigDecimal("11"),
        )

        override suspend fun getStoreSettings(): RepositoryResult<StoreSettings> =
            RepositoryResult.Success(current)

        override suspend fun updateStoreSettings(command: UpdateStoreSettingsCommand): RepositoryResult<StoreSettings> {
            current = current.copy(
                storeName = command.storeName ?: current.storeName,
                address = command.address ?: current.address,
                phone = command.phone ?: current.phone,
                receiptHeader = command.receiptHeader ?: current.receiptHeader,
                receiptFooter = command.receiptFooter ?: current.receiptFooter,
                taxEnabled = command.taxEnabled ?: current.taxEnabled,
                taxRate = command.taxRate ?: current.taxRate,
            )
            return RepositoryResult.Success(current)
        }

        override suspend fun updateTenantProfile(name: String): RepositoryResult<TenantProfile> {
            current = current.copy(tenantName = name)
            return RepositoryResult.Success(
                TenantProfile("ten-1", "MAJU", name, "Asia/Jakarta", "ACTIVE")
            )
        }
    }

    private class FakeOnboardingUserRepository : UserRepository {
        var lastCreatedCommand: CreateUserCommand? = null

        override suspend fun getUsers(page: Int, limit: Int, search: String?): RepositoryResult<UserPage> =
            RepositoryResult.Success(UserPage(emptyList(), 0L, 1, limit, 1))

        override suspend fun getUserById(userId: String): RepositoryResult<ManagedUser?> =
            RepositoryResult.Success(null)

        override suspend fun getRoles(): RepositoryResult<List<UserRole>> =
            RepositoryResult.Success(listOf(UserRole("KASIR", "KASIR")))

        override suspend fun getOutlets(): RepositoryResult<List<OutletOption>> =
            RepositoryResult.Success(listOf(OutletOption("out-1", "01", "Outlet Pusat")))

        override suspend fun createUser(command: CreateUserCommand): RepositoryResult<ManagedUser> {
            lastCreatedCommand = command
            return RepositoryResult.Success(
                ManagedUser(
                    id = "mbr-kasir-1",
                    name = command.name,
                    email = command.email,
                    username = command.username,
                    roleId = "KASIR",
                    roleName = "KASIR",
                    isActive = true,
                    lastLogin = null,
                    createdAt = "2026-12-14T00:00:00Z",
                )
            )
        }

        override suspend fun updateUser(userId: String, command: UpdateUserCommand): RepositoryResult<ManagedUser> =
            error("unused")

        override suspend fun deactivateUser(userId: String): RepositoryResult<Unit> = error("unused")
    }

    private class FakeOnboardingTerminalRepository(
        private var terminals: MutableList<PosTerminalDto> = mutableListOf(),
        private var nextRegisterError: RepositoryResult.Error? = null,
        private val terminalsOnRefresh: MutableList<PosTerminalDto>? = null,
    ) : TerminalRepository {
        private var calls = 0

        override suspend fun getTerminals(): RepositoryResult<List<PosTerminalDto>> {
            calls++
            val list = if (calls > 1 && terminalsOnRefresh != null) terminalsOnRefresh else terminals
            return RepositoryResult.Success(list.toList())
        }

        override suspend fun getMyTerminal(deviceId: String?): RepositoryResult<PosTerminalDto?> =
            RepositoryResult.Success(null)

        override suspend fun registerTerminal(
            terminalCode: String,
            label: String?,
            outletId: String?,
        ): RepositoryResult<PosTerminalDto> {
            nextRegisterError?.let { err ->
                nextRegisterError = null
                return err
            }
            val created = PosTerminalDto(
                id = "t-$terminalCode",
                terminalCode = terminalCode,
                deviceId = "android-owner-1",
                label = label.orEmpty(),
                isActive = true,
                outletId = outletId.orEmpty(),
            )
            terminals.add(created)
            return RepositoryResult.Success(created)
        }

        override suspend fun updateTerminal(
            terminalCode: String,
            label: String?,
            isActive: Boolean?,
        ): RepositoryResult<PosTerminalDto> = error("unused")

        override suspend fun reassignTerminal(
            terminalCode: String,
            deviceId: String?,
            label: String?,
        ): RepositoryResult<ReassignTerminalResponseDto> = error("unused")

        override suspend fun getDeviceHistory(
            terminalCode: String,
            page: Int,
            limit: Int,
        ): RepositoryResult<TerminalDeviceHistoryPage> = error("unused")
    }
}
