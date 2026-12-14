package id.dagara.app.data.repository

import id.dagara.app.data.model.CheckoutPreview
import id.dagara.app.data.model.CheckoutPreviewCommand
import id.dagara.app.data.model.CheckoutReceipt
import id.dagara.app.data.model.CheckoutSubmitCommand

/** Implementasi online: [id.dagara.app.data.repository.v1.V1CheckoutRepository] (`/api/v1/sales/checkout`). */
interface CheckoutRepository {
    suspend fun previewCheckout(command: CheckoutPreviewCommand): RepositoryResult<CheckoutPreview>
    suspend fun submitCheckout(command: CheckoutSubmitCommand): RepositoryResult<CheckoutReceipt>
}
