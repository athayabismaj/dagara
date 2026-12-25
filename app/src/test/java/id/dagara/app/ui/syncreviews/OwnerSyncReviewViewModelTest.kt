package id.dagara.app.ui.syncreviews

import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewActionResult
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.data.repository.v1.OwnerSyncReviewPage
import id.dagara.app.data.repository.v1.OwnerSyncReviewRepository
import id.dagara.app.data.repository.v1.SyncReviewCashImpact
import id.dagara.app.data.repository.v1.SyncReviewParsedSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerSyncReviewViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleItem(
        id: String = "rev-1",
        reasonCode: String = "OFFLINE_PRICE_CONFLICT",
        status: String = "PENDING",
    ) = OwnerSyncReviewItem(
        id = id,
        kind = "CHECKOUT",
        deviceId = "dev-1",
        clientGeneratedId = "cg-1",
        cashierUserId = "cashier-1",
        cashierName = "Rani",
        cashSessionId = "sess-1",
        reasonCode = reasonCode,
        status = status,
        resolutionNote = null,
        resolvedByName = null,
        resolvedAt = null,
        resultingResourceId = null,
        createdAt = "2026-12-13T10:00:00Z",
        summary = SyncReviewParsedSummary(
            reasonLabel = "Konflik harga",
            explanation = null,
            payloadSummary = emptyList(),
            priceDiffs = emptyList(),
            canAcceptClientValues = status == "PENDING",
            canAcceptAdjustedTime = false,
        ),
    )

    private class FakeReviewRepo(
        private val items: List<OwnerSyncReviewItem>,
    ) : OwnerSyncReviewRepository {
        override val pendingCountFlow = MutableStateFlow<Int?>(null)
        var lastListStatus: String? = null
        var lastListKind: String? = null
        var dismissCalls = 0
        var acceptClientCalls = 0

        override suspend fun listReviews(
            page: Int,
            limit: Int,
            status: String?,
            kind: String?,
            cashierId: String?,
            startDate: String?,
            endDate: String?,
        ): RepositoryResult<OwnerSyncReviewPage> {
            lastListStatus = status
            lastListKind = kind
            return RepositoryResult.Success(
                OwnerSyncReviewPage(
                    data = items,
                    total = items.size.toLong(),
                    page = page,
                    limit = limit,
                    totalPages = 1,
                ),
            )
        }

        override suspend fun getPendingCount(): RepositoryResult<Int> =
            RepositoryResult.Success(items.count { it.status == "PENDING" })

        override suspend fun getReviewDetail(id: String): RepositoryResult<OwnerSyncReviewItem> =
            RepositoryResult.Success(items.first { it.id == id })

        override suspend fun acceptReview(
            id: String,
            note: String,
            customerId: String?,
        ): RepositoryResult<OwnerSyncReviewActionResult> = retryReview(id)

        override suspend fun retryReview(id: String): RepositoryResult<OwnerSyncReviewActionResult> =
            RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = items.first { it.id == id }.copy(status = "ACCEPTED"),
                    resultingResourceId = "trx-1",
                    flags = emptyList(),
                    cashImpact = null,
                ),
            )

        override suspend fun acceptClientValues(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult> {
            acceptClientCalls++
            return RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = items.first { it.id == id }.copy(status = "ACCEPTED", resolutionNote = note),
                    resultingResourceId = "trx-1",
                    flags = listOf("CLIENT_VALUES_ACCEPTED_BY_OWNER"),
                    cashImpact = null,
                ),
            )
        }

        override suspend fun acceptAdjustedTime(id: String, note: String): RepositoryResult<OwnerSyncReviewActionResult> =
            RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = items.first { it.id == id }.copy(status = "ACCEPTED", resolutionNote = note),
                    resultingResourceId = "trx-1",
                    flags = listOf("OCCURRED_AT_ADJUSTED_BY_OWNER"),
                    cashImpact = null,
                ),
            )

        override suspend fun dismissReview(id: String, reason: String): RepositoryResult<OwnerSyncReviewActionResult> {
            dismissCalls++
            return RepositoryResult.Success(
                OwnerSyncReviewActionResult(
                    review = items.first { it.id == id }.copy(status = "DISMISSED", resolutionNote = reason),
                    resultingResourceId = null,
                    flags = emptyList(),
                    cashImpact = SyncReviewCashImpact(
                        cashSalesImpact = -125000L,
                        cashExpenseImpact = 0L,
                        netCashImpact = -125000L,
                        note = "Kas shift tidak bertambah Rp 125.000",
                    ),
                ),
            )
        }
    }

    @Test
    fun acceptClientValuesRequiresNonBlankNoteAndDismissRequiresAtLeastFiveChars() = runTest(dispatcher) {
        val item = sampleItem()
        val repo = FakeReviewRepo(listOf(item))
        val vm = OwnerSyncReviewViewModel(repo)
        advanceUntilIdle()

        vm.openReviewDetail(item)
        advanceUntilIdle()

        vm.acceptClientValues("   ")
        advanceUntilIdle()
        assertEquals(0, repo.acceptClientCalls)
        assertNotNull(vm.uiState.value.actionError)

        vm.dismissSelectedReview("abc")
        advanceUntilIdle()
        assertEquals(0, repo.dismissCalls)
        assertTrue(vm.uiState.value.actionError!!.contains("minimal 5 huruf"))

        vm.dismissSelectedReview("Dibatalkan kasir")
        advanceUntilIdle()
        assertEquals(1, repo.dismissCalls)
        assertEquals(-125000L, vm.uiState.value.lastCashImpact?.netCashImpact)
        assertTrue(vm.uiState.value.actionMessage!!.contains("Kas shift"))
    }

    @Test
    fun filterSelectionTriggersReloadWithSelectedParams() = runTest(dispatcher) {
        val repo = FakeReviewRepo(listOf(sampleItem()))
        val vm = OwnerSyncReviewViewModel(repo)
        advanceUntilIdle()

        vm.selectStatus("ACCEPTED")
        advanceUntilIdle()
        assertEquals("ACCEPTED", repo.lastListStatus)

        vm.selectKind("CASH_EXPENSE")
        advanceUntilIdle()
        assertEquals("CASH_EXPENSE", repo.lastListKind)
    }
}
