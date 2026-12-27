package id.dagara.app.ui.transaksi.detail

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.note
import id.dagara.app.ui.transaksi.detail.ReversalTestServer.Companion.refusal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailStrukViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val server = ReversalTestServer(note("a", "cash" to 100_000))

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun errorFor(role: String) = DetailStrukViewModel(server, role).also { it.load("a") }.let { vm ->
        dispatcher.scheduler.advanceUntilIdle()
        vm.uiState.value
    }

    @Test fun `nota kasir lain dijelaskan ke kasir bahwa pemilik yang bisa membatalkan atau merefund`() = runTest(dispatcher) {
        server.detailAnswer = refusal(403, "FORBIDDEN", "Anda tidak memiliki akses")
        val state = errorFor("KASIR")
        assertEquals(OTHER_CASHIER_NOTE, state.errorMessage)
        assertTrue(OTHER_CASHIER_NOTE.contains("pemilik") && OTHER_CASHIER_NOTE.contains("membatalkan") && OTHER_CASHIER_NOTE.contains("merefund"))
        assertNull(state.transaction)
    }

    @Test fun `pesan 403 lain dan peran lain tidak disebut nota kasir lain`() = runTest(dispatcher) {
        server.detailAnswer = refusal(403, "FORBIDDEN", "Tidak punya izin")
        assertEquals("Tidak punya izin", errorFor("OWNER").errorMessage)
        server.detailAnswer = refusal(404, "NOT_FOUND", "Transaksi tidak ditemukan")
        assertEquals("Transaksi tidak ditemukan", errorFor("KASIR").errorMessage)
    }

    @Test fun `muat ulang yang gagal tidak menghapus nota yang sudah tampil`() = runTest(dispatcher) {
        val viewModel = DetailStrukViewModel(server, "KASIR")
        viewModel.load("a"); advanceUntilIdle()
        server.detailAnswer = refusal(500, "INTERNAL_SERVER_ERROR", "Server bermasalah")
        viewModel.reload(); advanceUntilIdle()
        assertEquals("a", viewModel.uiState.value.transaction?.id)
        assertFalse(viewModel.uiState.value.isLoading)
        server.detailAnswer = null
        viewModel.reload(); advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test fun `berpindah nota tidak membawa hasil nota sebelumnya`() = runTest(dispatcher) {
        server.notes["b"] = note("b", "cash" to 50_000)
        val viewModel = DetailStrukViewModel(server, "KASIR")
        viewModel.load("a"); advanceUntilIdle()
        viewModel.reversalActions.open(id.dagara.app.data.transactions.ReversalType.VOID)
        viewModel.reversalActions.setReason("Salah barang")
        server.detailAnswer = RepositoryResult.Success(server.notes.getValue("b"))
        viewModel.load("b"); advanceUntilIdle()
        assertNull(viewModel.reversal.value.form)
        assertEquals(50_000, viewModel.reversal.value.returned.single().amount.toInt())
    }
}
