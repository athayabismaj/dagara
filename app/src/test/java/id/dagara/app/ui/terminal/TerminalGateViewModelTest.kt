package id.dagara.app.ui.terminal

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.local.database.TbTerminalDatabase
import id.dagara.app.data.local.receipt.TerminalReceiptSequenceManager
import id.dagara.app.data.remote.ApiEnvelope
import id.dagara.app.data.remote.dto.TerminalV1Dto
import id.dagara.app.data.remote.v1.TerminalV1Api
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TerminalGateViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var database: TbTerminalDatabase
    private var isOnline = true
    private var terminal: TerminalV1Dto? = TerminalV1Dto(id = "t", terminalCode = "04", deviceId = DEVICE, label = "Kasir 04")

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TbTerminalDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
    }

    @After fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    // Hanya pemeriksaan perangkat yang boleh dipanggil gerbang.
    private val api = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(TerminalV1Api::class.java)) { _, method, _ ->
        check(method.name == "getMyTerminal") { method.name }
        if (!isOnline) throw IOException("offline")
        Response.success(ApiEnvelope(data = terminal))
    } as TerminalV1Api

    private fun open() = TerminalGateViewModel(
        TerminalReceiptSequenceManager(
            database = database,
            localAppSettingsDataSource = LocalAppSettingsDataSource(database.appSettingDao()),
            deviceIdProvider = { DEVICE },
            clockMillis = { 1_000L },
            elapsedRealtimeMillis = { 1_000L },
            terminalApiProvider = { api },
        ),
    )

    @Test fun `HP yang sudah terdaftar tetap masuk saat offline`() = runTest(dispatcher) {
        open()
        advanceUntilIdle()
        isOnline = false
        val gate = open()
        advanceUntilIdle()
        assertEquals(TerminalGateState.Registered("04"), gate.state.value)
    }

    @Test fun `HP yang belum terdaftar ditahan lalu masuk setelah didaftarkan pemilik`() = runTest(dispatcher) {
        val registered = terminal
        terminal = null
        val gate = open()
        advanceUntilIdle()
        assertEquals(TerminalGateState.Unregistered(DEVICE), gate.state.value)

        terminal = registered
        gate.check()
        assertEquals(TerminalGateState.Checking, gate.state.value)
        advanceUntilIdle()
        assertEquals(TerminalGateState.Registered("04"), gate.state.value)
    }

    @Test fun `HP yang belum pernah diperiksa dan sedang offline diminta tersambung dulu`() = runTest(dispatcher) {
        isOnline = false
        val gate = open()
        advanceUntilIdle()
        assertTrue(gate.state.value is TerminalGateState.Error)
    }

    @Test fun `HP yang dinonaktifkan pemilik ditahan setelah server terjangkau`() = runTest(dispatcher) {
        open()
        advanceUntilIdle()
        terminal = terminal?.copy(isActive = false)
        val gate = open()
        advanceUntilIdle()
        assertTrue(gate.state.value is TerminalGateState.Inactive)
    }

    private companion object {
        const val DEVICE = "android-uji"
    }
}
