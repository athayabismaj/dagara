package id.dagara.app.ui.kasir.keranjang

import id.dagara.app.data.model.CreateManagerApprovalCommand
import id.dagara.app.data.model.ManagerApprovalAction
import id.dagara.app.data.model.ManagerApprovalContext
import id.dagara.app.data.model.ManagerApprovalGrant
import id.dagara.app.data.model.ManagerApprovalStatus
import id.dagara.app.data.remote.ApiResponse
import id.dagara.app.data.remote.NetworkResult
import id.dagara.app.data.repository.ApproverOption
import id.dagara.app.data.repository.ManagerApprovalRepository
import id.dagara.app.ui.kasir.shared.countdownText
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class PersetujuanPemilikViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val hendra = ApproverOption("m-1", "Hendra Wijaya")
    private val siti = ApproverOption("m-2", "Siti")

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeOwners(var owners: NetworkResult<List<ApproverOption>>) : ManagerApprovalRepository {
        var answer: NetworkResult<ApiResponse<ManagerApprovalGrant>>? = null
        val sent = mutableListOf<CreateManagerApprovalCommand>()
        override suspend fun approvers() = owners
        override suspend fun createApproval(command: CreateManagerApprovalCommand): NetworkResult<ApiResponse<ManagerApprovalGrant>> {
            sent += command
            return answer ?: NetworkResult.Success(
                ApiResponse(
                    success = true,
                    data = ManagerApprovalGrant(
                        "izin", command.action, command.resourceType, command.resourceId, ManagerApprovalStatus.APPROVED,
                        "2026-12-26T08:00:00Z", "2026-12-26T08:05:00Z",
                    ),
                ),
            )
        }
    }

    private fun TestScope.open(repository: FakeOwners) =
        PersetujuanPemilikViewModel(ManagerApprovalContext(ManagerApprovalAction.DISCOUNT_OVERRIDE, "attempt-1"), repository, elapsedMillis = { testScheduler.currentTime }).also { runCurrent() }

    private fun PersetujuanPemilikViewModel.type(pin: String) {
        onPinChanged(pin)
        submit()
    }

    @Test fun `satu pemilik cukup PIN dan PIN tidak tersisa`() = runTest(dispatcher) {
        val repository = FakeOwners(NetworkResult.Success(listOf(hendra)))
        val vm = open(repository)
        assertEquals("m-1", vm.uiState.value.ownerId)
        vm.type("1234")
        assertEquals("", vm.uiState.value.pin)
        runCurrent()
        assertEquals("izin", vm.uiState.value.grant?.approvalId)
        assertEquals("m-1", repository.sent.single().approverMembershipId)
        assertFalse(vm.uiState.value.toString().contains("1234"))
    }

    @Test fun `dua pemilik harus dipilih dulu`() = runTest(dispatcher) {
        val repository = FakeOwners(NetworkResult.Success(listOf(hendra, siti)))
        val vm = open(repository)
        assertNull(vm.uiState.value.ownerId)
        vm.type("1234")
        assertTrue(repository.sent.isEmpty())
        vm.selectOwner("m-2")
        assertEquals("", vm.uiState.value.pin)
        vm.type("1234")
        runCurrent()
        assertEquals("m-2", repository.sent.single().approverMembershipId)
    }

    @Test fun `PIN salah mengosongkan isian dan bisa dicoba lagi`() = runTest(dispatcher) {
        val repository = FakeOwners(NetworkResult.Success(listOf(hendra)))
        val vm = open(repository)
        repository.answer = NetworkResult.Error("MANAGER_APPROVAL_INVALID", "invalid")
        vm.type("1111")
        runCurrent()
        assertEquals("PIN salah. Coba lagi.", vm.uiState.value.error)
        assertEquals("", vm.uiState.value.pin)
        repository.answer = null
        vm.type("1234")
        runCurrent()
        assertEquals("izin", vm.uiState.value.grant?.approvalId)
    }

    @Test fun `terkunci menghitung mundur dari Retry-After, pemilik lain tetap bisa`() = runTest(dispatcher) {
        val repository = FakeOwners(NetworkResult.Success(listOf(hendra, siti)))
        val vm = open(repository)
        vm.selectOwner("m-1")
        repository.answer = NetworkResult.Error("MANAGER_APPROVER_LOCKED", "locked", retryAfterSeconds = 90)
        vm.type("1111")
        runCurrent()
        assertEquals(90L, vm.uiState.value.lockedSeconds)
        vm.onPinChanged("1234")
        assertFalse(vm.uiState.value.canSubmit)

        vm.selectOwner("m-2")
        assertEquals(0L, vm.uiState.value.lockedSeconds)
        vm.selectOwner("m-1")
        advanceTimeBy(30_500)
        assertEquals(60L, vm.uiState.value.lockedSeconds)
        advanceUntilIdle()
        vm.onPinChanged("1234")
        assertTrue(vm.uiState.value.canSubmit)
    }

    @Test fun `tanpa internet daftarnya bisa dicoba lagi`() = runTest(dispatcher) {
        val repository = FakeOwners(NetworkResult.Exception(IOException("putus")))
        val vm = open(repository)
        assertTrue(vm.uiState.value.isUnreachable)
        repository.owners = NetworkResult.Success(listOf(hendra))
        vm.loadOwners()
        runCurrent()
        assertEquals("m-1", vm.uiState.value.ownerId)
    }

    @Test fun `hitung mundur ditulis menit dan detik`() = assertEquals("4:09", countdownText(249))
}
