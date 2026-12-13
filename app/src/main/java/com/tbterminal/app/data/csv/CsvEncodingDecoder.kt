package com.tbterminal.app.data.csv

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

internal const val CSV_MAX_CHARACTERS = 2_000_000

sealed interface CsvDecodeResult {
    data class Success(
        val csv: String,
        val detectedEncoding: String,
    ) : CsvDecodeResult

    data class TooLarge(
        val charCount: Int,
        val maxCharacters: Int = CSV_MAX_CHARACTERS,
        val message: String = "Berkas CSV terlalu besar ($charCount karakter). Maksimal $maxCharacters karakter.",
    ) : CsvDecodeResult

    data class Invalid(
        val message: String,
    ) : CsvDecodeResult
}

/**
 * Deteksi encoding berkas CSV hasil export Excel / editor:
 * 1. UTF-16 LE BOM (FF FE) atau UTF-16 BE BOM (FE FF) -> konversi ke UTF-8.
 * 2. UTF-8 BOM (EF BB BF) -> hapus BOM, decode UTF-8 ketat.
 * 3. Tanpa BOM -> coba UTF-8 ketat; bila gagal (mis. ANSI / Excel Windows), konversi dari Windows-1252.
 * Selalu menghasilkan string UTF-8 bersih (tanpa BOM) dan menolak bila > [CSV_MAX_CHARACTERS] karakter.
 */
object CsvEncodingDecoder {
    private val WINDOWS_1252: Charset = Charset.forName("windows-1252")

    fun decode(bytes: ByteArray, maxCharacters: Int = CSV_MAX_CHARACTERS): CsvDecodeResult {
        if (bytes.isEmpty()) {
            return CsvDecodeResult.Invalid("Berkas CSV kosong.")
        }

        val (decoded, encoding) = when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> {
                decodeStrict(bytes, 2, StandardCharsets.UTF_16LE) to "UTF-16LE"
            }
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> {
                decodeStrict(bytes, 2, StandardCharsets.UTF_16BE) to "UTF-16BE"
            }
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> {
                decodeStrictOrNull(bytes, 3, StandardCharsets.UTF_8)?.let { it to "UTF-8-BOM" }
                    ?: (decodeWindows1252(bytes, 3) to "Windows-1252")
            }
            else -> {
                decodeStrictOrNull(bytes, 0, StandardCharsets.UTF_8)?.let { it to "UTF-8" }
                    ?: (decodeWindows1252(bytes, 0) to "Windows-1252")
            }
        }

        val normalized = decoded.removePrefix("\uFEFF")
        if (normalized.isBlank()) {
            return CsvDecodeResult.Invalid("Berkas CSV kosong atau hanya berisi spasi.")
        }
        if (normalized.length > maxCharacters) {
            return CsvDecodeResult.TooLarge(charCount = normalized.length, maxCharacters = maxCharacters)
        }
        return CsvDecodeResult.Success(csv = normalized, detectedEncoding = encoding)
    }

    private fun decodeStrict(bytes: ByteArray, offset: Int, charset: Charset): String {
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
        return decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
    }

    private fun decodeStrictOrNull(bytes: ByteArray, offset: Int, charset: Charset): String? {
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return runCatching {
            decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
        }.getOrNull()
    }

    private fun decodeWindows1252(bytes: ByteArray, offset: Int): String {
        return String(bytes, offset, bytes.size - offset, WINDOWS_1252)
    }
}
