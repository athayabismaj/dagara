package id.dagara.app.data.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerTextLimitTest {
    @Test
    fun sizeMatchesUtf8Bytes_likeTheServerCounts() {
        listOf("", "semen", "Rp 5.000 é", "titip • gudang", "🧱🧱", "👷🏽‍♂️ mandor", "日本").forEach {
            assertEquals(it, it.toByteArray(Charsets.UTF_8).size, it.utf8Size())
        }
    }

    @Test
    fun plainTextLimitIsUnchanged() {
        assertEquals("a".repeat(300), "a".repeat(400).limitUtf8(ServerTextLimit.ITEM_NOTE))
        assertEquals("pas", "pas".limitUtf8(3))
    }

    @Test
    fun emojiCountsFour_andIsNeverCutInHalf() {
        val limited = "🧱".repeat(100).limitUtf8(ServerTextLimit.ITEM_NOTE)
        assertEquals(75, limited.codePointCount(0, limited.length))
        assertEquals("ab", "ab🧱".limitUtf8(5))
        assertEquals("ab🧱", "ab🧱c".limitUtf8(6))
    }

    @Test
    fun guardRejectsWithAReadableMessage_insteadOfCutting() {
        requireServerText("a".repeat(300), 300, "Catatan barang")
        requireServerText(null, 300, "Catatan barang")
        val error = assertThrows(IllegalArgumentException::class.java) {
            requireServerText("🧱".repeat(76), 300, "Catatan barang")
        }
        assertTrue(error.message!!.startsWith("Catatan barang terlalu panjang"))
    }
}
