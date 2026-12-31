package id.dagara.app.ui.kasir.shift

import android.app.Application
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalResourceType
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikViewModel
import id.dagara.app.ui.kasir.shift.components.PersetujuanBukaShiftDialog
import id.dagara.app.ui.kasir.shift.components.openShiftApproval
import id.dagara.app.ui.theme.DagaraTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Kartu "Toko sedang tutup." dan lembar PIN pemilik. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class TokoTutupTest {
    @get:Rule val rule = createComposeRule()

    private val actions = mutableListOf<KasShiftAction>()
    private val closed = sampleClosed.copy(openingCash = "300000", shopClosed = ShopClosed(Instant.parse("2026-12-25T01:00:00Z")))
    private val approvals = object : ManagerApprovalRepository {
        val sent = mutableListOf<CreateManagerApprovalCommand>()
        var refusal: NetworkResult.Error? = null
        override suspend fun approvers() = NetworkResult.Success(listOf(ApproverOption("m-1", "Hendra Wijaya")))
        override suspend fun createApproval(command: CreateManagerApprovalCommand): NetworkResult<ApiResponse<ManagerApprovalGrant>> {
            sent += command
            return refusal ?: NetworkResult.Success(
                ApiResponse(success = true, data = ManagerApprovalGrant("izin-9", command.action, command.resourceType, command.resourceId, ManagerApprovalStatus.APPROVED, "", "")),
            )
        }
    }

    private fun show(state: KasShiftUiState) = rule.setContent { DagaraTheme { KasShiftScreen(state, onAction = { actions += it }) } }

    @Test fun `ditolak karena tutup, kasir melihat jam buka dan dua tombol`() {
        show(closed)
        rule.onNodeWithText("Toko sedang tutup.", substring = true).assertExists()
        rule.onNodeWithText("Buka lagi Jumat, 08.00.", substring = true).assertExists()
        listOf("kas-shift-coba-lagi", "kas-shift-minta-pin").forEach { rule.onNodeWithTag(it).assertHeightIsAtLeast(48.dp).performClick() }
        assertEquals(listOf(KasShiftAction.OpenShift, KasShiftAction.AskOwnerPin), actions)
    }

    @Test fun `selama menunggu jawaban kedua tombol mati`() {
        show(closed.copy(isBusy = true))
        listOf("kas-shift-coba-lagi", "kas-shift-minta-pin").forEach { rule.onNodeWithTag(it).assertIsNotEnabled() }
    }

    @Test fun `tanpa penolakan kartunya tidak ada`() {
        show(closed.copy(shopClosed = null))
        rule.onNodeWithTag("kas-shift-toko-tutup").assertDoesNotExist()
    }

    @Test fun `pemilik dan admin tidak ditawari membuka shift`() {
        show(closed.copy(canOpenShift = false))
        rule.onNodeWithTag("kas-shift-toko-tutup").assertDoesNotExist()
    }

    private fun showPin(onApproved: (String) -> Unit) {
        val viewModel = PersetujuanPemilikViewModel(openShiftApproval("outlet-1"), approvals, elapsedMillis = { 0L })
        rule.setContent { DagaraTheme { PersetujuanBukaShiftDialog("outlet-1", closed, approvals, onApproved, onDismiss = {}, viewModel = viewModel) } }
    }

    private fun typePin(pin: String) {
        rule.onNodeWithTag("persetujuan-pin").performTextInput(pin)
        rule.onNodeWithTag("persetujuan-setujui").performClick()
        rule.waitForIdle()
    }

    @Test fun `PIN benar, persetujuannya untuk membuka shift di toko ini`() {
        val approved = mutableListOf<String>()
        showPin { approved += it }
        typePin("1234")
        assertEquals(listOf("izin-9"), approved)
        val sent = approvals.sent.single()
        assertEquals(
            listOf(ManagerApprovalAction.OPEN_SHIFT_OUTSIDE_HOURS, ManagerApprovalResourceType.OUTLET, "outlet-1", "m-1"),
            listOf(sent.action, sent.resourceType, sent.resourceId, sent.approverMembershipId),
        )
    }

    @Test fun `PIN salah atau terkunci, tidak ada persetujuan`() {
        val approved = mutableListOf<String>()
        approvals.refusal = NetworkResult.Error("MANAGER_APPROVAL_INVALID", "invalid")
        showPin { approved += it }
        typePin("1111")
        rule.onNodeWithText("PIN salah. Coba lagi.").assertExists()
        approvals.refusal = NetworkResult.Error("MANAGER_APPROVER_LOCKED", "locked", retryAfterSeconds = 90)
        typePin("2222")
        rule.onNodeWithText("Terlalu banyak percobaan. Coba lagi dalam 1:30.").assertExists()
        rule.onNodeWithTag("persetujuan-setujui").assertIsNotEnabled()
        assertTrue(approved.isEmpty())
    }
}
