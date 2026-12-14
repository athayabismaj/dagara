package id.dagara.app.data.repository.v1

import id.dagara.app.data.local.cashexpense.CashMovementType
import id.dagara.app.data.model.CashExpense
import id.dagara.app.data.repository.CashReconciliationRepository
import id.dagara.app.data.repository.RepositoryResult
import java.math.BigDecimal

/**
 * Mutasi kas online (Fase 11b-1). Backend Go hanya mengenal pengeluaran kas
 * (`POST /sales/cash-sessions/{id}/expenses`); "kas masuk" manual tidak ada, jadi diblokir
 * saat online alih-alih dikirim sebagai pengeluaran (bug lama: kas masuk tercatat sebagai keluar).
 */
object CashMovementPolicy {
    const val CASH_IN_NOT_SUPPORTED = "CASH_IN_NOT_SUPPORTED"
    const val CASH_IN_NOT_SUPPORTED_MESSAGE =
        "Kas masuk belum didukung server. Catat hanya pengeluaran kas, atau minta pemilik mencatat penyesuaian."
    const val DEFAULT_CATEGORY = "Lainnya"
    const val MAX_CATEGORY_LENGTH = 100

    suspend fun submitOnline(
        repository: CashReconciliationRepository,
        type: CashMovementType,
        amount: BigDecimal,
        category: String,
        description: String,
    ): RepositoryResult<CashExpense> {
        if (type == CashMovementType.CASH_IN) {
            return RepositoryResult.Error(CASH_IN_NOT_SUPPORTED, CASH_IN_NOT_SUPPORTED_MESSAGE)
        }
        val normalizedCategory = category.trim().ifBlank { DEFAULT_CATEGORY }.take(MAX_CATEGORY_LENGTH)
        val normalizedDescription = description.trim().ifBlank { normalizedCategory }
        return repository.addCategorizedExpense(amount, normalizedCategory, normalizedDescription)
    }
}
