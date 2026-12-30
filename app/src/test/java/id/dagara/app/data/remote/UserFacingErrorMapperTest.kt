package id.dagara.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserFacingErrorMapperTest {
    @Test
    fun mapsHttpErrorsToPlainIndonesian() {
        assertEquals("Belum berhasil. Periksa isianmu, lalu coba lagi.", UserFacingErrorMapper.message(httpStatus = 400))
        assertEquals("Masuk lagi untuk melanjutkan.", UserFacingErrorMapper.message(httpStatus = 401))
        assertEquals("Akunmu tidak punya izin untuk ini. Minta ke pemilik.", UserFacingErrorMapper.message(httpStatus = 403))
        assertEquals("Datanya sudah tidak ada. Muat ulang.", UserFacingErrorMapper.message(httpStatus = 404))
        assertEquals("Datanya baru saja berubah. Muat ulang, lalu coba lagi.", UserFacingErrorMapper.message(httpStatus = 409))
        assertEquals("Terlalu sering mencoba. Tunggu sebentar, lalu coba lagi.", UserFacingErrorMapper.message(httpStatus = 429))
        assertEquals("Dagara sedang gangguan. Coba lagi sebentar lagi.", UserFacingErrorMapper.message(httpStatus = 503))
        assertEquals("Dagara sedang gangguan. Coba lagi sebentar lagi.", UserFacingErrorMapper.message(httpStatus = 502, code = "HTTP_502"))
    }

    @Test
    fun mapsTransportAndTimeoutSeparately() {
        val expected = mapOf(
            "NETWORK_UNAVAILABLE" to "Tidak ada internet. Nyalakan internet, lalu coba lagi.",
            "CONNECTION_FAILED" to "Dagara sedang gangguan. Coba lagi sebentar lagi.",
            "CONNECT_TIMEOUT" to "Dagara sedang gangguan. Coba lagi sebentar lagi.",
            "CONNECTION_INTERRUPTED" to "Internetnya putus. Periksa internet, lalu coba lagi.",
            "NETWORK_TIMEOUT" to "Internetnya lambat. Coba lagi.",
        )
        expected.forEach { (code, text) -> assertEquals(code, text, UserFacingErrorMapper.message(code = code)) }
    }

    @Test
    fun theSentenceFollowsThePhoneNetworkNotTheCode() {
        val codes = listOf("NETWORK_UNAVAILABLE", "CONNECTION_FAILED", "CONNECT_TIMEOUT")
        try {
            UserFacingErrorMapper.phoneHasInternet = { false }
            codes.forEach { assertEquals(it, "Tidak ada internet. Nyalakan internet, lalu coba lagi.", UserFacingErrorMapper.message(code = it)) }
            UserFacingErrorMapper.phoneHasInternet = { true }
            codes.forEach { assertEquals(it, "Dagara sedang gangguan. Coba lagi sebentar lagi.", UserFacingErrorMapper.message(code = it)) }
        } finally {
            UserFacingErrorMapper.phoneHasInternet = null
        }
    }

    @Test
    fun unknownCodeUsesTheGeneralSentence() {
        assertEquals("Belum berhasil. Coba lagi.", UserFacingErrorMapper.message(httpStatus = 409, code = "KODE_BARU"))
        assertEquals("Belum berhasil. Coba lagi.", UserFacingErrorMapper.message(code = "KODE_BARU"))
        assertEquals("Belum berhasil. Coba lagi.", UserFacingErrorMapper.message())
    }

    @Test
    fun validationNamesTheFieldWhenTheServerSaysWhich() {
        val parsed = ApiErrorParser.parse(
            422,
            """{"error":{"code":"VALIDATION_ERROR","message":"x","details":{"field":"name","reason":"required"}}}""",
        )
        assertEquals("Nama belum diisi.", UserFacingErrorMapper.message(422, parsed.code, parsedError = parsed))
    }

    @Test
    fun everyKnownCodeHasItsOwnPlainSentence() {
        val forbidden = Regex(
            "\\b(server|sinkron\\w*|sesi|token|timeout|koneksi|invalid|valid|database|error|http|request|null|void|hpp|tenant|outlet|manager|anda)\\b",
            RegexOption.IGNORE_CASE,
        )
        val codes = ApiErrorCodes::class.java.declaredFields
            .filter { it.type == String::class.java }
            .map { it.apply { isAccessible = true }.get(null) as String }
        assertTrue(codes.size > 100)
        (codes + FIXED_ERROR_MESSAGES.keys).distinct().forEach { code ->
            val text = UserFacingErrorMapper.message(httpStatus = 409, code = code)
            assertFalse("$code: $text", text == UserFacingErrorMapper.UNKNOWN)
            assertFalse("$code: $text", forbidden.containsMatchIn(text))
        }
    }

    @Test
    fun detectsOnlyItsOwnNetworkSentences() {
        @Suppress("DEPRECATION")
        with(UserFacingErrorMapper) {
            assertTrue(isNetworkOrServerMessage(message(httpStatus = 503)))
            assertTrue(isNetworkOrServerMessage(message(code = "NETWORK_TIMEOUT")))
            assertFalse(isNetworkOrServerMessage("Nama produk belum diisi."))
            assertFalse(isNetworkOrServerMessage(null))
        }
    }

    @Test
    fun maps429And423LockoutCodesWithRetryAfterDuration() {
        assertEquals(
            "Terlalu sering salah. Coba lagi dalam 45 detik.",
            UserFacingErrorMapper.message(httpStatus = 429, code = "TOO_MANY_ATTEMPTS", retryAfterSeconds = 45L),
        )
        assertEquals(
            "PIN pemilik salah terlalu sering. Coba lagi dalam 5 menit.",
            UserFacingErrorMapper.message(httpStatus = 429, code = "MANAGER_APPROVER_LOCKED", retryAfterSeconds = 300L),
        )
        assertEquals(
            "PIN dikunci sementara. Coba lagi dalam 1 menit 15 detik.",
            UserFacingErrorMapper.message(httpStatus = 423, code = "PIN_LOCKED", retryAfterSeconds = 75L),
        )
        assertEquals(
            "Terlalu sering mencoba. Coba lagi dalam 2 menit.",
            UserFacingErrorMapper.message(httpStatus = 429, code = "RATE_LIMITED", retryAfterSeconds = 120L),
        )
    }

    @Test
    fun mapsTerminalInactiveToClearOwnerContactMessage() {
        assertEquals(
            "HP ini dinonaktifkan oleh pemilik. Hubungi pemilik toko.",
            UserFacingErrorMapper.message(httpStatus = 403, code = ApiErrorCodes.TERMINAL_INACTIVE),
        )
    }
}
