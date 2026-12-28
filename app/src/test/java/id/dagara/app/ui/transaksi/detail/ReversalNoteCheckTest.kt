package id.dagara.app.ui.transaksi.detail

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.data.transactions.ReversalType
import id.dagara.app.ui.cashier.transactions.TransactionActionDialogs
import id.dagara.app.ui.kasir.detail.KoreksiAkibat
import id.dagara.app.ui.kasir.detail.KoreksiNote
import id.dagara.app.ui.kasir.detail.KoreksiSheet
import id.dagara.app.ui.kasir.detail.KoreksiSheetActions
import id.dagara.app.ui.kasir.keranjang.PersetujuanPemilikUiState
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Lihat nota" pada lembar batalkan dan refund, milik pemilik dan kasir. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class ReversalNoteCheckTest {
    @get:Rule val rule = createComposeRule()
    private var opened = 0

    private var state by mutableStateOf(ReversalUiState())

    private fun filled(type: ReversalType) = ReversalUiState(form = ReversalForm(type, reason = "Salah barang"))

    /** Lembarnya sudah terbuka dan alasannya terisi saat server menjawab. */
    private fun pressLihatNota() {
        rule.waitForIdle()
        state = state.copy(needsNoteCheck = true)
        rule.onNodeWithText("Periksa nota ini dulu").assertIsDisplayed()
        rule.onNodeWithText("Lihat nota").performClick()
        assertEquals(1, opened)
    }

    private fun owner(type: ReversalType) {
        state = filled(type)
        val actions = object : ReversalActions by NoReversalActions {
            override fun openNote() {
                opened++
            }
        }
        rule.setContent { TransactionActionDialogs(state, ReversalTestServer.note("a", "cash" to 60_000), NoApprovals, actions) }
        pressLihatNota()
    }

    @Test fun `pemilik membatalkan`() = owner(ReversalType.VOID)
    @Test fun `pemilik merefund`() = owner(ReversalType.REFUND)

    @Test fun `kasir`() {
        state = filled(ReversalType.VOID)
        rule.setContent {
            KoreksiSheet(
                KoreksiNote("Pelanggan umum", "TRX-1", BigDecimal(60_000), KoreksiAkibat(emptyList(), emptyList(), BigDecimal.ZERO)),
                state.form!!, state, PersetujuanPemilikUiState(), isOffline = false, KoreksiSheetActions(onOpenNote = { opened++ }),
            )
        }
        pressLihatNota()
    }
}

private object NoApprovals : ManagerApprovalRepository {
    override suspend fun approvers() = error("Tidak dipakai")
    override suspend fun createApproval(command: CreateManagerApprovalCommand) = error("Tidak dipakai")
}
