package id.dagara.app.data.remote

import android.content.Context
import id.dagara.app.BuildConfig
import id.dagara.app.data.local.id.DeviceIdProvider
import id.dagara.app.data.remote.dto.LogoutRequestDto
import id.dagara.app.data.remote.v1.AppConfigApi
import id.dagara.app.data.remote.v1.AuditV1Api
import id.dagara.app.data.remote.v1.AuthApi
import id.dagara.app.data.remote.v1.CashSessionV1Api
import id.dagara.app.data.remote.v1.CatalogV1Api
import id.dagara.app.data.remote.v1.CheckoutV1Api
import id.dagara.app.data.remote.v1.HealthApi
import id.dagara.app.data.remote.v1.ImportV1Api
import id.dagara.app.data.remote.v1.InventoryV1Api
import id.dagara.app.data.remote.v1.MembersV1Api
import id.dagara.app.data.remote.v1.OutletV1Api
import id.dagara.app.data.remote.v1.PurchasingV1Api
import id.dagara.app.data.remote.v1.ReportsV1Api
import id.dagara.app.data.remote.v1.SettingsV1Api
import id.dagara.app.data.remote.v1.SyncV1Api
import id.dagara.app.data.remote.v1.TerminalV1Api
import id.dagara.app.data.remote.v1.TokenRefreshApi
import id.dagara.app.data.remote.v1.TransactionV1Api
import id.dagara.app.data.session.SessionManager
import id.dagara.app.data.session.SharedPreferencesTokenStore
import id.dagara.app.data.session.TokenStore
import id.dagara.app.data.session.readOpenedMarker
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class NetworkModule(
    context: Context,
    baseUrl: String = BuildConfig.BASE_URL,
    private val serverEndpoint: ServerEndpoint = createServerEndpoint(context.applicationContext),
    private val deviceIdProvider: () -> String = {
        DeviceIdProvider(context.applicationContext, serverEndpoint).deviceId
    },
    private val isDebugBuild: Boolean = BuildConfig.DEBUG,
) {
    val tokenStore: TokenStore = SharedPreferencesTokenStore(context.applicationContext)
    val sessionManager: SessionManager = SessionManager(
        tokenStore = tokenStore,
        readOpenedMarker = { readOpenedMarker(context.applicationContext) },
    )

    private val json: Json
        get() = NETWORK_JSON

    fun activeBaseUrl(): String {
        return if (isDebugBuild) {
            serverEndpoint.resolveBaseUrl(normalizedBaseUrl)
        } else {
            normalizedBaseUrl
        }
    }

    private val normalizedBaseUrl: String = if (isDebugBuild) {
        baseUrl.asRetrofitBaseUrl()
    } else {
        BuildConfig.BASE_URL.asRetrofitBaseUrl().also { url ->
            require(url.startsWith("https://")) {
                "Build release wajib menggunakan BASE_URL HTTPS"
            }
        }
    }

    private val devDynamicBaseUrlInterceptor: okhttp3.Interceptor by lazy {
        okhttp3.Interceptor { chain ->
            val originalRequest = chain.request()
            if (!isDebugBuild) {
                return@Interceptor chain.proceed(originalRequest)
            }
            val targetBase = serverEndpoint.resolveBaseUrl(normalizedBaseUrl).toHttpUrlOrNull()
                ?: return@Interceptor chain.proceed(originalRequest)
            val currentUrl = originalRequest.url
            if (currentUrl.scheme == targetBase.scheme &&
                currentUrl.host == targetBase.host &&
                currentUrl.port == targetBase.port
            ) {
                return@Interceptor chain.proceed(originalRequest)
            }
            val rewrittenUrl = currentUrl.newBuilder()
                .scheme(targetBase.scheme)
                .host(targetBase.host)
                .port(targetBase.port)
                .build()
            chain.proceed(originalRequest.newBuilder().url(rewrittenUrl).build())
        }
    }

    internal val tokenRotationCoordinator = TokenRotationCoordinator()

    private val unauthenticatedHeadersInterceptor: StandardHeadersInterceptor by lazy {
        StandardHeadersInterceptor(
            tokenStore = null,
            deviceIdProvider = deviceIdProvider,
        )
    }

    private val authenticatedHeadersInterceptor: StandardHeadersInterceptor by lazy {
        StandardHeadersInterceptor(
            tokenStore = tokenStore,
            deviceIdProvider = deviceIdProvider,
            tokenRotationCoordinator = tokenRotationCoordinator,
        )
    }

    private val passwordChangeTokenInterceptor: PasswordChangeTokenInterceptor by lazy {
        PasswordChangeTokenInterceptor(
            sessionManager = sessionManager,
            coordinator = tokenRotationCoordinator,
            json = json,
        )
    }

    private val refreshOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .applyStandardTimeouts()
            .retryOnConnectionFailure(false)
            .apply {
                if (isDebugBuild) {
                    addInterceptor(devDynamicBaseUrlInterceptor)
                    HttpLoggingInterceptorFactory.create()?.let { addInterceptor(it) }
                }
            }
            .addInterceptor(unauthenticatedHeadersInterceptor)
            .addInterceptor(GlobalPolicyInterceptor(sessionManager))
            .build()
    }

    private val refreshApi: TokenRefreshApi by lazy {
        Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .client(refreshOkHttpClient)
            .addConverterFactory(json.asConverterFactory(JSON_MEDIA_TYPE))
            .build()
            .create(TokenRefreshApi::class.java)
    }

    private val preDispatchTracker = PreDispatchRequestTracker()

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .applyStandardTimeouts()
            .eventListenerFactory(preDispatchTracker.eventListenerFactory)
            .addInterceptor(preDispatchTracker.interceptor)
            .apply {
                if (isDebugBuild) {
                    addInterceptor(devDynamicBaseUrlInterceptor)
                    HttpLoggingInterceptorFactory.create()?.let { addInterceptor(it) }
                }
            }
            .addInterceptor(passwordChangeTokenInterceptor)
            .addInterceptor(authenticatedHeadersInterceptor)
            .addInterceptor(GlobalPolicyInterceptor(sessionManager))
            .authenticator(
                RefreshTokenAuthenticator(
                    tokenStore = tokenStore,
                    sessionManager = sessionManager,
                    refreshApi = refreshApi,
                    tokenRotationCoordinator = tokenRotationCoordinator,
                )
            )
            .addInterceptor(UnauthorizedInterceptor(sessionManager, tokenRotationCoordinator))
            .build()
    }

    private val healthOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(HEALTH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(HEALTH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(HEALTH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .apply {
                if (isDebugBuild) {
                    addInterceptor(devDynamicBaseUrlInterceptor)
                    HttpLoggingInterceptorFactory.create()?.let { addInterceptor(it) }
                }
            }
            .addInterceptor(unauthenticatedHeadersInterceptor)
            .addInterceptor(GlobalPolicyInterceptor(sessionManager))
            .build()
    }

    private val checkoutPreviewOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(PREVIEW_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(PREVIEW_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(PREVIEW_WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(PREVIEW_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .apply {
                if (isDebugBuild) {
                    addInterceptor(devDynamicBaseUrlInterceptor)
                    HttpLoggingInterceptorFactory.create()?.let { addInterceptor(it) }
                }
            }
            .addInterceptor(authenticatedHeadersInterceptor)
            .addInterceptor(GlobalPolicyInterceptor(sessionManager))
            .authenticator(
                RefreshTokenAuthenticator(
                    tokenStore = tokenStore,
                    sessionManager = sessionManager,
                    refreshApi = refreshApi,
                    tokenRotationCoordinator = tokenRotationCoordinator,
                )
            )
            .addInterceptor(UnauthorizedInterceptor(sessionManager, tokenRotationCoordinator))
            .build()
    }

    val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(JSON_MEDIA_TYPE))
            .build()
    }

    private val checkoutPreviewRetrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .client(checkoutPreviewOkHttpClient)
            .addConverterFactory(json.asConverterFactory(JSON_MEDIA_TYPE))
            .build()
    }

    private val healthRetrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(normalizedBaseUrl)
            .client(healthOkHttpClient)
            .addConverterFactory(json.asConverterFactory(JSON_MEDIA_TYPE))
            .build()
    }

    val authApi: AuthApi by lazy {
        retrofit.create(AuthApi::class.java)
    }

    val appConfigApi: AppConfigApi by lazy {
        healthRetrofit.create(AppConfigApi::class.java)
    }

    // Modular /api/v1 Go API interfaces aligned with OpenAPI tags
    val settingsV1Api: SettingsV1Api by lazy { retrofit.create(SettingsV1Api::class.java) }
    val membersV1Api: MembersV1Api by lazy { retrofit.create(MembersV1Api::class.java) }
    val terminalV1Api: TerminalV1Api by lazy { retrofit.create(TerminalV1Api::class.java) }
    val catalogV1Api: CatalogV1Api by lazy { retrofit.create(CatalogV1Api::class.java) }
    val inventoryV1Api: InventoryV1Api by lazy { retrofit.create(InventoryV1Api::class.java) }
    val outletV1Api: OutletV1Api by lazy { retrofit.create(OutletV1Api::class.java) }
    val businessHoursV1Api: id.dagara.app.data.remote.v1.BusinessHoursV1Api by lazy {
        retrofit.create(id.dagara.app.data.remote.v1.BusinessHoursV1Api::class.java)
    }
    val bankAccountV1Api: id.dagara.app.data.remote.v1.BankAccountV1Api by lazy {
        retrofit.create(id.dagara.app.data.remote.v1.BankAccountV1Api::class.java)
    }
    val onboardingV1Api: id.dagara.app.data.remote.v1.OnboardingV1Api by lazy {
        retrofit.create(id.dagara.app.data.remote.v1.OnboardingV1Api::class.java)
    }
    val importV1Api: ImportV1Api by lazy { retrofit.create(ImportV1Api::class.java) }
    val cashSessionV1Api: CashSessionV1Api by lazy { retrofit.create(CashSessionV1Api::class.java) }
    val checkoutV1Api: CheckoutV1Api by lazy { retrofit.create(CheckoutV1Api::class.java) }
    val transactionV1Api: TransactionV1Api by lazy { retrofit.create(TransactionV1Api::class.java) }
    val quotationV1Api: id.dagara.app.data.remote.v1.QuotationV1Api by lazy {
        retrofit.create(id.dagara.app.data.remote.v1.QuotationV1Api::class.java)
    }
    val receivableV1Api: id.dagara.app.data.remote.v1.ReceivableV1Api by lazy {
        retrofit.create(id.dagara.app.data.remote.v1.ReceivableV1Api::class.java)
    }
    val syncV1Api: SyncV1Api by lazy { retrofit.create(SyncV1Api::class.java) }
    val purchasingV1Api: PurchasingV1Api by lazy { retrofit.create(PurchasingV1Api::class.java) }
    val reportsV1Api: ReportsV1Api by lazy { retrofit.create(ReportsV1Api::class.java) }
    val exportsV1Api: id.dagara.app.data.remote.v1.ExportsV1Api by lazy {
        retrofit.create(id.dagara.app.data.remote.v1.ExportsV1Api::class.java)
    }
    val auditV1Api: AuditV1Api by lazy { retrofit.create(AuditV1Api::class.java) }

    init {
        sessionManager.configureRemoteLogout { accessToken, refreshToken ->
            val effectiveBaseUrl = if (isDebugBuild) {
                serverEndpoint.resolveBaseUrl(normalizedBaseUrl)
            } else {
                normalizedBaseUrl
            }
            val payload = json.encodeToString(LogoutRequestDto(refreshToken = refreshToken))
            val builder = Request.Builder()
                .url("${effectiveBaseUrl}api/v1/auth/logout")
                .header("Authorization", "Bearer $accessToken")
                .header(StandardHeadersInterceptor.HEADER_REQUEST_ID, UUID.randomUUID().toString())
                .header(
                    StandardHeadersInterceptor.HEADER_APP_NAME,
                    StandardHeadersInterceptor.APP_NAME_HEADER_VALUE,
                )
                .header(StandardHeadersInterceptor.HEADER_APP_VERSION, AppVersionInfo.versionName)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            val deviceId = deviceIdProvider().trim()
            if (deviceId.isNotEmpty()) {
                builder.header(StandardHeadersInterceptor.HEADER_DEVICE_ID, deviceId)
            }
            refreshOkHttpClient.newCall(builder.build()).enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) = Unit
                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    response.close()
                }
            })
        }
    }

    /** Preview v1 memakai klien preview (timeout ketat) agar fallback offline tetap cepat. */
    val checkoutV1PreviewApi: id.dagara.app.data.remote.v1.CheckoutV1Api by lazy {
        checkoutPreviewRetrofit.create(id.dagara.app.data.remote.v1.CheckoutV1Api::class.java)
    }

    val healthApi: HealthApi by lazy {
        healthRetrofit.create(HealthApi::class.java)
    }

    companion object {
        internal val NETWORK_JSON: Json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
        }
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
        private const val HEALTH_TIMEOUT_SECONDS = 2L
        private const val PREVIEW_CONNECT_TIMEOUT_SECONDS = 3L
        private const val PREVIEW_READ_TIMEOUT_SECONDS = 5L
        private const val PREVIEW_WRITE_TIMEOUT_SECONDS = 5L
        private const val PREVIEW_CALL_TIMEOUT_SECONDS = 7L
        private const val CONNECT_TIMEOUT_SECONDS = 10L
        private const val READ_TIMEOUT_SECONDS = 30L
        private const val WRITE_TIMEOUT_SECONDS = 30L
        private const val CALL_TIMEOUT_SECONDS = 45L
    }

    private fun OkHttpClient.Builder.applyStandardTimeouts(): OkHttpClient.Builder {
        return connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }
}

private fun String.asRetrofitBaseUrl(): String {
    val normalized = if (endsWith("/")) this else "$this/"
    require(normalized.startsWith("http://") || normalized.startsWith("https://")) {
        "BASE_URL harus menggunakan skema http atau https"
    }
    return normalized
}
