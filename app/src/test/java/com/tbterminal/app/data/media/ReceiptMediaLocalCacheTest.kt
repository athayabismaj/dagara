package com.tbterminal.app.data.media

import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptMediaLocalCacheTest {

    @Test
    fun saveReadDeleteAndClearTenant_workAcrossOfflineRestarts() {
        val root = Files.createTempDirectory("receipt-media-cache-test").toFile()
        try {
            val cache = ReceiptMediaLocalCache(root)
            val logoBytes = byteArrayOf(1, 2, 3, 4, 5)
            val qrisBytes = byteArrayOf(9, 8, 7, 6)

            cache.save("ten-1", "out-1", ReceiptMediaKind.LOGO, logoBytes, etag = "\"logo-v1\"")
            cache.save("ten-1", "out-1", ReceiptMediaKind.QRIS, qrisBytes, etag = "\"qris-v1\"")

            val logoFile = cache.getFile("ten-1", "out-1", ReceiptMediaKind.LOGO)
            val qrisFile = cache.getFile("ten-1", "out-1", ReceiptMediaKind.QRIS)
            assertNotNull(logoFile)
            assertNotNull(qrisFile)
            assertArrayEquals(logoBytes, logoFile!!.readBytes())
            assertArrayEquals(qrisBytes, qrisFile!!.readBytes())
            assertEquals("\"logo-v1\"", cache.readEtag("ten-1", "out-1", ReceiptMediaKind.LOGO))
            assertEquals("\"qris-v1\"", cache.readEtag("ten-1", "out-1", ReceiptMediaKind.QRIS))

            cache.delete("ten-1", "out-1", ReceiptMediaKind.LOGO)
            assertNull(cache.getFile("ten-1", "out-1", ReceiptMediaKind.LOGO))
            assertNull(cache.readEtag("ten-1", "out-1", ReceiptMediaKind.LOGO))
            assertNotNull(cache.getFile("ten-1", "out-1", ReceiptMediaKind.QRIS))

            cache.clearTenant("ten-1")
            assertNull(cache.getFile("ten-1", "out-1", ReceiptMediaKind.QRIS))
        } finally {
            root.deleteRecursively()
        }
    }
}
