package id.dagara.app.ui.kasir

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Aturan redesign: halaman Kasir hanya memakai warna tema, dan tidak memakai nama lama `Tb…`. */
class KasirSourceTest {
    @Test fun `tidak ada warna tetap atau nama lama di halaman Kasir`() {
        val root = File("src/main/java/id/dagara/app/ui/kasir").takeIf(File::isDirectory) ?: File("app/src/main/java/id/dagara/app/ui/kasir")
        val files = root.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("berkas tidak ditemukan di $root", files.size > 20)
        val forbidden = Regex("""Color\(0x|\bT[bB][A-Z]\w+|KawanSans""")
        val found = files.flatMap { file ->
            file.readLines().withIndex().filter { forbidden.containsMatchIn(it.value) }.map { "${file.name}:${it.index + 1} ${it.value.trim()}" }
        }
        assertEquals(emptyList<String>(), found)
    }
}
