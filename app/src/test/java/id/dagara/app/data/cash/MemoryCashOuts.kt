package id.dagara.app.data.cash

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.repository.CashReconciliationRepository

/** Pengirim kas keluar di atas [repository]; catatannya hanya di memori. */
internal fun memoryCashOuts(repository: CashReconciliationRepository) = CashOutSubmitter(MemoryPendingSubmissions(), post = repository::send)

internal class MemoryPendingSubmissions : PendingSubmissionStore {
    val records = linkedMapOf<String, PendingSubmissionRecord>()
    override suspend fun load(scope: String): PendingSubmissionRecord? = records[scope]
    override suspend fun loadByScopePrefix(scopePrefix: String) = records.values.filter { it.scope.startsWith(scopePrefix) }
    override suspend fun save(record: PendingSubmissionRecord): Boolean { records[record.scope] = record; return true }
    override suspend fun clear(scope: String) { records.remove(scope) }
    override suspend fun purgeExpired() = Unit
}
