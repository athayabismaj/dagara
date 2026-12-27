package id.dagara.app.ui.kasir.detail

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import id.dagara.app.data.cash.CashierShift
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.session.SessionUser
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.transaksi.detail.DetailStrukRoute
import id.dagara.app.ui.transaksi.detail.DetailStrukViewModel
import id.dagara.app.ui.transaksi.detail.PhoneStore
import id.dagara.app.ui.transaksi.detail.ReversalTestServer
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.note
import java.math.BigDecimal
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Batalkan dan refund dari layar kasir sampai server. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class KasirKoreksiFlowTest {
    @get:Rule val compose = createComposeRule()

    private val server = ReversalTestServer(note("a", "cash" to 60_000, "transfer" to 40_000).copy(userId = "kasir-1"))
    private val phone = PhoneStore()
    private var shift: CashierShift = CashierShift.Open("shift-1", BigDecimal(500_000), localId = 1)
    private var drawerOpened = 0
    private val owners = Owners()

    private class Owners : ManagerApprovalRepository {
        val asked = mutableListOf<CreateManagerApprovalCommand>()
        override suspend fun approvers() = NetworkResult.Success(listOf(ApproverOption("m-1", "Hendra")))
        override suspend fun createApproval(command: CreateManagerApprovalCommand): NetworkResult<ApiResponse<ManagerApprovalGrant>> {
            asked += command
            if (command.approverPin != "1234") return NetworkResult.Error("MANAGER_APPROVAL_INVALID", "invalid")
            return NetworkResult.Success(
                ApiResponse(
                    success = true,
                    data = ManagerApprovalGrant(
                        "izin-${asked.size}", command.action, command.resourceType, command.resourceId, ManagerApprovalStatus.APPROVED, "2026-12-28T03:00:00Z", "2026-12-28T03:05:00Z",
                    ),
                ),
            )
        }
    }

    private fun newViewModel() = DetailStrukViewModel(server, "KASIR", pendingSubmissionStore = phone, readShift = { shift }, onCashReturned = { drawerOpened++ })

    private fun open(viewModel: DetailStrukViewModel = newViewModel()): DetailStrukViewModel {
        val user = SessionUser(userId = "kasir-1", name = "Sari", role = "KASIR", isActive = true)
        compose.setContent {
            DagaraTheme {
                DetailStrukRoute(user, "a", viewModel, owners, onBack = {}, kasir = kasirDetailExtras(user, viewModel, owners, onOpenReceivable = {}))
            }
        }
        compose.waitForIdle()
        return viewModel
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).run { runCatching { performScrollTo() }; assertIsDisplayed(); performClick(); compose.waitForIdle() }
    private fun typePin(pin: String) = compose.onNodeWithTag("persetujuan-pin").run { performScrollTo(); performTextInput(pin); compose.waitForIdle() }
    private fun seen(text: String) = compose.onAllNodesWithText(text, substring = true).onLast().run { runCatching { performScrollTo() }; assertIsDisplayed() }

    /** Terlihat tanpa menggulir. */
    private fun shown(text: String) = compose.onNodeWithText(text, substring = true).assertIsDisplayed()

    @Test fun `PIN salah tidak menghapus alasan, dan uang yang kembali tetap tampil setelah berhasil`() {
        open()
        tap("detail-struk-void-btn")
        seen("Kembalikan ke pembeli"); seen("Tunai"); seen("Rp 60.000"); seen("Transfer"); seen("Rp 40.000")
        seen("Aplikasi tidak mengirim uangnya.")
        compose.onNodeWithTag("koreksi-simpan").assertIsNotEnabled()
        tap("koreksi-alasan-cepat-1")
        typePin("9999")
        tap("koreksi-simpan")
        shown("PIN salah. Coba lagi.")
        compose.onNodeWithTag("koreksi-alasan").assertTextContains("Salah jumlah")
        assertTrue(server.calls.isEmpty())

        typePin("1234")
        tap("koreksi-simpan")
        assertEquals(listOf("Salah jumlah" to "izin-2"), server.calls.map { it.reason to it.approvalId })
        compose.onNodeWithTag("koreksi-hasil").assertIsDisplayed()
        seen("Kembalikan ke pembeli"); seen("Rp 100.000")
        assertEquals(1, drawerOpened)
        tap("koreksi-hasil-selesai")
        compose.onNodeWithTag("koreksi").assertDoesNotExist()
    }

    @Test fun `belum pasti lalu aplikasi ditutup, Periksa lagi memberi tahu hasilnya dan laci terbuka sekali`() {
        server.loseNextAnswer = true
        newViewModel().run {
            // Kiriman dari sebelum aplikasi ditutup.
            load("a"); compose.waitForIdle()
            reversalActions.open(id.dagara.app.data.transactions.ReversalType.REFUND)
            reversalActions.setReason("Barang rusak")
            reversalActions.submit()
            reversalActions.onApprovalGranted(ReversalTestServer.approval("izin", id.dagara.app.data.model.ManagerApprovalAction.REFUND_TRANSACTION, "a"))
            compose.waitForIdle()
        }
        // Server belum menampilkan nota sebagai direfund ketika dibuka lagi.
        server.detailAnswer = RepositoryResult.Success(note("a", "cash" to 60_000, "transfer" to 40_000).copy(userId = "kasir-1"))
        assertEquals(0, drawerOpened)
        open()
        seen("Refund ini belum pasti tersimpan")
        compose.onNodeWithTag("detail-struk-void-btn").assertDoesNotExist()
        server.detailAnswer = null
        tap("koreksi-belum-pasti-action")
        seen("Refund sebelumnya ternyata berhasil.")
        seen("Rp 60.000"); seen("Rp 40.000")
        assertEquals(1, server.calls.toSet().size)
        assertEquals(1, drawerOpened)
        assertTrue(phone.records.isEmpty())
    }

    @Test fun `nota yang sudah dicicil dijelaskan sebelum meminta PIN`() {
        server.notes["a"] = server.notes.getValue("a").copy(customerId = "c-1", receivableId = "r-1", receivablePaidAmount = BigDecimal(200_000), receivableRemainingAmount = BigDecimal(50_000))
        open()
        seen("Nota ini sudah dicicil Rp 200.000")
        compose.onNodeWithTag("detail-struk-refund-btn").assertDoesNotExist()
        server.notes["a"] = server.notes.getValue("a").copy(receivablePaidAmount = BigDecimal.ZERO)
        tap("koreksi-muat-ulang")
        compose.onNodeWithTag("detail-struk-refund-btn").assertExists()
    }

    @Test fun `cicilan yang masuk saat lembar terbuka disebut jumlahnya, tidak ada yang dikirim lagi`() {
        open()
        tap("detail-struk-refund-btn")
        tap("koreksi-alasan-cepat-0")
        typePin("1234")
        server.refusals += RepositoryResult.Error(
            "TRANSACTION_HAS_RECEIVABLE_PAYMENTS", "ditolak", httpStatus = 409, details = buildJsonObject { put("receivableId", "r-1"); put("paidAmount", 150_000) },
        )
        tap("koreksi-simpan")
        shown("sudah dicicil Rp 150.000")
        assertEquals(0, drawerOpened)
    }

    @Test fun `persetujuan yang habis waktu meminta PIN lagi dengan isian yang sama`() {
        open()
        tap("detail-struk-refund-btn")
        tap("koreksi-alasan-cepat-0")
        tap("koreksi-barang-1")
        seen("Barangnya rusak, jadi stok tidak bertambah.")
        server.expiredApprovals += "izin-1"
        typePin("1234")
        tap("koreksi-simpan")
        seen("Persetujuannya sudah habis waktu. Masukkan PIN lagi.")
        typePin("1234")
        tap("koreksi-simpan")
        assertEquals(listOf("izin-1", "izin-2"), server.calls.map { it.approvalId })
        compose.onNodeWithTag("koreksi-hasil").assertIsDisplayed()
    }

    @Test fun `laci kurang harus dicentang dulu`() {
        shift = CashierShift.Open("shift-1", BigDecimal(20_000), localId = 1)
        open()
        tap("detail-struk-void-btn")
        tap("koreksi-alasan-cepat-0")
        seen("kurang Rp 40.000")
        typePin("1234")
        compose.onNodeWithTag("koreksi-simpan").assertIsNotEnabled()
        tap("koreksi-uang-ada")
        tap("koreksi-simpan")
        assertEquals(1, server.calls.size)
    }

    @Test fun `shift asal sudah ditutup hanya bisa refund, dan tidak ada pilihan refund sebagian`() {
        shift = CashierShift.Open("shift-2", BigDecimal(500_000), localId = 2)
        open()
        compose.onNodeWithTag("detail-struk-void-btn").assertDoesNotExist()
        seen("Shift transaksi ini sudah ditutup, jadi hanya bisa direfund.")
        tap("detail-struk-refund-btn")
        seen("Refund selalu untuk seluruh nota.")
        compose.onNodeWithText("sebagian", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test fun `nota yang dibatalkan pihak lain menutup lembar dan tidak membuka laci`() {
        open()
        server.notes["a"] = server.notes.getValue("a").copy(status = "VOIDED")
        tap("detail-struk-void-btn")
        seen("sudah dibatalkan sebelumnya")
        assertEquals(0, drawerOpened)
        assertTrue(server.calls.isEmpty())
    }
}
