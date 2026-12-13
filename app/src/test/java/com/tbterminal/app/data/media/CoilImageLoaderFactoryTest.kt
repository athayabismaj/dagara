package com.tbterminal.app.data.media

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoilImageLoaderFactoryTest {

    @Test
    fun bearerHeaderAttachedOnlyForBackendOrigin() {
        val backendServer = MockWebServer()
        val cdnServer = MockWebServer()
        backendServer.start()
        cdnServer.start()
        try {
            backendServer.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
            cdnServer.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

            val backendBase = backendServer.url("/").toString()
            val interceptor = CoilImageLoaderFactory.createOriginScopedAuthInterceptor(
                accessTokenProvider = { "secret-jwt" },
                activeBaseUrlProvider = { backendBase },
            )
            val client = OkHttpClient.Builder().addInterceptor(interceptor).build()

            client.newCall(
                Request.Builder()
                    .url(backendServer.url("/api/v1/inventory/products/p1/photo"))
                    .build()
            ).execute().close()

            client.newCall(
                Request.Builder()
                    .url(cdnServer.url("/external/photo.jpg"))
                    .build()
            ).execute().close()

            assertEquals("Bearer secret-jwt", backendServer.takeRequest().getHeader("Authorization"))
            assertNull(cdnServer.takeRequest().getHeader("Authorization"))
        } finally {
            backendServer.shutdown()
            cdnServer.shutdown()
        }
    }

    @Test
    fun resolvesRelativeApiPathsAgainstActiveServerBaseUrl() {
        val resolved = BackendMediaUrlResolver.resolveUrl(
            rawUrl = "/api/v1/media/products/p1.jpg",
            activeBaseUrl = "http://192.168.1.50:8081/api/v1/",
        )
        assertEquals("http://192.168.1.50:8081/api/v1/media/products/p1.jpg", resolved)

        val external = BackendMediaUrlResolver.resolveUrl(
            rawUrl = "https://cdn.example.com/photo.jpg",
            activeBaseUrl = "http://192.168.1.50:8081",
        )
        assertEquals("https://cdn.example.com/photo.jpg", external)
    }
}
