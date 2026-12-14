package id.dagara.app.data.repository

import id.dagara.app.data.remote.NetworkResult

internal inline fun <T, R> NetworkResult<T>.toRepositoryResult(
    transform: (T) -> RepositoryResult<R>
): RepositoryResult<R> {
    return when (this) {
        is NetworkResult.Success -> transform(data)
        is NetworkResult.Error -> RepositoryResult.Error(
            code = code,
            message = message,
            retryAfterSeconds = retryAfterSeconds,
            httpStatus = httpStatus,
            details = details,
            parsedError = parsedError,
            requestId = requestId,
        )
        is NetworkResult.Exception -> RepositoryResult.Exception(e)
    }
}
