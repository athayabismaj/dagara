package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.remote.ApiErrorCodes
import com.tbterminal.app.data.remote.NetworkResult
import com.tbterminal.app.data.remote.dto.ReceiptBankAccountDto
import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.BankAccountUpsertV1RequestDto
import com.tbterminal.app.data.remote.v1.BankAccountV1Api
import com.tbterminal.app.data.remote.v1.BankAccountV1Dto
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import com.tbterminal.app.data.sync.catalog.CatalogSyncRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BankAccount(
    val id: String,
    val outletId: String? = null,
    val bankName: String,
    val accountNumber: String,
    val accountHolder: String,
    val showOnReceipt: Boolean = true,
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
    val createdAt: String = "",
    val updatedAt: String = "",
)

data class BankAccountUpsertCommand(
    val outletId: String? = null,
    val bankName: String,
    val accountNumber: String,
    val accountHolder: String,
    val showOnReceipt: Boolean = true,
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
)

interface BankAccountRepository {
    suspend fun listBankAccounts(isActive: Boolean? = null): RepositoryResult<List<BankAccount>>

    suspend fun createBankAccount(command: BankAccountUpsertCommand): RepositoryResult<BankAccount>

    suspend fun updateBankAccount(
        id: String,
        command: BankAccountUpsertCommand,
    ): RepositoryResult<BankAccount>

    suspend fun deleteBankAccount(id: String): RepositoryResult<Unit>

    suspend fun swapSortOrder(
        first: BankAccount,
        second: BankAccount,
    ): RepositoryResult<List<BankAccount>> =
        RepositoryResult.Error("UNSUPPORTED", "Urutan rekening bank tidak didukung.")
}

class V1BankAccountRepository(
    private val apiProvider: () -> BankAccountV1Api,
    private val localAppSettingsDataSource: LocalAppSettingsDataSource? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BankAccountRepository {

    private val api: BankAccountV1Api
        get() = apiProvider()

    override suspend fun listBankAccounts(isActive: Boolean?): RepositoryResult<List<BankAccount>> =
        withContext(ioDispatcher) {
            safeApiCall { api.listBankAccounts(isActive = isActive) }.toRepositoryResult { envelope ->
                val list = envelope.data.orEmpty()
                    .map { it.toDomain() }
                    .sortedWith(SORT_ORDER_COMPARATOR)
                if (isActive == null) {
                    persistReceiptBankAccountsCache(list)
                }
                RepositoryResult.Success(list)
            }.mapBankError()
        }

    override suspend fun createBankAccount(command: BankAccountUpsertCommand): RepositoryResult<BankAccount> =
        withContext(ioDispatcher) {
            val validationError = validateCommand(command)
            if (validationError != null) {
                return@withContext RepositoryResult.Error(ApiErrorCodes.VALIDATION_ERROR, validationError)
            }
            val request = command.toRequestDto()
            val result = safeApiCall { api.createBankAccount(request) }.toRepositoryResult { envelope ->
                val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                    code = "BANK_ACCOUNT_CREATE_FAILED",
                    message = "Data rekening bank hasil penyimpanan kosong.",
                )
                RepositoryResult.Success(dto.toDomain())
            }.mapBankError()
            if (result is RepositoryResult.Success) {
                refreshReceiptCacheFromServerBestEffort()
            }
            result
        }

    override suspend fun updateBankAccount(
        id: String,
        command: BankAccountUpsertCommand,
    ): RepositoryResult<BankAccount> = withContext(ioDispatcher) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) {
            return@withContext RepositoryResult.Error(ApiErrorCodes.VALIDATION_ERROR, "ID rekening bank tidak valid.")
        }
        val validationError = validateCommand(command)
        if (validationError != null) {
            return@withContext RepositoryResult.Error(ApiErrorCodes.VALIDATION_ERROR, validationError)
        }
        val request = command.toRequestDto()
        val result = safeApiCall { api.updateBankAccount(cleanId, request) }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "BANK_ACCOUNT_UPDATE_FAILED",
                message = "Data rekening bank hasil pembaruan kosong.",
            )
            RepositoryResult.Success(dto.toDomain())
        }.mapBankError()
        if (result is RepositoryResult.Success) {
            refreshReceiptCacheFromServerBestEffort()
        }
        result
    }

    override suspend fun deleteBankAccount(id: String): RepositoryResult<Unit> =
        withContext(ioDispatcher) {
            val cleanId = id.trim()
            if (cleanId.isEmpty()) {
                return@withContext RepositoryResult.Error(ApiErrorCodes.VALIDATION_ERROR, "ID rekening bank tidak valid.")
            }
            val result = safeApiCall { api.deleteBankAccount(cleanId) }.toRepositoryResult { envelope ->
                val deleted = envelope.data?.deleted ?: true
                if (!deleted) {
                    RepositoryResult.Error("BANK_ACCOUNT_DELETE_FAILED", "Rekening bank gagal dihapus.")
                } else {
                    RepositoryResult.Success(Unit)
                }
            }.mapBankError()
            if (result is RepositoryResult.Success) {
                refreshReceiptCacheFromServerBestEffort()
            }
            result
        }

    override suspend fun swapSortOrder(
        first: BankAccount,
        second: BankAccount,
    ): RepositoryResult<List<BankAccount>> = withContext(ioDispatcher) {
        val (firstOrder, secondOrder) = if (first.sortOrder == second.sortOrder) {
            (first.sortOrder + 1) to first.sortOrder
        } else {
            second.sortOrder to first.sortOrder
        }
        val r1 = safeApiCall {
            api.updateBankAccount(
                first.id,
                BankAccountUpsertV1RequestDto(
                    outletId = first.outletId,
                    bankName = first.bankName,
                    accountNumber = first.accountNumber,
                    accountHolder = first.accountHolder,
                    showOnReceipt = first.showOnReceipt,
                    sortOrder = firstOrder,
                    isActive = first.isActive,
                ),
            )
        }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it) }
                ?: RepositoryResult.Error("BANK_ACCOUNT_UPDATE_FAILED", "Gagal memperbarui urutan rekening.")
        }.mapBankError()
        if (r1 !is RepositoryResult.Success) {
            return@withContext when (r1) {
                is RepositoryResult.Error -> r1
                is RepositoryResult.Exception -> r1
                is RepositoryResult.Success -> error("unreachable")
            }
        }
        val r2 = safeApiCall {
            api.updateBankAccount(
                second.id,
                BankAccountUpsertV1RequestDto(
                    outletId = second.outletId,
                    bankName = second.bankName,
                    accountNumber = second.accountNumber,
                    accountHolder = second.accountHolder,
                    showOnReceipt = second.showOnReceipt,
                    sortOrder = secondOrder,
                    isActive = second.isActive,
                ),
            )
        }.toRepositoryResult { envelope ->
            envelope.data?.let { RepositoryResult.Success(it) }
                ?: RepositoryResult.Error("BANK_ACCOUNT_UPDATE_FAILED", "Gagal memperbarui urutan rekening.")
        }.mapBankError()
        if (r2 !is RepositoryResult.Success) {
            return@withContext when (r2) {
                is RepositoryResult.Error -> r2
                is RepositoryResult.Exception -> r2
                is RepositoryResult.Success -> error("unreachable")
            }
        }
        listBankAccounts(isActive = null)
    }

    private suspend fun refreshReceiptCacheFromServerBestEffort() {
        val ds = localAppSettingsDataSource ?: return
        val res = runCatching { safeApiCall { api.listBankAccounts(isActive = null) } }.getOrNull()
        if (res is NetworkResult.Success) {
            val list = res.data.data.orEmpty()
                .map { it.toDomain() }
                .sortedWith(SORT_ORDER_COMPARATOR)
            persistReceiptBankAccountsCache(list, ds)
        }
    }

    private suspend fun persistReceiptBankAccountsCache(
        accounts: List<BankAccount>,
        ds: LocalAppSettingsDataSource? = localAppSettingsDataSource,
    ) {
        if (ds == null) return
        val visibleForReceipt = accounts
            .filter { it.isActive && it.showOnReceipt }
            .sortedWith(SORT_ORDER_COMPARATOR)
            .map {
                ReceiptBankAccountDto(
                    id = it.id,
                    bankName = it.bankName,
                    accountNumber = it.accountNumber,
                    accountHolder = it.accountHolder,
                    sortOrder = it.sortOrder,
                )
            }
        val encoded = CatalogSyncRepository.encodeBankAccounts(visibleForReceipt)
        runCatching {
            ds.updateReceiptMediaState(
                bankAccountsJson = encoded,
                updateBankAccounts = true,
            )
        }
    }

    private fun validateCommand(command: BankAccountUpsertCommand): String? {
        val bank = command.bankName.trim()
        val number = command.accountNumber.trim()
        val holder = command.accountHolder.trim()
        return when {
            bank.isEmpty() -> "Nama bank wajib diisi."
            bank.length > 60 -> "Nama bank maksimal 60 karakter."
            number.isEmpty() -> "Nomor rekening wajib diisi."
            number.length > 40 -> "Nomor rekening maksimal 40 karakter."
            holder.isEmpty() -> "Nama pemilik rekening wajib diisi."
            holder.length > 100 -> "Nama pemilik rekening maksimal 100 karakter."
            else -> null
        }
    }

    private fun BankAccountUpsertCommand.toRequestDto(): BankAccountUpsertV1RequestDto =
        BankAccountUpsertV1RequestDto(
            outletId = outletId?.trim()?.takeIf(String::isNotEmpty),
            bankName = bankName.trim(),
            accountNumber = accountNumber.trim(),
            accountHolder = accountHolder.trim(),
            showOnReceipt = showOnReceipt,
            sortOrder = sortOrder,
            isActive = isActive,
        )

    private fun <T> RepositoryResult<T>.mapBankError(): RepositoryResult<T> {
        if (this !is RepositoryResult.Error) return this
        val friendly = when (code.trim().uppercase()) {
            ApiErrorCodes.BANK_ACCOUNT_NOT_FOUND -> "Rekening bank tidak ditemukan."
            ApiErrorCodes.OUTLET_NOT_FOUND -> "Outlet yang dipilih tidak ditemukan."
            else -> message
        }
        return copy(message = friendly)
    }

    private fun BankAccountV1Dto.toDomain(): BankAccount = BankAccount(
        id = id,
        outletId = outletId,
        bankName = bankName,
        accountNumber = accountNumber,
        accountHolder = accountHolder,
        showOnReceipt = showOnReceipt,
        sortOrder = sortOrder,
        isActive = isActive,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {
        internal val SORT_ORDER_COMPARATOR: Comparator<BankAccount> =
            compareBy<BankAccount>({ it.sortOrder }, { it.bankName.lowercase() }, { it.id })
    }
}
