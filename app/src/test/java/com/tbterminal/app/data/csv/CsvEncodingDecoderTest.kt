package com.tbterminal.app.data.csv

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvEncodingDecoderTest {
    private val sampleCsv = "name;unit\nCat Tembok Ø 5kg;kaleng\nPipa ½ inch;btg\n"

    @Test
    fun decodesUtf8WithoutAndWithBom() {
        val plainBytes = sampleCsv.toByteArray(StandardCharsets.UTF_8)
        val plainResult = CsvEncodingDecoder.decode(plainBytes)
        assertTrue(plainResult is CsvDecodeResult.Success)
        assertEquals(sampleCsv, (plainResult as CsvDecodeResult.Success).csv)

        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val bomResult = CsvEncodingDecoder.decode(bom + plainBytes)
        assertTrue(bomResult is CsvDecodeResult.Success)
        assertEquals(sampleCsv, (bomResult as CsvDecodeResult.Success).csv)
        assertEquals("UTF-8-BOM", bomResult.detectedEncoding)
    }

    @Test
    fun convertsWindows1252ToUtf8WithSpecialCharacters() {
        val win1252 = Charset.forName("windows-1252")
        val bytes = sampleCsv.toByteArray(win1252)

        val result = CsvEncodingDecoder.decode(bytes)
        assertTrue(result is CsvDecodeResult.Success)
        val success = result as CsvDecodeResult.Success
        assertEquals("Windows-1252", success.detectedEncoding)
        assertEquals(sampleCsv, success.csv)
    }

    @Test
    fun convertsUtf16LeAndUtf16BeWithBomToUtf8() {
        val leBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        val leBytes = leBom + sampleCsv.toByteArray(StandardCharsets.UTF_16LE)
        val leResult = CsvEncodingDecoder.decode(leBytes)
        assertTrue(leResult is CsvDecodeResult.Success)
        assertEquals("UTF-16LE", (leResult as CsvDecodeResult.Success).detectedEncoding)
        assertEquals(sampleCsv, leResult.csv)

        val beBom = byteArrayOf(0xFE.toByte(), 0xFF.toByte())
        val beBytes = beBom + sampleCsv.toByteArray(StandardCharsets.UTF_16BE)
        val beResult = CsvEncodingDecoder.decode(beBytes)
        assertTrue(beResult is CsvDecodeResult.Success)
        assertEquals("UTF-16BE", (beResult as CsvDecodeResult.Success).detectedEncoding)
        assertEquals(sampleCsv, beResult.csv)
    }

    @Test
    fun rejectsCsvExceedingMaxCharactersBeforeUpload() {
        val oversized = "a".repeat(CSV_MAX_CHARACTERS + 1)
        val result = CsvEncodingDecoder.decode(oversized.toByteArray(StandardCharsets.UTF_8))
        assertTrue(result is CsvDecodeResult.TooLarge)
        val tooLarge = result as CsvDecodeResult.TooLarge
        assertEquals(CSV_MAX_CHARACTERS + 1, tooLarge.charCount)
        assertTrue(tooLarge.message.contains("2000000"))
    }
}
