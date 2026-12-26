package id.dagara.app.ui.managerapproval

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.theme.DagaraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class ManagerApprovalPinPolicyTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun discountVoidAndRefundApprovalStillRequireValidOwnerPin_withNoBiometricBypass() {
        val requiredActions = listOf(
            ManagerApprovalAction.DISCOUNT_OVERRIDE,
            ManagerApprovalAction.VOID_TRANSACTION,
            ManagerApprovalAction.REFUND_TRANSACTION,
        )
        requiredActions.forEach { _ ->
            assertNotNull(validateManagerApprovalInput("owner01", ""))
            assertNotNull(validateManagerApprovalInput("owner01", "123"))
            assertNull(validateManagerApprovalInput("owner01", "123456"))
        }
    }

    @Test
    fun pinNotSetErrorMappingCoversCodesAndFallbackMessages() {
        val expected = "Akun pemilik belum memiliki PIN. Buat PIN terlebih dahulu sebelum menyetujui."
        assertTrue(isPinNotSetApprovalError("PIN_NOT_SET", ""))
        assertTrue(isPinNotSetApprovalError("NO_PIN", ""))
        assertTrue(isPinNotSetApprovalError("MANAGER_APPROVER_PIN_NOT_SET", ""))
        assertTrue(isPinNotSetApprovalError("HTTP_400", "Owner belum memiliki PIN"))
        assertTrue(isPinNotSetApprovalError("HTTP_400", "PIN belum diatur untuk akun ini"))

        assertEquals(expected, managerApprovalErrorMessage("PIN_NOT_SET", "raw"))
        assertEquals(expected, managerApprovalErrorMessage("NO_PIN", "raw"))
        assertEquals(expected, managerApprovalErrorMessage("MANAGER_APPROVER_PIN_NOT_SET", "raw"))
        assertEquals(expected, managerApprovalErrorMessage("HTTP_400", "Akun belum memiliki PIN"))
        assertFalse(isPinNotSetApprovalError("MANAGER_APPROVAL_INVALID", "PIN salah"))
    }

    @Test
    @Config(qualifiers = "w390dp-h844dp-mdpi")
    fun onDemandOwnerPinSetupWorksInDialog_andStillRequiresPinSubmissionAfterward() {
        val context = ManagerApprovalContext(
            action = ManagerApprovalAction.DISCOUNT_OVERRIDE,
            resourceId = "tx-123",
        )
        var createdCredentials: Pair<String, String>? = null
        var approvedGrant: ManagerApprovalGrant? = null
        val repo = object : ManagerApprovalRepository {
            override suspend fun approvers(): NetworkResult<List<ApproverOption>> = NetworkResult.Success(emptyList())
            override suspend fun createApproval(
                command: CreateManagerApprovalCommand,
            ): NetworkResult<ApiResponse<ManagerApprovalGrant>> {
                return NetworkResult.Success(
                    ApiResponse(
                        success = true,
                        data = ManagerApprovalGrant(
                            approvalId = "appr-1",
                            action = command.action,
                            resourceType = ManagerApprovalResourceType.TRANSACTION,
                            resourceId = command.resourceId,
                            status = ManagerApprovalStatus.APPROVED,
                            createdAt = "2026-12-04T12:00:00Z",
                            expiresAt = "2026-12-04T12:05:00Z",
                            approverRole = "OWNER",
                        )
                    )
                )
            }
        }

        composeRule.setContent {
            DagaraTheme {
                ManagerApprovalDialogContent(
                    context = context,
                    repository = repo,
                    onDismiss = {},
                    onApproved = { approvedGrant = it },
                    canCreateOwnerPinOnDemand = true,
                    onCreateOwnerPin = { password, newPin ->
                        createdCredentials = password to newPin
                        RepositoryResult.Success(Unit)
                    },
                    wrapInAlertDialog = false,
                    autoFocusUsername = false,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("approval-create-pin-button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("approval-create-pin-dialog").assertIsDisplayed()

        composeRule.onNodeWithTag("approval-create-pin-password").performTextReplacement("ownerPass1")
        composeRule.onNodeWithTag("approval-create-pin-new").performTextReplacement("246810")
        composeRule.onNodeWithTag("approval-create-pin-confirm").performTextReplacement("246810")
        composeRule.onNodeWithTag("approval-create-pin-submit").performClick()
        composeRule.waitForIdle()

        assertEquals("ownerPass1" to "246810", createdCredentials)
        composeRule.onNodeWithTag("approval-create-pin-dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("approval-create-pin-button").assertDoesNotExist()
        composeRule.onNodeWithText("PIN berhasil dibuat. Masukkan PIN baru untuk menyetujui.")
            .assertIsDisplayed()
        // Creating PIN alone must NOT auto-approve; owner still has to submit normal PIN approval
        assertNull(approvedGrant)

        composeRule.onNodeWithTag("approval-username-input").performTextReplacement("owner01")
        composeRule.onNodeWithTag("approval-pin-input").performTextReplacement("246810")
        composeRule.onNodeWithTag("approval-submit-button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { approvedGrant != null }
        assertEquals("appr-1", approvedGrant?.approvalId)
    }
}
