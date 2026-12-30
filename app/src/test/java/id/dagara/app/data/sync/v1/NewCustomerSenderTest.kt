package id.dagara.app.data.sync.v1

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.customer.LocalCustomerService
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.model.SyncStatus
import id.dagara.app.data.model.CustomerCommand
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.sync.OfflineSyncCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Pelanggan baru dikirim tepat sebelum pembayaran, tidak pernah menjadi dua, dan kegagalannya punya sebab. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NewCustomerSenderTest {
    private lateinit var database: TbTerminalDatabase
    private val web = MockWebServer()
    private var now = 1_800_000_000_000L
    private var user: String? = "kasir-1"

    /** Isi kiriman yang sampai ke server, urut datangnya. */
    private val bodies = CopyOnWriteArrayList<String>()
    private val savedIds = linkedSetOf<String>()
    private var losesNextAnswer = false
    private var nextAnswer: MockResponse? = null

    @Before fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().build()
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = request.body.readUtf8()
                bodies += body
                nextAnswer?.let { nextAnswer = null; return it }
                val isNew = savedIds.add(Json.parseToJsonElement(body).jsonObject.getValue("clientGeneratedId").jsonPrimitive.content)
                if (losesNextAnswer) {
                    losesNextAnswer = false
                    return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                }
                return json(if (isNew) 201 else 200, """{"data":{"id":"srv-1","code":"CUS-1","name":"Dewi","isActive":true}}""")
            }
        }
        web.start()
    }

    @After fun tearDown() {
        web.shutdown()
        database.close()
    }

    private fun json(status: Int, body: String) =
        MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body)

    private fun refusal(status: Int, code: String) = json(status, """{"error":{"code":"$code","message":"x"}}""")

    /** Klien baru setiap kali: setelah sambungan putus, OkHttp sempat menghindari alamat yang sama. */
    private fun api() = Retrofit.Builder().baseUrl(web.url("/"))
        .client(OkHttpClient.Builder().retryOnConnectionFailure(false).build())
        .addConverterFactory(Json { ignoreUnknownKeys = true; explicitNulls = false }.asConverterFactory("application/json".toMediaType()))
        .build().create(SyncV1Api::class.java)

    private val engine by lazy { V1SyncEngine(database, ::api, deviceId = "android-test", clockMillis = { now }) }
    private fun sender(timeout: kotlin.time.Duration = 10.seconds) = NewCustomerSender(database, engine, { user }, { now }, timeout)

    private suspend fun dewi(): Long {
        val created = LocalCustomerService(database, "android-test", { now })
            .createOffline(CustomerCommand("Dewi", "0822", null, false, BigDecimal.ZERO, 0), "kasir-1")
        return database.customerDao().getByClientGeneratedId(created.id)!!.localId
    }

    private suspend fun serverId(localId: Long) = database.customerDao().getByLocalId(localId)?.serverId

    @Test fun `terkirim sekali walau diminta berkali-kali`() = runBlocking<Unit> {
        val dewi = dewi()
        repeat(3) { assertEquals(QueuedSendResult.Sent, sender().send(dewi)) }
        engine.runOnce("kasir-1")
        assertEquals(1, bodies.size)
        assertEquals("srv-1", serverId(dewi))
    }

    @Test fun `jawaban yang hilang tidak membuat pelanggan ganda`() = runBlocking<Unit> {
        val dewi = dewi()
        losesNextAnswer = true
        assertEquals(QueuedSendResult.Unreachable, sender().send(dewi))
        assertEquals("sudah tersimpan walau jawabannya hilang", 1, savedIds.size)
        assertEquals(QueuedSendResult.Sent, sender().send(dewi))
        assertEquals(1, savedIds.size)
        assertEquals("isi kiriman ulangnya sama persis", 1, bodies.toSet().size)
    }

    @Test fun `ditolak karena datanya, tetap tersimpan di HP`() = runBlocking<Unit> {
        val dewi = dewi()
        nextAnswer = refusal(409, "CUSTOMER_PHONE_EXISTS")
        assertEquals(QueuedSendResult.Refused("CUSTOMER_PHONE_EXISTS", 409, UserFacingErrorMapper.UNKNOWN, isFinal = true), sender().send(dewi))
        assertEquals(SyncStatus.FAILED, database.syncQueueDao().getAllNonSynced().single().status)
        assertEquals(QueuedSendResult.Sent, sender().send(dewi))
    }

    @Test fun `gangguan server dan permintaan menunggu dibedakan`() = runBlocking<Unit> {
        val dewi = dewi()
        nextAnswer = refusal(500, "INTERNAL_ERROR")
        assertEquals(QueuedSendResult.Refused("INTERNAL_ERROR", 500, UserFacingErrorMapper.UNKNOWN), sender().send(dewi))
        nextAnswer = refusal(426, "APP_UPDATE_REQUIRED")
        assertEquals("APP_UPDATE_REQUIRED", (sender().send(dewi) as QueuedSendResult.Refused).code)
        nextAnswer = refusal(503, "SERVICE_UNAVAILABLE")
        assertEquals(QueuedSendResult.Unreachable, sender().send(dewi))
    }

    @Test fun `selama server meminta menunggu tidak ada yang dikirim`() = runBlocking<Unit> {
        val dewi = dewi()
        nextAnswer = refusal(429, "RATE_LIMITED").setHeader("Retry-After", "40")
        assertEquals(40L, (sender().send(dewi) as QueuedSendResult.Refused).retryAfterSeconds)
        now += 10_000
        assertEquals(QueuedSendResult.Refused("RATE_LIMITED", 429, null, 30), sender().send(dewi))
        assertEquals(1, bodies.size)
        now += 30_000
        assertEquals(QueuedSendResult.Sent, sender().send(dewi))
    }

    @Test fun `pelanggan kasir lain dan sesi yang habis tidak dikirim`() = runBlocking<Unit> {
        val dewi = dewi()
        user = "kasir-2"
        assertEquals(QueuedSendResult.OwnedByOther, sender().send(dewi))
        user = null
        assertEquals(QueuedSendResult.SignInRequired, sender().send(dewi))
        assertEquals(0, bodies.size)
    }

    @Test fun `antrean lain yang masih dikirim tidak ditunggu selamanya`() = runBlocking<Unit> {
        val dewi = dewi()
        val otherRunDone = CompletableDeferred<Unit>()
        val isHeld = CompletableDeferred<Unit>()
        val otherRun = launch { OfflineSyncCoordinator.withSyncLock { isHeld.complete(Unit); otherRunDone.await() } }
        isHeld.await()
        assertEquals(QueuedSendResult.Busy, sender(timeout = 400.milliseconds).send(dewi))
        assertEquals(0, bodies.size)

        // Putaran itu ternyata sudah mengirim pelanggannya, tetapi masih mengirim data lain.
        val paying = async { sender().send(dewi) }
        delay(100)
        val saved = database.customerDao().getByLocalId(dewi)!!
        database.customerDao().upsert(saved.copy(serverId = "srv-1", syncStatus = SyncStatus.SYNCED))
        assertEquals(QueuedSendResult.Sent, paying.await())
        otherRunDone.complete(Unit)
        otherRun.join()
    }
}
