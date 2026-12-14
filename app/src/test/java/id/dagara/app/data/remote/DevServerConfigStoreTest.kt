package id.dagara.app.data.remote

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DevServerConfigStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("dagara_dev_server_config", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun physicalDeviceUsesDetectedLanBaseUrlWhenDefaultIsEmulatorHost() {
        val store = DevServerConfigStore(
            context = context,
            isPhysicalDeviceProvider = { true },
            devLanBaseUrl = "http://192.168.1.7:8081/",
        )

        assertEquals(
            "http://192.168.1.7:8081/",
            store.resolveDefaultDebugBaseUrl("http://10.0.2.2:8081/"),
        )
        assertEquals(
            "http://192.168.1.7:8081/",
            store.resolveBaseUrl("http://10.0.2.2:8081/"),
        )
    }

    @Test
    fun emulatorKeepsEmulatorHostEvenWhenLanIpIsPresent() {
        val store = DevServerConfigStore(
            context = context,
            isPhysicalDeviceProvider = { false },
            devLanBaseUrl = "http://192.168.1.7:8081/",
        )

        assertEquals(
            "http://10.0.2.2:8081/",
            store.resolveDefaultDebugBaseUrl("http://10.0.2.2:8081/"),
        )
        assertEquals(
            "http://10.0.2.2:8081/",
            store.resolveBaseUrl("http://10.0.2.2:8081/"),
        )
    }

    @Test
    fun explicitManualOverrideTakesPriorityOverPhysicalDeviceLanUrl() {
        val store = DevServerConfigStore(
            context = context,
            isPhysicalDeviceProvider = { true },
            devLanBaseUrl = "http://192.168.1.7:8081/",
        )

        store.setBaseUrlOverride("http://192.168.1.99:8081")
        assertEquals(
            "http://192.168.1.99:8081/",
            store.resolveBaseUrl("http://10.0.2.2:8081/"),
        )

        store.setBaseUrlOverride(null)
        assertEquals(
            "http://192.168.1.7:8081/",
            store.resolveBaseUrl("http://10.0.2.2:8081/"),
        )
    }

    @Test
    fun explicitNonEmulatorDefaultUrlIsNotRewrittenOnPhysicalDevice() {
        val store = DevServerConfigStore(
            context = context,
            isPhysicalDeviceProvider = { true },
            devLanBaseUrl = "http://192.168.1.7:8081/",
        )

        assertEquals(
            "http://localhost:9999/",
            store.resolveBaseUrl("http://localhost:9999/"),
        )
        assertEquals(
            "http://10.0.0.5:8081/",
            store.resolveBaseUrl("http://10.0.0.5:8081/"),
        )
    }

    @Test
    fun emulatorAndPhysicalDeviceHeuristicHandlesKnownSignatures() {
        // Default Robolectric runtime must not be misclassified as physical phone
        assertFalse(DevServerConfigStore.isPhysicalAndroidDevice())
        assertFalse(
            DevServerConfigStore.isPhysicalAndroidDevice(
                fingerprint = null,
                model = null,
                manufacturer = null,
                brand = null,
                device = null,
                product = null,
                hardware = null,
            )
        )
        assertFalse(
            DevServerConfigStore.isPhysicalAndroidDevice(
                fingerprint = "google/sdk_gphone64_arm64/emu64a:14/UE1A/1234:userdebug/dev-keys",
                model = "sdk_gphone64_arm64",
                manufacturer = "Google",
                brand = "google",
                device = "emu64a",
                product = "sdk_gphone64_arm64",
                hardware = "ranchu",
            )
        )
        assertTrue(
            DevServerConfigStore.isPhysicalAndroidDevice(
                fingerprint = "samsung/dm1qxxx/dm1q:14/UP1A.231005.007/S911BXXU3:user/release-keys",
                model = "SM-S911B",
                manufacturer = "samsung",
                brand = "samsung",
                device = "dm1q",
                product = "dm1qxxx",
                hardware = "qcom",
            )
        )
        assertTrue(
            DevServerConfigStore.isPhysicalAndroidDevice(
                fingerprint = "Xiaomi/marble_global/marble:14/UKQ1.230804.001/V816:user/release-keys",
                model = "23049PCD8G",
                manufacturer = "Xiaomi",
                brand = "POCO",
                device = "marble",
                product = "marble_global",
                hardware = "qcom",
            )
        )
    }

    @Test
    fun networkModuleRoutesEmulatorDefaultUrlToMockServerOnPhysicalDevice() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":{"status":"ready","service":"dagara-be","database":"up"},"meta":null}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"data":{"dagara":{"minSupportedVersion":"1.0.0","latestVersion":"1.0.8"}},"meta":null}"""
            )
        )
        server.start()
        try {
            val store = DevServerConfigStore(
                context = context,
                isPhysicalDeviceProvider = { true },
                devLanBaseUrl = server.url("/").toString(),
            )
            val module = NetworkModule(
                context = context,
                baseUrl = "http://10.0.2.2:8081/",
                devServerConfigStore = store,
                deviceIdProvider = { "physical-phone-01" },
            )

            val readinessResp = module.healthApi.getReadiness()
            val configResp = module.appConfigApi.getAppConfig()

            assertTrue(readinessResp.isSuccessful)
            assertTrue(configResp.isSuccessful)
            assertEquals("/api/v1/readiness", server.takeRequest().path)
            assertEquals("/api/v1/app-config", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun releaseModeDisablesAllRuntimeOverridesAndAlwaysUsesConfiguredReleaseUrl() {
        val debugStore = DevServerConfigStore(
            context = context,
            isPhysicalDeviceProvider = { true },
            devLanBaseUrl = "http://192.168.1.7:8081/",
            isDebugBuild = true,
        )
        debugStore.setBaseUrlOverride("http://192.168.1.99:8081/")
        debugStore.setDebugDeviceIdOverride("debug-device-01")

        val releaseStore = DevServerConfigStore(
            context = context,
            isPhysicalDeviceProvider = { true },
            devLanBaseUrl = "http://192.168.1.7:8081/",
            isDebugBuild = false,
        )

        assertFalse(releaseStore.isRuntimeOverrideEnabled)
        assertNull(releaseStore.getBaseUrlOverride())
        assertNull(releaseStore.getDebugDeviceIdOverride())

        // Mutating in release mode is a complete no-op
        releaseStore.setBaseUrlOverride("https://attacker.invalid/")
        releaseStore.setDebugDeviceIdOverride("spoofed-device")
        assertNull(releaseStore.getBaseUrlOverride())
        assertNull(releaseStore.getDebugDeviceIdOverride())

        assertEquals(
            "https://api.dagara.id/",
            releaseStore.resolveDefaultDebugBaseUrl("https://api.dagara.id"),
        )
        assertEquals(
            "https://api.dagara.id/",
            releaseStore.resolveBaseUrl("https://api.dagara.id/"),
        )
    }

    @Test
    fun networkModuleRejectsNonHttpsBaseUrlInReleaseMode() {
        val releaseStore = DevServerConfigStore(
            context = context,
            isDebugBuild = false,
        )
        val failure = runCatching {
            NetworkModule(
                context = context,
                baseUrl = "https://api.dagara.id/",
                devServerConfigStore = releaseStore,
                isDebugBuild = false,
            )
        }.exceptionOrNull()

        // In debug unit tests BuildConfig.BASE_URL is http://10.0.2.2:8081/, so release mode must fail-fast.
        assertTrue(failure is IllegalArgumentException)
    }
}
