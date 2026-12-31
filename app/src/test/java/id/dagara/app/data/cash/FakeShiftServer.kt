package id.dagara.app.data.cash

import id.dagara.app.data.hours.hoursDto
import id.dagara.app.data.hours.toBusinessHours
import id.dagara.app.data.local.database.RoomPendingSubmissionStore
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.v1.BusinessHoursDto
import id.dagara.app.data.remote.v1.BusinessHoursV1Api
import id.dagara.app.data.remote.v1.CashEntryVoidDto
import id.dagara.app.data.remote.v1.CashExpenseDto
import id.dagara.app.data.remote.v1.CashInDto
import id.dagara.app.data.remote.v1.CashSessionDto
import id.dagara.app.data.remote.v1.CashSessionSummaryDto
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.CashierSyncReviewDto
import id.dagara.app.data.remote.v1.CashierTransactionDto
import id.dagara.app.data.remote.v1.CreateCashExpenseRequestDto
import id.dagara.app.data.remote.v1.OpenCashSessionRequestDto
import id.dagara.app.data.remote.v1.SyncCashExpenseRequestDto
import id.dagara.app.data.remote.v1.SyncCheckoutRequestDto
import id.dagara.app.data.remote.v1.SyncCloseCashSessionRequestDto
import id.dagara.app.data.remote.v1.SyncEntityRefDto
import id.dagara.app.data.remote.v1.SyncOpenCashSessionRequestDto
import id.dagara.app.data.remote.v1.SyncResponseDataDto
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.remote.v1.TransactionV1Api
import id.dagara.app.data.remote.v1.VoidCashEntryRequestDto
import id.dagara.app.data.repository.v1.V1CashReconciliationRepository
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.ui.transaksi.barangmasuk.unusedProxy
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import retrofit2.Response

internal class ServerReview(val save: () -> String, var status: String = "PENDING")

/** Satu shift seperti yang tersimpan di server. */
internal class ServerShift(
    val id: String,
    val openingCash: Long,
    val openedAt: String,
    val terminal: String,
    /** Hanya shift yang dibuka lewat sinkron yang punya identitas dari HP; buka shift online tidak menyimpannya. */
    val clientId: String?,
) {
    var closedAt: String? = null
    var closingCash: Long? = null
    var closeCount = 0
    var expectedAtClose: Long? = null
    var cashSales = 0L
    var receivableCash = 0L
    /** Kas masuk yang tidak dirinci di [cashIns]. */
    var otherCashIn = 0L
    var returnedCash = 0L
    var hasPendingReviews = false
    val saleIds = mutableListOf<String>()
    val expenses = mutableListOf<CashExpenseDto>()
    val cashIns = mutableListOf<CashInDto>()
    var closedByOwner = false
    var isCashCounted = true

    val isOpen: Boolean get() = closedAt == null
    val manualCashIn: Long get() = otherCashIn + cashIns.filter { it.void == null }.sumOf { it.amount }
    val cashOut: Long get() = expenses.filter { it.void == null }.sumOf { it.amount }
    val expectedCash: Long get() = openingCash + cashSales + receivableCash + manualCashIn - cashOut - returnedCash
}

/**
 * Aturan shift di dagara-be: satu shift terbuka per kasir, kunci idempotensi menyimpan hanya yang berhasil, kiriman sinkron
 * dikenali lewat `clientGeneratedId`, dan item yang induknya belum ada ditunda dengan 409.
 */
internal class FakeShiftServer(private val clockMillis: () -> Long) {
    val shifts = mutableListOf<ServerShift>()
    val reviews = mutableListOf<String>()

    /** Tinjauan di server; kuncinya `clientGeneratedId`. */
    private val reviewItems = linkedMapOf<String, ServerReview>()

    /** Kiriman ini masuk tinjauan pemilik, bukan langsung tersimpan. */
    var sendsToReview = false

    /** Pemilik menerima atau tidak mencatat semua yang sedang ditinjau. */
    fun decideReviews(isAccepted: Boolean) = reviewItems.filterValues { it.status == "PENDING" }.forEach { (clientId, review) ->
        review.status = if (isAccepted) "ACCEPTED" else "DISMISSED"
        if (isAccepted) syncedIds[clientId] = review.save()
    }

    /** Nama endpoint yang dipanggil, urut datangnya. */
    val calls = mutableListOf<String>()

    /** Tersimpan di server, tetapi jawabannya tidak sampai ke HP dan internet putus. */
    val losesAnswerOf = mutableSetOf<String>()

    /** Dijawab sebelum kunci atau identitasnya dicari. */
    val answers = mutableMapOf<String, Response<Any>>()

    /** Jawaban di [answers] dipakai terus sampai dibuang. */
    var repeatsAnswers = false

    /** Internet putus: tidak ada yang sampai. */
    var isDown = false

    /** Kiriman pasti tidak berangkat, bukan jawaban yang hilang. */
    var refusesConnection = false
    private val byKey = mutableMapOf<String, Any>()
    private val syncedIds = mutableMapOf<String, String>()

    /** Jam buka toko; bawaannya mati seperti di server. */
    var hours: BusinessHoursDto = hoursDto(enabled = false)

    /** Berapa kali jam buka dibaca; dipisah dari [calls] karena tidak mengubah apa pun. */
    var hoursReads = 0

    /** Persetujuan PIN pemilik yang belum dipakai. */
    val approvals = mutableSetOf<String>()

    /** Persetujuan yang sudah dipakai membuka shift. */
    val usedApprovals = mutableSetOf<String>()

    /** Kiriman terakhir ini hilang di jalan sebelum sampai server, dan HP tidak bisa membedakannya. */
    val losesRequestOf = mutableSetOf<String>()
    private val openRequests = mutableMapOf<String, OpenCashSessionRequestDto>()

    val hoursApi: BusinessHoursV1Api = object : BusinessHoursV1Api by unusedProxy<BusinessHoursV1Api>() {
        override suspend fun getBusinessHours(outletId: String): Response<ApiEnvelope<BusinessHoursDto>> {
            hoursReads++
            if (isDown || refusesConnection) throw IOException("unexpected end of stream")
            return Response.success(ApiEnvelope(data = hours))
        }
    }

    /** Aturan `POST /sales/cash-sessions/open`: kunci dulu, lalu shift terbuka, lalu jam buka. Penolakan tidak menyimpan kuncinya. */
    private fun openOnline(request: OpenCashSessionRequestDto): Response<ApiEnvelope<CashSessionDto>> {
        val before = openRequests[request.idempotencyKey]
        if (before != null && before != request) return refusal(409, "IDEMPOTENCY_KEY_REUSED")
        return once("open:${request.idempotencyKey}") {
            if (active != null) return@once refusal(409, "ACTIVE_CASH_SESSION_EXISTS")
            val rules = hours.toBusinessHours()
            val at = Instant.ofEpochMilli(clockMillis())
            if (!rules.allowsShiftOpenAt(at) && rules.activePermit?.isActiveAt(at) != true) {
                val approval = request.managerApprovalId
                if (approval == null) {
                    val next = rules.nextOpenAfter(at)
                    return@once refusal(422, "OUTSIDE_BUSINESS_HOURS", """{"nextOpenAt":"$next","shiftOpenFrom":"${next?.minusSeconds(1_800)}","timezone":"${hours.timezone}"}""")
                }
                if (!approvals.remove(approval)) return@once refusal(404, "MANAGER_APPROVAL_NOT_FOUND")
                usedApprovals += approval
            }
            openRequests[request.idempotencyKey] = request
            Response.success(201, ApiEnvelope(data = dto(addShift(request.openingCash))))
        }
    }

    val active: ServerShift? get() = shifts.firstOrNull { it.isOpen }

    fun addShift(openingCash: Long, clientId: String? = null, terminal: String = TERMINAL, openedAt: String = now()): ServerShift =
        ServerShift("srv-shift-${shifts.size + 1}", openingCash, openedAt, terminal, clientId).also(shifts::add)

    /** Pemilik menutup paksa shift yang sedang terbuka. */
    fun closeByOwner(closingCash: Long, isCounted: Boolean = true) {
        val shift = active!!
        shift.closedByOwner = true
        shift.isCashCounted = isCounted
        close(shift, closingCash, now())
    }

    /** Kas keluar yang sudah tersimpan dengan [key], tetapi jawabannya tidak pernah sampai ke versi lama. */
    fun expenseSentByOldVersion(shift: ServerShift, key: String, amount: Long, category: String, description: String) {
        byKey["expense:$key"] = expense(shift, amount, category, description)
    }

    private fun now(): String = Instant.ofEpochMilli(clockMillis()).toString()

    @Suppress("UNCHECKED_CAST")
    private fun <T> handle(name: String, answer: () -> Response<T>): Response<T> {
        calls += name
        if (refusesConnection) throw java.net.ConnectException("refused")
        if (isDown) throw IOException("unexpected end of stream")
        if (name in losesRequestOf) {
            losesRequestOf.clear()
            isDown = true
            throw SocketTimeoutException("Read timed out")
        }
        (if (repeatsAnswers) answers[name] else answers.remove(name))?.let { return it as Response<T> }
        val result = answer()
        if (name in losesAnswerOf) {
            losesAnswerOf.clear()
            isDown = true
            throw SocketTimeoutException("Read timed out")
        }
        return result
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> once(key: String, create: () -> Response<ApiEnvelope<T>>): Response<ApiEnvelope<T>> {
        byKey[key]?.let { return Response.success(200, ApiEnvelope(data = it as T)) }
        return create().also { response -> response.body()?.data?.let { byKey[key] = it } }
    }

    private fun dto(shift: ServerShift) = CashSessionDto(
        id = shift.id, sessionNumber = "SHF-${shift.id.takeLast(1)}", terminalCode = shift.terminal, cashierUserId = "kasir-1",
        cashierName = "Sari", status = if (shift.isOpen) "OPEN" else "CLOSED", openedAt = shift.openedAt, closedAt = shift.closedAt,
        openingCash = shift.openingCash, expectedCash = shift.expectedCash, closingCash = shift.closingCash,
        difference = shift.closingCash?.let { it - shift.expectedCash }, totalCashSales = shift.cashSales,
        totalExpenses = shift.cashOut, totalCashInReceivable = shift.receivableCash, totalManualCashIn = shift.manualCashIn,
        totalCashOutReversal = shift.returnedCash, hasPendingReviews = shift.hasPendingReviews,
        transactionCount = shift.saleIds.size.toLong(), totalSales = shift.cashSales, netCashSales = shift.cashSales - shift.returnedCash,
        totalNonCashSales = 0, closedByUserId = if (shift.isOpen) null else if (shift.closedByOwner) "pemilik-1" else "kasir-1",
        closedByName = if (shift.closedByOwner) "Budi" else null, closeMode = if (shift.closedByOwner) "FORCE" else null, cashCounted = shift.isCashCounted,
    )

    private fun close(shift: ServerShift, closingCash: Long, at: String) {
        shift.closedAt = at
        shift.closingCash = closingCash
        shift.closeCount++
        shift.expectedAtClose = shift.expectedCash
    }

    private fun expense(shift: ServerShift, amount: Long, category: String, description: String, occurredAt: String = now()) = CashExpenseDto(
        id = "exp-${shift.id}-${shift.expenses.size + 1}", expenseNumber = "EXP-${shift.expenses.size + 1}", cashSessionId = shift.id,
        amount = amount, category = category, description = description, occurredAt = occurredAt, createdBy = "kasir-1", createdByName = "Sari",
    ).also(shift.expenses::add)

    private fun cashIn(shift: ServerShift, amount: Long, category: String, description: String, occurredAt: String = now()) = CashInDto(
        id = "cash-in-${shift.cashIns.size + 1}", cashInNumber = "KMS-${shift.cashIns.size + 1}", cashSessionId = shift.id,
        amount = amount, category = category, description = description, occurredAt = occurredAt,
    ).also(shift.cashIns::add)

    private fun <T : Any> voidEntry(
        shiftId: String, entryId: String, request: VoidCashEntryRequestDto, entries: (ServerShift) -> MutableList<T>, idOf: (T) -> String,
        isVoided: (T) -> Boolean, voided: (T, CashEntryVoidDto) -> T,
    ): Response<ApiEnvelope<T>> = once("void:${request.idempotencyKey}") {
        val shift = shifts.first { it.id == shiftId }
        val rows = entries(shift)
        val index = rows.indexOfFirst { idOf(it) == entryId }
        when {
            !shift.isOpen -> refusal(409, "SESSION_NOT_OPEN")
            index < 0 -> refusal(404, "CASH_ENTRY_NOT_FOUND")
            isVoided(rows[index]) -> refusal(409, "CASH_ENTRY_ALREADY_VOIDED")
            else -> {
                rows[index] = voided(rows[index], CashEntryVoidDto(request.reason, now(), "Sari"))
                Response.success(201, ApiEnvelope(data = rows[index]))
            }
        }
    }

    val cashApi: CashSessionV1Api = object : CashSessionV1Api by unusedProxy<CashSessionV1Api>() {
        override suspend fun getActive(): Response<ApiEnvelope<CashSessionDto?>> = handle("active") { Response.success(ApiEnvelope(data = active?.let(::dto))) }

        override suspend fun open(request: OpenCashSessionRequestDto, deviceId: String) = handle("open") { openOnline(request) }

        override suspend fun get(id: String) = handle("get") {
            shifts.firstOrNull { it.id == id }?.let { Response.success(ApiEnvelope(data = dto(it))) } ?: refusal(404, "CASH_SESSION_NOT_FOUND")
        }

        override suspend fun summary(id: String) = handle("summary") {
            val shift = shifts.first { it.id == id }
            Response.success(
                ApiEnvelope(
                    data = CashSessionSummaryDto(
                        sessionId = shift.id, sessionNumber = "SHF-${shift.id.takeLast(1)}", terminalCode = shift.terminal,
                        status = if (shift.isOpen) "OPEN" else "CLOSED", openingCash = shift.openingCash, totalCashSales = shift.cashSales,
                        totalCashInReceivable = shift.receivableCash, totalManualCashIn = shift.manualCashIn, totalExpenses = shift.cashOut,
                        totalCashOutReversal = shift.returnedCash, expectedCash = shift.expectedCash, closingCash = shift.closingCash,
                        difference = shift.closingCash?.let { it - shift.expectedCash }, transactionCount = shift.saleIds.size.toLong(),
                        totalSales = shift.cashSales, netCashSales = shift.cashSales - shift.returnedCash, totalNonCashSales = 0,
                    )
                )
            )
        }

        override suspend fun createExpense(id: String, request: CreateCashExpenseRequestDto, deviceId: String) = handle("expense") {
            once("expense:${request.idempotencyKey}") {
                val shift = shifts.first { it.id == id }
                when {
                    !shift.isOpen -> refusal(409, "SESSION_NOT_OPEN")
                    !shift.hasPendingReviews && request.amount > shift.expectedCash -> refusal(422, "CASH_DRAWER_INSUFFICIENT", """{"expectedCash":${shift.expectedCash}}""")
                    else -> Response.success(201, ApiEnvelope(data = expense(shift, request.amount, request.category, request.description)))
                }
            }
        }

        override suspend fun listExpenses(id: String, includeVoided: Boolean?) = handle("expenses") {
            Response.success(ApiEnvelope(data = shifts.first { it.id == id }.expenses.filter { includeVoided == true || it.void == null }))
        }

        override suspend fun createCashIn(id: String, request: CreateCashExpenseRequestDto, deviceId: String) = handle("cash-in") {
            once("cash-in:${request.idempotencyKey}") {
                val shift = shifts.first { it.id == id }
                if (!shift.isOpen) refusal(409, "SESSION_NOT_OPEN")
                else Response.success(201, ApiEnvelope(data = cashIn(shift, request.amount, request.category, request.description)))
            }
        }

        override suspend fun listCashIns(id: String, includeVoided: Boolean?) = handle("cash-ins") {
            Response.success(ApiEnvelope(data = shifts.first { it.id == id }.cashIns.filter { includeVoided == true || it.void == null }))
        }

        override suspend fun voidExpense(id: String, entryId: String, request: VoidCashEntryRequestDto) = handle("void-expense") {
            voidEntry(id, entryId, request, { it.expenses }, { it.id }, { it.void != null }) { entry, void -> entry.copy(void = void) }
        }

        override suspend fun voidCashIn(id: String, entryId: String, request: VoidCashEntryRequestDto) = handle("void-cash-in") {
            voidEntry(id, entryId, request, { it.cashIns }, { it.id }, { it.void != null }) { entry, void -> entry.copy(void = void) }
        }
    }

    val syncApi: SyncV1Api = object : SyncV1Api by unusedProxy<SyncV1Api>() {
        override suspend fun openCashSession(body: RequestBody, deviceId: String) = handle("sync-open") {
            val request = SyncPayloads.json.decodeFromString<SyncOpenCashSessionRequestDto>(body.text())
            sync(request.clientGeneratedId) {
                if (active != null) return@handle refusal(409, "ACTIVE_CASH_SESSION_EXISTS", """{"retryable":true}""")
                addShift(request.openingCash, request.clientGeneratedId, openedAt = request.openedAt).id
            }
        }

        override suspend fun closeCashSession(body: RequestBody, deviceId: String) = handle("sync-close") {
            val request = SyncPayloads.json.decodeFromString<SyncCloseCashSessionRequestDto>(body.text())
            val shift = find(request.sessionRef) ?: return@handle missingShift()
            if (request.clientGeneratedId !in syncedIds && !shift.isOpen) {
                reviews += "SESSION_ALREADY_CLOSED"
                return@handle Response.success(202, ApiEnvelope(data = SyncResponseDataDto("IN_REVIEW", reasonCode = "SESSION_ALREADY_CLOSED")))
            }
            sync(request.clientGeneratedId) { close(shift, request.closingCash, request.closedAt); shift.id }
        }

        override suspend fun cashExpense(body: RequestBody, deviceId: String) = handle("sync-expense") {
            val request = SyncPayloads.json.decodeFromString<SyncCashExpenseRequestDto>(body.text())
            val shift = find(request.sessionRef) ?: return@handle missingShift()
            syncEntry(request.clientGeneratedId) { expense(shift, request.amount, request.category, request.description, request.occurredAt).id }
        }

        override suspend fun cashIn(body: RequestBody, deviceId: String) = handle("sync-cash-in") {
            val request = SyncPayloads.json.decodeFromString<SyncCashExpenseRequestDto>(body.text())
            val shift = find(request.sessionRef) ?: return@handle missingShift()
            syncEntry(request.clientGeneratedId) { cashIn(shift, request.amount, request.category, request.description, request.occurredAt).id }
        }

        override suspend fun checkout(body: RequestBody, deviceId: String) = handle("sync-checkout") {
            val request = SyncPayloads.json.decodeFromString<SyncCheckoutRequestDto>(body.text())
            val shift = find(request.sessionRef) ?: return@handle missingShift()
            syncEntry(request.clientGeneratedId) {
                shift.saleIds += request.receiptNumber
                shift.cashSales += request.totals.total
                "tx-${request.receiptNumber}"
            }
        }

        override suspend fun listReviews(deviceId: String, page: Int, limit: Int, status: String?): Response<ApiEnvelope<List<CashierSyncReviewDto>>> =
            handle("reviews") {
                val rows = reviewItems.map { (id, review) -> CashierSyncReviewDto(id = "rev-$id", kind = "CHECKOUT", clientGeneratedId = id, status = review.status, resultingResourceId = syncedIds[id]) }
                Response.success(ApiEnvelope(data = rows))
            }
    }

    val transactionApi: TransactionV1Api = object : TransactionV1Api by unusedProxy<TransactionV1Api>() {
        override suspend fun list(
            page: Int, limit: Int, search: String?, status: String?, paymentMethod: String?, cashierId: String?, customerId: String?,
            sessionId: String?, startDate: String?, endDate: String?, includeItems: Boolean?, flags: List<String>?, sort: String?,
            includeSummary: Boolean?,
        ): Response<ApiEnvelope<List<CashierTransactionDto>>> = handle("transactions") { Response.success(ApiEnvelope(data = emptyList())) }
    }

    /** Penjualan atau catatan kas; bisa masuk tinjauan. */
    private fun syncEntry(clientId: String, create: () -> String): Response<ApiEnvelope<SyncResponseDataDto>> {
        if (clientId in syncedIds || !sendsToReview && clientId !in reviewItems) return sync(clientId, create)
        reviewItems.getOrPut(clientId) { ServerReview(create) }
        return Response.success(202, ApiEnvelope(data = SyncResponseDataDto("IN_REVIEW", reviewId = "rev-$clientId", reasonCode = "OFFLINE_PRICE_CONFLICT")))
    }

    private inline fun sync(clientId: String, create: () -> String): Response<ApiEnvelope<SyncResponseDataDto>> {
        syncedIds[clientId]?.let { return Response.success(200, ApiEnvelope(data = SyncResponseDataDto("DUPLICATE", serverId = it))) }
        val id = create()
        syncedIds[clientId] = id
        return Response.success(201, ApiEnvelope(data = SyncResponseDataDto("CREATED", serverId = id, sessionNumber = "SHF-${id.takeLast(1)}")))
    }

    private fun find(ref: SyncEntityRefDto): ServerShift? =
        shifts.firstOrNull { shift -> ref.serverId?.let { it == shift.id } ?: (ref.clientGeneratedId == shift.clientId) }

    private fun <T> missingShift(): Response<T> = refusal(409, "OFFLINE_DEPENDENCY_MISSING", """{"retryable":true,"dependency":"cashSession"}""")

    private fun RequestBody.text(): String = Buffer().also(::writeTo).readUtf8()

    companion object {
        const val TERMINAL = "01"

        fun <T> refusal(status: Int, code: String, details: String = "null"): Response<T> = Response.error(
            status, """{"error":{"code":"$code","message":"x","details":$details}}""".toResponseBody("application/json".toMediaType()),
        )
    }
}

/** Repositori yang sungguhan di atas server ini, dengan catatan kiriman yang tersimpan di [database]. */
internal fun FakeShiftServer.repository(database: TbTerminalDatabase, clockMillis: () -> Long) = V1CashReconciliationRepository(
    apiProvider = { cashApi },
    deviceIdProvider = { "device-test" },
    currentUserIdProvider = { "kasir-1" },
    transactionApiProvider = { transactionApi },
)
