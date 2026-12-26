package id.dagara.app.data.repository.v1

import id.dagara.app.data.remote.v1.OwnerSyncReviewV1Dto
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncReviewDetailsParserTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun parse(body: String, zone: String = "Asia/Jakarta") =
        SyncReviewDetailsParser.parse(json.decodeFromString<OwnerSyncReviewV1Dto>(body), ZoneId.of(zone))

    private fun sale(
        reason: String = "OFFLINE_STOCK_INSUFFICIENT",
        occurredAt: String = "2026-12-23T18:30:00Z",
        payments: String = """[{"method":"CASH","amount":100000}]""",
        change: Long = 0,
        details: String = "{}",
    ) = """
        {"id":"r","kind":"CHECKOUT","status":"PENDING","reasonCode":"$reason","createdAt":"2026-12-24T02:00:00Z","details":$details,
         "payload":{"occurredAt":"$occurredAt","totals":{"total":90000},"items":[{"productId":"p-1","unitId":"u-2","qty":2}]},
         "saleSummary":{"occurredAt":"$occurredAt","total":90000,"paidAmount":90000,"changeAmount":$change,"remainingAmount":0,
           "payments":$payments,"items":[{"productId":"p-1","productName":"Semen","productFound":true,"unitSymbol":"dus",
           "qty":"2","grossAmount":90000,"discountAmount":0,"subtotal":90000}]}}
    """.trimIndent()

    @Test
    fun everyServerReasonHasItsOwnLabelAndUnknownCodesAreNotGuessed() {
        val codes = SyncReviewReasons.knownCodes
        assertEquals(22, codes.size)
        assertEquals(codes.size, codes.map { SyncReviewReasons.of(it).label }.toSet().size)
        assertEquals("Perlu diperiksa", SyncReviewReasons.of("OFFLINE_STOCK_INSUFFICIENT_V2").label)
        assertEquals("Perlu diperiksa", SyncReviewReasons.of("STOCK").label)
        assertEquals(setOf("OFFLINE_STOCK_INSUFFICIENT"), codes.filter { SyncReviewReasons.of(it).needsStockAdjustment }.toSet())
    }

    @Test
    fun phoneTimeIsKeptEvenWhenOldAndDateFollowsStoreTimeZone() {
        val time = parse(sale()).recordedTime!!
        assertEquals(LocalDate.of(2026, 12, 24), time.date)
        assertFalse(time.isServerReceiveTime)
        assertNull(time.replacedPhoneTime)
        assertEquals(LocalDate.of(2020, 1, 1), parse(sale(occurredAt = "2020-01-01T03:00:00Z")).recordedTime!!.date)
    }

    @Test
    fun clockTooFarAheadUsesReceiveTimeLikeTheServer() {
        val ahead = parse(sale(reason = "OFFLINE_TIME_IN_FUTURE", occurredAt = "2027-02-01T03:00:00Z")).recordedTime!!
        assertEquals(LocalDate.of(2026, 12, 24), ahead.date)
        assertTrue(ahead.isServerReceiveTime)
        assertTrue(ahead.replacedPhoneTime!!.contains("2027"))

        assertFalse(parse(sale(occurredAt = "2026-12-24T02:05:00Z")).recordedTime!!.isServerReceiveTime)
        assertTrue(parse(sale(occurredAt = "2026-12-24T02:05:01Z")).recordedTime!!.isServerReceiveTime)

        val unreadable = parse(sale(occurredAt = "kemarin")).recordedTime!!
        assertTrue(unreadable.isServerReceiveTime)
        assertNull(unreadable.replacedPhoneTime)
    }

    @Test
    fun onlyCashChangesTheShift() {
        assertEquals(90_000L, parse(sale(change = 10_000)).cashChange)
        assertEquals(0L, parse(sale(payments = """[{"method":"TRANSFER","amount":90000}]""")).cashChange)
        assertEquals(0L, parse(sale(payments = """[{"method":"QRIS","amount":90000}]""")).cashChange)
        assertEquals(0L, parse(sale(payments = "[]")).cashChange)
        assertEquals(
            40_000L,
            parse(sale(payments = """[{"method":"CASH","amount":40000},{"method":"TRANSFER","amount":50000}]""")).cashChange,
        )
        val expense = parse("""{"id":"e","kind":"CASH_EXPENSE","status":"PENDING","payload":{"amount":25000}}""")
        assertEquals(-25_000L, expense.cashChange)
        assertEquals(25_000L, parse("""{"id":"i","kind":"CASH_IN","status":"PENDING","payload":{"amount":25000}}""").cashChange)
        assertNull(parse("""{"id":"o","kind":"CASH_SESSION_OPEN","status":"PENDING","payload":{"openingCash":25000}}""").cashChange)
    }

    @Test
    fun valueDifferencesNameTheItemAndSkipEqualValues() {
        val summary = parse(
            sale(
                reason = "OFFLINE_PRICE_CONFLICT",
                details = """{"diffs":[{"productId":"p-1","clientSubtotal":90000,"serverSubtotal":95000}],"clientTotal":90000,"serverTotal":95000}""",
            ),
        )
        assertEquals(listOf("Semen", "Total nota"), summary.priceDiffs.map { it.label })
        assertEquals("Rp 90.000", summary.priceDiffs.first().clientValue)
        assertEquals("Rp 95.000", summary.priceDiffs.first().serverValue)

        val tax = parse(
            sale(reason = "OFFLINE_TAX_CONFLICT", details = """{"clientTaxAmount":0,"serverTaxAmount":9900,"clientTotal":90000,"serverTotal":90000}"""),
        )
        assertEquals(listOf("Pajak"), tax.priceDiffs.map { it.label })
    }

    @Test
    fun rejectedContentExplainsWhichPartIsBroken() {
        val problems = parse(
            sale(
                reason = "OFFLINE_CONTENT_REJECTED",
                details = """{"unreadableFields":{"items[1].qty":"dua","totals.total":"","kolom.baru":"x"},"truncatedFields":["notes"]}""",
            ),
        ).problems
        assertEquals(
            listOf(
                "Jumlah barang ke-2 tidak terbaca (tertulis \"dua\")",
                "Total nota tidak terbaca",
                "Sebagian isi tidak terbaca (tertulis \"x\")",
                "Catatan terlalu panjang, sebagian terpotong",
            ),
            problems,
        )
    }

    @Test
    fun saleKeepsUnitIdAndMissingProducts() {
        val item = parse(sale()).sale!!.items.single()
        assertEquals("u-2", item.unitId)
        assertEquals("2", item.quantity!!.toPlainString())
        assertTrue(item.foundOnServer)
    }

    @Test
    fun deactivatedTimeFollowsStoreTimeZone() {
        val summary = parse(
            """{"id":"t","kind":"CHECKOUT","status":"PENDING","reasonCode":"TERMINAL_INACTIVE","details":{"deactivatedAt":"2026-12-13T10:30:00Z"}}""",
            zone = "Asia/Makassar",
        )
        assertEquals("Perangkat kasir dinonaktifkan", summary.reason.label)
        assertEquals("13 Des 2026, 18.30", summary.payloadSummary.single { it.label == "Waktu dinonaktifkan" }.value)
    }
}
