package id.dagara.app.backup

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/** Antrean, kunci kiriman, dan identitas perangkat tidak boleh hidup di dua HP lewat cadangan Android atau pindah HP. */
class NothingLeavesInBackupTest {
    private val main = File("src/main")
    private val everyDomain = setOf(
        "root", "file", "database", "sharedpref", "external", "device_root", "device_file", "device_database", "device_sharedpref",
    )

    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(main, path)).documentElement

    private fun Element.elements(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }

    private fun assertExcludesEverything(rules: Element) {
        assertEquals("tidak ada pengecualian yang mengizinkan", 0, rules.elements("include").size)
        val excluded = rules.elements("exclude")
        assertEquals(everyDomain, excluded.map { it.getAttribute("domain") }.toSet())
        assertEquals(setOf("."), excluded.map { it.getAttribute("path") }.toSet())
    }

    @Test
    fun manifestTurnsBackupOffAndPointsToTheRules() {
        val app = parse("AndroidManifest.xml").elements("application").single()
        assertEquals("false", app.getAttribute("android:allowBackup"))
        assertEquals("@xml/data_extraction_rules", app.getAttribute("android:dataExtractionRules"))
        assertEquals("@xml/backup_rules", app.getAttribute("android:fullBackupContent"))
    }

    @Test
    fun cloudBackupAndMovingToANewPhoneCarryNothing() {
        val rules = parse("res/xml/data_extraction_rules.xml")
        assertExcludesEverything(rules.elements("cloud-backup").single())
        assertExcludesEverything(rules.elements("device-transfer").single())
        assertExcludesEverything(parse("res/xml/backup_rules.xml"))
    }
}
