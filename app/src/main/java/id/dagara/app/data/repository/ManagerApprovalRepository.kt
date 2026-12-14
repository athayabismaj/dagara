package id.dagara.app.data.repository

import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult

/** Implementasi online: [id.dagara.app.data.repository.v1.V1ManagerApprovalRepository]. */
interface ManagerApprovalRepository {
    suspend fun createApproval(
        command: CreateManagerApprovalCommand,
    ): NetworkResult<ApiResponse<ManagerApprovalGrant>>
}
