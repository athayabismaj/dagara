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
    CUSTOMER;

    val isSupported: Boolean
        get() = true

    companion object {
        val supported: Set<SyncEntityType> = setOf(TRANSACTION, CASH_SESSION, CASH_EXPENSE, CUSTOMER)
    }
}

enum class AppDataMode {
    OFFLINE_ONLY,
    SYNC_SERVER
}
