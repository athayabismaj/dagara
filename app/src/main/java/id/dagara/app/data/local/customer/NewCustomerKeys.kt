package id.dagara.app.data.local.customer

import id.dagara.app.data.local.database.PendingSubmissionRecord
import id.dagara.app.data.local.database.PendingSubmissionScopes
import id.dagara.app.data.local.database.PendingSubmissionStatus
import id.dagara.app.data.local.database.PendingSubmissionStore
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.sync.runSuspendCatching
import id.dagara.app.data.sync.v1.SyncPayloads
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Kunci pembuatan pelanggan baru, disimpan di HP sebelum dikirim. Selama hasilnya belum diketahui, menyimpan orang yang sama
 * (nama dan telepon) memakai kunci yang sama, juga setelah aplikasi mati, jadi server tidak mencatatnya dua kali.
 */
class NewCustomerKeys(
    private val store: PendingSubmissionStore,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun keyFor(command: CustomerCommand): String {
        val person = Person(command.name.trim(), command.phone?.trim().orEmpty())
        val unresolved = store.load(PendingSubmissionScopes.CUSTOMER_CREATE)
        if (unresolved != null && unresolved.person() == person) return unresolved.idempotencyKey
        val key = SyncPayloads.newClientGeneratedId()
        val now = clockMillis()
        store.save(
            PendingSubmissionRecord(
                scope = PendingSubmissionScopes.CUSTOMER_CREATE,
                idempotencyKey = key,
                intentJson = Json.encodeToString(Person.serializer(), person),
                status = PendingSubmissionStatus.IN_FLIGHT,
                createdAt = now,
                updatedAt = now,
            )
        )
        return key
    }

    /** Pelanggannya sudah tersimpan di server atau di antrean; orang berikutnya yang bernama sama adalah orang lain. */
    suspend fun onSaved() = store.clear(PendingSubmissionScopes.CUSTOMER_CREATE)

    private suspend fun PendingSubmissionRecord.person(): Person? =
        runSuspendCatching { Json.decodeFromString(Person.serializer(), intentJson) }.getOrNull()

    @Serializable
    private data class Person(val name: String, val phone: String)
}
