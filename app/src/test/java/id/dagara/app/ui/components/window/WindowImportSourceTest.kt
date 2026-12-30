package id.dagara.app.ui.components.window

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** Dialog dan lembar bawaan Compose tidak menghitung sentuhan sebagai aktivitas, jadi aplikasi bisa terkunci selagi dipakai. */
class WindowImportSourceTest {
    @Test
    fun `dialog dan lembar memakai yang menghitung sentuhan`() {
        val sumber = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val bawaan = Regex(
            """androidx\.compose\.(ui\.window\.(Dialog|\*)|material3\.(ModalBottomSheet|AlertDialog|BasicAlertDialog|DatePickerDialog|TimePickerDialog))\b""",
        )
        val pelanggar = sumber.walkTopDown()
            // Layar kunci kasir hanya tampil selama terkunci, jadi tidak ada aktivitas yang perlu dihitung.
            .filter { it.extension == "kt" && it.name !in setOf("Windows.kt", "KasirLockHost.kt") }
            .filter { berkas -> berkas.readLines().any { bawaan.containsMatchIn(it) } }
            .map { it.name }
            .toList()
        assertEquals(emptyList<String>(), pelanggar)
    }
}
