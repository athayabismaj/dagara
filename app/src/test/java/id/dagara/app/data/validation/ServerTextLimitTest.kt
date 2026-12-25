package id.dagara.app.data.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerTextLimitTest {
    /** Contoh dari OpenAPI (Panjang Teks): code point, bukan byte UTF-8 dan bukan unit UTF-16. */
    @Test
    fun countsCharactersLikeTheServer() {
        mapOf("" to 0, "semen" to 5, "é" to 1, "😀" to 1, "👨‍👩‍👧" to 5, "a\nb" to 3, "日本" to 2).forEach { (text, count) ->
            assertEquals(text, count, text.charCount())
        }
    }

    @Test
    fun plainTextLimitIsUnchanged() {
        assertEquals("a".repeat(300), "a".repeat(400).limitChars(ServerTextLimit.ITEM_NOTE))
        assertEquals("pas", "pas".limitChars(3))
        assertEquals("", "pas".limitChars(0))
    }

    @Test
    fun emojiCountsOne_andIsNeverCutInHalf() {
        val limited = "🧱".repeat(400).limitChars(ServerTextLimit.ITEM_NOTE)
        assertEquals(300, limited.charCount())
        assertEquals("ab", "ab🧱".limitChars(2))
        assertEquals("ab🧱", "ab🧱c".limitChars(3))
    }

    @Test
    fun guardIgnoresOuterSpaces_andRejectsWithAReadableMessage() {
        requireServerText("  " + "🧱".repeat(300) + "\n", 300, "Catatan barang")
        requireServerText(null, 300, "Catatan barang")
        val error = assertThrows(IllegalArgumentException::class.java) {
            requireServerText("é".repeat(301), 300, "Catatan barang")
        }
        assertTrue(error.message!!.startsWith("Catatan barang terlalu panjang"))
    }
}
