package com.tbterminal.app.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptMediaValidatorTest {

    private val pngHeader = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
    )
    private val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

    @Test
    fun logo_acceptsValidPngUpTo512Kb_andRejectsOver512Kb() {
        val exact = ByteArray(512 * 1024).apply { pngHeader.copyInto(this) }
        val valid = ReceiptMediaValidator.validate(exact, ReceiptMediaKind.LOGO, "toko.png")
        assertTrue(valid is ReceiptMediaValidationResult.Valid)
        valid as ReceiptMediaValidationResult.Valid
        assertEquals("image/png", valid.mimeType)
        assertEquals("toko.png", valid.fileName)

        val tooBig = ByteArray(512 * 1024 + 1).apply { pngHeader.copyInto(this) }
        val invalid = ReceiptMediaValidator.validate(tooBig, ReceiptMediaKind.LOGO, "toko.png")
        assertTrue(invalid is ReceiptMediaValidationResult.Invalid)
        assertTrue((invalid as ReceiptMediaValidationResult.Invalid).message.contains("512 KB"))
    }

    @Test
    fun qris_acceptsValidJpegUpTo1Mb_andRejectsOver1Mb() {
        val exact = ByteArray(1024 * 1024).apply { jpegHeader.copyInto(this) }
        val valid = ReceiptMediaValidator.validate(exact, ReceiptMediaKind.QRIS, "qris-toko.jpg")
        assertTrue(valid is ReceiptMediaValidationResult.Valid)
        valid as ReceiptMediaValidationResult.Valid
        assertEquals("image/jpeg", valid.mimeType)
        assertEquals("qris-toko.jpg", valid.fileName)

        val tooBig = ByteArray(1024 * 1024 + 1).apply { jpegHeader.copyInto(this) }
        val invalid = ReceiptMediaValidator.validate(tooBig, ReceiptMediaKind.QRIS, "qris-toko.jpg")
        assertTrue(invalid is ReceiptMediaValidationResult.Invalid)
        assertTrue((invalid as ReceiptMediaValidationResult.Invalid).message.contains("1 MB"))
    }

    @Test
    fun rejectsNonPngOrJpegAndEmptyBytes() {
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray()
        val resWebp = ReceiptMediaValidator.validate(webp, ReceiptMediaKind.LOGO)
        assertTrue(resWebp is ReceiptMediaValidationResult.Invalid)
        assertTrue((resWebp as ReceiptMediaValidationResult.Invalid).message.contains("PNG atau JPEG"))

        val resEmpty = ReceiptMediaValidator.validate(ByteArray(0), ReceiptMediaKind.QRIS)
        assertTrue(resEmpty is ReceiptMediaValidationResult.Invalid)
    }
}
