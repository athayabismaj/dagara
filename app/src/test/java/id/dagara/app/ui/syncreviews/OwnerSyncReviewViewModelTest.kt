package id.dagara.app.ui.syncreviews

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewActionResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.OwnerSyncReviewPage
import id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerSyncReviewViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class FakeRepo(var server: OwnerSyncReviewItem = sampleSyncReview()) : OwnerSyncReviewRepository {
        override val pendingCountFlow = MutableStateFlow<Int?>(null)
        val accepts = mutableListOf<Triple<String, String, String?>>()
        val dismissals = mutableListOf<String>()
        val listCalls = mutableListOf<List<String?>>()
        var detailFailure: RepositoryResult<OwnerSyncReviewItem>? = null
        var answer: suspend () -> RepositoryResult<OwnerSyncReviewActionResult> = { decided("ACCEPTED") }

        fun decided(status: String): RepositoryResult<OwnerSyncReviewActionResult> {
            server = sampleSyncReview(id = server.id, status = status)
            return RepositoryResult.Success(OwnerSyncReviewActionResult(server, "trx-1", emptyList(), null))
        }

        override suspend fun listReviews(
            page: Int, limit: Int, status: String?, kind: String?, cashierId: String?, startDate: String?, endDate: String?,
        ): RepositoryResult<OwnerSyncReviewPage> {
            listCalls += listOf(status, kind, cashierId, startDate, endDate)
            return RepositoryResult.Success(OwnerSyncReviewPage(listOf(server), 1L, page, limit, 1))
        }

        override suspend fun getPendingCount(): RepositoryResult<Int> = RepositoryResult.Success(1)
        override suspend fun getReviewDetail(id: String) = detailFailure ?: RepositoryResult.Success(server)

        override suspend fun acceptReview(id: String, note: String, customerId: String?): RepositoryResult<OwnerSyncReviewActionResult> {
            accepts += Triple(id, note, customerId)
            return answer()
        }

        override suspend fun dismissReview(id: String, reason: String): RepositoryResult<OwnerSyncReviewActionResult> {
            dismissals += reason
            return answer()
        }
    }

    private fun error(status: Int, code: String, details: String = "{}") =
        RepositoryResult.Error(code, "pesan server", httpStatus = status, details = Json.parseToJsonElement(details).jsonObject)

    private val OwnerSyncReviewViewModel.detail get() = uiState.value.detail!!

    private fun kotlinx.coroutines.test.TestScope.openForAccept(
        repo: FakeRepo,
        checker: SyncReviewStockChecker? = null,
    ): OwnerSyncReviewViewModel {
        val vm = OwnerSyncReviewViewModel(repo, checker)
        vm.openReview(repo.server)
        advanceUntilIdle()
        vm.goToStep(SyncReviewStep.ACCEPT)
        vm.changeNote("Sudah dicek")
        return vm
    }

    @Test
    fun acceptNeedsNoteAndShowsResult() = runTest(dispatcher) {
        val repo = FakeRepo()
        val vm = openForAccept(repo)
        vm.changeNote("   ")
        vm.accept()
        advanceUntilIdle()
        assertTrue(repo.accepts.isEmpty())

        vm.changeNote(" Sudah dicek ")
        vm.accept()
        advanceUntilIdle()
        assertEquals(listOf(Triple("r-1", "Sudah dicek", null)), repo.accepts)
        assertEquals("ACCEPTED", vm.detail.review.status)
        assertNotNull(vm.detail.result)
        assertFalse(vm.detail.canDecide)
    }

    @Test
    fun doubleTapInTheSameFrameSendsOnce() = runTest(dispatcher) {
        val repo = FakeRepo()
        val vm = openForAccept(repo)
        vm.accept()
        vm.accept()
        vm.dismiss()
        assertTrue(vm.detail.isSending)
        advanceUntilIdle()
        vm.accept()
        advanceUntilIdle()
        assertEquals(1, repo.accepts.size)
        assertTrue(repo.dismissals.isEmpty())
    }

    @Test
    fun sheetCannotBeClosedOrEditedWhileWaitingForAnswer() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeRepo()
        repo.answer = { gate.await(); repo.decided("ACCEPTED") }
        val vm = openForAccept(repo)
        vm.accept()
        advanceUntilIdle()
        vm.closeReview()
        vm.changeNote("lain")
        assertEquals("Sudah dicek", vm.detail.note)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("ACCEPTED", vm.detail.review.status)
        vm.closeReview()
        assertNull(vm.uiState.value.detail)
    }

    @Test
    fun lostAnswerLocksDecisionUntilChecked() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.answer = { RepositoryResult.Exception(IOException("timeout")) }
        val vm = openForAccept(repo)
        vm.accept()
        advanceUntilIdle()
        assertTrue(vm.detail.isUncertain)
        vm.accept()
        advanceUntilIdle()
        assertEquals(1, repo.accepts.size)

        repo.detailFailure = RepositoryResult.Exception(IOException("putus"))
        vm.checkDecision()
        advanceUntilIdle()
        assertTrue(vm.detail.isUncertain)
        assertFalse(vm.detail.isChecking)

        repo.detailFailure = null
        repo.answer = { repo.decided("ACCEPTED") }
        vm.checkDecision()
        advanceUntilIdle()
        assertEquals(SyncReviewIssueKind.TRY_AGAIN, vm.detail.issue!!.kind)
        assertEquals("Sudah dicek", vm.detail.note)
        vm.accept()
        advanceUntilIdle()
        assertEquals(2, repo.accepts.size)
        assertEquals("ACCEPTED", vm.detail.review.status)
    }

    @Test
    fun lostAnswerThatWasRecordedIsShownWithoutSendingAgain() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.answer = { repo.decided("ACCEPTED"); error(502, "BAD_GATEWAY") }
        val vm = openForAccept(repo)
        vm.accept()
        advanceUntilIdle()
        assertTrue(vm.detail.isUncertain)
        vm.checkDecision()
        advanceUntilIdle()
        assertEquals("ACCEPTED", vm.detail.review.status)
        assertNull(vm.detail.issue)
        assertEquals(1, repo.accepts.size)
    }

    @Test
    fun closingAnUncertainDecisionIsAllowedAndRefreshesTheList() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.answer = { RepositoryResult.Exception(IOException()) }
        val vm = openForAccept(repo)
        vm.accept()
        advanceUntilIdle()
        val before = repo.listCalls.size
        vm.closeReview()
        advanceUntilIdle()
        assertNull(vm.uiState.value.detail)
        assertEquals(before + 1, repo.listCalls.size)
    }

    @Test
    fun otherDeviceDecidedFirstShowsTheirResult() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.answer = { repo.decided("DISMISSED"); error(409, "SYNC_REVIEW_ALREADY_RESOLVED") }
        val vm = openForAccept(repo)
        vm.accept()
        advanceUntilIdle()
        assertEquals("DISMISSED", vm.detail.review.status)
        assertEquals("Pak Budi", vm.detail.review.resolvedByName)
        assertEquals(SyncReviewIssueKind.ALREADY_DECIDED, vm.detail.issue!!.kind)
        assertFalse(vm.detail.canDecide)
    }

    @Test
    fun customerIsSentOnlyAfterServerAsksForIt() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.answer = { error(422, "SYNC_REVIEW_INPUT_REQUIRED", """{"requiredInput":["customerId"]}""") }
        val vm = openForAccept(repo)
        vm.accept()
        advanceUntilIdle()
        assertTrue(vm.detail.needsCustomer)
        assertEquals(SyncReviewStep.ACCEPT, vm.detail.step)
        assertEquals("Sudah dicek", vm.detail.note)
        assertFalse(vm.detail.canConfirmAccept)

        vm.chooseCustomer(SyncReviewCustomerChoice("c-1", "Bu Sari"))
        repo.answer = { error(404, "CUSTOMER_NOT_FOUND") }
        vm.accept()
        advanceUntilIdle()
        assertNull(vm.detail.customer)

        vm.chooseCustomer(SyncReviewCustomerChoice("c-2", "Pak Joko"))
        repo.answer = { repo.decided("ACCEPTED") }
        vm.accept()
        advanceUntilIdle()
        assertEquals(listOf(null, "c-1", "c-2"), repo.accepts.map { it.third })
    }

    @Test
    fun notAcceptableLeavesOnlyDismiss() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.answer = { error(422, "SYNC_REVIEW_NOT_ACCEPTABLE", """{"problems":["Isi rusak"]}""") }
        val vm = openForAccept(repo)
        vm.accept()
        advanceUntilIdle()
        assertFalse(vm.detail.canAccept)
        assertEquals(SyncReviewStep.DETAIL, vm.detail.step)
        assertEquals(listOf("Isi rusak"), vm.detail.issue!!.points)
        vm.goToStep(SyncReviewStep.ACCEPT)
        assertEquals(SyncReviewStep.DETAIL, vm.detail.step)

        vm.goToStep(SyncReviewStep.DISMISS)
        vm.changeReason("abc")
        vm.dismiss()
        advanceUntilIdle()
        assertTrue(repo.dismissals.isEmpty())
        repo.answer = { repo.decided("DISMISSED") }
        vm.changeReason("Dicatat manual")
        vm.dismiss()
        advanceUntilIdle()
        assertEquals(listOf("Dicatat manual"), repo.dismissals)
        assertEquals("DISMISSED", vm.detail.review.status)
    }

    @Test
    fun decisionWaitsForLatestDetail() = runTest(dispatcher) {
        val repo = FakeRepo().apply { detailFailure = RepositoryResult.Exception(IOException()) }
        val vm = OwnerSyncReviewViewModel(repo)
        vm.openReview(repo.server)
        advanceUntilIdle()
        assertNotNull(vm.detail.loadError)
        vm.goToStep(SyncReviewStep.ACCEPT)
        assertEquals(SyncReviewStep.DETAIL, vm.detail.step)
        repo.detailFailure = null
        vm.reloadDetail()
        advanceUntilIdle()
        assertTrue(vm.detail.canEdit)
    }

    @Test
    fun stockAdjustedFromHereClearsShortageOnlyAfterItIsSaved() = runTest(dispatcher) {
        val repo = FakeRepo()
        repo.answer = {
            error(422, "OFFLINE_STOCK_INSUFFICIENT", """{"items":[{"productId":"p-1","available":"1.00","requested":"4.00"}]}""")
        }
        val vm = openForAccept(repo, SyncReviewStockChecker({ _, _ -> null }, { null }, { emptyList() }))
        advanceUntilIdle()
        vm.accept()
        advanceUntilIdle()
        assertEquals(SyncReviewIssueKind.STOCK_SHORT, vm.detail.issue!!.kind)

        vm.onStockAdjusted()
        assertTrue(vm.detail.adjustedProductIds.isEmpty())
        vm.startStockAdjustment("p-1")
        assertEquals(SyncReviewIssueKind.STOCK_SHORT, vm.detail.issue!!.kind)
        vm.onStockAdjusted()
        advanceUntilIdle()
        assertNull(vm.detail.issue)
        assertEquals(setOf("p-1"), vm.detail.adjustedProductIds)
    }

    @Test
    fun acceptWaitsForStockHistoryCheck() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeRepo()
        val vm = OwnerSyncReviewViewModel(repo, SyncReviewStockChecker({ _, _ -> null }, { gate.await(); null }, { emptyList() }))
        vm.openReview(repo.server)
        testScheduler.runCurrent()
        vm.goToStep(SyncReviewStep.ACCEPT)
        vm.changeNote("Oke")
        assertEquals(SyncReviewStockCheck.Loading, vm.detail.stockCheck)
        assertFalse(vm.detail.canConfirmAccept)
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.detail.canConfirmAccept)
        assertEquals(2, (vm.detail.stockCheck as SyncReviewStockCheck.Done).unchecked.size)
    }

    @Test
    fun filtersAndTabsReloadFromServer() = runTest(dispatcher) {
        val repo = FakeRepo()
        val vm = OwnerSyncReviewViewModel(repo)
        advanceUntilIdle()
        vm.selectStatus("ACCEPTED")
        advanceUntilIdle()
        vm.applyFilter(OwnerSyncReviewFilter(kind = "CASH_EXPENSE", cashierId = "u-1", startDate = "2026-12-01", endDate = "2026-12-02"))
        advanceUntilIdle()
        assertEquals(listOf("PENDING", null, null, null, null), repo.listCalls.first())
        assertEquals(listOf("ACCEPTED", "CASH_EXPENSE", "u-1", "2026-12-01", "2026-12-02"), repo.listCalls.last())
    }
}
