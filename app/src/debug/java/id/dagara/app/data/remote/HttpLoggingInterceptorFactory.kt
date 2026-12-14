package id.dagara.app.data.remote

import okhttp3.Interceptor
import okhttp3.logging.HttpLoggingInterceptor

internal object HttpLoggingInterceptorFactory {
    fun create(): Interceptor? {
        return HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
            redactHeader("Cookie")
            redactHeader("Set-Cookie")
            redactHeader("X-Api-Key")
        }
    }
}
