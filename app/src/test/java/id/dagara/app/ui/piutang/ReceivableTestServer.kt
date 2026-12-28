package id.dagara.app.ui.piutang

import id.dagara.app.data.remote.v1.ReceivableV1Api
import id.dagara.app.data.repository.v1.V1ReceivableRepository
import java.io.IOException
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Meniru `GET /receivables/summary/customers` dan `GET /receivables` di dagara-be: bawaan 20 baris per halaman, paling banyak
 * 100, dan `limit` di atas itu ditolak. Jawabannya langsung, tanpa thread lain.
 */
internal class ReceivableTestServer(customerCount: Int) {
    data class Debtor(val id: String, val name: String, val remaining: Long, val notes: List<String>)

    var debtors: List<Debtor> = (1..customerCount).map {
        Debtor("cust-$it", "Pelanggan %03d".format(it), 1_000L * it, listOf("TRX-0112%04d".format(it)))
    }

    /** Dipanggil sebelum tiap halaman ringkasan dijawab, untuk mengubah data di tengah pemuatan. */
    var beforeSummaryPage: (page: Int) -> Unit = {}
    var failSummaryPage: Int? = null
    var failNoteSearch = false

    /** Nama pelanggan yang sudah lunas: tidak ada lagi di ringkasan, tetapi notanya tetap ada. */
    var paidOff = emptySet<String>()
    var failReceivablesPage: Int? = null
    val requests = mutableListOf<HttpUrl>()

    /** Pembayaran yang tersimpan di server, per kunci. */
    val payments = LinkedHashMap<String, JsonObject>()
    val sentPayments = mutableListOf<JsonObject>()
    var paymentAnswer = PaymentAnswer()

    /** Shift yang sudah terlalu lama ditutup untuk menerima cicilan susulan. */
    var longClosedShifts = emptySet<String>()

    /** Dipanggil saat pembayaran sampai, sebelum dijawab. */
    var beforePayment: () -> Unit = {}

    val paidTotal: Long get() = payments.values.sumOf { it.long("amount") }

    /**
     * Nasib pembayaran berikutnya: [saves] berarti server menyimpannya, [status] null berarti jawabannya hilang di jalan. Tanpa
     * keduanya, server menjawab seperti biasa.
     */
    data class PaymentAnswer(val isNormal: Boolean = true, val saves: Boolean = false, val status: Int? = null, val code: String = "") {
        companion object {
            fun lost(saves: Boolean) = PaymentAnswer(isNormal = false, saves = saves)
            fun error(status: Int, code: String, saves: Boolean = false) = PaymentAnswer(false, saves, status, code)
        }
    }

    val repository = V1ReceivableRepository { api }

    private val api: ReceivableV1Api by lazy {
        Retrofit.Builder()
            .baseUrl("http://server.test/")
            .client(OkHttpClient.Builder().dispatcher(Dispatcher(SameThread())).addInterceptor(Interceptor(::answer)).build())
            .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ReceivableV1Api::class.java)
    }

    private fun answer(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        requests += url
        val page = url.queryParameter("page")?.toInt() ?: 1
        val limit = url.queryParameter("limit")?.toInt() ?: 20
        fun reply(status: Int, body: String) = Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            .code(status).message("test").body(body.toResponseBody("application/json".toMediaType())).build()
        if (url.encodedPath == "/api/v1/receivable-payments/batch") {
            val body = Json.parseToJsonElement(Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8()).jsonObject
            sentPayments += body
            beforePayment()
            val answer = paymentAnswer
            if (!answer.isNormal) {
                if (answer.saves) payments[body.text("idempotencyKey")] = body
                if (answer.status == null) throw IOException("terputus")
                return reply(answer.status, """{"error":{"code":"${answer.code}","message":"x"}}""")
            }
            // Shift tidak termasuk isi yang dibandingkan server.
            val saved = payments[body.text("idempotencyKey")]
            val outstanding = debtors.filter { it.id == body.text("customerId") }.sumOf { it.remaining * it.notes.size } -
                payments.values.filter { it.text("customerId") == body.text("customerId") }.sumOf { it.long("amount") }
            when {
                saved != null && saved - "cashSessionId" != body - "cashSessionId" -> return reply(409, """{"error":{"code":"IDEMPOTENCY_KEY_REUSED","message":"x"}}""")
                saved == null && body["cashSessionId"]?.jsonPrimitive?.content in longClosedShifts ->
                    return reply(409, """{"error":{"code":"CASH_SESSION_CLOSED_TOO_LONG","message":"x","details":{"closedAt":"2026-12-20T10:00:00Z","maxHoursAfterClose":48}}}""")
                saved == null && outstanding <= 0 -> return reply(409, """{"error":{"code":"RECEIVABLE_ALREADY_PAID","message":"x"}}""")
                saved == null && body.long("amount") > outstanding ->
                    return reply(409, """{"error":{"code":"RECEIVABLE_PAYMENT_EXCEEDS_BALANCE","message":"x"}}""")
            }
            payments[body.text("idempotencyKey")] = body
            return reply(201, """{"data":{"id":"p-${payments.size}","amount":${body.long("amount")},"method":"${body.text("method")}"}}""")
        }
        if (url.encodedPath.endsWith("/receipt")) {
            val id = url.pathSegments[url.pathSegments.size - 2]
            return reply(200, """{"data":{"payment":{"id":"$id","paymentNumber":"RCP-1","customerId":"cust-1","customerName":"Pak Budi","amount":200000,"method":"CASH"},"tenantName":"Toko","receivableRemaining":50000}}""")
        }
        if (limit > 100) return reply(400, """{"error":{"code":"VALIDATION_ERROR","message":"limit"}}""")
        val rows = when (url.encodedPath) {
            "/api/v1/receivables/summary/customers" -> {
                beforeSummaryPage(page)
                if (failSummaryPage == page) return reply(500, """{"error":{"code":"INTERNAL_SERVER_ERROR","message":"x"}}""")
                // Urutan server: sisa terbesar dulu.
                debtors.filter { it.name !in paidOff }.sortedByDescending { it.remaining }.map {
                    """{"customerId":"${it.id}","customerCode":"${it.id}","customerName":"${it.name}","outstandingAmount":${it.remaining},""" +
                        """"totalAmount":${it.remaining},"unpaidCount":${it.notes.size},"earliestDueDate":"2027-01-10"}"""
                }
            }
            "/api/v1/receivables" -> {
                if (failReceivablesPage == page) return reply(500, """{"error":{"code":"INTERNAL_SERVER_ERROR","message":"x"}}""")
                val search = url.queryParameter("search")
                if (search != null && failNoteSearch) return reply(500, """{"error":{"code":"INTERNAL_SERVER_ERROR","message":"x"}}""")
                val customer = url.queryParameter("customerId")
                val status = url.queryParameter("status")
                debtors.filter { customer == null || it.id == customer }.flatMap { debtor ->
                    debtor.notes.filter { search == null || it.contains(search, true) || debtor.name.contains(search, true) }.map {
                        """{"id":"$it","receiptNumber":"$it","customerId":"${debtor.id}","customerName":"${debtor.name}","status":"UNPAID",""" +
                            """"amount":${debtor.remaining},"remainingAmount":${debtor.remaining},"dueDate":"2027-01-10"}"""
                    }
                }.takeIf { status == null || status == "UNPAID" }.orEmpty()
            }
            "/api/v1/receivable-payments" -> emptyList()
            else -> error("Tidak ditiru: ${url.encodedPath}")
        }
        val pages = (rows.size + limit - 1) / limit
        val data = rows.drop((page - 1) * limit).take(limit).joinToString(",", "[", "]")
        return reply(200, """{"data":$data,"meta":{"page":$page,"limit":$limit,"total":${rows.size},"totalPages":$pages}}""")
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.long(key: String) = getValue(key).jsonPrimitive.long

    private class SameThread : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() = Unit
        override fun shutdownNow(): MutableList<Runnable> = mutableListOf()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }
}
