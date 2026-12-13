package com.tbterminal.app.data.repository

import com.tbterminal.app.data.media.CoilImageLoaderFactory
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertNull
import org.junit.Test

class InventoryRepositoryPhotoTest {

    @Test
    fun `clean Coil OkHttpClient does not send Authorization header to image host`() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        server.start()

        try {
            val client = CoilImageLoaderFactory.createCleanHttpClient()
            val response = client.newCall(Request.Builder().url(server.url("/image/upload/demo.jpg")).build()).execute()
            response.close()

            val recorded = server.takeRequest()
            assertNull(recorded.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }
}
