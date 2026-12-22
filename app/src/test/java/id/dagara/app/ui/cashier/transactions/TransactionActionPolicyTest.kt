package id.dagara.app.ui.cashier.transactions

import androidx.compose.ui.graphics.Color
import id.dagara.app.data.model.CashTransactionDetail
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.ui.salestransactions.buildReceiptShareText
import id.dagara.app.ui.salestransactions.getStatusBadgeStyle
import id.dagara.app.ui.theme.LightDagaraColors
import id.dagara.app.ui.transaksi.resolveSaleStatusDisplay
import java.math.BigDecimal
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionActionPolicyTest {
    @Test
    fun ownerCanVoidAndRefundDirectlyAndAdminHasNoAccess() {
        val ownerAccess = transactionActionAccess("OWNER", "LUNAS", "PENJUALAN")
        assertTrue(ownerAccess.canVoid)
        assertTrue(ownerAccess.canRefund)
        assertFalse(ownerAccess.requiresManagerApproval)

        val adminAccess = transactionActionAccess("ADMIN", "LUNAS", "PENJUALAN")
        assertFalse(adminAccess.canVoid)
        assertFalse(adminAccess.canRefund)
        assertFalse(adminAccess.requiresManagerApproval)
    }

    @Test
    fun cashierCanUseActionsOnlyWithManagerApproval() {
        val access = transactionActionAccess("KASIR", "LUNAS", "PENJUALAN")
        assertTrue(access.canVoid)
        assertTrue(access.canRefund)
        assertTrue(access.requiresManagerApproval)
    }

    @Test
    fun terminalStatusesHideInvalidActions() {
        val voided = transactionActionAccess("OWNER", "VOIDED", "PENJUALAN")
        val refunded = transactionActionAccess("KASIR", "REFUNDED", "PENJUALAN")
        assertFalse(voided.canRefund)
        assertFalse(refunded.canVoid)
        assertFalse(refunded.canRefund)
    }

    @Test
    fun approvalMustMatchActionAndTransaction() {
        val transaction = transaction()
        assertNotNull(
            validateActionApproval(
                ManagerApprovalAction.VOID_TRANSACTION,
                transaction,
                grant(ManagerApprovalAction.REFUND_TRANSACTION, transaction.id),
            ),
        )
        assertNotNull(
            validateActionApproval(
                ManagerApprovalAction.VOID_TRANSACTION,
                transaction,
                grant(ManagerApprovalAction.VOID_TRANSACTION, "other-transaction"),
            ),
        )
        assertNull(
            validateActionApproval(
                ManagerApprovalAction.VOID_TRANSACTION,
                transaction,
                grant(ManagerApprovalAction.VOID_TRANSACTION, transaction.id),
            ),
        )
    }

    @Test
    fun expiredApprovalRequiresNewApproval() {
        assertTrue(requiresNewActionApproval("MANAGER_APPROVAL_EXPIRED"))
        assertTrue(requiresNewActionApproval("MANAGER_APPROVAL_RESOURCE_MISMATCH"))
        assertTrue(requiresNewActionApproval("MANAGER_APPROVAL_NOT_FOUND"))
        assertFalse(requiresNewActionApproval("TRANSACTION_ALREADY_FINAL"))
    }

    @Test
    fun alreadyFinalIsDecidedByCodeAndDetailsStatusNotMessageText() {
        val voided = buildJsonObject { put("status", JsonPrimitive("VOIDED")) }
        val refunded = buildJsonObject { put("status", JsonPrimitive("REFUNDED")) }
        assertTrue(isTransactionAlreadyVoidedError("TRANSACTION_ALREADY_FINAL", voided))
        assertFalse(isTransactionAlreadyVoidedError("TRANSACTION_ALREADY_FINAL", refunded))
        assertTrue(isTransactionAlreadyRefundedError("TRANSACTION_ALREADY_FINAL", refunded))
        assertFalse(isTransactionAlreadyRefundedError("TRANSACTION_ALREADY_FINAL", null))
        // Kode lain dengan teks "sudah dibatalkan" tidak boleh dianggap final.
        assertFalse(isTransactionAlreadyVoidedError("VALIDATION_ERROR", null))
        assertTrue(isTransactionActionIdempotencyConflictError("IDEMPOTENCY_KEY_REUSED"))
        assertFalse(isTransactionActionIdempotencyConflictError("VALIDATION_ERROR"))
    }

    @Test
    fun v1BusinessCodesHaveSpecificMessages() {
        assertTrue(transactionActionErrorMessage("VOID_REQUIRES_OWNER", "x").contains("pemilik"))
        assertTrue(transactionActionErrorMessage("TRANSACTION_HAS_RECEIVABLE_PAYMENTS", "x").contains("piutang"))
        assertTrue(transactionActionErrorMessage("SESSION_NOT_OPEN", "x").contains("sesi kas"))
        assertEquals("fallback", transactionActionErrorMessage("SOMETHING_NEW", "fallback"))
        assertTrue(isAmbiguousTransactionActionError("STOCK_VERSION_CONFLICT"))
    }

    @Test
    fun refundedStatusUsesRefundBadgeColorAndShareText() {
        val display = resolveSaleStatusDisplay("refunded", LightDagaraColors)
        assertEquals("Direfund", display.label)
        assertEquals(LightDagaraColors.merah, display.color)
        assertTrue(display.isStruckThrough)
        val badge = getStatusBadgeStyle("refunded", BigDecimal.ZERO)
        assertTrue(badge.label == "REFUND")
        val shareText = buildReceiptShareText(transaction().copy(status = "REFUNDED"))
        assertTrue(shareText.contains("Status    : REFUND"))
        assertFalse(shareText.contains("Status    : LUNAS"))
    }

    private fun transaction() = CashTransactionDetail(
        id = "transaction-1",
        receiptId = "TRX-1",
        sessionId = "session-1",
        customerId = null,
        customerName = null,
        type = "PENJUALAN",
        status = "LUNAS",
        total = BigDecimal("100000"),
        paidAmount = BigDecimal("100000"),
        amountTendered = BigDecimal("100000"),
        changeAmount = BigDecimal.ZERO,
        createdAt = "2026-09-01T00:00:00Z",
        items = emptyList(),
    )

    private fun grant(action: ManagerApprovalAction, resourceId: String) = ManagerApprovalGrant(
        approvalId = "approval-1",
        action = action,
        resourceType = ManagerApprovalResourceType.TRANSACTION,
        resourceId = resourceId,
        status = ManagerApprovalStatus.APPROVED,
        createdAt = "2026-09-01T00:00:00Z",
        expiresAt = "2026-09-01T00:05:00Z",
    )

    @Test
    fun v1SaleType_isEligibleForVoidAndRefund_expenseIsNot() {
        val kasir = transactionActionAccess("KASIR", "PAID", "SALE")
        assertTrue(kasir.canVoid)
        assertTrue(kasir.canRefund)
        assertTrue(kasir.requiresManagerApproval)
        assertFalse(transactionActionAccess("KASIR", "PAID", "EXPENSE").canVoid)
        assertFalse(transactionActionAccess("OWNER", "VOIDED", "SALE").canRefund)
    }
}
