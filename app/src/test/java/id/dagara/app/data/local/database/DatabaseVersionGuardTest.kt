package id.dagara.app.data.local.database

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Menaikkan versi database tanpa jalur pembaruan akan menghentikan aplikasi di semua toko; test ini gagal lebih dulu. */
class DatabaseVersionGuardTest {
    private val versions = FIRST_STORE_VERSION..TbTerminalDatabase.DATABASE_VERSION

    @Test
    fun everyVersionSince15HasAMigrationASchemaAndASample() {
        assertEquals(
            versions.zipWithNext(),
            TbTerminalDatabase.MIGRATIONS.map { it.startVersion to it.endVersion },
        )
        versions.forEach { version ->
            assertTrue("schemas/$version.json", File("schemas/${TbTerminalDatabase::class.java.name}/$version.json").isFile)
            assertTrue("contoh isi HP toko versi $version", File("src/test/resources/database/versi-$version.db").isFile)
        }
    }

    @Test
    fun nothingInTheAppCanEmptyTheDatabase() {
        val forbidden = Regex("fallbackToDestructiveMigration|deleteDatabase\\(|allowDataLossOnRecovery\\(true\\)|clearAllTables\\(")
        val offenders = File("src/main/java").walkTopDown().filter { it.extension == "kt" }
            .filter { file -> file.readLines().any { !it.trim().startsWith("*") && forbidden.containsMatchIn(it) } }.map { it.name }.toList()

        assertEquals(emptyList<String>(), offenders)
    }

    private companion object {
        const val FIRST_STORE_VERSION = 15
    }
}
