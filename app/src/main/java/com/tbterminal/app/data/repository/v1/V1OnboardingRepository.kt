package com.tbterminal.app.data.repository.v1

import com.tbterminal.app.data.remote.safeApiCall
import com.tbterminal.app.data.remote.v1.OnboardingChecklistItemV1Dto
import com.tbterminal.app.data.remote.v1.OnboardingV1Api
import com.tbterminal.app.data.repository.RepositoryResult
import com.tbterminal.app.data.repository.toRepositoryResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object OnboardingItemKey {
    const val OUTLET_IDENTITY = "outlet_identity"
    const val TAX_AND_ROUNDING_REVIEWED = "tax_and_rounding_reviewed"
    const val HAS_CASHIER = "has_cashier"
    const val HAS_TERMINAL = "has_terminal"
    const val HAS_PRODUCTS = "has_products"
    const val HAS_OPENING_STOCK = "has_opening_stock"
    const val OWNER_PASSWORD_CHANGED = "owner_password_changed"
    const val PAYMENT_IDENTITY = "payment_identity"
}

data class OnboardingChecklistItem(
    val key: String,
    val done: Boolean,
    val required: Boolean,
    val detail: String,
)

data class OnboardingStatus(
    val ready: Boolean,
    val completedRequired: Int,
    val totalRequired: Int,
    val items: List<OnboardingChecklistItem>,
) {
    fun isDone(key: String): Boolean = items.any { it.key == key && it.done }
}

interface OnboardingRepository {
    suspend fun getStatus(): RepositoryResult<OnboardingStatus>
}

class V1OnboardingRepository(
    private val onboardingApiProvider: () -> OnboardingV1Api,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : OnboardingRepository {

    override suspend fun getStatus(): RepositoryResult<OnboardingStatus> = withContext(ioDispatcher) {
        safeApiCall {
            onboardingApiProvider().getOnboardingStatus()
        }.toRepositoryResult { envelope ->
            val dto = envelope.data ?: return@toRepositoryResult RepositoryResult.Error(
                code = "ONBOARDING_STATUS_EMPTY",
                message = "Status penyiapan toko kosong.",
            )
            RepositoryResult.Success(
                OnboardingStatus(
                    ready = dto.ready,
                    completedRequired = dto.completedRequired,
                    totalRequired = dto.totalRequired,
                    items = dto.items.map { it.toDomain() },
                )
            )
        }
    }
}

private fun OnboardingChecklistItemV1Dto.toDomain() = OnboardingChecklistItem(
    key = key,
    done = done,
    required = required,
    detail = detail,
)
