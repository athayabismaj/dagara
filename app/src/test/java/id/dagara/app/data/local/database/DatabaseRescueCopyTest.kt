package id.dagara.app.data.local.database

import android.app.Application
import id.dagara.app.data.local.model.SyncEntityType
import id.dagara.app.data.sync.v1.SyncPayloads
import id.dagara.app.data.sync.v1.V1SyncEngine
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Salinan hanya berguna bila isinya bisa dipakai lagi; di sini salinannya dipulihkan dan dikirim sungguhan. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DatabaseRescueCopyTest {
    @get:Rule val folder = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val info = RescueInfo("1.0.0 (1)", "device-test", "2026-12-27T00:00:00Z", DatabaseStopReason.UPDATE_FAILED)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private val files by lazy { DatabaseFiles(folder.root.resolve("hp/dagara_local.db").also { it.parentFile!!.mkdirs() }, folder.newFolder("tanda")) }
    private val copy by lazy { DatabaseRescueCopy(files, folder.root.resolve("kerja")) }

    private fun saveCopy(): Map<String, ByteArray> {
        val zip = ByteArrayOutputStream()
        assertTrue(copy.save(info, { zip }, { ByteArrayInputStream(zip.toByteArray()) }))
        return ZipInputStream(ByteArrayInputStream(zip.toByteArray())).use { input ->
            generateSequence { input.nextEntry }.associate { it.name to input.readBytes() }
        }
    }

    private suspend fun TestScope.brokenStorePhone() = fillStorePhone(fileDatabase(files.database)).also { it.close() }

    @Test
    fun everythingUnsentCanBeReadAndSentFromTheCopy() = runTest(dispatcher) {
        val phone = brokenStorePhone()
        val original = fileDatabase(files.database).let { db -> db.storeContent().also { db.close() } }
        original.assertComplete()

        val saved = saveCopy()

        val restoredFile = folder.root.resolve("pulih/dagara_local.db").also { it.parentFile!!.mkdirs() }
        saved.filterKeys { it.startsWith("database/") }.forEach { (name, bytes) -> restoredFile.resolveSibling(File(name).name).writeBytes(bytes) }
        val restored = fileDatabase(restoredFile)
        assertEquals("penjualan, transaksi diparkir, belum pasti, dan shift sama persis", original, restored.storeContent())

        phone.server.isDown = false
        val engine = V1SyncEngine(restored, { phone.server.syncApi }, "device-test") { 1_800_000_600_000L }
        repeat(2) { engine.runOnce("kasir-1") }

        assertEquals(1, phone.server.shifts.single().saleIds.size)
        assertEquals(listOf(40_000L), phone.server.shifts.single().expenses.map { it.amount })
        restored.close()
    }

    @Test
    fun listInTheCopyHasTheExactContentToSend() = runTest(dispatcher) {
        brokenStorePhone()
        val original = fileDatabase(files.database).let { db -> db.storeContent().also { db.close() } }

        val data = Json.parseToJsonElement(saveCopy().getValue("data.json").decodeToString()).jsonObject
        val queue = data.getValue("belumTerkirim").jsonArray.map { it.jsonObject }

        assertEquals(original.queue.map { it.payloadJson }, queue.map { it.getValue("payloadJson").jsonPrimitive.content })
        val sale = queue.single { it.getValue("entityType").jsonPrimitive.content == SyncEntityType.TRANSACTION.name }
        assertEquals("prod-1", SyncPayloads.decodeCheckout(sale.getValue("payloadJson").jsonPrimitive.content)!!.items.single().productId)
        val uncertain = data.getValue("belumPasti").jsonArray.map { it.jsonObject.getValue("idempotencyKey").jsonPrimitive.content }
        assertTrue(original.uncertain.single().idempotencyKey in uncertain)
        assertTrue("Bu Ani" in data.getValue("transaksiDiparkir").toString())
        assertEquals("OPEN", data.getValue("shift").jsonArray.single().jsonObject.getValue("status").jsonPrimitive.content)
        assertEquals(RescueSummary(unsent = 3, parked = 2, uncertain = 1, openShifts = 1), copy.summary())
    }

    @Test
    fun originalFilesAreOnlyRead() = runTest(dispatcher) {
        brokenStorePhone()
        val before = files.database.readBytes()

        saveCopy()
        copy.summary()

        assertArrayEquals(before, files.database.readBytes())
        assertFalse("tiruan untuk pemeriksaan tidak ditinggal", folder.root.resolve("kerja").exists())
    }

    @Test
    fun damagedDatabaseIsStillCopiedByteForByte() {
        files.database.writeBytes(ByteArray(10_000) { (it % 199).toByte() })

        val saved = saveCopy()

        assertArrayEquals(files.database.readBytes(), saved["database/dagara_local.db"])
        assertNull(saved["data.json"])
        assertNull(copy.summary())
    }

    @Test
    fun copyThatCannotBeReadBackIsNotASuccess() = runTest(dispatcher) {
        brokenStorePhone()

        assertFalse(copy.save(info, { ByteArrayOutputStream() }, { ByteArrayInputStream(ByteArray(0)) }))
        assertFalse(copy.save(info, { null }, { null }))
    }

    /** Rahasia tidak pernah masuk database, jadi salinannya juga tidak memuatnya. */
    @Test
    fun copyHasNoPlaceForTokensPasswordsOrPins() = runTest(dispatcher) {
        brokenStorePhone()
        val secret = Regex("(access|refresh)_?token|password|sandi|\\bpin\\b|pin_?hash|verifier|secret", RegexOption.IGNORE_CASE)

        val saved = saveCopy()

        val schema = File("schemas/${TbTerminalDatabase::class.java.name}/${TbTerminalDatabase.DATABASE_VERSION}.json").readText()
        val columns = Regex("\"columnName\": \"(\\w+)\"").findAll(schema).map { it.groupValues[1] }.toSet()
        assertTrue(columns.size > 50)
        assertEquals(emptyList<String>(), columns.filter(secret::containsMatchIn))
        (saved - "BACA-DULU.txt").forEach { (name, bytes) ->
            assertNull(name, secret.find(bytes.toString(Charsets.ISO_8859_1)))
        }
    }
}
