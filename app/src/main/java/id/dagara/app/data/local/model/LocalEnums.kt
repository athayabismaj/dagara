package id.dagara.app.data.local.model

enum class SyncStatus {
    PENDING,
    SYNCING,
    SYNCED,
    FAILED,
    CONFLICT,
    IN_REVIEW,

    /** Pemilik memutuskan tidak mencatat data ini. Barisnya tetap disimpan, tidak pernah dikirim lagi. */
    DISMISSED;

    /** Masih ada di HP ini saja: belum tercatat di server dan belum diputuskan pemilik. */
    val isUnsent: Boolean get() = this != SYNCED && this != DISMISSED
}

enum class SyncOperation {
    CREATE,
    UPDATE,
    DELETE
}

enum class SyncEntityType {
    TRANSACTION,
    CASH_SESSION,
    CASH_EXPENSE,
    CUSTOMER,
    CASH_IN;

    val isSupported: Boolean
        get() = true

    companion object {
        val supported: Set<SyncEntityType> = setOf(TRANSACTION, CASH_SESSION, CASH_EXPENSE, CUSTOMER, CASH_IN)

        /** Catatan kas laci: keduanya tersimpan di `local_cash_expenses`. */
        val cashEntries: List<SyncEntityType> = listOf(CASH_EXPENSE, CASH_IN)

        /** Yang mengubah uang di laci. */
        val drawerEntries: Set<SyncEntityType> = cashEntries.toSet() + TRANSACTION
    }
}

enum class AppDataMode {
    OFFLINE_ONLY,
    SYNC_SERVER
}
