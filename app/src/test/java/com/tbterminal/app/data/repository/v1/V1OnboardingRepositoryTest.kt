package com.tbterminal.app.data.repository.v1

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tbterminal.app.data.local.database.LocalAppSettingsDataSource
import com.tbterminal.app.data.local.database.TbTerminalDatabase
import com.tbterminal.app.data.remote.NetworkModule
import com.tbterminal.app.data.remote.v1.OnboardingV1Api
import com.tbterminal.app.data.repository.RepositoryResult
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class V1OnboardingRepositoryTest {
    private lateinit var database: TbTerminalDatabase
    private lateinit var localDataSource: LocalAppSettingsDataSource

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TbTerminalDatabase::class.java,
        ).allowMainThreadQueries().build()
        localDataSource = LocalAppSettingsDataSource(database.appSettingDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun getStatus_parsesChecklistAndRequiredCounts() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "data": {
                    "ready": false,
                    "completedRequired": 2,
                    "totalRequired": 4,
                    "items": [
                      {"key": "outlet_identity", "done": true, "required": true, "detail": "TB Maju"},
                      {"key": "tax_and_rounding_reviewed", "done": true, "required": true, "detail": "PPN 11%"},
                      {"key": "has_cashier", "done": false, "required": true, "detail": "Belum ada kasir aktif"},
                      {"key": "has_terminal", "done": false, "required": true, "detail": "Belum ada terminal"},
                      {"key": "payment_identity", "done": false, "required": false, "detail": "Opsional"}
                    ]
                  },
                  "meta": null
                }
                """.trimIndent()
            )
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(NetworkModule.NETWORK_JSON.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(OnboardingV1Api::class.java)
            val repo = V1OnboardingRepository(onboardingApiProvider = { api })

            val res = repo.getStatus() as RepositoryResult.Success
            val status = res.data

            assertFalse(status.ready)
            assertEquals(2, status.completedRequired)
            assertEquals(4, status.totalRequired)
            assertEquals(5, status.items.size)
            assertTrue(status.isDone(OnboardingItemKey.OUTLET_IDENTITY))
            assertFalse(status.isDone(OnboardingItemKey.HAS_TERMINAL))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun onboardingSeenFlag_isPerTenantAndSurvivesTenantScopedClear() = runTest {
        assertFalse(localDataSource.hasSeenOnboardingFullScreen("ten-A"))
        assertFalse(localDataSource.hasSeenOnboardingFullScreen("ten-B"))

        localDataSource.markOnboardingFullScreenSeen("ten-A")
        assertTrue(localDataSource.hasSeenOnboardingFullScreen("ten-A"))
        assertFalse(localDataSource.hasSeenOnboardingFullScreen("ten-B"))

        // Switching tenants clears tenant-scoped settings but preserves per-tenant seen flag
        localDataSource.clearTenantScopedSettings()
        assertTrue(localDataSource.hasSeenOnboardingFullScreen("ten-A"))
    }
}
