package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.RefundDisposition
import id.dagara.app.data.transactions.ReversalType

internal object NoReversalActions : ReversalActions {
    override fun open(type: ReversalType) = Unit
    override fun close() = Unit
    override fun setReason(value: String) = Unit
    override fun setDisposition(value: RefundDisposition) = Unit
    override fun setCashReady(value: Boolean) = Unit
    override fun submit() = Unit
    override fun onApprovalGranted(grant: ManagerApprovalGrant) = Unit
    override fun cancelApproval() = Unit
    override fun dismissDone() = Unit
    override fun openNote() = Unit
}
