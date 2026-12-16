package id.dagara.app.ui.users

import id.dagara.app.data.model.CreateUserCommand
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.UpdateUserCommand
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.model.UserRole
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UserDetailViewModelTest {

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
    fun loadDetail_findsNonOwnerUserIncludingInactive() = runTest {
        val repo = FakeDetailUserRepository(
            users = listOf(sampleManagedUser(id = "u1", isActive = false))
        )

        val viewModel = UserDetailViewModel(repo, "u1")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals("Andi Pratama", state.staff?.name)
        assertEquals(StaffStatus.Inactive, state.staff?.status)
    }

    @Test
    fun loadDetail_whenUserIsOwnerOrMissing_setsNotFoundError() = runTest {
        val repo = FakeDetailUserRepository(
            users = listOf(sampleManagedUser(id = "owner-1", roleName = "OWNER"))
        )

        val viewModel = UserDetailViewModel(repo, "owner-1")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals("Pengguna tidak ditemukan.", viewModel.uiState.value.errorMessage)
    }

    @Test
    fun deactivateActivateAndUndo_updatesStatusCorrectly() = runTest {
        val repo = FakeDetailUserRepository(
            users = listOf(sampleManagedUser(id = "u1", isActive = true))
        )
        val viewModel = UserDetailViewModel(repo, "u1")
        advanceUntilIdle()

        viewModel.deactivate()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isDeactivated)
        assertEquals(StaffStatus.Inactive, viewModel.uiState.value.staff?.status)

        viewModel.resetDeactivatedState()
        viewModel.activate()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isReactivated)
        assertEquals(StaffStatus.Active, viewModel.uiState.value.staff?.status)

        viewModel.undoActivate()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isReactivated)
        assertFalse(viewModel.uiState.value.isDeactivated)
        assertEquals(StaffStatus.Inactive, viewModel.uiState.value.staff?.status)
    }

    @Test
    fun activate_whenHttp404_setsNotFoundFlag() = runTest {
        val repo = FakeDetailUserRepository(
            users = listOf(sampleManagedUser(id = "u1", isActive = false)),
            updateResult = RepositoryResult.Error(code = "HTTP_404", message = "Pengguna tidak ditemukan.")
        )
        val viewModel = UserDetailViewModel(repo, "u1")
        advanceUntilIdle()

        viewModel.activate()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isNotFoundError)
        assertEquals("Pengguna tidak ditemukan.", viewModel.uiState.value.actionErrorMessage)
    }

    @Test
    fun changePasswordAndPin_updatesStaffAndSetsSuccessMessage() = runTest {
        val repo = FakeDetailUserRepository(
            users = listOf(sampleManagedUser(id = "u1", isActive = true))
        )
        val viewModel = UserDetailViewModel(repo, "u1")
        advanceUntilIdle()

        viewModel.changePassword("barokah25", "barokah25")
        advanceUntilIdle()
        assertEquals("Kata sandi berhasil diperbarui", viewModel.uiState.value.credentialSuccessMessage)
        assertEquals("barokah25", repo.lastResetPassword)

        viewModel.clearCredentialMessages()
        viewModel.changePassword("1234567", "1234567")
        assertNotNull(viewModel.uiState.value.credentialErrorMessage)

        viewModel.clearCredentialMessages()
        viewModel.changePassword("a".repeat(73), "a".repeat(73))
        assertNotNull(viewModel.uiState.value.credentialErrorMessage)

        viewModel.clearCredentialMessages()
        viewModel.changePin("1234", "1234")
        assertNotNull(viewModel.uiState.value.credentialErrorMessage)
        assertNull(repo.lastResetPin)

        viewModel.clearCredentialMessages()
        viewModel.changePin("111111", "111111")
        assertEquals("PIN terlalu mudah ditebak. Pilih yang lain.", viewModel.uiState.value.credentialErrorMessage)
        assertNull(repo.lastResetPin)

        viewModel.clearCredentialMessages()
        viewModel.changePin("357924", "357924")
        advanceUntilIdle()
        assertEquals("PIN transaksi berhasil diperbarui", viewModel.uiState.value.credentialSuccessMessage)
        assertEquals("357924", repo.lastResetPin)
    }

    private fun sampleManagedUser(
        id: String,
        roleName: String = "KASIR",
        isActive: Boolean = true
    ) = ManagedUser(
        id = id,
        name = "Andi Pratama",
        email = "andi@toko.id",
        username = "andi.kasir",
        roleId = "r-kasir",
        roleName = roleName,
        isActive = isActive,
        lastLogin = null,
        createdAt = "2026-01-01T00:00:00Z"
    )

    private class FakeDetailUserRepository(
        private val users: List<ManagedUser>,
        private val updateResult: RepositoryResult<ManagedUser>? = null
    ) : UserRepository {
        var lastCommand: UpdateUserCommand? = null
            private set
        var lastResetPassword: String? = null
            private set
        var lastResetPin: String? = null
            private set

        override suspend fun getUsers(
            page: Int,
            limit: Int,
            search: String?
        ): RepositoryResult<UserPage> =
            RepositoryResult.Success(UserPage(users, users.size.toLong(), 1, limit, 1))

        override suspend fun getUserById(userId: String): RepositoryResult<ManagedUser?> =
            RepositoryResult.Success(users.firstOrNull { it.id == userId })

        override suspend fun getRoles(): RepositoryResult<List<UserRole>> =
            RepositoryResult.Success(emptyList())

        override suspend fun createUser(command: CreateUserCommand): RepositoryResult<ManagedUser> =
            RepositoryResult.Error(code = "ERR", message = "Not implemented")

        override suspend fun updateUser(
            userId: String,
            command: UpdateUserCommand
        ): RepositoryResult<ManagedUser> {
            lastCommand = command
            updateResult?.let { return it }
            val existing = users.first { it.id == userId }
            return RepositoryResult.Success(
                existing.copy(
                    name = command.name,
                    username = command.username,
                    email = command.email,
                    roleId = command.roleId,
                    isActive = command.isActive
                )
            )
        }

        override suspend fun deactivateUser(userId: String): RepositoryResult<Unit> =
            RepositoryResult.Success(Unit)

        override suspend fun resetMemberPassword(userId: String, newPassword: String): RepositoryResult<Unit> {
            lastResetPassword = newPassword
            return RepositoryResult.Success(Unit)
        }

        override suspend fun resetMemberPin(userId: String, newPin: String): RepositoryResult<Unit> {
            lastResetPin = newPin
            return RepositoryResult.Success(Unit)
        }
    }
}
