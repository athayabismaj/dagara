package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.CashEntry
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.ServerUnavailabilityClassifier
import id.dagara.app.data.remote.safeApiCall
import id.dagara.app.data.remote.v1.CashEntryVoidDto
import id.dagara.app.data.remote.v1.CashExpenseDto
import id.dagara.app.data.remote.v1.CashInDto
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.CreateCashExpenseRequestDto
import id.dagara.app.data.remote.v1.VoidCashEntryRequestDto
import id.dagara.app.data.repository.CashEntryRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.repository.toRepositoryResult
import id.dagara.app.data.sync.BackendHealthMonitor
import java.time.OffsetDateTime
import retrofit2.Response

class V1CashEntryRepository(
    private val apiProvider: () -> CashSessionV1Api,
    private val deviceIdProvider: () -> String,
    private val backendHealthMonitor: BackendHealthMonitor? = null,
) : CashEntryRepository {
    private val api: CashSessionV1Api get() = apiProvider()

    override suspend fun record(
        shiftId: String,
        type: CashMovementType,
        idempotencyKey: String,
        amount: Long,
        category: String,
        description: String,
    ): RepositoryResult<CashEntry> {
        val body = CreateCashExpenseRequestDto(idempotencyKey, amount, category, description)
        return when (type) {
            CashMovementType.CASH_OUT -> one({ api.createExpense(shiftId, body, deviceIdProvider()) }) { it.toEntry() }
            CashMovementType.CASH_IN -> one({ api.createCashIn(shiftId, body, deviceIdProvider()) }) { it.toEntry() }
        }
    }

    override suspend fun cancel(
        shiftId: String,
        type: CashMovementType,
        entryId: String,
        idempotencyKey: String,
        reason: String,
    ): RepositoryResult<CashEntry> {
        val body = VoidCashEntryRequestDto(idempotencyKey, reason)
        return when (type) {
            CashMovementType.CASH_OUT -> one({ api.voidExpense(shiftId, entryId, body) }) { it.toEntry() }
            CashMovementType.CASH_IN -> one({ api.voidCashIn(shiftId, entryId, body) }) { it.toEntry() }
        }
    }

    override suspend fun entries(shiftId: String): RepositoryResult<List<CashEntry>> {
        val out = one({ api.listExpenses(shiftId, includeVoided = true) }) { rows -> rows.map { it.toEntry() } }
        if (out !is RepositoryResult.Success) return out
        val incoming = one({ api.listCashIns(shiftId, includeVoided = true) }) { rows -> rows.map { it.toEntry() } }
        if (incoming !is RepositoryResult.Success) return incoming
        return RepositoryResult.Success(out.data + incoming.data)
    }

    private suspend fun <D, T> one(call: suspend () -> Response<ApiEnvelope<D>>, map: (D) -> T): RepositoryResult<T> {
        val result: RepositoryResult<T> = safeApiCall { call() }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(map(it)) }
                ?: RepositoryResult.Error("EMPTY_RESPONSE", "Jawaban server tidak lengkap. Coba lagi.")
        }
        when {
            result is RepositoryResult.Success -> backendHealthMonitor?.markConnected()
            ServerUnavailabilityClassifier.isServerUnavailable(result) -> backendHealthMonitor?.markUnreachable()
        }
        return result
    }
}

private fun CashExpenseDto.toEntry() =
    cashEntry(id, CashMovementType.CASH_OUT, amount, category, description, expenseNumber, occurredAt.ifBlank { createdAt }, void)

private fun CashInDto.toEntry() =
    cashEntry(id, CashMovementType.CASH_IN, amount, category, description, cashInNumber, occurredAt.ifBlank { createdAt }, void)

private fun cashEntry(
    id: String, type: CashMovementType, amount: Long, category: String, description: String, number: String, occurredAt: String, void: CashEntryVoidDto?,
) = CashEntry(
    id = id,
    type = type,
    amount = amount,
    category = category,
    // Catatan wajib di server: yang kosong dikirim sebagai nama kategorinya.
    note = description.trim().takeUnless { it.equals(category.trim(), ignoreCase = true) }.orEmpty(),
    number = number.takeIf(String::isNotBlank),
    occurredAt = occurredAt.toMillis(),
    cancellation = void?.let { CashEntry.Cancellation(it.reason.trim(), it.voidedAt.toMillis()) },
)

private fun String.toMillis(): Long = runCatching { OffsetDateTime.parse(this).toInstant().toEpochMilli() }.getOrDefault(0L)
