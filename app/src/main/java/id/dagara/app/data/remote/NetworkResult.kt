package id.dagara.app.data.remote

import kotlinx.serialization.json.JsonObject

sealed interface NetworkResult<out T> {
    data class Success<T>(val data: T) : NetworkResult<T>
    data class Error(
        val code: String,
        val message: String,
        val retryAfterSeconds: Long? = null,
        val httpStatus: Int? = null,
        val details: JsonObject? = null,
        val parsedError: ParsedApiError? = null,
        val requestId: String? = null,
    ) : NetworkResult<Nothing>
    data class Exception(val e: Throwable) : NetworkResult<Nothing>
}
