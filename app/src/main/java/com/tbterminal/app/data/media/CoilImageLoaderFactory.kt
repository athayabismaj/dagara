package com.tbterminal.app.data.media

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

object CoilImageLoaderFactory {
    private const val DISK_CACHE_BYTES = 50L * 1024L * 1024L

    /**
     * OkHttpClient untuk Coil yang hanya mengirim Bearer JWT ke origin backend kita sendiri
     * (`BackendMediaUrlResolver.isSameOrigin`), sehingga token tidak pernah terkirim ke CDN pihak ketiga.
     */
    fun createCleanHttpClient(
        accessTokenProvider: () -> String? = { null },
        activeBaseUrlProvider: () -> String? = { null },
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(createOriginScopedAuthInterceptor(accessTokenProvider, activeBaseUrlProvider))
            .build()
    }

    internal fun createOriginScopedAuthInterceptor(
        accessTokenProvider: () -> String?,
        activeBaseUrlProvider: () -> String?,
    ): Interceptor {
        return Interceptor { chain ->
            val request = chain.request()
            val token = accessTokenProvider()?.trim()?.takeIf(String::isNotEmpty)
            val updated = if (token != null && BackendMediaUrlResolver.isSameOrigin(request.url, activeBaseUrlProvider())) {
                request.newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            } else {
                request.newBuilder()
                    .removeHeader("Authorization")
                    .build()
            }
            chain.proceed(updated)
        }
    }

    fun create(
        context: Context,
        okHttpClient: OkHttpClient = createCleanHttpClient()
    ): ImageLoader {
        val appContext = context.applicationContext
        return ImageLoader.Builder(appContext)
            .okHttpClient(okHttpClient)
            .diskCache {
                DiskCache.Builder()
                    .directory(File(appContext.cacheDir, "image_cache"))
                    .maxSizeBytes(DISK_CACHE_BYTES)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
