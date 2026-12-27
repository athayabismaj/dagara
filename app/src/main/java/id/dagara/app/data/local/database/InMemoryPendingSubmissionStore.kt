package id.dagara.app.data.local.database

/** Untuk pemanggil tanpa penyimpanan, misalnya pratinjau. Isinya hilang bersama halamannya. */
internal class InMemoryPendingSubmissionStore : PendingSubmissionStore {
    private val records = mutableMapOf<String, PendingSubmissionRecord>()

    override suspend fun load(scope: String) = records[scope]

    override suspend fun loadByScopePrefix(scopePrefix: String) = records.values.filter { it.scope.startsWith(scopePrefix) }

    override suspend fun save(record: PendingSubmissionRecord): Boolean {
        records[record.scope] = record
        return true
    }

    override suspend fun clear(scope: String) {
        records.remove(scope)
    }

    override suspend fun purgeExpired() = Unit
}
