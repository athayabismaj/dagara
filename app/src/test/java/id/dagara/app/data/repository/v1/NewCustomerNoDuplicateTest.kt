package id.dagara.app.data.repository.v1

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.customer.LocalCustomerService
import id.dagara.app.data.local.database.CustomerLocalDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.model.Customer
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.remote.v1.CatalogV1Api
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.data.sync.v1.V1SyncEngine
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** Pelanggan baru dari kasir tersimpan sekali di server, juga saat offline atau jawabannya hilang. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NewCustomerNoDuplicateTest {
    private lateinit var database: TbTerminalDatabase
    private val web = MockWebServer()

    /** Pelanggan yang benar-benar tersimpan di server, menurut `deviceId` + `clientGeneratedId`. */
    private val saved = linkedMapOf<String, JsonObject>()
    private var losesNextAnswer = false
    private var refusesNext = false
    private var isOffline = false

    @Before fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().build()
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                if (refusesNext) {
                    refusesNext = false
                    return json(409, """{"error":{"code":"CUSTOMER_PHONE_EXISTS","message":"Nomor sudah dipakai."}}""")
                }
                val key = "${request.getHeader("X-Device-Id")}:${body.getValue("clientGeneratedId").jsonPrimitive.content}"
                val isNew = saved.putIfAbsent(key, body) == null
                if (losesNextAnswer) {
                    losesNextAnswer = false
                    return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                }
                val id = "srv-${saved.keys.indexOf(key) + 1}"
                val name = saved.getValue(key).getValue("name")
                return json(if (isNew) 201 else 200, """{"data":{"id":"$id","code":"CUS-1","name":$name,"isActive":true}}""")
            }
        }
        web.start()
    }

    private fun json(status: Int, body: String) =
        MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body)

    @After fun tearDown() {
        web.shutdown()
        database.close()
    }

    /** Klien baru setiap kali: setelah sambungan putus, OkHttp sempat menghindari alamat yang sama. */
    private fun retrofit() =
        Retrofit.Builder().baseUrl(web.url("/"))
            .client(OkHttpClient.Builder().retryOnConnectionFailure(false).build())
            .addConverterFactory(Json { ignoreUnknownKeys = true; explicitNulls = false }.asConverterFactory("application/json".toMediaType()))
            .build()

    private val repository by lazy {
        OfflineCapableCustomerRepository(
            online = V1CustomerRepository({ retrofit().create(CatalogV1Api::class.java) }, database.customerDao(), { DEVICE }),
            localCustomerService = LocalCustomerService(database, DEVICE),
            customerLocalDataSource = CustomerLocalDataSource(database.customerDao()),
            isOffline = { isOffline },
            ownerUserIdProvider = { "kasir-1" },
        )
    }

    private suspend fun send() = V1SyncEngine(database, { retrofit().create(SyncV1Api::class.java) }, deviceId = DEVICE).runOnce("kasir-1")

    private fun dewi(key: String? = null) = CustomerCommand("Dewi", "0822", null, false, BigDecimal.ZERO, 0, clientGeneratedId = key)

    private fun RepositoryResult<Customer>.customer() = (this as RepositoryResult.Success).data

    private suspend fun cachedNames() = database.customerDao().getCachedCustomers(null, null, 50, 0).map { it.name }

    @Test fun `offline tersimpan di HP lalu terkirim sekali`() = runBlocking {
        isOffline = true
        val created = repository.createCustomer(dewi()).customer()
        assertTrue(created.isUnsent)
        assertEquals(listOf("Dewi"), repository.getUnsentCustomers("dew").map { it.name })
        assertTrue(repository.getUnsentCustomers("budi").isEmpty())

        isOffline = false
        send()
        send()
        assertEquals(1, saved.size)
        assertTrue(repository.getUnsentCustomers(null).isEmpty())
        assertEquals("srv-1", database.customerDao().getByClientGeneratedId(created.id)?.serverId)
        assertEquals(listOf("Dewi"), cachedNames())
    }

    @Test fun `jawaban server hilang tetap menjadi satu pelanggan`() = runBlocking {
        losesNextAnswer = true
        val created = repository.createCustomer(dewi()).customer()
        assertTrue(created.isUnsent)
        assertEquals("sudah tersimpan walau jawabannya hilang", 1, saved.size)

        send().let { assertEquals(it.toString(), 1, it.synced) }
        assertEquals(1, saved.size)
        assertEquals("srv-1", database.customerDao().getByClientGeneratedId(created.id)?.serverId)
    }

    @Test fun `mencoba lagi dengan kunci yang sama tidak menambah antrean atau pelanggan`() = runBlocking {
        isOffline = true
        val first = repository.createCustomer(dewi("kunci-1")).customer()
        val second = repository.createCustomer(dewi("kunci-1")).customer()
        assertEquals(first.id, second.id)
        assertEquals(listOf("Dewi"), cachedNames())

        isOffline = false
        assertEquals("srv-1", repository.createCustomer(dewi("kunci-1")).customer().id)
        send()
        assertEquals(1, saved.size)
    }

    @Test fun `penolakan server tidak diam-diam masuk antrean`() = runBlocking {
        refusesNext = true
        val result = repository.createCustomer(dewi())
        assertEquals("CUSTOMER_PHONE_EXISTS", (result as RepositoryResult.Error).code)
        assertTrue(repository.getUnsentCustomers(null).isEmpty())
        assertFalse("Dewi" in cachedNames())
    }

    private companion object {
        const val DEVICE = "android-test"
    }
}
