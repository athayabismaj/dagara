package id.dagara.app.data.repository

import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult

/** Implementasi online: [id.dagara.app.data.repository.v1.V1ManagerApprovalRepository]. */
interface ManagerApprovalRepository {
    /** Pemilik aktif yang bisa menyetujui. Server hanya mengirim nama, tanpa email atau nomor HP. */
    suspend fun approvers(): NetworkResult<List<ApproverOption>>

    suspend fun createApproval(
        command: CreateManagerApprovalCommand,
    ): NetworkResult<ApiResponse<ManagerApprovalGrant>>
}

data class ApproverOption(val membershipId: String, val name: String)
