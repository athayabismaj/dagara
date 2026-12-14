package id.dagara.app.data.remote

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.Response

suspend fun <T> safeApiCall(
    apiCall: suspend () -> Response<T>
): NetworkResult<T> = executeSafeCall {
    val response = apiCall()
    if (!response.isSuccessful) {
        val rawBody = runCatching { response.errorBody()?.string() }.getOrNull()
        val parsed = ApiErrorParser.parse(
            httpStatus = response.code(),
            rawBody = rawBody,
            retryAfterHeader = response.headers()["Retry-After"],
        )
        return@executeSafeCall NetworkResult.Error(
            code = parsed.code,
            message = UserFacingErrorMapper.message(
                httpStatus = response.code(),
                code = parsed.code,
                backendMessage = parsed.message,
                retryAfterSeconds = parsed.retryAfterSeconds,
                parsedError = parsed,
            ),
            retryAfterSeconds = parsed.retryAfterSeconds,
            httpStatus = response.code(),
            details = parsed.details,
            parsedError = parsed,
            requestId = parsed.requestId,
        )
    }

    val body = response.body()
    if (body != null) {
        NetworkResult.Success(body)
    } else {
        NetworkResult.Error(
            code = ApiErrorCodes.EMPTY_BODY,
            message = UserFacingErrorMapper.message(code = ApiErrorCodes.EMPTY_BODY),
            httpStatus = response.code(),
        )
    }
}

suspend fun safeUnitApiCall(
    apiCall: suspend () -> Response<Unit>
): NetworkResult<Unit> = executeSafeCall {
    val response = apiCall()
    if (response.isSuccessful) {
        NetworkResult.Success(Unit)
    } else {
        val rawBody = runCatching { response.errorBody()?.string() }.getOrNull()
        val parsed = ApiErrorParser.parse(
            httpStatus = response.code(),
            rawBody = rawBody,
            retryAfterHeader = response.headers()["Retry-After"],
        )
        NetworkResult.Error(
            code = parsed.code,
            message = UserFacingErrorMapper.message(
                httpStatus = response.code(),
                code = parsed.code,
                backendMessage = parsed.message,
                retryAfterSeconds = parsed.retryAfterSeconds,
                parsedError = parsed,
            ),
            retryAfterSeconds = parsed.retryAfterSeconds,
            httpStatus = response.code(),
            details = parsed.details,
            parsedError = parsed,
            requestId = parsed.requestId,
        )
    }
}

private inline fun <T> executeSafeCall(
    block: () -> NetworkResult<T>
): NetworkResult<T> {
    return try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (preDispatch: PreDispatchIOException) {
        val code = when (preDispatch.cause) {
            is UnknownHostException -> ApiErrorCodes.NETWORK_UNAVAILABLE
            is SocketTimeoutException -> ApiErrorCodes.CONNECT_TIMEOUT
            else -> ApiErrorCodes.CONNECTION_FAILED
        }
        NetworkResult.Error(code, UserFacingErrorMapper.message(code = code))
    } catch (_: SocketTimeoutException) {
        NetworkResult.Error(ApiErrorCodes.NETWORK_TIMEOUT, UserFacingErrorMapper.message(code = ApiErrorCodes.NETWORK_TIMEOUT))
    } catch (_: UnknownHostException) {
        NetworkResult.Error(ApiErrorCodes.NETWORK_UNAVAILABLE, UserFacingErrorMapper.message(code = ApiErrorCodes.NETWORK_UNAVAILABLE))
    } catch (_: ConnectException) {
        NetworkResult.Error(ApiErrorCodes.CONNECTION_FAILED, UserFacingErrorMapper.message(code = ApiErrorCodes.CONNECTION_FAILED))
    } catch (_: SerializationException) {
        NetworkResult.Error(ApiErrorCodes.INVALID_RESPONSE, UserFacingErrorMapper.message(code = ApiErrorCodes.INVALID_RESPONSE))
    } catch (_: IOException) {
        NetworkResult.Error(ApiErrorCodes.CONNECTION_INTERRUPTED, UserFacingErrorMapper.message(code = ApiErrorCodes.CONNECTION_INTERRUPTED))
    } catch (exception: Exception) {
        NetworkResult.Exception(exception)
    }
}

internal fun parseRetryAfterSeconds(
    headerValue: String?,
    clockMillis: () -> Long = { System.currentTimeMillis() },
): Long? = ApiErrorParser.parseRetryAfterSeconds(headerValue, clockMillis)
