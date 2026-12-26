package id.dagara.app.data.repository.v1

import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CheckoutV1Api
import id.dagara.app.data.remote.v1.CreateManagerApprovalRequestDto
import id.dagara.app.data.remote.v1.ManagerApprovalDto
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import java.util.Locale

/**
 * Persetujuan owner v1: `GET /sales/approvers` → pilih owner → `POST /sales/manager-approvals`
 * dengan `approverMembershipId` + PIN. Persetujuan diskon mengirim
 * pemilik yang dipilih; dialog pembatalan dan retur masih mencocokkan nama yang diketik, atau satu-satunya pemilik.
 * PIN hanya hidup di request ini dan tidak pernah dicatat (toString DTO menyamarkan PIN).
 */
class V1ManagerApprovalRepository(
    private val apiProvider: () -> CheckoutV1Api,
    private val deviceIdProvider: () -> String,
) : ManagerApprovalRepository {

    override suspend fun approvers(): NetworkResult<List<ApproverOption>> =
        when (val result = safeApiCall { apiProvider().listApprovers() }) {
            is NetworkResult.Success -> NetworkResult.Success(result.data.data.orEmpty().map { ApproverOption(it.membershipId, it.name) })
            is NetworkResult.Error -> result
            is NetworkResult.Exception -> result
        }

    override suspend fun createApproval(
        command: CreateManagerApprovalCommand,
    ): NetworkResult<ApiResponse<ManagerApprovalGrant>> {
        val membershipId = command.approverMembershipId ?: when (val result = approvers()) {
            is NetworkResult.Success -> selectApprover(result.data, command.approverUsername)?.membershipId
                ?: return NetworkResult.Error(code = APPROVER_NOT_FOUND, message = approverNotFoundMessage(result.data))
            is NetworkResult.Error -> return result
            is NetworkResult.Exception -> return result
        }
        val request = CreateManagerApprovalRequestDto(
            action = command.action.name,
            resourceType = command.resourceType.name,
            resourceId = command.resourceId,
            approverMembershipId = membershipId,
            approverPin = command.approverPin,
        )
        return when (val result = safeApiCall { apiProvider().createManagerApproval(request, deviceIdProvider()) }) {
            is NetworkResult.Success -> {
                val grant = result.data.data?.toGrant(approverRole = "OWNER")
                NetworkResult.Success(ApiResponse(success = grant != null, data = grant, message = if (grant == null) "Respons persetujuan kosong." else null))
            }
            is NetworkResult.Error -> result
            is NetworkResult.Exception -> result
        }
    }

    companion object {
        const val APPROVER_NOT_FOUND = "APPROVER_NOT_FOUND"

        fun selectApprover(approvers: List<ApproverOption>, typedName: String): ApproverOption? {
            val wanted = typedName.trim().lowercase(Locale.ROOT)
            val exact = approvers.firstOrNull { it.name.trim().lowercase(Locale.ROOT) == wanted }
            return exact ?: approvers.singleOrNull()
        }

        fun approverNotFoundMessage(approvers: List<ApproverOption>): String =
            if (approvers.isEmpty()) {
                "Belum ada owner aktif yang dapat memberi persetujuan."
            } else {
                "Nama owner tidak dikenali. Pilih salah satu: ${approvers.joinToString(", ") { it.name }}."
            }
    }
}

internal fun ManagerApprovalDto.toGrant(approverRole: String?): ManagerApprovalGrant? {
    val parsedAction = ManagerApprovalAction.entries.firstOrNull { it.name == action } ?: return null
    val parsedType = ManagerApprovalResourceType.entries.firstOrNull { it.name == resourceType } ?: return null
    val parsedStatus = ManagerApprovalStatus.entries.firstOrNull { it.name == status } ?: return null
    return ManagerApprovalGrant(
        approvalId = approvalId,
        action = parsedAction,
        resourceType = parsedType,
        resourceId = resourceId,
        status = parsedStatus,
        createdAt = createdAt,
        expiresAt = expiresAt,
        usedAt = usedAt,
        approverRole = approverRole,
    )
}
