package com.tbterminal.app.data.remote.v1

import com.tbterminal.app.data.remote.ApiEnvelope
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.GET

@Serializable
data class OnboardingChecklistItemV1Dto(
    val key: String,
    val done: Boolean,
    val required: Boolean,
    val detail: String = "",
)

@Serializable
data class OnboardingStatusV1Dto(
    val ready: Boolean,
    val completedRequired: Int,
    val totalRequired: Int,
    val items: List<OnboardingChecklistItemV1Dto> = emptyList(),
)

interface OnboardingV1Api {
    @GET("/api/v1/onboarding/status")
    suspend fun getOnboardingStatus(): Response<ApiEnvelope<OnboardingStatusV1Dto>>
}
