package com.tbterminal.app.data.repository

import com.tbterminal.app.data.model.CreateUserCommand
import com.tbterminal.app.data.model.ManagedUser
import com.tbterminal.app.data.model.OutletOption
import com.tbterminal.app.data.model.UpdateUserCommand
import com.tbterminal.app.data.model.UserPage
import com.tbterminal.app.data.model.UserRole
import com.tbterminal.app.data.remote.dto.DeviceSessionDto

interface UserRepository {
    suspend fun getUsers(
        page: Int = 1,
        limit: Int = 100,
        search: String? = null
    ): RepositoryResult<UserPage>

    suspend fun getUserById(userId: String): RepositoryResult<ManagedUser?>

    suspend fun getRoles(): RepositoryResult<List<UserRole>>

    suspend fun getOutlets(): RepositoryResult<List<OutletOption>> =
        RepositoryResult.Success(emptyList())

    suspend fun createUser(command: CreateUserCommand): RepositoryResult<ManagedUser>

    suspend fun updateUser(
        userId: String,
        command: UpdateUserCommand
    ): RepositoryResult<ManagedUser>

    suspend fun deactivateUser(userId: String): RepositoryResult<Unit>

    suspend fun resetMemberPassword(
        userId: String,
        newPassword: String
    ): RepositoryResult<Unit> = RepositoryResult.Error("UNSUPPORTED", "Reset password tidak didukung.")

    suspend fun resetMemberPin(
        userId: String,
        newPin: String
    ): RepositoryResult<Unit> = RepositoryResult.Error("UNSUPPORTED", "Reset PIN tidak didukung.")

    suspend fun getMemberSessions(userId: String): RepositoryResult<List<DeviceSessionDto>> =
        RepositoryResult.Success(emptyList())

    suspend fun revokeMemberSession(
        userId: String,
        familyId: String
    ): RepositoryResult<Unit> = RepositoryResult.Error("UNSUPPORTED", "Cabut sesi tidak didukung.")

    fun currentSessionUserId(): String? = null

    fun currentSessionMembershipId(): String? = null
}
