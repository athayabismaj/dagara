package id.dagara.app.ui.kasir.shift

import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** HP tiruan sendiri harus bisa dipercaya sebelum dipakai membuktikan "shift ditutup satu kali". */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ShiftPhoneTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * Pemeriksaan server di utas lain membuat test melanjutkan sebelum aplikasi selesai: langkah tutup shift
     * terlewat dan test gagal sekitar satu dari seratus kali saat komputer sibuk.
     */
    @Test
    fun appNeverWorksOutsideTheTestClock() = runTest(dispatcher) {
        val phone = ShiftPhone(this).also { it.open() }
        phone.openShift("300000")

        assertEquals(setOf(Thread.currentThread()), phone.kasir.healthCheckThreads)
        phone.close()
    }
}
