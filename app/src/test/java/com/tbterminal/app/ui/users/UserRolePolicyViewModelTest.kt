package com.tbterminal.app.ui.users

import com.tbterminal.app.data.model.CreateUserCommand
import com.tbterminal.app.data.model.ManagedUser
import com.tbterminal.app.data.model.UpdateUserCommand
import com.tbterminal.app.data.model.UserPage
import com.tbterminal.app.data.model.UserRole
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.UserRepository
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UserRolePolicyViewModelTest {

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
    fun `addUserViewModel filters out ADMIN and OWNER from server roles`() = runTest {
        val repo = FakeRoleUserRepository(
            roles = listOf(
                UserRole(id = "r-owner", name = "OWNER"),
                UserRole(id = "r-admin", name = "ADMIN"),
                UserRole(id = "r-kasir", name = "KASIR"),
            ),
            users = emptyList(),
        )

        val vm = AddUserViewModel(repo)
        advanceUntilIdle()

        val roleNames = vm.uiState.value.roles.map { it.name.uppercase() }
        assertEquals(listOf("KASIR"), roleNames)
        assertEquals("r-kasir", vm.uiState.value.selectedRoleId)
        assertFalse(vm.uiState.value.isLoadingRoles)
    }

    @Test
    fun `editUserViewModel filters out ADMIN role while allowing legacy admin user reassignment to KASIR`() = runTest {
        val legacyAdmin = ManagedUser(
            id = "u-legacy-admin",
            name = "Andi Legacy",
            email = "andi@toko.id",
            username = "andi.admin",
            roleId = "r-admin",
            roleName = "ADMIN",
            isActive = true,
            lastLogin = null,
            createdAt = "2026-01-01T00:00:00Z",
        )
        val repo = FakeRoleUserRepository(
            roles = listOf(
                UserRole(id = "r-owner", name = "OWNER"),
                UserRole(id = "r-admin", name = "ADMIN"),
                UserRole(id = "r-kasir", name = "KASIR"),
            ),
            users = listOf(legacyAdmin),
        )

        val vm = EditUserViewModel(repo)
        vm.load(legacyAdmin.id)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(listOf("KASIR"), state.roles.map { it.name.uppercase() })
        assertEquals("r-kasir", state.selectedRoleId)
        assertEquals("Andi Legacy", state.fullName)
    }

    private class FakeRoleUserRepository(
        private val roles: List<UserRole>,
        private val users: List<ManagedUser>,
    ) : UserRepository {
        override suspend fun getUsers(page: Int, limit: Int, search: String?): RepositoryResult<UserPage> =
            RepositoryResult.Success(UserPage(users, users.size.toLong(), 1, limit, 1))

        override suspend fun getUserById(userId: String): RepositoryResult<ManagedUser?> =
            RepositoryResult.Success(users.firstOrNull { it.id == userId })

        override suspend fun getRoles(): RepositoryResult<List<UserRole>> =
            RepositoryResult.Success(roles)

        override suspend fun createUser(command: CreateUserCommand): RepositoryResult<ManagedUser> =
            RepositoryResult.Error(code = "ERR", message = "unused")

        override suspend fun updateUser(userId: String, command: UpdateUserCommand): RepositoryResult<ManagedUser> =
            RepositoryResult.Error(code = "ERR", message = "unused")

        override suspend fun deactivateUser(userId: String): RepositoryResult<Unit> =
            RepositoryResult.Success(Unit)
    }
}
