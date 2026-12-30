package id.dagara.app

import id.dagara.app.data.remote.UserFacingErrorMapper
import android.app.Application
import android.os.Build
import android.os.StrictMode
import coil.Coil
import id.dagara.app.data.di.AppContainer
import id.dagara.app.data.di.DefaultAppContainer
import id.dagara.app.data.local.retention.LocalTempFileCleaner
import id.dagara.app.data.media.BackendMediaUrlResolver
import id.dagara.app.data.media.CoilImageLoaderFactory
import id.dagara.app.data.telemetry.SentryCrashReporter
import id.dagara.app.data.worker.StockAlertScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DagaraApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        enableDebugStrictModeIfApplicable()
        SentryCrashReporter.initIfEnabled(this)
        appContainer = DefaultAppContainer(this)
        UserFacingErrorMapper.phoneHasInternet = { appContainer.networkMonitor.isOnline() }
        BackendMediaUrlResolver.activeBaseUrlProvider = appContainer.activeServerBaseUrlProvider
        Coil.setImageLoader(
            CoilImageLoaderFactory.create(
                context = this,
                okHttpClient = CoilImageLoaderFactory.createCleanHttpClient(
                    accessTokenProvider = appContainer.mediaAccessTokenProvider,
                    activeBaseUrlProvider = appContainer.activeServerBaseUrlProvider,
                ),
            )
        )
        CoroutineScope(Dispatchers.IO).launch {
            // Membuka database selagi layar pertama disiapkan, jadi tidak menambah waktu tunggu.
            if (!appContainer.databaseGate.open()) return@launch
            runCatching { StockAlertScheduler.followSession(this@DagaraApplication, appContainer.sessionManager.activeSessionFlow) }
        }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                LocalTempFileCleaner.cleanLegacyBackupArtifacts(this@DagaraApplication)
            }
            if (!appContainer.databaseGate.open()) return@launch
            runCatching {
                val prefs = appContainer.localAppSettingsDataSource.getDevicePreferences()
                id.dagara.app.ui.barcode.BarcodeFeedbackHelper.isSoundEnabled = prefs.scannerSoundFeedback
                id.dagara.app.ui.barcode.BarcodeFeedbackHelper.isVibrateEnabled = prefs.scannerVibrateFeedback
            }
            runCatching {
                appContainer.localAppSettingsDataSource.observeTerminalConfig().collectLatest { cfg ->
                    SentryCrashReporter.updateTerminalCode(cfg.terminalCode)
                }
            }
        }
    }

    private fun enableDebugStrictModeIfApplicable() {
        if (!BuildConfig.DEBUG) return
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build()
        )
    }

    /** Android di HP tidak pernah memanggilnya; Robolectric memanggilnya sesudah tiap test. */
    override fun onTerminate() {
        UserFacingErrorMapper.phoneHasInternet = null
        super.onTerminate()
    }
}
