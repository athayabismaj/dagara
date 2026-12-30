package id.dagara.app.ui.produk.shared

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OnScreenReturnedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class ControlledLifecycleOwner(initial: Lifecycle.State) : LifecycleOwner {
        val registry = LifecycleRegistry(this).apply { currentState = initial }
        override val lifecycle: Lifecycle get() = registry
    }

    private class TestStoreOwner : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun tidakDipanggilSaatBukaAwal_danDipanggilSetiapKembali() {
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)
        val storeOwner = TestStoreOwner()
        var returnedCount = 0

        composeRule.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalViewModelStoreOwner provides storeOwner,
            ) {
                OnScreenReturned(key = "k1") { returnedCount++ }
            }
        }

        composeRule.waitForIdle()
        assertEquals(0, returnedCount)

        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()
        assertEquals("ON_RESUME pertama tidak memanggil callback", 0, returnedCount)

        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.CREATED
        }
        composeRule.waitForIdle()
        assertEquals(0, returnedCount)

        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()
        assertEquals("Kembali setelah ON_PAUSE/ON_STOP memanggil 1x", 1, returnedCount)

        composeRule.runOnIdle {
            lifecycleOwner.registry.currentState = Lifecycle.State.STARTED
            lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()
        assertEquals("Kembali kedua memanggil lagi", 2, returnedCount)
    }

    @Test
    fun bukaLangsungDiResumedTidakMemanggilCallback() {
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.RESUMED)
        val storeOwner = TestStoreOwner()
        var returnedCount = 0

        composeRule.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalViewModelStoreOwner provides storeOwner,
            ) {
                OnScreenReturned(key = "k-resumed") { returnedCount++ }
            }
        }

        composeRule.waitForIdle()
        assertEquals(0, returnedCount)
    }

    @Test
    fun keluarSebelumResumePertamaLaluKembaliTetapMemanggilCallback() {
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.STARTED)
        val storeOwner = TestStoreOwner()
        var mounted by mutableStateOf(true)
        var returnedCount = 0

        composeRule.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalViewModelStoreOwner provides storeOwner,
            ) {
                if (mounted) {
                    OnScreenReturned(key = "k-fast") { returnedCount++ }
                }
            }
        }

        composeRule.waitForIdle()
        assertEquals(0, returnedCount)

        // Simulasi tap cepat sebelum animasi masuk selesai (dilepas dari komposisi sebelum ON_RESUME).
        composeRule.runOnIdle { mounted = false }
        composeRule.waitForIdle()
        assertEquals(0, returnedCount)

        // Dipasang kembali di ViewModelStoreOwner yang sama lalu masuk RESUMED.
        composeRule.runOnIdle { mounted = true }
        composeRule.waitForIdle()
        composeRule.runOnIdle { lifecycleOwner.registry.currentState = Lifecycle.State.RESUMED }
        composeRule.waitForIdle()
        assertEquals(1, returnedCount)
    }

    @Test
    fun gantiKeyTidakLangsungMemicuCallbackDiGateBaru() {
        val lifecycleOwner = ControlledLifecycleOwner(Lifecycle.State.RESUMED)
        val storeOwner = TestStoreOwner()
        var key by mutableStateOf("tenant-a-user-a")
        var returnedCount = 0

        composeRule.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalViewModelStoreOwner provides storeOwner,
            ) {
                OnScreenReturned(key = key) { returnedCount++ }
            }
        }

        composeRule.waitForIdle()
        assertEquals(0, returnedCount)

        composeRule.runOnIdle { key = "tenant-b-user-b" }
        composeRule.waitForIdle()
        assertEquals("Gate baru untuk akun/usaha baru tidak boleh memicu returned", 0, returnedCount)
    }
}
