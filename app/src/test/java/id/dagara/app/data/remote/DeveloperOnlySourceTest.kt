package id.dagara.app.data.remote

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Alat pengembang hanya boleh ditulis di `src/debug`; `src/main` dan `src/release` ikut terpasang di APK rilis. */
class DeveloperOnlySourceTest {
    @Test
    fun shippedSourcesDoNotContainDeveloperTools() {
        val roots = listOf("src/main/java", "src/release/java").map { path ->
            listOf(File(path), File("app/$path")).first(File::isDirectory)
        }
        val files = roots.flatMap { root -> root.walkTopDown().filter { it.extension == "kt" }.toList() }
        assertTrue(files.size > 100)

        val leaks = files.flatMap { file ->
            val text = file.readText()
            FORBIDDEN.filter { it in text }.map { "${file.name}: $it" }
        }
        assertEquals(emptyList<String>(), leaks)
    }

    private companion object {
        val FORBIDDEN = listOf(
            "DevServerConfig",
            "DEV_LAN_BASE_URL",
            "dev_base_url",
            "Server Dev",
            "server dev",
            "10.0.2.2",
            "HttpLoggingInterceptor(",
            "Data mentah (pengembang)",
        )
    }
}
