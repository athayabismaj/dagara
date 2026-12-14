package id.dagara.app.data.repository

import id.dagara.app.data.remote.ParsedApiError
import kotlinx.serialization.json.JsonObject

sealed interface RepositoryResult<out T> {
    data class Success<T>(val data: T) : RepositoryResult<T>
    data class Error(
        val code: String,
        val message: String,
        val retryAfterSeconds: Long? = null,
        val httpStatus: Int? = null,
        val details: JsonObject? = null,
        val parsedError: ParsedApiError? = null,
        val requestId: String? = null,
    ) : RepositoryResult<Nothing>
    data class Exception(val throwable: Throwable) : RepositoryResult<Nothing>
}
