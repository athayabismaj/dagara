package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CreateUserCommand
import id.dagara.app.data.model.ManagedUser
import id.dagara.app.data.model.OutletOption
import id.dagara.app.data.model.UpdateUserCommand
import id.dagara.app.data.model.UserPage
import id.dagara.app.data.model.UserRole
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.remote.dto.DeviceSessionDto
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CreateMemberV1RequestDto
import id.dagara.app.data.remote.v1.MemberV1Dto
import id.dagara.app.data.remote.v1.MembersV1Api
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.ResetMemberPasswordV1RequestDto
import id.dagara.app.data.remote.v1.ResetMemberPinV1RequestDto
import id.dagara.app.data.remote.v1.UpdateMemberV1RequestDto
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.UserRepository
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.session.SessionManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class V1MemberRepository(
    private val membersApiProvider: () -> MembersV1Api,
    private val outletApiProvider: () -> OutletV1Api,
    private val sessionManager: SessionManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : UserRepository {

    private val membersApi: MembersV1Api
        get() = membersApiProvider()

    private val outletApi: OutletV1Api
        get() = outletApiProvider()

    override fun currentSessionUserId(): String? = sessionManager.readSessionUser()?.userId

    override fun currentSessionMembershipId(): String? = sessionManager.readSessionUser()?.membershipId

    override suspend fun getUsers(
        page: Int,
        limit: Int,
        search: String?,
    ): RepositoryResult<UserPage> = withContext(ioDispatcher) {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, MAX_PAGE_LIMIT)
        val normalizedSearch = search?.trim()?.takeIf { it.isNotEmpty() }
        safeApiCall {
            membersApi.listMembers(
                page = safePage,
                limit = safeLimit,
                search = normalizedSearch,
            )
        }.mapMemberError("Gagal memuat daftar pengguna.") { envelope ->
            val items = envelope.data ?: return@mapMemberError RepositoryResult.Error(
                code = "MEMBERS_FAILED",
                message = "Gagal memuat daftar pengguna.",
            )
            val meta = envelope.paginationMeta()
            val mapped = items.map { it.toManagedUser() }
            val resolvedTotal = meta?.total ?: mapped.size.toLong()
            val resolvedLimit = meta?.limit?.takeIf { it > 0 } ?: safeLimit
            val resolvedTotalPages = meta?.totalPages?.takeIf { it > 0 }
                ?: if (resolvedTotal == 0L) 1 else ((resolvedTotal + resolvedLimit - 1) / resolvedLimit).toInt()
            RepositoryResult.Success(
                UserPage(
                    data = mapped,
                    total = resolvedTotal,
                    page = meta?.page?.takeIf { it > 0 } ?: safePage,
                    limit = resolvedLimit,
                    totalPages = resolvedTotalPages,
                )
            )
        }
    }

    override suspend fun getUserById(userId: String): RepositoryResult<ManagedUser?> =
        withContext(ioDispatcher) {
            val cleanedId = userId.trim()
            if (cleanedId.isEmpty()) {
                return@withContext RepositoryResult.Error(
                    code = CODE_HTTP_404,
                    message = "Pengguna tidak ditemukan.",
                    httpStatus = 404,
                )
            }
            safeApiCall { membersApi.getMember(cleanedId) }
                .mapMemberError("Data pengguna gagal dimuat.") { envelope ->
                    val dto = envelope.data ?: return@mapMemberError RepositoryResult.Error(
                        code = CODE_HTTP_404,
                        message = "Pengguna tidak ditemukan.",
                        httpStatus = 404,
                    )
                    RepositoryResult.Success(dto.toManagedUser())
                }
        }

    override suspend fun getRoles(): RepositoryResult<List<UserRole>> =
        RepositoryResult.Success(FIXED_V1_ROLES)

    override suspend fun getOutlets(): RepositoryResult<List<OutletOption>> = withContext(ioDispatcher) {
        safeApiCall { outletApi.listOutlets() }.mapMemberError("Daftar outlet gagal dimuat.") { envelope ->
            val outlets = envelope.data ?: return@mapMemberError RepositoryResult.Error(
                code = "OUTLETS_FAILED",
                message = "Daftar outlet gagal dimuat.",
            )
            RepositoryResult.Success(
                outlets
                    .filter { it.isActive }
                    .map { dto ->
                        OutletOption(
                            id = dto.id,
                            name = dto.name,
                            code = dto.code,
                        )
                    }
            )
        }
    }

    override suspend fun createUser(command: CreateUserCommand): RepositoryResult<ManagedUser> =
        withContext(ioDispatcher) {
            val normalizedRole = normalizeMemberRole(command.roleId)
            val request = CreateMemberV1RequestDto(
                name = command.name.trim(),
                email = command.email?.trim()?.takeIf { it.isNotEmpty() },
                username = command.username.trim().takeIf { it.isNotEmpty() },
                password = command.password,
                pin = command.pin,
                role = normalizedRole,
                outletId = command.outletId?.trim()?.takeIf { it.isNotEmpty() },
            )
            safeApiCall { membersApi.createMember(request) }
                .mapMemberError("Anggota baru gagal disimpan.") { envelope ->
                    val dto = envelope.data ?: return@mapMemberError RepositoryResult.Error(
                        code = "CREATE_MEMBER_FAILED",
                        message = "Data anggota hasil penyimpanan kosong.",
                    )
                    RepositoryResult.Success(dto.toManagedUser())
                }
        }

    override suspend fun updateUser(
        userId: String,
        command: UpdateUserCommand,
    ): RepositoryResult<ManagedUser> = withContext(ioDispatcher) {
        if (!command.isActive && isSelfMemberId(userId)) {
            return@withContext RepositoryResult.Error(
                code = CODE_SELF_DEACTIVATE_FORBIDDEN,
                message = MSG_SELF_DEACTIVATE_FORBIDDEN,
            )
        }

        val normalizedRole = normalizeMemberRole(command.roleId)
        val status = if (command.isActive) STATUS_ACTIVE else STATUS_DISABLED
        val request = UpdateMemberV1RequestDto(
            name = command.name.trim(),
            role = normalizedRole,
            status = status,
            username = command.username.trim().takeIf { it.isNotEmpty() },
            email = command.email?.trim()?.takeIf { it.isNotEmpty() },
            outletId = command.outletId?.trim()?.takeIf { it.isNotEmpty() },
        )

        val updated = when (
            val updateResult = safeApiCall { membersApi.updateMember(userId, request) }
                .mapMemberError("Data anggota gagal diperbarui.") { envelope ->
                    val dto = envelope.data ?: return@mapMemberError RepositoryResult.Error(
                        code = "UPDATE_MEMBER_FAILED",
                        message = "Data anggota hasil pembaruan kosong.",
                    )
                    RepositoryResult.Success(dto.toManagedUser())
                }
        ) {
            is RepositoryResult.Success -> updateResult.data
            is RepositoryResult.Error -> return@withContext updateResult
            is RepositoryResult.Exception -> return@withContext updateResult
        }

        val newPassword = command.newPassword?.takeIf { it.isNotBlank() }
        if (newPassword != null) {
            when (val pwResult = resetMemberPassword(userId, newPassword)) {
                is RepositoryResult.Error -> return@withContext pwResult
                is RepositoryResult.Exception -> return@withContext pwResult
                is RepositoryResult.Success -> Unit
            }
        }

        val newPin = command.newPin?.takeIf { it.isNotBlank() }
        if (newPin != null) {
            when (val pinResult = resetMemberPin(userId, newPin)) {
                is RepositoryResult.Error -> return@withContext pinResult
                is RepositoryResult.Exception -> return@withContext pinResult
                is RepositoryResult.Success -> Unit
            }
        }

        RepositoryResult.Success(updated)
    }

    override suspend fun deactivateUser(userId: String): RepositoryResult<Unit> =
        withContext(ioDispatcher) {
            if (isSelfMemberId(userId)) {
                return@withContext RepositoryResult.Error(
                    code = CODE_SELF_DEACTIVATE_FORBIDDEN,
                    message = MSG_SELF_DEACTIVATE_FORBIDDEN,
                )
            }

            val existing = safeApiCall { membersApi.getMember(userId.trim()) }
                .mapMemberError("Data anggota gagal dimuat.") { envelope ->
                    val dto = envelope.data ?: return@mapMemberError RepositoryResult.Error(
                        code = CODE_HTTP_404,
                        message = "Pengguna tidak ditemukan.",
                        httpStatus = 404,
                    )
                    RepositoryResult.Success(dto)
                }
            when (existing) {
                is RepositoryResult.Error -> return@withContext existing
                is RepositoryResult.Exception -> return@withContext existing
                is RepositoryResult.Success -> {
                    val member = existing.data
                    if (isSelfMemberId(member.id, member.userId)) {
                        return@withContext RepositoryResult.Error(
                            code = CODE_SELF_DEACTIVATE_FORBIDDEN,
                            message = MSG_SELF_DEACTIVATE_FORBIDDEN,
                        )
                    }
                    val request = UpdateMemberV1RequestDto(
                        name = member.name,
                        role = normalizeMemberRole(member.role),
                        status = STATUS_DISABLED,
                        username = member.username?.takeIf { it.isNotBlank() },
                        email = member.email?.takeIf { it.isNotBlank() },
                        outletId = (member.outlet?.id ?: member.outletId)?.takeIf { it.isNotBlank() },
                    )
                    safeApiCall { membersApi.updateMember(member.id, request) }
                        .mapMemberError("Anggota gagal dinonaktifkan.") {
                            RepositoryResult.Success(Unit)
                        }
                }
            }
        }

    override suspend fun resetMemberPassword(
        userId: String,
        newPassword: String,
    ): RepositoryResult<Unit> = withContext(ioDispatcher) {
        safeApiCall {
            membersApi.resetMemberPassword(
                id = userId,
                request = ResetMemberPasswordV1RequestDto(newPassword = newPassword),
            )
        }.mapMemberError("Kata sandi anggota gagal direset.") {
            RepositoryResult.Success(Unit)
        }
    }

    override suspend fun resetMemberPin(
        userId: String,
        newPin: String,
    ): RepositoryResult<Unit> = withContext(ioDispatcher) {
        safeApiCall {
            membersApi.resetMemberPin(
                id = userId,
                request = ResetMemberPinV1RequestDto(newPin = newPin),
            )
        }.mapMemberError("PIN transaksi anggota gagal direset.") {
            RepositoryResult.Success(Unit)
        }
    }

    override suspend fun getMemberSessions(userId: String): RepositoryResult<List<DeviceSessionDto>> =
        withContext(ioDispatcher) {
            safeApiCall { membersApi.listMemberSessions(userId) }
                .mapMemberError("Daftar HP pengguna ini belum bisa dimuat.") { envelope ->
                    RepositoryResult.Success(envelope.data.orEmpty())
                }
        }

    override suspend fun revokeMemberSession(
        userId: String,
        familyId: String,
    ): RepositoryResult<Unit> = withContext(ioDispatcher) {
        safeApiCall { membersApi.revokeMemberSession(id = userId, familyId = familyId) }
            .mapMemberError("HP itu belum berhasil dikeluarkan. Coba lagi.") {
                RepositoryResult.Success(Unit)
            }
    }

    private fun isSelfMemberId(
        memberId: String,
        targetUserId: String? = null,
    ): Boolean {
        val current = sessionManager.readSessionUser() ?: return false
        val selfMembershipId = current.membershipId?.trim()?.takeIf { it.isNotEmpty() }
        val selfUserId = current.userId?.trim()?.takeIf { it.isNotEmpty() }
        return (selfMembershipId != null && selfMembershipId == memberId) ||
            (selfUserId != null && selfUserId == memberId) ||
            (!targetUserId.isNullOrBlank() && selfUserId != null && selfUserId == targetUserId)
    }

    private inline fun <T, R> NetworkResult<ApiEnvelope<T>>.mapMemberError(
        fallbackMessage: String,
        transform: (ApiEnvelope<T>) -> RepositoryResult<R>,
    ): RepositoryResult<R> {
        return when (val mapped = toRepositoryResult(transform)) {
            is RepositoryResult.Error -> mapGoMemberError(mapped, fallbackMessage)
            else -> mapped
        }
    }

    private fun mapGoMemberError(
        error: RepositoryResult.Error,
        fallbackMessage: String,
    ): RepositoryResult.Error {
        val upperCode = error.code.trim().uppercase()
        if (error.httpStatus == 404 || upperCode == "NOT_FOUND" || upperCode == "MEMBER_NOT_FOUND") {
            return error.copy(
                code = CODE_HTTP_404,
                message = "Pengguna tidak ditemukan.",
            )
        }
        val friendly = when (upperCode) {
            "SELF_DEACTIVATE_FORBIDDEN" -> MSG_SELF_DEACTIVATE_FORBIDDEN
            "LAST_OWNER_REQUIRED" -> "Harus ada minimal satu pemilik yang aktif."
            "USERNAME_TAKEN" -> "Nama pengguna sudah dipakai. Pilih yang lain."
            "EMAIL_TAKEN" -> "Email sudah terdaftar pada akun lain."
            "DEFAULT_CREDENTIAL_FORBIDDEN" -> "Kata sandi atau PIN terlalu lemah atau tidak diperbolehkan."
            ApiErrorCodes.PIN_TOO_WEAK -> UserFacingErrorMapper.message(code = ApiErrorCodes.PIN_TOO_WEAK)
            "PLAN_LIMIT_REACHED" -> error.message.ifBlank {
                "Paket langgananmu sudah penuh. Naikkan paket untuk menambah."
            }
            "OUTLET_NOT_FOUND" -> "Toko yang dipilih tidak ditemukan."
            "FORBIDDEN" -> error.message.ifBlank { "Akses ditolak. Hanya pemilik yang dapat melakukan tindakan ini." }
            else -> error.message.ifBlank { fallbackMessage }
        }
        return error.copy(message = friendly)
    }

    companion object {
        private const val MAX_PAGE_LIMIT = 100
        private const val ROLE_OWNER = "OWNER"
        private const val ROLE_KASIR = "KASIR"
        private const val STATUS_ACTIVE = "ACTIVE"
        private const val STATUS_DISABLED = "DISABLED"
        private const val CODE_SELF_DEACTIVATE_FORBIDDEN = "SELF_DEACTIVATE_FORBIDDEN"
        private const val MSG_SELF_DEACTIVATE_FORBIDDEN = "Pemilik tidak dapat menonaktifkan akun sendiri."
        private const val CODE_HTTP_404 = "HTTP_404"

        internal fun normalizeMemberRole(raw: String): String {
            return when (raw.trim().uppercase()) {
                ROLE_OWNER, "PEMILIK" -> ROLE_OWNER
                ROLE_KASIR, "CASHIER" -> ROLE_KASIR
                else -> ROLE_KASIR
            }
        }

        internal fun normalizeMemberStatus(raw: String): String {
            return when (raw.trim().uppercase()) {
                STATUS_DISABLED, "INACTIVE", "SUSPENDED" -> STATUS_DISABLED
                else -> STATUS_ACTIVE
            }
        }

        private val FIXED_V1_ROLES = listOf(
            UserRole(id = ROLE_OWNER, name = ROLE_OWNER),
            UserRole(id = ROLE_KASIR, name = ROLE_KASIR),
        )
    }
}

private fun MemberV1Dto.toManagedUser(): ManagedUser {
    val normalizedRole = role.trim().uppercase().ifBlank { "KASIR" }
    val normalizedStatus = status.trim().uppercase().ifBlank { "ACTIVE" }
    val active = normalizedStatus == "ACTIVE" && userActive
    return ManagedUser(
        id = id,
        roleId = normalizedRole,
        roleName = normalizedRole,
        name = name,
        username = username.orEmpty(),
        email = email,
        isActive = active,
        lastLogin = lastLoginAt,
        createdAt = createdAt,
        userId = userId,
        outletId = outlet?.id ?: outletId,
        outletName = outlet?.name ?: outletName,
        status = normalizedStatus,
    )
}
