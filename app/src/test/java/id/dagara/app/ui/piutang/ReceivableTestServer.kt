package id.dagara.app.ui.piutang

import id.dagara.app.data.remote.v1.ReceivableV1Api
import id.dagara.app.data.repository.v1.V1ReceivableRepository
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
    var failReceivablesPage: Int? = null
    val requests = mutableListOf<HttpUrl>()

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
        if (limit > 100) return reply(400, """{"error":{"code":"VALIDATION_ERROR","message":"limit"}}""")
        val rows = when (url.encodedPath) {
            "/api/v1/receivables/summary/customers" -> {
                beforeSummaryPage(page)
                if (failSummaryPage == page) return reply(500, """{"error":{"code":"INTERNAL_SERVER_ERROR","message":"x"}}""")
                // Urutan server: sisa terbesar dulu.
                debtors.sortedByDescending { it.remaining }.map {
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

    private class SameThread : AbstractExecutorService() {
        override fun execute(command: Runnable) = command.run()
        override fun shutdown() = Unit
        override fun shutdownNow(): MutableList<Runnable> = mutableListOf()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }
}
